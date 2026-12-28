#include "http_ota.h"
#include "bt_ctrl.h"
#include "net_blynk.h"
#include "relay_ctrl.h"
#include "schedule_ctrl.h"
#include <WiFi.h>
#include <ArduinoOTA.h>
#include <Update.h>
#include <ESPmDNS.h>
#include <esp_ota_ops.h>
#include <esp_system.h>
#include <esp_task_wdt.h>

static bool otaPendingVerify = false;
static uint32_t otaBootStartMs = 0;

static bool otaServerStarted = false;
static bool arduinoOtaStarted = false;
static bool mdnsStarted = false;
static uint32_t lastOtaIpRaw = 0;
static uint32_t otaLastActivityMs = 0;

static char otaToken[65] = "";
static AuthRateLimiter otaAuthLimiter;
static bool otaUploadAuthorized = false;
static bool otaFirstChunkChecked = false;
static bool otaUpdateSucceeded = false;
static size_t otaBytesWritten = 0;
static const size_t MIN_OTA_FIRMWARE_BYTES = 32768;
static char lastOtaError[192] = "";

void initOtaRollbackGuard() {
  otaBootStartMs = millis();
  const esp_partition_t* running = esp_ota_get_running_partition();
  esp_ota_img_states_t otaState;
  if (running != nullptr && esp_ota_get_state_partition(running, &otaState) == ESP_OK) {
    if (otaState == ESP_OTA_IMG_PENDING_VERIFY) {
      otaPendingVerify = true;
      Serial.println("[OTA] Firmware baru dalam mode uji stabilitas (auto-rollback aktif jika crash)");
    }
  }
}

void processOtaRollbackGuard() {
  if (!otaPendingVerify) return;
  if ((millis() - otaBootStartMs) >= OTA_VERIFY_STABLE_MS) {
    otaPendingVerify = false;

    const uint32_t freeHeap = ESP.getFreeHeap();
    const esp_reset_reason_t rst = esp_reset_reason();
    const bool heapHealthy = (freeHeap >= OTA_MIN_HEALTHY_HEAP_BYTES);
    const bool btHealthy = (systemState == STATE_AP) || isBtReady();
    const bool resetClean = (rst != ESP_RST_PANIC &&
                             rst != ESP_RST_TASK_WDT &&
                             rst != ESP_RST_INT_WDT &&
                             rst != ESP_RST_WDT);

    if (heapHealthy && btHealthy && resetClean) {
      esp_err_t err = esp_ota_mark_app_valid_cancel_rollback();
      if (err == ESP_OK) {
        Serial.printf("[OTA] Firmware baru terverifikasi sehat (heap=%u B, BLE=%s) -> rollback dibatalkan\n",
                      (unsigned)freeHeap, btHealthy ? "OK" : "FAIL");
      } else {
        Serial.printf("[OTA] Gagal menandai firmware valid (err=0x%x)\n", (unsigned)err);
      }
    } else {
      Serial.printf("[OTA] Self-test GAGAL (heap=%u B, BLE=%u, rst=%s) -> rollback ke firmware sebelumnya!\n",
                    (unsigned)freeHeap, btHealthy ? 1U : 0U, getResetReasonStr());
      flushRelayNvsNow();
      esp_ota_mark_app_invalid_rollback_and_reboot();
    }
  }
}

bool isOtaPendingVerify() {
  return otaPendingVerify;
}

static void abortOtaCleanup() {
  otaActive = false;
  otaUpdateSucceeded = false;
  resetNetworkOtaIp();
}

static void sendJsonError(int httpCode, const char* rawMsg) {
  char clean[192];
  char body[240];
  sanitizeJsonInto(rawMsg, clean, sizeof(clean));
  snprintf(body, sizeof(body), "{\"ok\":false,\"error\":\"%s\"}", clean);
  httpServer.send(httpCode, "application/json", body);
}

