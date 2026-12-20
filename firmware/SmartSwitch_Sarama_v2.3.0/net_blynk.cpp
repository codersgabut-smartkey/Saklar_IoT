#include "config.h"
#include <BlynkSimpleEsp32.h>
#include "net_blynk.h"
#include "relay_ctrl.h"
#include "schedule_ctrl.h"
#include "web_ap.h"
#include <WiFi.h>
#include <BluetoothSerial.h>
#if defined(CONFIG_BT_ENABLED) && defined(CONFIG_BLUEDROID_ENABLED)
#include <esp_gap_bt_api.h>
#endif
#include <ArduinoOTA.h>
#include <WebServer.h>
#include <Update.h>
#include <ESPmDNS.h>
#include <esp_task_wdt.h>

static BluetoothSerial SerialBT;
static WebServer otaServer(80);
static bool otaServerStarted = false;
static bool arduinoOtaStarted = false;
static bool mdnsStarted = false;
static uint32_t lastOtaIpRaw = 0;
static uint32_t otaLastActivityMs = 0;
static bool btReady = false;
static bool blynkFirstConnect = true;

static char ssid[33] = "";
static char pass[65] = "";
static char token[41] = "";
static char otaToken[65] = "";
static char btPin[17] = DEFAULT_BT_PIN;

static bool otaUploadAuthorized = false;
static bool otaFirstChunkChecked = false;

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

static bool wifiSetupArmed = false;
static uint32_t wifiSetupArmAt = 0;

static void sendBtStatus(uint8_t i) {
  if (btReady && SerialBT.hasClient()) {
    SerialBT.printf("S,%d,%d\n", i, relayState[i] ? 1 : 0);
  }
}

bool isBlynkConnected() {
  return wifiConnectedFlag && Blynk.connected();
}

void handleBlynk() {
  if (systemState != STATE_NORMAL || otaActive) return;
  if (wifiConnectedFlag && Blynk.connected()) {
    Blynk.run();
  }
}

void notifyRelayChanged(uint8_t i, bool state) {
  if (i >= RELAY_COUNT) return;
  // Prioritize instant local Bluetooth status before network Blynk write
  sendBtStatus(i);
  if (wifiConnectedFlag && Blynk.connected()) {
    Blynk.virtualWrite(vPin[i], state ? 1 : 0);
  }
}

void notifyRebootArmed() {
  if (btReady && SerialBT.hasClient()) {
    SerialBT.println("REBOOT ARMED (press again within 5s)");
  }
  if (wifiConnectedFlag && Blynk.connected()) {
    Blynk.logEvent("reboot_arm", "Tekan lagi untuk reboot");
  }
}

void notifyRebootExecuting() {
  if (btReady && SerialBT.hasClient()) {
    SerialBT.println("REBOOTING NOW...");
    SerialBT.flush();
  }
}

static void requestWifiSetup(const char* source) {
  if (otaActive || seqActive) return;

  uint32_t now = millis();
  if (!wifiSetupArmed || (now - wifiSetupArmAt) >= REBOOT_ARM_WINDOW_MS) {
    wifiSetupArmed = true;
    wifiSetupArmAt = now;
    if (btReady && SerialBT.hasClient()) {
      SerialBT.println("WIFI SETUP ARMED (press again within 5s)");
    }
    Serial.printf("WIFI SETUP ARMED from %s\n", source);
    return;
  }

  wifiSetupArmed = false;
  wifiSetupArmAt = 0;
  Serial.printf("WIFI SETUP EXECUTED from %s -> AP MODE...\n", source);
  if (btReady && SerialBT.hasClient()) {
    SerialBT.println("ENTERING SWITCH_SETUP AP...");
    SerialBT.flush();
  }
  pref.putBool("cfg", false);
  delay(250);
  ESP.restart();
}

