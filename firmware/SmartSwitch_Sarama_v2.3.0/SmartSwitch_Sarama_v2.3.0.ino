/******************************************************************************
 * PROJECT     : SMART SWITCH – ESP32 8-CHANNEL RELAY CONTROLLER (MODULAR)
 * AUTHOR      : Ahmad Nurdin
 * VERSION     : 2.3.0
 * YEAR        : 2026
 * COMPANY     : SARAMA TECHNO
 ******************************************************************************/

#include "config.h"
#include "relay_ctrl.h"
#include "web_ap.h"
#include "net_blynk.h"
#include <esp_task_wdt.h>

void logHealth() {
  static uint32_t lastHeapLog = 0;
  uint32_t now = millis();
  if ((now - lastHeapLog) >= HEAP_LOG_INTERVAL_MS) {
    lastHeapLog = now;
    Serial.printf("[HEALTH] Free Heap: %u bytes | WiFi: %s | Blynk: %s\n",
                  ESP.getFreeHeap(),
                  wifiConnectedFlag ? "OK" : "DOWN",
                  (wifiConnectedFlag && Blynk.connected()) ? "OK" : "DOWN");
  }
}

void setup() {
  Serial.begin(115200);
  Serial.println("\n--- SMART SWITCH BY SARAMA TECHNO ---");
  Serial.print("Firmware Version : ");
  Serial.println(FW_VERSION);

  pref.begin("sys", false);

  pinMode(LED_STATUS, OUTPUT);
  pinMode(BOOT_PIN, INPUT_PULLUP);
  digitalWrite(LED_STATUS, LOW);

  initRelayHardware();

  esp_task_wdt_init(WDT_TIMEOUT_SEC, true);
  esp_task_wdt_add(NULL);

  systemState = pref.getBool("cfg", false) ? STATE_NORMAL : STATE_AP;
  if (systemState == STATE_AP) {
    startAP();
  } else {
    startNormal();
  }
}

void loop() {
  esp_task_wdt_reset();

  readSwitch();
  processSeq();
  readBT();
  handleBoot();
  handleWiFi();
  logHealth();

  if (systemState == STATE_AP) {
    handleAPClient();
    ledState = LED_AP;
    ledTask();
    return;
  }

  if (otaActive) {
    handleOTA();
    ledState = LED_OTA;
    ledTask();
    return;
  }

  ledState = (wifiState == WIFI_CONNECTED) ? LED_ONLINE : LED_CONNECTING;

  if (wifiConnectedFlag && Blynk.connected()) {
    Blynk.run();
  }

  handleOTA();
  ledTask();
  yield();
}
