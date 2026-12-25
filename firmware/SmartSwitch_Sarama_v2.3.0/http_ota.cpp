#include "http_ota.h"
#include "net_blynk.h"
#include "relay_ctrl.h"
#include "schedule_ctrl.h"
#include <WiFi.h>
#include <ArduinoOTA.h>
#include <WebServer.h>
#include <Update.h>
#include <ESPmDNS.h>
#include <esp_system.h>
#include <esp_task_wdt.h>

static const char* resetReasonStr(esp_reset_reason_t reason) {
  switch (reason) {
    case ESP_RST_POWERON:  return "POWERON";
    case ESP_RST_SW:       return "SW";
    case ESP_RST_PANIC:    return "PANIC";
    case ESP_RST_INT_WDT:
    case ESP_RST_TASK_WDT:
    case ESP_RST_WDT:      return "WDT";
    case ESP_RST_BROWNOUT: return "BROWNOUT";
    default:               return "OTHER";
  }
}

static WebServer otaServer(80);
static bool otaServerStarted = false;
static bool arduinoOtaStarted = false;
static bool mdnsStarted = false;
static uint32_t lastOtaIpRaw = 0;
static uint32_t otaLastActivityMs = 0;

static char otaToken[65] = "";
static bool otaUploadAuthorized = false;
static bool otaFirstChunkChecked = false;
static bool otaUpdateSucceeded = false;
static size_t otaBytesWritten = 0;
static const size_t MIN_OTA_FIRMWARE_BYTES = 32768;
static String lastOtaError = "";

static void abortOtaCleanup() {
  otaActive = false;
  otaUpdateSucceeded = false;
  resetNetworkOtaIp();
}

static void captureUpdateError(const char* stage, size_t bytesSoFar) {
  String err = String(Update.errorString());
  err.replace("\\", "");
  err.replace("\"", "");
  lastOtaError = String(stage) + " (" + String(bytesSoFar) + " B, heap=" + String(ESP.getFreeHeap()) + ", maxAlloc=" + String(ESP.getMaxAllocHeap()) + "): " + err;
  Serial.printf("[HTTP-OTA] %s\n", lastOtaError.c_str());
}

void setOtaToken(const char* tokenStr) {
  strlcpy(otaToken, tokenStr ? tokenStr : "", sizeof(otaToken));
  if (strlen(otaToken) == 0) {
    Serial.println("[WARN] OTA auth NONAKTIF. Set OTA_AUTH_TOKEN (config.h) atau NVS key \"ota_tok\" untuk unit produksi.");
  }
}

void resetNetworkOtaIp() {
  lastOtaIpRaw = 0;
}