void readBT() {
  if (systemState != STATE_NORMAL || !btReady || otaActive) return;

  static bool readingTimeLine = false;
  static char timeBuf[24];
  static uint8_t timeLen = 0;

  while (SerialBT.available()) {
    char c = SerialBT.read();

    if (readingTimeLine) {
      if (c == '\n' || c == '\r') {
        timeBuf[timeLen] = '\0';
        readingTimeLine = false;
        timeLen = 0;
        const char* numPtr = (timeBuf[0] == ':') ? (timeBuf + 1) : timeBuf;
        uint32_t epoch = (uint32_t)strtoul(numPtr, nullptr, 10);
        if (setDeviceEpoch(epoch)) {
          if (SerialBT.hasClient()) {
            SerialBT.printf("TIME_OK:%u\n", epoch);
          }
        } else if (SerialBT.hasClient()) {
          SerialBT.println("TIME_ERR:invalid_epoch");
        }
      } else if (timeLen < sizeof(timeBuf) - 1 && (c == ':' || (c >= '0' && c <= '9'))) {
        timeBuf[timeLen++] = c;
        continue;
      } else {
        // Corrupted/interrupted T-frame: exit time mode and re-process `c` as a normal command
        readingTimeLine = false;
        timeLen = 0;
      }
      if (readingTimeLine || c == '\n' || c == '\r') {
        continue;
      }
    }

    if (c == 'T') {
      readingTimeLine = true;
      timeLen = 0;
    } else if (c == 'R') {
      for (uint8_t i = 0; i < RELAY_COUNT; i++) {
        sendBtStatus(i);
      }
    } else if (c == 'M') {
      if (SerialBT.hasClient()) {
        SerialBT.print("MENU_FW:");
        SerialBT.println(FW_VERSION);
      }
    } else if (c == 'I') {
      if (SerialBT.hasClient()) {
        SerialBT.print("IP:");
        SerialBT.println(wifiConnectedFlag ? WiFi.localIP().toString() : "0.0.0.0");
      }
    } else if (c == 'Z') {
      setAllRelay(true);
    } else if (c == 'z') {
      setAllRelay(false);
    } else if (c >= 'A' && c <= 'H') {
      setRelay((uint8_t)(c - 'A'), true);
    } else if (c >= 'a' && c <= 'h') {
      setRelay((uint8_t)(c - 'a'), false);
    } else if (c == 'X') {
      requestReboot("BLUETOOTH");
    } else if (c == 'W') {
      requestWifiSetup("BLUETOOTH");
    }
  }
}

BLYNK_WRITE_DEFAULT() {
  if (otaActive || seqActive) return;
  for (uint8_t i = 0; i < RELAY_COUNT; i++) {
    if (request.pin == vPin[i]) {
      setRelay(i, param.asInt() != 0);
      break;
    }
  }
}

BLYNK_CONNECTED() {
  for (uint8_t i = 0; i < RELAY_COUNT; i++) {
    Blynk.virtualWrite(vPin[i], relayState[i] ? 1 : 0);
  }
}

static bool shouldTriggerBlynkPulse(int val, bool& lastHigh, uint32_t& lastTriggerMs) {
  bool nowHigh = (val != 0);
  if (!nowHigh) {
    lastHigh = false;
    return false;
  }
  uint32_t now = millis();
  if (!lastHigh || (now - lastTriggerMs) >= BLYNK_PULSE_COOLDOWN_MS) {
    lastHigh = true;
    lastTriggerMs = now;
    return true;
  }
  return false;
}

BLYNK_WRITE(VPIN_ALL_ON) {
  static bool last = false;
  static uint32_t lastMs = 0;
  if (shouldTriggerBlynkPulse(param.asInt(), last, lastMs)) {
    setAllRelay(true);
  }
}

BLYNK_WRITE(VPIN_ALL_OFF) {
  static bool last = false;
  static uint32_t lastMs = 0;
  if (shouldTriggerBlynkPulse(param.asInt(), last, lastMs)) {
    setAllRelay(false);
  }
}

