#include "net_blynk.h"
#include "relay_ctrl.h"
#include "web_ap.h"
#include <WiFi.h>
#include <BluetoothSerial.h>
#include <ArduinoOTA.h>

#ifndef VPIN_WIFI_SETUP
#define VPIN_WIFI_SETUP V12
#endif

static BluetoothSerial SerialBT;

static char ssid[33] = "";
static char pass[65] = "";
static char token[41] = "";

static uint32_t wifiSetupArmAt = 0;

static void sendBtStatus(uint8_t i) {
  if (SerialBT.hasClient()) {
    SerialBT.printf("S,%d,%d\n", i, relayState[i] ? 1 : 0);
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
  if (SerialBT.hasClient()) {
    SerialBT.println("REBOOT ARMED (press again within 5s)");
  }
  if (wifiConnectedFlag && Blynk.connected()) {
    Blynk.logEvent("reboot_arm", "Tekan lagi untuk reboot");
  }
}

void notifyRebootExecuting() {
  if (SerialBT.hasClient()) {
    SerialBT.println("REBOOTING NOW...");
    SerialBT.flush();
  }
}

static void requestWifiSetup(const char* source) {
  if (otaActive || seqActive) return;

  uint32_t now = millis();
  if (wifiSetupArmAt == 0 || (now - wifiSetupArmAt) >= REBOOT_ARM_WINDOW_MS) {
    wifiSetupArmAt = now;
    if (SerialBT.hasClient()) {
      SerialBT.println("WIFI SETUP ARMED (press again within 5s)");
    }
    Serial.printf("WIFI SETUP ARMED from %s\n", source);
    return;
  }

  wifiSetupArmAt = 0;
  Serial.printf("WIFI SETUP EXECUTED from %s -> AP MODE...\n", source);
  if (SerialBT.hasClient()) {
    SerialBT.println("ENTERING SWITCH_SETUP AP...");
    SerialBT.flush();
  }
  pref.putBool("cfg", false);
  delay(250);
  ESP.restart();
}

void readBT() {
  if (otaActive) return;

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

void handleOTA() {
  ArduinoOTA.handle();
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

  SerialBT.setPin("1234");
  SerialBT.begin(DEVICE_HOSTNAME);

  WiFi.mode(WIFI_STA);
  WiFi.setSleep(false);
  WiFi.setAutoReconnect(true);
  WiFi.persistent(false);
  WiFi.setTxPower(WIFI_POWER_11dBm);
  WiFi.begin(ssid, pass);

  wifiState = WIFI_CONNECTING;
  wifiConnectedFlag = false;

  Blynk.config(token);
  Blynk.connect(500);
  setupOTA();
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

  if (!Blynk.connected() && (now - lastBlynkRetry) >= BLYNK_RETRY_INTERVAL_MS) {
    lastBlynkRetry = now;
    Serial.println("Reconnect Blynk...");
    Blynk.connect(0);
  }
}
