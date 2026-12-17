#include "config.h"
#include <BlynkSimpleEsp32.h>
#include "net_blynk.h"
#include "relay_ctrl.h"
#include "web_ap.h"
#include <WiFi.h>
#include <BluetoothSerial.h>
#include <ArduinoOTA.h>
#include <WebServer.h>
#include <Update.h>
#include <ESPmDNS.h>
#include <esp_task_wdt.h>

#ifndef VPIN_WIFI_SETUP
#define VPIN_WIFI_SETUP 12
#endif

static BluetoothSerial SerialBT;
static WebServer otaServer(80);
static bool otaServerStarted = false;
static bool arduinoOtaStarted = false;
static bool mdnsStarted = false;
static uint32_t lastOtaIpRaw = 0;
static bool btReady = false;
static bool blynkFirstConnect = true;

static char ssid[33] = "";
static char pass[65] = "";
static char token[41] = "";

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
  if (wifiSetupArmAt == 0 || (now - wifiSetupArmAt) >= REBOOT_ARM_WINDOW_MS) {
    wifiSetupArmAt = now;
    if (btReady && SerialBT.hasClient()) {
      SerialBT.println("WIFI SETUP ARMED (press again within 5s)");
    }
    Serial.printf("WIFI SETUP ARMED from %s\n", source);
    return;
  }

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

  while (SerialBT.available()) {
    char c = SerialBT.read();
    if (c == 'R') {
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

BLYNK_WRITE(VPIN_ALL_ON) {
  static bool last = false;
  bool now = (param.asInt() != 0);
  if (now && !last) {
    setAllRelay(true);
  }
  last = now;
}

BLYNK_WRITE(VPIN_ALL_OFF) {
  static bool last = false;
  bool now = (param.asInt() != 0);
  if (now && !last) {
    setAllRelay(false);
  }
  last = now;
}

BLYNK_WRITE(VPIN_REBOOT) {
  static bool last = false;
  bool now = (param.asInt() != 0);
  if (now && !last) {
    requestReboot("BLYNK");
  }
  last = now;
}

BLYNK_WRITE(VPIN_WIFI_SETUP) {
  static bool last = false;
  bool now = (param.asInt() != 0);
  if (now && !last) {
    requestWifiSetup("BLYNK");
  }
  last = now;
}

static void setupOTA() {
  ArduinoOTA.setHostname(DEVICE_HOSTNAME);

  ArduinoOTA.onStart([]() {
    otaActive = true;
    Serial.println("OTA Start...");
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

  otaServer.on("/ota/info", HTTP_GET, []() {
    String json = "{";
    json += "\"device\":\"" + String(DEVICE_ID) + "\",";
    json += "\"hostname\":\"" + String(DEVICE_HOSTNAME) + "\",";
    json += "\"fw\":\"" + String(FW_VERSION) + "\",";
    json += "\"ip\":\"" + WiFi.localIP().toString() + "\",";
    json += "\"heap\":" + String(ESP.getFreeHeap());
    json += "}";
    otaServer.send(200, "application/json", json);
  });

  otaServer.on(
    "/ota/update",
    HTTP_POST,
    []() {
      esp_task_wdt_reset();
      if (Update.hasError()) {
        otaActive = false;
        otaServer.send(500, "application/json", "{\"ok\":false,\"error\":\"Update firmware gagal ditulis ke flash\"}");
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
        otaActive = true;
        ledState = LED_OTA;
        Serial.printf("[HTTP-OTA] Start: %s\n", upload.filename.c_str());
        if (!Update.begin(UPDATE_SIZE_UNKNOWN, U_FLASH)) {
          Update.printError(Serial);
          otaActive = false;
        }
      } else if (upload.status == UPLOAD_FILE_WRITE) {
        if (Update.isRunning()) {
          if (Update.write(upload.buf, upload.currentSize) != upload.currentSize) {
            Update.printError(Serial);
          }
          ledTask();
        }
      } else if (upload.status == UPLOAD_FILE_END) {
        if (Update.end(true)) {
          Serial.printf("[HTTP-OTA] Success: %u bytes\n", upload.totalSize);
        } else {
          Update.printError(Serial);
          otaActive = false;
        }
      } else if (upload.status == UPLOAD_FILE_ABORTED) {
        Update.abort();
        otaActive = false;
        Serial.println("[HTTP-OTA] Aborted");
      }
      yield();
    }
  );

  otaServer.begin();
  otaServerStarted = true;
  Serial.printf("HTTP Local OTA siap: http://%s/ota/info\n", WiFi.localIP().toString().c_str());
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
  startLocalOtaServer();
}

void handleOTA() {
  if (systemState != STATE_NORMAL) return;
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
  s.trim();
  t.trim();

  strlcpy(ssid, s.c_str(), sizeof(ssid));
  strlcpy(pass, p.c_str(), sizeof(pass));
  strlcpy(token, t.c_str(), sizeof(token));

  if (strlen(ssid) == 0 || strlen(token) == 0) {
    Serial.println("Konfigurasi kosong, kembali ke mode AP.");
    pref.putBool("cfg", false);
    systemState = STATE_AP;
    startAP();
    return;
  }

#if defined(ESP_IDF_VERSION_MAJOR) && ESP_IDF_VERSION_MAJOR >= 5
  SerialBT.setPin("1234", 4);
#else
  SerialBT.setPin("1234");
#endif
  btReady = SerialBT.begin(DEVICE_HOSTNAME);

  WiFi.mode(WIFI_STA);
  WiFi.setHostname(DEVICE_HOSTNAME);
  WiFi.setSleep(false);
  WiFi.setAutoReconnect(true);
  WiFi.persistent(false);
  WiFi.setTxPower(WIFI_POWER_11dBm);
  WiFi.begin(ssid, pass);

  wifiState = WIFI_CONNECTING;
  wifiConnectedFlag = false;
  blynkFirstConnect = true;

  Blynk.config(token);
}

void handleWiFi() {
  if (systemState != STATE_NORMAL || otaActive) return;

  static uint32_t lastWifiRetry = 0;
  static uint32_t lastBlynkRetry = 0;
  static uint32_t failStart = 0;
  uint32_t now = millis();

  if (WiFi.status() != WL_CONNECTED) {
    wifiConnectedFlag = false;
    wifiState = WIFI_CONNECTING;

    if (failStart == 0) {
      failStart = now;
    }

    if ((now - lastWifiRetry) >= WIFI_RETRY_INTERVAL_MS) {
      lastWifiRetry = now;
      Serial.println("Retry WiFi...");
      WiFi.disconnect(false);
      WiFi.begin(ssid, pass);
    }

    if ((now - failStart) >= WIFI_FAIL_RESTART_MS) {
      restartDevice("WIFI_TIMEOUT_10M");
    }
    return;
  }

  failStart = 0;
  wifiState = WIFI_CONNECTED;
  wifiConnectedFlag = true;

  startOrRefreshNetworkOta(WiFi.localIP());

  if (!Blynk.connected()) {
    if (blynkFirstConnect || (now - lastBlynkRetry) >= BLYNK_RETRY_INTERVAL_MS) {
      blynkFirstConnect = false;
      lastBlynkRetry = now;
      Serial.println("Connect/Reconnect Blynk...");
      Blynk.connect(0);
    }
  }
}