static void captureUpdateError(const char* stage, size_t bytesSoFar) {
  char cleanErr[80];
  sanitizeJsonInto(Update.errorString(), cleanErr, sizeof(cleanErr));
  snprintf(
    lastOtaError, sizeof(lastOtaError),
    "%s (%u B, heap=%u, maxAlloc=%u): %s",
    stage, (unsigned)bytesSoFar,
    (unsigned)ESP.getFreeHeap(), (unsigned)ESP.getMaxAllocHeap(),
    cleanErr
  );
  Serial.printf("[HTTP-OTA] %s\n", lastOtaError);
}

void setOtaToken(const char* tokenStr) {
  strlcpy(otaToken, tokenStr ? tokenStr : "", sizeof(otaToken));
  if (otaToken[0] == '\0') {
    Serial.println("[WARN] OTA auth NONAKTIF. Set OTA_AUTH_TOKEN (config.h) atau NVS key \"ota_tok\" untuk unit produksi.");
  }
}

void resetNetworkOtaIp() {
  lastOtaIpRaw = 0;
}

static bool isOtaRequestAuthorized() {
#if PRODUCTION_SECURITY_MODE
  if (otaToken[0] == '\0') return false;
#else
  if (otaToken[0] == '\0') return true;
#endif
  uint32_t now = millis();
  if (otaAuthLimiter.isLocked(now)) return false;

  char supplied[68];
  strlcpy(supplied, httpServer.header("X-OTA-Token").c_str(), sizeof(supplied));
  trimCString(supplied);
  if (constantTimeEquals(supplied, otaToken)) {
    otaAuthLimiter.recordSuccess();
    return true;
  }
  otaAuthLimiter.recordFailure(now, OTA_AUTH_MAX_FAILURES, OTA_AUTH_LOCKOUT_MS);
  return false;
}

static bool requireOtaAuth() {
#if PRODUCTION_SECURITY_MODE
  if (otaToken[0] == '\0') {
    sendJsonError(503, "Mode produksi aktif tetapi token OTA belum di-provision pada NVS factory");
    return false;
  }
#endif
  if (otaAuthLimiter.isLocked(millis())) {
    sendJsonError(429, "Terlalu banyak percobaan token salah, coba lagi dalam 30 detik");
    return false;
  }
  if (isOtaRequestAuthorized()) return true;
  sendJsonError(401, "Token OTA tidak valid atau belum diisi");
  return false;
}

static bool parseJsonOrArgInt(const char* key, int& outVal) {
  if (httpServer.hasArg(key)) {
    outVal = httpServer.arg(key).toInt();
    return true;
  }
  String body = httpServer.arg("plain");
  char needle[24];
  snprintf(needle, sizeof(needle), "\"%s\"", key);
  int idx = body.indexOf(needle);
  if (idx < 0) return false;
  int colon = body.indexOf(':', idx + (int)strlen(needle));
  if (colon < 0) return false;
  int i = colon + 1;
  while (i < (int)body.length() && (body[i] == ' ' || body[i] == '\t')) i++;
  if (i >= (int)body.length()) return false;
  if (body.startsWith("true", i))  { outVal = 1; return true; }
  if (body.startsWith("false", i)) { outVal = 0; return true; }
  if (body[i] == '-' || isDigit(body[i])) {
    outVal = atoi(body.c_str() + i);
    return true;
  }
  return false;
}

static void setupOTA() {
  ArduinoOTA.setHostname(getUniqueHostname());
  if (otaToken[0] != '\0') {
    ArduinoOTA.setPassword(otaToken);
  }

  ArduinoOTA.onStart([]() {
    otaActive = true;
    otaLastActivityMs = millis();
    Serial.println("OTA Start...");
  });

  ArduinoOTA.onProgress([](unsigned int progress, unsigned int total) {
    (void)progress;
    (void)total;
    otaLastActivityMs = millis();
    esp_task_wdt_reset();
  });

  ArduinoOTA.onEnd([]() {
    Serial.println("\nOTA Finish, restarting...");
    scheduleDeviceRestart(400);
  });

  ArduinoOTA.onError([](ota_error_t error) {
    otaActive = false;
    Serial.printf("OTA Error[%u]\n", error);
  });

  ArduinoOTA.begin();
}