static bool isValidHexMd5(const String& md5) {
  if (md5.length() != 32) return false;
  for (size_t i = 0; i < md5.length(); i++) {
    char c = md5[i];
    bool isHex = (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
    if (!isHex) return false;
  }
  return true;
}

static bool isOtaRequestAuthorized() {
  if (strlen(otaToken) == 0) return true;
  String supplied = otaServer.header("X-OTA-Token");
  if (supplied.length() == 0) {
    supplied = otaServer.arg("token");
  }
  supplied.trim();
  return supplied.equals(otaToken);
}

static void setupOTA() {
  String uniqueHost = getUniqueHostname();
  ArduinoOTA.setHostname(uniqueHost.c_str());
  if (strlen(otaToken) > 0) {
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
    delay(500);
    ESP.restart();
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
  otaServer.collectHeaders(collectedHeaders, 2);

  otaServer.on("/ota/info", HTTP_GET, []() {
    String chipHex = getUniqueChipHex();
    String uniqueHost = getUniqueHostname();
    String serial = factoryPref.getString("serial", "");
    serial.trim();
    if (serial.length() == 0) {
      serial = String("SRM-") + chipHex;
    }
    serial.replace("\\", "");
    serial.replace("\"", "");

    String json = "{";
    json += "\"device\":\"" + String(DEVICE_ID) + "\",";
    json += "\"hostname\":\"" + uniqueHost + "\",";
    json += "\"fw\":\"" + String(FW_VERSION) + "\",";
    json += "\"ip\":\"" + WiFi.localIP().toString() + "\",";
    json += "\"heap\":" + String(ESP.getFreeHeap()) + ",";
    json += "\"minHeap\":" + String(ESP.getMinFreeHeap()) + ",";
    json += "\"maxAllocHeap\":" + String(ESP.getMaxAllocHeap()) + ",";
    json += "\"rssi\":" + String(WiFi.RSSI()) + ",";
    json += "\"uptimeSec\":" + String((uint32_t)(millis() / 1000UL)) + ",";
    json += "\"resetReason\":\"" + String(resetReasonStr(esp_reset_reason())) + "\",";
    json += "\"authRequired\":" + String(strlen(otaToken) > 0 ? "true" : "false") + ",";
    json += "\"chip\":\"" + chipHex + "\",";
    json += "\"serial\":\"" + serial + "\",";
    json += "\"powerMode\":" + String(getPowerOnMode());
    json += "}";
    otaServer.send(200, "application/json", json);
  });

  otaServer.on("/reboot", HTTP_POST, []() {
    if (!isOtaRequestAuthorized()) {
      otaServer.send(401, "application/json", "{\"ok\":false,\"error\":\"Token OTA tidak valid atau belum diisi\"}");
      return;
    }
    if (otaActive || seqActive) {
      otaServer.send(409, "application/json", "{\"ok\":false,\"error\":\"Perangkat sedang sibuk\"}");
      return;
    }
    flushRelayNvsNow();
    otaServer.send(200, "application/json", "{\"ok\":true,\"message\":\"Perangkat sedang memulai ulang...\"}");
    otaServer.client().flush();
    delay(350);
    ESP.restart();
  });

  otaServer.on(
    "/ota/update",
    HTTP_POST,
    []() {
      esp_task_wdt_reset();
      if (!otaUploadAuthorized) {
        abortOtaCleanup();
        otaServer.send(401, "application/json", "{\"ok\":false,\"error\":\"Token OTA tidak valid atau belum diisi\"}");
        return;
      }
      if (!otaUpdateSucceeded || lastOtaError.length() > 0 || Update.hasError() || !Update.isFinished()) {
        abortOtaCleanup();
        String detail = lastOtaError;
        if (detail.length() == 0) {
          detail = String(Update.errorString());
          detail.replace("\\", "");
          detail.replace("\"", "");
        }
        if (detail.length() == 0) detail = "Update firmware gagal ditulis atau MD5 tidak cocok";
        otaServer.send(500, "application/json", "{\"ok\":false,\"error\":\"OTA gagal: " + detail + "\"}");
      } else {
        otaServer.send(200, "application/json", "{\"ok\":true,\"message\":\"Firmware berhasil diperbarui, ESP32 restart...\"}");
        otaServer.client().flush();
        delay(450);
        ESP.restart();
      }
    },
    []() {
      HTTPUpload& upload = otaServer.upload();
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
        lastOtaError = "";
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
            lastOtaError = "Memori ESP32 tidak cukup/terfragmentasi (heap=" + String(ESP.getFreeHeap()) +
                           " B, maxAlloc=" + String(ESP.getMaxAllocHeap()) +
                           " B). Mulai ulang alat lalu coba OTA lagi";
            Serial.printf("[HTTP-OTA] %s\n", lastOtaError.c_str());
          } else {
            captureUpdateError("begin", 0);
          }
          abortOtaCleanup();
          return;
        }
        String expectedMd5 = otaServer.header("X-OTA-MD5");
        expectedMd5.trim();
        if (expectedMd5.length() > 0) {
          if (isValidHexMd5(expectedMd5)) {
            expectedMd5.toLowerCase();
            Update.setMD5(expectedMd5.c_str());
            Serial.printf("[HTTP-OTA] MD5 verification aktif: %s\n", expectedMd5.c_str());
          } else {
            lastOtaError = "Header X-OTA-MD5 tidak valid";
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
            if (writeLen == 0) {
              return;
            }
            otaFirstChunkChecked = true;
            if (writeBuf[0] != 0xE9) {
              lastOtaError = "Magic byte tidak valid (0x" + String(writeBuf[0], HEX) + ")";
              Serial.printf("[HTTP-OTA] Ditolak: magic byte tidak valid (0x%02X != 0xE9)\n", writeBuf[0]);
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
          if (lastOtaError.length() == 0) {
            lastOtaError = "Update tidak berjalan (memori/init gagal)";
          }
          abortOtaCleanup();
        } else if (otaBytesWritten < MIN_OTA_FIRMWARE_BYTES) {
          lastOtaError = "Data firmware tidak lengkap (" + String(otaBytesWritten) + " B)";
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
        if (lastOtaError.length() == 0) {
          lastOtaError = "Koneksi upload terputus (UPLOAD_FILE_ABORTED, " + String(upload.totalSize) + " B)";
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

  otaServer.on("/power-mode", HTTP_POST, []() {
    if (!isOtaRequestAuthorized()) {
      otaServer.send(401, "application/json", "{\"ok\":false,\"error\":\"Token OTA tidak valid atau belum diisi\"}");
      return;
    }
    int mode = -1;
    if (otaServer.hasArg("mode")) {
      mode = otaServer.arg("mode").toInt();
    } else {
      String body = otaServer.arg("plain");
      int idx = body.indexOf("\"mode\"");
      if (idx >= 0) {
        int colon = body.indexOf(':', idx + 6);
        if (colon >= 0) {
          mode = body.substring(colon + 1).toInt();
        }
      }
    }
    if (mode < 0 || mode > POWER_ON_ALL_ON || !setPowerOnMode((uint8_t)mode)) {
      otaServer.send(400, "application/json", "{\"ok\":false,\"error\":\"mode harus 0 (Restore), 1 (All Off), atau 2 (All On)\"}");
      return;
    }
    otaServer.send(200, "application/json", "{\"ok\":true,\"powerMode\":" + String(mode) + "}");
  });

  otaServer.on("/schedules", HTTP_GET, []() {
    otaServer.send(200, "application/json", getSchedulesJson());
  });

  otaServer.on("/schedules", HTTP_POST, []() {
    if (!isOtaRequestAuthorized()) {
      otaServer.send(401, "application/json", "{\"ok\":false,\"error\":\"Token OTA tidak valid atau belum diisi\"}");
      return;
    }
    String body = otaServer.arg("plain");
    if (body.length() > 4096) {
      otaServer.send(413, "application/json", "{\"ok\":false,\"error\":\"Payload jadwal terlalu besar (maks 4096 byte)\"}");
      return;
    }
    String err;
    if (!saveSchedulesFromJson(body, err)) {
      otaServer.send(400, "application/json", "{\"ok\":false,\"error\":\"" + err + "\"}");
      return;
    }
    otaServer.send(200, "application/json", getSchedulesJson());
  });

  otaServer.begin();
  otaServerStarted = true;
  Serial.printf("HTTP Local OTA siap: http://%s/ota/info (auth=%s)\n",
                WiFi.localIP().toString().c_str(),
                strlen(otaToken) > 0 ? "ON" : "OFF");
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

  String uniqueHost = getUniqueHostname();
  if (!arduinoOtaStarted) {
    setupOTA();
    arduinoOtaStarted = true;
    mdnsStarted = true;
    MDNS.addService("http", "tcp", 80);
    Serial.printf("mDNS + ArduinoOTA aktif: %s.local (%s)\n",
                  uniqueHost.c_str(), currentIp.toString().c_str());
  } else if (ipChanged) {
    if (MDNS.begin(uniqueHost.c_str())) {
      MDNS.enableArduino(3232, false);
      MDNS.addService("http", "tcp", 80);
      mdnsStarted = true;
      Serial.printf("mDNS diperbarui untuk IP baru: %s.local (%s)\n",
                    uniqueHost.c_str(), currentIp.toString().c_str());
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
    otaServer.handleClient();
  }
}
