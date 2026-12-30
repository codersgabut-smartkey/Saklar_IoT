/******************************************************************************
 * PROJECT     : SMART SWITCH – ESP32 8-CHANNEL RELAY CONTROLLER (MODULAR)
 * AUTHOR      : Ahmad Nurdin
 * VERSION     : 2.3.15
 * YEAR        : 2026
 * COMPANY     : SARAMA TECHNO
 ******************************************************************************/

#include "config.h"
#include "relay_ctrl.h"
#include "schedule_ctrl.h"
#include "web_ap.h"
#include "bt_ctrl.h"
#include "http_ota.h"
#include "net_blynk.h"
#include <esp_task_wdt.h>

WebServer httpServer(80);

static void logHealth() {
  static uint32_t lastHeapLog = 0;
  uint32_t now = millis();
  if ((now - lastHeapLog) >= HEAP_LOG_INTERVAL_MS) {
    lastHeapLog = now;
    Serial.printf("[HEALTH] Free Heap: %u B (maxAlloc: %u B) | WiFi: %s | Blynk(TLS): %s | BLE: %s\n",
                  ESP.getFreeHeap(),
                  ESP.getMaxAllocHeap(),
                  wifiConnectedFlag ? "OK" : "DOWN",
                  isBlynkConnected() ? "OK" : "DOWN",
                  isBtClientConnected() ? "CONN" : "ADV");
  }
}

void setup() {
  Serial.begin(115200);
  Serial.println("\n--- SMART SWITCH BY SARAMA TECHNO ---");
  Serial.printf("Firmware Version : %s (Reset: %s)\n", FW_VERSION, getResetReasonStr());

  pref.begin("sys", false);
  factoryPref.begin("factory", true); // Read-only pabrik: tahan Factory Reset
  initDeviceIdentity();
  initOtaRollbackGuard();

  pinMode(LED_STATUS, OUTPUT);
  pinMode(BOOT_PIN, INPUT_PULLUP);
  digitalWrite(LED_STATUS, LOW);

  initRelayHardware();
  initSchedules();

#if defined(ESP_IDF_VERSION_MAJOR) && ESP_IDF_VERSION_MAJOR >= 5
  esp_task_wdt_config_t wdtCfg = {
    .timeout_ms = WDT_TIMEOUT_SEC * 1000,
    .idle_core_mask = (1 << portNUM_PROCESSORS) - 1,
    .trigger_panic = true
  };
  esp_task_wdt_reconfigure(&wdtCfg);
  esp_task_wdt_add(NULL);
#else
  esp_task_wdt_init(WDT_TIMEOUT_SEC, true);
  esp_task_wdt_add(NULL);
#endif

  char storedBtPin[20];
  size_t btPinLen = getFactoryOrSysString("bt_pin", DEFAULT_BT_PIN, storedBtPin, sizeof(storedBtPin));
  if (btPinLen < 4 || btPinLen > 16) {
    strlcpy(storedBtPin, DEFAULT_BT_PIN, sizeof(storedBtPin));
  }
  startBT(storedBtPin);

  systemState = pref.getBool("cfg", false) ? STATE_NORMAL : STATE_AP;
  if (systemState == STATE_AP) {
    startAP();
  } else {
    startNormal();
  }
}

void loop() {
  esp_task_wdt_reset();

  processPendingRestart();
  processOtaRollbackGuard();
  readSwitch();
  processSeq();
  processRelayNvsSave();
  handleBoot();
  processSchedules();
  logHealth();

  if (otaActive) {
    handleOTA();
    ledState = LED_OTA;
    ledTask();
    return;
  }

  readBT();

  if (systemState == STATE_AP) {
    handleAPClient();
    ledState = LED_AP;
    ledTask();
    yield();
    return;
  }

  handleWiFi();
  handleBlynk();
  handleOTA();

  ledState = isBlynkConnected() ? LED_ONLINE : LED_CONNECTING;
  ledTask();
  yield();
}