static void startLocalOtaServer() {
  if (otaServerStarted) return;

  const char* collectedHeaders[] = { "X-OTA-Token", "X-OTA-MD5" };
  httpServer.collectHeaders(collectedHeaders, 2);

  httpServer.on("/ota/info", HTTP_GET, []() {
    char rawSerial[32] = "";
    factoryPref.getString("serial", rawSerial, sizeof(rawSerial));
    trimCString(rawSerial);
    if (rawSerial[0] == '\0') {
      snprintf(rawSerial, sizeof(rawSerial), "SRM-%s", getUniqueChipHex());
    }
    char cleanSerial[32];
    sanitizeJsonInto(rawSerial, cleanSerial, sizeof(cleanSerial));

    IPAddress ip = WiFi.localIP();
    char json[512];
    snprintf(
      json, sizeof(json),
      "{\"device\":\"%s\",\"hostname\":\"%s\",\"fw\":\"%s\",\"ip\":\"%u.%u.%u.%u\","
      "\"heap\":%u,\"minHeap\":%u,\"maxAllocHeap\":%u,\"rssi\":%d,\"uptimeSec\":%lu,"
      "\"resetReason\":\"%s\",\"authRequired\":%s,\"chip\":\"%s\",\"serial\":\"%s\","
      "\"powerMode\":%u,\"otaPendingVerify\":%s,\"ble\":true,\"blynkTls\":true}",
      DEVICE_ID,
      getUniqueHostname(),
      FW_VERSION,
      ip[0], ip[1], ip[2], ip[3],
      (unsigned)ESP.getFreeHeap(),
      (unsigned)ESP.getMinFreeHeap(),
      (unsigned)ESP.getMaxAllocHeap(),
      (int)WiFi.RSSI(),
      (unsigned long)(millis() / 1000UL),
      getResetReasonStr(),
      (otaToken[0] != '\0') ? "true" : "false",
      getUniqueChipHex(),
      cleanSerial,
      (unsigned)getPowerOnMode(),
      otaPendingVerify ? "true" : "false"
    );
    httpServer.send(200, "application/json", json);
  });

  // ==================== LOCAL LAN RELAY CONTROL (OFFLINE INTERNET) ====================

  httpServer.on("/relays", HTTP_GET, []() {
    char json[128];
    snprintf(
      json, sizeof(json),
      "{\"mask\":%u,\"states\":[%u,%u,%u,%u,%u,%u,%u,%u],\"seqActive\":%s}",
      (unsigned)getRelayBitmask(),
      relayState[0] ? 1U : 0U, relayState[1] ? 1U : 0U,
      relayState[2] ? 1U : 0U, relayState[3] ? 1U : 0U,
      relayState[4] ? 1U : 0U, relayState[5] ? 1U : 0U,
      relayState[6] ? 1U : 0U, relayState[7] ? 1U : 0U,
      seqActive ? "true" : "false"
    );
    httpServer.send(200, "application/json", json);
  });

  httpServer.on("/relay", HTTP_POST, []() {
    if (!requireOtaAuth()) return;
    if (otaActive || seqActive) {
      sendJsonError(409, "Perangkat sedang sibuk");
      return;
    }
    int ch = -1;
    int on = -1;
    if (!parseJsonOrArgInt("ch", ch) || !parseJsonOrArgInt("on", on) || ch < 0 || ch >= RELAY_COUNT) {
      sendJsonError(400, "Parameter tidak valid (ch: 0-7, on: 0/1 atau true/false)");
      return;
    }
    setRelayState((uint8_t)ch, on != 0, SRC_HTTP);
    char resp[64];
    snprintf(resp, sizeof(resp), "{\"ok\":true,\"ch\":%d,\"on\":%s}", ch, relayState[ch] ? "true" : "false");
    httpServer.send(200, "application/json", resp);
  });

  httpServer.on("/all", HTTP_POST, []() {
    if (!requireOtaAuth()) return;
    if (otaActive || seqActive) {
      sendJsonError(409, "Perangkat sedang sibuk");
      return;
    }
    int on = -1;
    if (!parseJsonOrArgInt("on", on)) {
      sendJsonError(400, "Parameter on wajib diisi (0/1 atau true/false)");
      return;
    }
    setAllRelay(on != 0);
    char resp[64];
    snprintf(resp, sizeof(resp), "{\"ok\":true,\"targetOn\":%s}", (on != 0) ? "true" : "false");
    httpServer.send(200, "application/json", resp);
  });

  httpServer.on("/reboot", HTTP_POST, []() {
    if (!requireOtaAuth()) return;
    if (otaActive || seqActive) {
      sendJsonError(409, "Perangkat sedang sibuk");
      return;
    }
    flushRelayNvsNow();
    httpServer.send(200, "application/json", "{\"ok\":true,\"message\":\"Perangkat sedang memulai ulang...\"}");
    httpServer.client().flush();
    scheduleDeviceRestart(350);
  });

  httpServer.on(
    "/ota/update",
    HTTP_POST,
    []() {
      esp_task_wdt_reset();
      if (!otaUploadAuthorized) {
        abortOtaCleanup();
        sendJsonError(401, "Token OTA tidak valid atau belum diisi");
        return;
      }
      if (!otaUpdateSucceeded || lastOtaError[0] != '\0' || Update.hasError() || !Update.isFinished()) {
        abortOtaCleanup();
        char detail[210];
        if (lastOtaError[0] != '\0') {
          snprintf(detail, sizeof(detail), "OTA gagal: %s", lastOtaError);
        } else {
          char updErr[80];
          sanitizeJsonInto(Update.errorString(), updErr, sizeof(updErr));
          snprintf(detail, sizeof(detail), "OTA gagal: %s",
                   (updErr[0] != '\0') ? updErr : "Update firmware gagal ditulis atau MD5 tidak cocok");
        }
        sendJsonError(500, detail);
      } else {
        httpServer.send(200, "application/json", "{\"ok\":true,\"message\":\"Firmware berhasil diperbarui, ESP32 restart...\"}");
        httpServer.client().flush();
        scheduleDeviceRestart(450);
      }
    },
    []() {
      HTTPUpload& upload = httpServer.upload();
      esp_task_wdt_reset();

      if (upload.status == UPLOAD_FILE_START) {
        otaUploadAuthorized = isOtaRequestAuthorized();
        if (!otaUploadAuthorized) {
          Serial.println("[HTTP-OTA] Ditolak: X-OTA-Token tidak valid");
          abortOtaCleanup();
          return;
        }
        otaActive = true;
        otaFirstChunkChecked = false;
        otaUpdateSucceeded = false;
        otaBytesWritten = 0;
        lastOtaError[0] = '\0';
        otaLastActivityMs = millis();
        ledState = LED_OTA;
        flushRelayNvsNow();
        disconnectBlynkForOta();
        if (mdnsStarted) {
          MDNS.end();
          mdnsStarted = false;
        }
        delay(80);
        esp_task_wdt_reset();
        Serial.printf("[HTTP-OTA] Start: %s (Free Heap: %u, Max Alloc: %u)\n",
                      upload.filename.c_str(), ESP.getFreeHeap(), ESP.getMaxAllocHeap());
        if (!Update.begin(UPDATE_SIZE_UNKNOWN, U_FLASH)) {
          Update.printError(Serial);
          if (Update.getError() == UPDATE_ERROR_OK) {
            snprintf(
              lastOtaError, sizeof(lastOtaError),
              "Memori ESP32 tidak cukup/terfragmentasi (heap=%u B, maxAlloc=%u B). Mulai ulang alat lalu coba OTA lagi",
              (unsigned)ESP.getFreeHeap(), (unsigned)ESP.getMaxAllocHeap()
            );
            Serial.printf("[HTTP-OTA] %s\n", lastOtaError);
          } else {
            captureUpdateError("begin", 0);
          }
          abortOtaCleanup();
          return;
        }
        char expectedMd5[40];
        strlcpy(expectedMd5, httpServer.header("X-OTA-MD5").c_str(), sizeof(expectedMd5));
        trimCString(expectedMd5);
        if (expectedMd5[0] != '\0') {
          if (isValidHexMd5(expectedMd5)) {
            for (size_t i = 0; i < 32; i++) {
              if (expectedMd5[i] >= 'A' && expectedMd5[i] <= 'F') {
                expectedMd5[i] = (char)(expectedMd5[i] - 'A' + 'a');
              }
            }
            Update.setMD5(expectedMd5);
            Serial.printf("[HTTP-OTA] MD5 verification aktif: %s\n", expectedMd5);
          } else {
            strlcpy(lastOtaError, "Header X-OTA-MD5 tidak valid", sizeof(lastOtaError));
            Serial.println("[HTTP-OTA] Header X-OTA-MD5 tidak valid -> dibatalkan");
            Update.abort();
            abortOtaCleanup();
          }
        }
      } else if (upload.status == UPLOAD_FILE_WRITE) {
        if (!otaUploadAuthorized) return;
        otaLastActivityMs = millis();
        if (Update.isRunning()) {
          uint8_t* writeBuf = upload.buf;
          size_t writeLen = upload.currentSize;

          if (!otaFirstChunkChecked && writeLen > 0) {
            // Skip stray leading CR/LF bytes emitted by ESP32 WebServer 2.x multipart parser
            while (writeLen > 0 && (writeBuf[0] == 0x0D || writeBuf[0] == 0x0A)) {
              writeBuf++;
              writeLen--;
            }
            if (writeLen == 0) return;

            otaFirstChunkChecked = true;
            if (writeBuf[0] != 0xE9) {
              snprintf(lastOtaError, sizeof(lastOtaError), "Magic byte tidak valid (0x%02X)", writeBuf[0]);
              Serial.printf("[HTTP-OTA] Ditolak: %s != 0xE9\n", lastOtaError);
              Update.abort();
              abortOtaCleanup();
              return;
            }
          }
          if (writeLen > 0) {
            if (Update.write(writeBuf, writeLen) != writeLen) {
              Update.printError(Serial);
              captureUpdateError("write", upload.totalSize);
              Update.abort();
              abortOtaCleanup();
            } else {
              otaBytesWritten += writeLen;
            }
          }
          ledTask();
        }
      } else if (upload.status == UPLOAD_FILE_END) {
        if (!otaUploadAuthorized) return;
        otaLastActivityMs = millis();
        if (!Update.isRunning()) {
          if (lastOtaError[0] == '\0') {
            strlcpy(lastOtaError, "Update tidak berjalan (memori/init gagal)", sizeof(lastOtaError));
          }
          abortOtaCleanup();
        } else if (otaBytesWritten < MIN_OTA_FIRMWARE_BYTES) {
          snprintf(lastOtaError, sizeof(lastOtaError), "Data firmware tidak lengkap (%u B)", (unsigned)otaBytesWritten);
          Update.abort();
          abortOtaCleanup();
        } else if (Update.end(true)) {
          otaUpdateSucceeded = true;
          Serial.printf("[HTTP-OTA] Success: %u bytes\n", upload.totalSize);
        } else {
          Update.printError(Serial);
          captureUpdateError("end", upload.totalSize);
          abortOtaCleanup();
        }
      } else if (upload.status == UPLOAD_FILE_ABORTED) {
        if (lastOtaError[0] == '\0') {
          snprintf(lastOtaError, sizeof(lastOtaError),
                   "Koneksi upload terputus (UPLOAD_FILE_ABORTED, %u B)", (unsigned)upload.totalSize);
        }
        if (Update.isRunning()) {
          Update.abort();
        }
        abortOtaCleanup();
        otaUploadAuthorized = false;
        otaFirstChunkChecked = false;
        Serial.println("[HTTP-OTA] Aborted");
      }
      yield();
    }
  );

  httpServer.on("/power-mode", HTTP_POST, []() {
    if (!requireOtaAuth()) return;
    int mode = -1;
    if (!parseJsonOrArgInt("mode", mode) || mode < 0 || mode > POWER_ON_ALL_ON || !setPowerOnMode((uint8_t)mode)) {
      sendJsonError(400, "mode harus 0 (Restore), 1 (All Off), atau 2 (All On)");
      return;
    }
    char resp[48];
    snprintf(resp, sizeof(resp), "{\"ok\":true,\"powerMode\":%d}", mode);
    httpServer.send(200, "application/json", resp);
  });

  httpServer.on("/schedules", HTTP_GET, []() {
    httpServer.send(200, "application/json", getSchedulesJson());
  });

  httpServer.on("/schedules", HTTP_POST, []() {
    if (!requireOtaAuth()) return;
    String body = httpServer.arg("plain");
    if (body.length() > 4096) {
      sendJsonError(413, "Payload jadwal terlalu besar (maks 4096 byte)");
      return;
    }
    char err[96] = "";
    if (!saveSchedulesFromJson(body, err, sizeof(err))) {
      sendJsonError(400, err);
      return;
    }
    httpServer.send(200, "application/json", getSchedulesJson());
  });

  httpServer.begin();
  otaServerStarted = true;
  IPAddress ip = WiFi.localIP();
  Serial.printf("HTTP Local OTA & LAN API siap: http://%u.%u.%u.%u/ota/info (auth=%s)\n",
                ip[0], ip[1], ip[2], ip[3],
                (otaToken[0] != '\0') ? "ON" : "OFF");
}