BLYNK_WRITE(VPIN_REBOOT) {
  static bool last = false;
  static uint32_t lastMs = 0;
  if (shouldTriggerBlynkPulse(param.asInt(), last, lastMs)) {
    requestReboot("BLYNK");
  }
}

BLYNK_WRITE(VPIN_WIFI_SETUP) {
  static bool last = false;
  static uint32_t lastMs = 0;
  if (shouldTriggerBlynkPulse(param.asInt(), last, lastMs)) {
    requestWifiSetup("BLYNK");
  }
}

static void setupOTA() {
  ArduinoOTA.setHostname(DEVICE_HOSTNAME);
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
    String json = "{";
    json += "\"device\":\"" + String(DEVICE_ID) + "\",";
    json += "\"hostname\":\"" + String(DEVICE_HOSTNAME) + "\",";
    json += "\"fw\":\"" + String(FW_VERSION) + "\",";
    json += "\"ip\":\"" + WiFi.localIP().toString() + "\",";
    char chipHex[5];
    snprintf(chipHex, sizeof(chipHex), "%04X", (uint16_t)(ESP.getEfuseMac() & 0xFFFF));
    String serial = factoryPref.getString("serial", "");
    serial.trim();
    if (serial.length() == 0) {
      serial = String("SRM-") + chipHex;
    }
    serial.replace("\\", "");
    serial.replace("\"", "");
    json += "\"heap\":" + String(ESP.getFreeHeap()) + ",";
    json += "\"authRequired\":" + String(strlen(otaToken) > 0 ? "true" : "false") + ",";
    json += "\"chip\":\"" + String(chipHex) + "\",";
    json += "\"serial\":\"" + serial + "\"";
    json += "}";
    otaServer.send(200, "application/json", json);
  });

  otaServer.on(
    "/ota/update",
    HTTP_POST,
    []() {
      esp_task_wdt_reset();
      if (!otaUploadAuthorized) {
        otaActive = false;
        otaServer.send(401, "application/json", "{\"ok\":false,\"error\":\"Token OTA tidak valid atau belum diisi\"}");
        return;
      }
      if (Update.hasError() || !Update.isFinished()) {
        otaActive = false;
        otaServer.send(500, "application/json", "{\"ok\":false,\"error\":\"Update firmware gagal ditulis atau MD5 tidak cocok\"}");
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
          otaActive = false;
          return;
        }
        otaActive = true;
        otaFirstChunkChecked = false;
        otaLastActivityMs = millis();
        ledState = LED_OTA;
        Serial.printf("[HTTP-OTA] Start: %s\n", upload.filename.c_str());
        if (!Update.begin(UPDATE_SIZE_UNKNOWN, U_FLASH)) {
          Update.printError(Serial);
          otaActive = false;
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
            Serial.println("[HTTP-OTA] Header X-OTA-MD5 tidak valid -> dibatalkan");
            Update.abort();
            otaActive = false;
          }
        }
      } else if (upload.status == UPLOAD_FILE_WRITE) {
        if (!otaUploadAuthorized) return;
        otaLastActivityMs = millis();
        if (Update.isRunning()) {
          if (!otaFirstChunkChecked && upload.currentSize > 0) {
            otaFirstChunkChecked = true;
            if (upload.buf[0] != 0xE9) {
              Serial.printf("[HTTP-OTA] Ditolak: magic byte tidak valid (0x%02X != 0xE9)\n", upload.buf[0]);
              Update.abort();
              otaActive = false;
              return;
            }
          }
          if (Update.write(upload.buf, upload.currentSize) != upload.currentSize) {
            Update.printError(Serial);
            Update.abort();
            otaActive = false;
          }
          ledTask();
        }
      } else if (upload.status == UPLOAD_FILE_END) {
        if (!otaUploadAuthorized) return;
        otaLastActivityMs = millis();
        if (Update.end(true)) {
          Serial.printf("[HTTP-OTA] Success: %u bytes\n", upload.totalSize);
        } else {
          Update.printError(Serial);
          otaActive = false;
        }
      } else if (upload.status == UPLOAD_FILE_ABORTED) {
        if (Update.isRunning()) {
          Update.abort();
        }
        otaActive = false;
        otaUploadAuthorized = false;
        otaFirstChunkChecked = false;
        Serial.println("[HTTP-OTA] Aborted");
      }
      yield();
    }
  );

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

