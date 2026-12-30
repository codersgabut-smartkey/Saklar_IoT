#include "config.h"
#define BLYNK_PRINT Serial
#include <BlynkSimpleEsp32_SSL.h>
#include "net_blynk.h"
#include "bt_ctrl.h"
#include "http_ota.h"
#include "relay_ctrl.h"
#include "schedule_ctrl.h"
#include "web_ap.h"
#include <WiFi.h>
#include <esp_task_wdt.h>

static bool blynkFirstConnect = true;
static char ssid[33] = "";
static char pass[65] = "";
static char token[41] = "";

static TwoStepArmer wifiSetupArmer;

static BlynkPulseGate gateAllOn;
static BlynkPulseGate gateAllOff;
static BlynkPulseGate gateReboot;
static BlynkPulseGate gateWifiSetup;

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

void notifyRelayChanged(uint8_t i, bool state, RelaySource source) {
  if (i >= RELAY_COUNT) return;
  // Prioritaskan update lokal BLE secara instan
  sendBtStatus(i);
  // Hindari redundant echo kembali ke Blynk Cloud bila perintah memang berasal dari Blynk
  if (source != SRC_BLYNK && wifiConnectedFlag && Blynk.connected()) {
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

  if (systemState == STATE_AP) {
    sendBtLine("ALREADY IN SWITCH_SETUP AP MODE");
    Serial.printf("WIFI SETUP: sudah di Mode AP (%s)\n", source);
    return;
  }

  if (!wifiSetupArmer.armOrConfirm(millis(), REBOOT_ARM_WINDOW_MS)) {
    sendBtLine("WIFI SETUP ARMED (press again within 5s)");
    Serial.printf("WIFI SETUP ARMED from %s\n", source);
    return;
  }

  flushRelayNvsNow();
  Serial.printf("WIFI SETUP EXECUTED from %s -> AP MODE...\n", source);
  sendBtLineFlush("ENTERING SWITCH_SETUP AP...");
  pref.putBool("cfg", false);
  scheduleDeviceRestart(250);
}

BLYNK_WRITE_DEFAULT() {
  if (otaActive || seqActive) return;
  for (uint8_t i = 0; i < RELAY_COUNT; i++) {
    if (request.pin == vPin[i]) {
      setRelayState(i, param.asInt() != 0, SRC_BLYNK);
      break;
    }
  }
}

BLYNK_CONNECTED() {
  // ESP32 adalah source-of-truth agar status saklar fisik/offline tidak tertimpa saat reconnect
  for (uint8_t i = 0; i < RELAY_COUNT; i++) {
    Blynk.virtualWrite(vPin[i], relayState[i] ? 1 : 0);
  }
}

BLYNK_WRITE(VPIN_ALL_ON)     { if (gateAllOn.trigger(param.asInt(), millis(), BLYNK_PULSE_COOLDOWN_MS))     setAllRelay(true); }
BLYNK_WRITE(VPIN_ALL_OFF)    { if (gateAllOff.trigger(param.asInt(), millis(), BLYNK_PULSE_COOLDOWN_MS))    setAllRelay(false); }
BLYNK_WRITE(VPIN_REBOOT)     { if (gateReboot.trigger(param.asInt(), millis(), BLYNK_PULSE_COOLDOWN_MS))    requestReboot("BLYNK"); }
BLYNK_WRITE(VPIN_WIFI_SETUP) { if (gateWifiSetup.trigger(param.asInt(), millis(), BLYNK_PULSE_COOLDOWN_MS)) requestWifiSetup("BLYNK"); }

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

static void beginWifiSta() {
  WiFi.mode(WIFI_STA);
  WiFi.setHostname(getUniqueHostname());
  // WiFi modem-sleep wajib aktif saat coexistence bersama radio BLE di ESP32
  WiFi.setSleep(true);
  WiFi.setAutoReconnect(true);
  WiFi.persistent(false);
  WiFi.setTxPower(WIFI_POWER_17dBm);
  WiFi.begin(ssid, pass);
}

void startNormal() {
  ssid[0] = '\0';
  pass[0] = '\0';
  token[0] = '\0';
  pref.getString("ssid", ssid, sizeof(ssid));
  pref.getString("pass", pass, sizeof(pass));
  pref.getString("token", token, sizeof(token));
  trimCString(ssid);
  trimCString(token);

  char storedOta[65];
  getFactoryOrSysString("ota_tok", OTA_AUTH_TOKEN, storedOta, sizeof(storedOta));

  if (ssid[0] == '\0' || token[0] == '\0') {
    Serial.println("Konfigurasi kosong, kembali ke mode AP.");
    pref.putBool("cfg", false);
    systemState = STATE_AP;
    startAP();
    return;
  }

  setOtaToken(storedOta);
  beginWifiSta();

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
  static uint32_t wifiConnectedAtMs = 0;
  uint32_t now = millis();

  if (WiFi.status() != WL_CONNECTED) {
    if (wifiConnectedFlag) {
      wifiConnectedFlag = false;
      if (Blynk.connected()) {
        Blynk.disconnect();
      }
    }
    const bool btBusy = isBtClientConnected();

    if (!wifiFailActive) {
      wifiFailActive = true;
      failStart = now;
    }

    if (btBusy) {
      // Tunda reset driver Wi-Fi saat sesi BLE aktif agar koneksi lokal tidak terganggu
      failStart = now;
    } else if ((now - failStart) >= WIFI_FAIL_RESTART_MS) {
      failStart = now;
      lastWifiRetry = now;
      wifiBackoffMs = WIFI_RETRY_INTERVAL_MS;
      resetNetworkOtaIp();
      Serial.println("[WiFi] 10 menit terputus -> reset driver WiFi (BLE & saklar tetap aktif)...");
      esp_task_wdt_reset();
      WiFi.disconnect(false, false);
      WiFi.mode(WIFI_OFF);
      readSwitch();
      beginWifiSta();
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
                    btBusy ? ", BLE aktif" : "");
      WiFi.disconnect(false);
      WiFi.begin(ssid, pass);
      if (wifiBackoffMs < WIFI_RETRY_MAX_MS) {
        wifiBackoffMs = min((uint32_t)(wifiBackoffMs * 2U), (uint32_t)WIFI_RETRY_MAX_MS);
      }
    }
    return;
  }

  bool justReconnected = !wifiConnectedFlag;
  wifiFailActive = false;
  failStart = 0;
  wifiBackoffMs = WIFI_RETRY_INTERVAL_MS;
  lastWifiRetry = now;
  wifiConnectedFlag = true;

  if (justReconnected) {
    wifiConnectedAtMs = now;
    blynkFirstConnect = true;
    blynkBackoffMs = BLYNK_RETRY_INTERVAL_MS;
    lastBlynkRetry = now;
    refreshNtpSync();
  }
  startOrRefreshNetworkOta(WiFi.localIP());

  if (Blynk.connected()) {
    blynkFirstConnect = false;
    blynkBackoffMs = BLYNK_RETRY_INTERVAL_MS;
  } else {
    bool readyForFirst = blynkFirstConnect && ((now - wifiConnectedAtMs) >= BLYNK_WIFI_SETTLE_MS);
    bool readyForRetry = !blynkFirstConnect && ((now - lastBlynkRetry) >= blynkBackoffMs);
    if (readyForFirst || readyForRetry) {
      bool wasFirst = blynkFirstConnect;
      blynkFirstConnect = false;
      Serial.printf("Connect/Reconnect Blynk TLS (timeout=%ums, heap=%u, maxAlloc=%u)...\n",
                    (unsigned)BLYNK_CONNECT_TIMEOUT_MS,
                    (unsigned)ESP.getFreeHeap(),
                    (unsigned)ESP.getMaxAllocHeap());
      esp_task_wdt_reset();
      bool ok = Blynk.connect(BLYNK_CONNECT_TIMEOUT_MS);
      readSwitch();
      esp_task_wdt_reset();
      lastBlynkRetry = millis();
      if (ok) {
        blynkBackoffMs = BLYNK_RETRY_INTERVAL_MS;
        Serial.printf("[BLYNK] Terhubung (heap=%u, maxAlloc=%u)\n",
                      (unsigned)ESP.getFreeHeap(),
                      (unsigned)ESP.getMaxAllocHeap());
      } else {
        Blynk.disconnect();
        if (!wasFirst && blynkBackoffMs < BLYNK_RETRY_MAX_MS) {
          blynkBackoffMs = min((uint32_t)(blynkBackoffMs * 2U), (uint32_t)BLYNK_RETRY_MAX_MS);
        }
        Serial.printf("[BLYNK] Gagal terhubung (retry dalam %lus, heap=%u, maxAlloc=%u)\n",
                      (unsigned long)(blynkBackoffMs / 1000UL),
                      (unsigned)ESP.getFreeHeap(),
                      (unsigned)ESP.getMaxAllocHeap());
      }
    }
  }
}
