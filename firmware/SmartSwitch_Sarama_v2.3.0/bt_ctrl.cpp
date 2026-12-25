#include "bt_ctrl.h"
#include "relay_ctrl.h"
#include "schedule_ctrl.h"
#include "net_blynk.h"
#include <WiFi.h>
#include <BluetoothSerial.h>
#if defined(CONFIG_BT_ENABLED) && defined(CONFIG_BLUEDROID_ENABLED)
#include <esp_bt.h>
#include <esp_gap_bt_api.h>
#include <esp_spp_api.h>
#endif

static BluetoothSerial SerialBT;
static bool btReady = false;

#if defined(CONFIG_BT_ENABLED) && defined(CONFIG_BLUEDROID_ENABLED)
static void onSppEvent(esp_spp_cb_event_t event, esp_spp_cb_param_t *param) {
  (void)param;
  if (event == ESP_SPP_CLOSE_EVT && !SerialBT.hasClient()) {
    // Segera aktifkan kembali mode discoverable & connectable setelah sesi putus
    esp_bt_gap_set_scan_mode(ESP_BT_CONNECTABLE, ESP_BT_GENERAL_DISCOVERABLE);
  }
}
#endif

bool isBtClientConnected() {
  return btReady && SerialBT.hasClient();
}

void startBT(const char* pin) {
  if (strcmp(pin, DEFAULT_BT_PIN) == 0) {
    Serial.println("[WARN] BT PIN masih default. Set NVS key \"bt_pin\" unik per unit untuk produksi.");
  }

  String uniqueName = getUniqueHostname();
#if defined(CONFIG_BT_ENABLED) && defined(CONFIG_BLUEDROID_ENABLED)
  SerialBT.register_callback(onSppEvent);
#endif
  btReady = static_cast<bool>(SerialBT.begin(uniqueName.c_str()));
  if (btReady) {
#if defined(ESP_ARDUINO_VERSION_MAJOR) && ESP_ARDUINO_VERSION_MAJOR == 3
    SerialBT.setPin(pin, strlen(pin));
#else
    SerialBT.setPin(pin);
#endif
#if defined(CONFIG_BT_ENABLED) && defined(CONFIG_BLUEDROID_ENABLED)
    esp_bredr_tx_power_set(ESP_PWR_LVL_P3, ESP_PWR_LVL_P9);
    esp_bt_gap_set_scan_mode(ESP_BT_CONNECTABLE, ESP_BT_GENERAL_DISCOVERABLE);
#endif
    Serial.printf("Bluetooth Classic AKTIF: %s | Free Heap: %u bytes\n",
                  uniqueName.c_str(), ESP.getFreeHeap());
  } else {
    Serial.printf("ERROR: Bluetooth Classic GAGAL start! Free Heap: %u bytes\n",
                  ESP.getFreeHeap());
  }
}

void sendBtStatus(uint8_t i) {
  if (btReady && SerialBT.hasClient() && i < RELAY_COUNT) {
    SerialBT.printf("S,%d,%d\n", i, relayState[i] ? 1 : 0);
  }
}

void sendBtLine(const char* line) {
  if (btReady && SerialBT.hasClient()) {
    SerialBT.println(line);
  }
}

void sendBtLineFlush(const char* line) {
  if (btReady && SerialBT.hasClient()) {
    SerialBT.println(line);
    SerialBT.flush();
  }
}

void readBT() {
  if (systemState != STATE_NORMAL || !btReady || otaActive) return;

  static bool readingTimeLine = false;
  static char timeBuf[32];
  static uint8_t timeLen = 0;

  while (SerialBT.available()) {
    char c = SerialBT.read();

    if (readingTimeLine) {
      if (c == '\n' || c == '\r') {
        timeBuf[timeLen] = '\0';
        readingTimeLine = false;
        timeLen = 0;
        const char* numPtr = (timeBuf[0] == ':') ? (timeBuf + 1) : timeBuf;
        char* endPtr = nullptr;
        uint32_t epoch = (uint32_t)strtoul(numPtr, &endPtr, 10);
        if (endPtr != nullptr && *endPtr == ':') {
          char* tzEnd = nullptr;
          long tzVal = strtol(endPtr + 1, &tzEnd, 10);
          if (tzEnd != (endPtr + 1) && tzVal >= MIN_TZ_OFFSET_MIN && tzVal <= MAX_TZ_OFFSET_MIN) {
            setDeviceTimezoneOffsetMin((int16_t)tzVal, true);
          }
        }
        if (setDeviceEpoch(epoch)) {
          if (SerialBT.hasClient()) {
            SerialBT.printf("TIME_OK:%u:%s\n", epoch, getDeviceTimezoneLabel().c_str());
          }
        } else if (SerialBT.hasClient()) {
          SerialBT.println("TIME_ERR:invalid_epoch");
        }
      } else if (timeLen < sizeof(timeBuf) - 1 && (c == ':' || c == '-' || (c >= '0' && c <= '9'))) {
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