void startOrRefreshNetworkOta(IPAddress currentIp) {
  uint32_t currentIpRaw = (uint32_t)currentIp;
  if (currentIpRaw == 0) return;

  bool ipChanged = (lastOtaIpRaw != currentIpRaw);
  if (otaServerStarted && arduinoOtaStarted && !ipChanged) {
    return;
  }

  if (ipChanged && mdnsStarted) {
    MDNS.end();
    mdnsStarted = false;
  }

  const char* uniqueHost = getUniqueHostname();
  if (!arduinoOtaStarted) {
    setupOTA();
    arduinoOtaStarted = true;
    mdnsStarted = true;
    MDNS.addService("http", "tcp", 80);
    Serial.printf("mDNS + ArduinoOTA aktif: %s.local (%u.%u.%u.%u)\n",
                  uniqueHost, currentIp[0], currentIp[1], currentIp[2], currentIp[3]);
  } else if (ipChanged) {
    if (MDNS.begin(uniqueHost)) {
      MDNS.enableArduino(3232, false);
      MDNS.addService("http", "tcp", 80);
      mdnsStarted = true;
      Serial.printf("mDNS diperbarui untuk IP baru: %s.local (%u.%u.%u.%u)\n",
                    uniqueHost, currentIp[0], currentIp[1], currentIp[2], currentIp[3]);
    }
  }

  lastOtaIpRaw = currentIpRaw;
  startNtpSync();
  startLocalOtaServer();
}

void handleOTA() {
  if (systemState != STATE_NORMAL) return;
  if (otaActive && (millis() - otaLastActivityMs) >= OTA_INACTIVITY_TIMEOUT_MS) {
    Serial.println("[OTA] Timeout tanpa aktivitas (30s) -> membatalkan OTA agar saklar tetap aktif.");
    if (Update.isRunning()) {
      Update.abort();
    }
    abortOtaCleanup();
  }
  if (arduinoOtaStarted) {
    ArduinoOTA.handle();
  }
  if (otaServerStarted) {
    httpServer.handleClient();
  }
}