static void startOrRefreshNetworkOta(IPAddress currentIp) {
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

  if (!arduinoOtaStarted) {
    // ArduinoOTA.begin() starts mDNS + registers _arduino._tcp (port 3232) once WiFi has an IP
    setupOTA();
    arduinoOtaStarted = true;
    mdnsStarted = true;
    MDNS.addService("http", "tcp", 80);
    Serial.printf("mDNS + ArduinoOTA aktif: %s.local (%s)\n",
                  DEVICE_HOSTNAME, currentIp.toString().c_str());
  } else if (ipChanged) {
    // DHCP assigned a new IP after reconnect -> refresh mDNS services for Arduino IDE & Android app
    if (MDNS.begin(DEVICE_HOSTNAME)) {
      MDNS.enableArduino(3232, false);
      MDNS.addService("http", "tcp", 80);
      mdnsStarted = true;
      Serial.printf("mDNS diperbarui untuk IP baru: %s.local (%s)\n",
                    DEVICE_HOSTNAME, currentIp.toString().c_str());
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
    otaActive = false;
  }
  if (arduinoOtaStarted) {
    ArduinoOTA.handle();
  }
  if (otaServerStarted) {
    otaServer.handleClient();
  }
}

void ledTask() {
  static uint32_t t = 0;
  static bool on = false;

  if (ledState == LED_ONLINE) {
    digitalWrite(LED_STATUS, HIGH);
    return;
  }

  uint16_t d = 1000;
  if (ledState == LED_CONNECTING) d = 300;
  else if (ledState == LED_OTA) d = 100;

  uint32_t now = millis();
  if ((now - t) >= d) {
    on = !on;
    t = now;
    digitalWrite(LED_STATUS, on ? HIGH : LOW);
  }
}

void startNormal() {
  String s = pref.getString("ssid", "");
  String p = pref.getString("pass", "");
  String t = pref.getString("token", "");
  String storedOta = factoryPref.getString("ota_tok", "");
  if (storedOta.length() == 0) {
    storedOta = pref.getString("ota_tok", OTA_AUTH_TOKEN);
  }
  String storedBtPin = factoryPref.getString("bt_pin", "");
  if (storedBtPin.length() == 0) {
    storedBtPin = pref.getString("bt_pin", DEFAULT_BT_PIN);
  }
  s.trim();
  t.trim();
  storedOta.trim();
  storedBtPin.trim();
  if (storedBtPin.length() < 4 || storedBtPin.length() > 16) {
    storedBtPin = DEFAULT_BT_PIN;
  }

  strlcpy(ssid, s.c_str(), sizeof(ssid));
  strlcpy(pass, p.c_str(), sizeof(pass));
  strlcpy(token, t.c_str(), sizeof(token));
  strlcpy(otaToken, storedOta.c_str(), sizeof(otaToken));
  strlcpy(btPin, storedBtPin.c_str(), sizeof(btPin));

  if (strlen(ssid) == 0 || strlen(token) == 0) {
    Serial.println("Konfigurasi kosong, kembali ke mode AP.");
    pref.putBool("cfg", false);
    systemState = STATE_AP;
    startAP();
    return;
  }

  if (strlen(otaToken) == 0) {
    Serial.println("[WARN] OTA auth NONAKTIF. Set OTA_AUTH_TOKEN (config.h) atau NVS key \"ota_tok\" untuk unit produksi.");
  }
  if (strcmp(btPin, DEFAULT_BT_PIN) == 0) {
    Serial.println("[WARN] BT PIN masih default. Set NVS key \"bt_pin\" unik per unit untuk produksi.");
  }

  btReady = SerialBT.begin(DEVICE_HOSTNAME);
  if (btReady) {
#if defined(ESP_IDF_VERSION_MAJOR) && ESP_IDF_VERSION_MAJOR >= 5
    SerialBT.setPin(btPin, strlen(btPin));
#else
    SerialBT.setPin(btPin);
#endif
#if defined(CONFIG_BT_ENABLED) && defined(CONFIG_BLUEDROID_ENABLED)
    esp_bt_gap_set_scan_mode(ESP_BT_CONNECTABLE, ESP_BT_GENERAL_DISCOVERABLE);
#endif
    Serial.printf("Bluetooth Classic AKTIF: %s | Free Heap: %u bytes\n",
                  DEVICE_HOSTNAME, ESP.getFreeHeap());
  } else {
    Serial.printf("ERROR: Bluetooth Classic GAGAL start! Free Heap: %u bytes\n",
                  ESP.getFreeHeap());
  }

  WiFi.mode(WIFI_STA);
  WiFi.setHostname(DEVICE_HOSTNAME);
  // WiFi modem-sleep wajib aktif saat coexistence bersama Bluetooth Classic di ESP32
  WiFi.setSleep(true);
  WiFi.setAutoReconnect(true);
  WiFi.persistent(false);
  WiFi.setTxPower(WIFI_POWER_11dBm);
  WiFi.begin(ssid, pass);

  wifiConnectedFlag = false;
  blynkFirstConnect = true;

  Blynk.config(token);
}

void handleWiFi() {
  if (systemState != STATE_NORMAL || otaActive) return;

  static uint32_t lastWifiRetry = 0;
  static uint32_t lastBlynkRetry = 0;
  static bool wifiFailActive = false;
  static uint32_t failStart = 0;
  uint32_t now = millis();

  if (WiFi.status() != WL_CONNECTED) {
    wifiConnectedFlag = false;

    if (!wifiFailActive) {
      wifiFailActive = true;
      failStart = now;
    }

    if ((now - failStart) >= WIFI_FAIL_RESTART_MS) {
      // Reset stack WiFi secara bersih tanpa me-reboot ESP32 agar Bluetooth & saklar fisik tidak terputus
      failStart = now;
      lastWifiRetry = now;
      lastOtaIpRaw = 0;
      Serial.println("[WiFi] 10 menit terputus -> reset driver WiFi (Bluetooth & saklar tetap aktif)...");
      esp_task_wdt_reset();
      WiFi.disconnect(false, false);
      WiFi.mode(WIFI_OFF);
      delay(100);
      WiFi.mode(WIFI_STA);
      WiFi.setHostname(DEVICE_HOSTNAME);
      WiFi.setSleep(true);
      WiFi.setAutoReconnect(true);
      WiFi.persistent(false);
      WiFi.setTxPower(WIFI_POWER_11dBm);
      WiFi.begin(ssid, pass);
      esp_task_wdt_reset();
      return;
    }

    if ((now - lastWifiRetry) >= WIFI_RETRY_INTERVAL_MS) {
      lastWifiRetry = now;
      Serial.println("Retry WiFi...");
      WiFi.disconnect(false);
      WiFi.begin(ssid, pass);
    }
    return;
  }

  wifiFailActive = false;
  failStart = 0;
  wifiConnectedFlag = true;

  startOrRefreshNetworkOta(WiFi.localIP());

  if (!Blynk.connected()) {
    if (blynkFirstConnect || (now - lastBlynkRetry) >= BLYNK_RETRY_INTERVAL_MS) {
      blynkFirstConnect = false;
      lastBlynkRetry = now;
      Serial.println("Connect/Reconnect Blynk...");
      esp_task_wdt_reset();
      Blynk.connect(1500);
      esp_task_wdt_reset();
    }
  }
}
