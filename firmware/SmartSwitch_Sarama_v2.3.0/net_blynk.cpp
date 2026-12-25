#include "config.h"
#include <BlynkSimpleEsp32.h>
#include "net_blynk.h"
#include "bt_ctrl.h"
#include "http_ota.h"
#include "relay_ctrl.h"
#include "web_ap.h"
#include <WiFi.h>
#include <esp_task_wdt.h>

static bool blynkFirstConnect = true;
static char ssid[33] = "";
static char pass[65] = "";
static char token[41] = "";

static bool wifiSetupArmed = false;
static uint32_t wifiSetupArmAt = 0;

bool isBlynkConnected() {
  return wifiConnectedFlag && Blynk.connected();
}

void disconnectBlynkForOta() {
  if (Blynk.connected()) {
    Blynk.disconnect();
    Serial.println("[BLYNK] Diputus sementara untuk membebaskan heap saat OTA");
  }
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
  sendBtLine("REBOOT ARMED (press again within 5s)");
  if (wifiConnectedFlag && Blynk.connected()) {
    Blynk.logEvent("reboot_arm", "Tekan lagi untuk reboot");
  }
}

void notifyRebootExecuting() {
  sendBtLineFlush("REBOOTING NOW...");
}

void requestWifiSetup(const char* source) {
  if (otaActive || seqActive) return;

  uint32_t now = millis();
  if (!wifiSetupArmed || (now - wifiSetupArmAt) >= REBOOT_ARM_WINDOW_MS) {
    wifiSetupArmed = true;
    wifiSetupArmAt = now;
    sendBtLine("WIFI SETUP ARMED (press again within 5s)");
    Serial.printf("WIFI SETUP ARMED from %s\n", source);
    return;
  }

  wifiSetupArmed = false;
  wifiSetupArmAt = 0;
  Serial.printf("WIFI SETUP EXECUTED from %s -> AP MODE...\n", source);
  sendBtLineFlush("ENTERING SWITCH_SETUP AP...");
  pref.putBool("cfg", false);
  delay(250);
  ESP.restart();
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

  if (strlen(ssid) == 0 || strlen(token) == 0) {
    Serial.println("Konfigurasi kosong, kembali ke mode AP.");
    pref.putBool("cfg", false);
    systemState = STATE_AP;
    startAP();
    return;
  }

  setOtaToken(storedOta.c_str());
  startBT(storedBtPin.c_str());

  WiFi.mode(WIFI_STA);
  String uniqueHost = getUniqueHostname();
  WiFi.setHostname(uniqueHost.c_str());
  // WiFi modem-sleep wajib aktif saat coexistence bersama Bluetooth Classic di ESP32
  WiFi.setSleep(true);
  WiFi.setAutoReconnect(true);
  WiFi.persistent(false);
  WiFi.setTxPower(WIFI_POWER_17dBm);
  WiFi.begin(ssid, pass);

  wifiConnectedFlag = false;
  blynkFirstConnect = true;

  Blynk.config(token);
}

void handleWiFi() {
  if (systemState != STATE_NORMAL || otaActive) return;

  static uint32_t lastWifiRetry = 0;
  static uint32_t lastBlynkRetry = 0;
  static uint32_t wifiBackoffMs = WIFI_RETRY_INTERVAL_MS;
  static uint32_t blynkBackoffMs = BLYNK_RETRY_INTERVAL_MS;
  static bool wifiFailActive = false;
  static uint32_t failStart = 0;
  uint32_t now = millis();

  if (WiFi.status() != WL_CONNECTED) {
    wifiConnectedFlag = false;
    const bool btBusy = isBtClientConnected();

    if (!wifiFailActive) {
      wifiFailActive = true;
      failStart = now;
    }

    if (btBusy) {
      // Tunda reset driver Wi-Fi saat sesi Bluetooth aktif agar koneksi lokal tidak terputus
      failStart = now;
    } else if ((now - failStart) >= WIFI_FAIL_RESTART_MS) {
      failStart = now;
      lastWifiRetry = now;
      wifiBackoffMs = WIFI_RETRY_INTERVAL_MS;
      resetNetworkOtaIp();
      Serial.println("[WiFi] 10 menit terputus -> reset driver WiFi (Bluetooth & saklar tetap aktif)...");
      esp_task_wdt_reset();
      WiFi.disconnect(false, false);
      WiFi.mode(WIFI_OFF);
      delay(100);
      WiFi.mode(WIFI_STA);
      String uniqueHost = getUniqueHostname();
      WiFi.setHostname(uniqueHost.c_str());
      WiFi.setSleep(true);
      WiFi.setAutoReconnect(true);
      WiFi.persistent(false);
      WiFi.setTxPower(WIFI_POWER_17dBm);
      WiFi.begin(ssid, pass);
      esp_task_wdt_reset();
      return;
    }

    uint32_t effectiveWifiRetryMs = btBusy
      ? max(wifiBackoffMs, (uint32_t)WIFI_RETRY_BT_ACTIVE_MS)
      : wifiBackoffMs;
    if ((now - lastWifiRetry) >= effectiveWifiRetryMs) {
      lastWifiRetry = now;
      Serial.printf("Retry WiFi (interval=%lus%s)...\n",
                    (unsigned long)(effectiveWifiRetryMs / 1000UL),
                    btBusy ? ", BT aktif" : "");
      WiFi.disconnect(false);
      WiFi.begin(ssid, pass);
      if (wifiBackoffMs < WIFI_RETRY_MAX_MS) {
        wifiBackoffMs = min((uint32_t)(wifiBackoffMs * 2U), (uint32_t)WIFI_RETRY_MAX_MS);
      }
    }
    return;
  }

  wifiFailActive = false;
  failStart = 0;
  wifiBackoffMs = WIFI_RETRY_INTERVAL_MS;
  lastWifiRetry = now;
  wifiConnectedFlag = true;

  startOrRefreshNetworkOta(WiFi.localIP());

  if (Blynk.connected()) {
    blynkBackoffMs = BLYNK_RETRY_INTERVAL_MS;
  } else {
    if (blynkFirstConnect || (now - lastBlynkRetry) >= blynkBackoffMs) {
      blynkFirstConnect = false;
      lastBlynkRetry = now;
      Serial.printf("Connect/Reconnect Blynk (interval=%lus)...\n", (unsigned long)(blynkBackoffMs / 1000UL));
      esp_task_wdt_reset();
      bool ok = Blynk.connect(600);
      esp_task_wdt_reset();
      if (ok) {
        blynkBackoffMs = BLYNK_RETRY_INTERVAL_MS;
      } else if (blynkBackoffMs < BLYNK_RETRY_MAX_MS) {
        blynkBackoffMs = min((uint32_t)(blynkBackoffMs * 2U), (uint32_t)BLYNK_RETRY_MAX_MS);
      }
    }
  }
}
