#include "bt_ctrl.h"
#include "relay_ctrl.h"
#include "schedule_ctrl.h"
#include "net_blynk.h"
#include "http_ota.h"
#include <WiFi.h>
#include <NimBLEDevice.h>

// Nordic UART Service (NUS) — 100% kompatibel dengan BleSerialClient.kt di aplikasi Android
static const char* NUS_SERVICE_UUID  = "6e400001-b5a3-f393-e0a9-e50e24dcca9e";
static const char* NUS_RX_CHAR_UUID  = "6e400002-b5a3-f393-e0a9-e50e24dcca9e"; // Android write -> ESP32
static const char* NUS_TX_CHAR_UUID  = "6e400003-b5a3-f393-e0a9-e50e24dcca9e"; // ESP32 notify -> Android

static NimBLEServer* bleServer = nullptr;
static NimBLECharacteristic* bleTxChar = nullptr;
static bool bleReady = false;
static volatile bool bleConnected = false;
static volatile bool bleRestartAdv = false;
static volatile uint16_t blePeerMtu = 23;

// Lock-free SPSC ring buffer antara callback NimBLE (Core 0) dan loop() (Core 1)
static SpscByteRingBuffer<256> rxRing;

class NusServerCallbacks : public NimBLEServerCallbacks {
  void onConnect(NimBLEServer* pServer) override {
    (void)pServer;
    blePeerMtu = 23;
    bleConnected = true;
  }

  void onMTUChange(uint16_t MTU, ble_gap_conn_desc* desc) override {
    (void)desc;
    if (MTU >= 23 && MTU <= 517) {
      blePeerMtu = MTU;
    }
  }

  void onDisconnect(NimBLEServer* pServer) override {
    (void)pServer;
    bleConnected = false;
    blePeerMtu = 23;
    bleRestartAdv = true;
  }
};

class NusRxCallbacks : public NimBLECharacteristicCallbacks {
  void onWrite(NimBLECharacteristic* pCharacteristic) override {
    std::string val = pCharacteristic->getValue();
    if (!val.empty()) {
      rxRing.pushBlock(reinterpret_cast<const uint8_t*>(val.data()), val.size());
    }
  }
};

static NusServerCallbacks serverCallbacks;
static NusRxCallbacks rxCallbacks;

static void notifyRawBytes(const char* data, size_t len) {
  if (!bleReady || !bleConnected || bleTxChar == nullptr || !data || len == 0) return;
  // Sesuaikan ukuran chunk dengan ATT MTU peer aktual (default 23 -> payload 20 byte)
  uint16_t peerMtu = blePeerMtu;
  size_t maxChunk = (peerMtu > 23U) ? (size_t)(peerMtu - 3U) : 20U;
  if (maxChunk < 20U) maxChunk = 20U;
  if (maxChunk > 125U) maxChunk = 125U;
  size_t offset = 0;
  while (offset < len) {
    size_t chunk = ((len - offset) > maxChunk) ? maxChunk : (len - offset);
    bleTxChar->setValue(reinterpret_cast<const uint8_t*>(data + offset), chunk);
    bleTxChar->notify();
    offset += chunk;
  }
}

bool isBtReady() {
  return bleReady;
}

bool isBtClientConnected() {
  return bleReady && bleConnected;
}

void startBT(const char* pin) {
  const char* uniqueName = getUniqueHostname();

  NimBLEDevice::init(uniqueName);
  NimBLEDevice::setPower(ESP_PWR_LVL_P9);
  NimBLEDevice::setMTU(128);

  // Opsional passkey keamanan jika NVS "bt_pin" diisi 6 digit khusus produksi (non-default)
  if (pin != nullptr && strcmp(pin, DEFAULT_BT_PIN) != 0 && strlen(pin) >= 6) {
    uint32_t passkey = (uint32_t)strtoul(pin, nullptr, 10) % 1000000UL;
    NimBLEDevice::setSecurityAuth(true, true, true);
    NimBLEDevice::setSecurityPasskey(passkey);
    NimBLEDevice::setSecurityIOCap(BLE_HS_IO_DISPLAY_ONLY);
  } else {
    // Just-Works BLE bonding: koneksi langsung dari aplikasi tetap instan tanpa PIN,
    // dan jika pengguna mengetuk di Pengaturan Bluetooth HP tidak gagal "tidak dapat berkomunikasi".
    NimBLEDevice::setSecurityAuth(true, false, false);
    NimBLEDevice::setSecurityIOCap(BLE_HS_IO_NO_INPUT_OUTPUT);
    if (pin != nullptr && strcmp(pin, DEFAULT_BT_PIN) == 0) {
      Serial.println("[WARN] BT PIN masih default. Set NVS key \"bt_pin\" 6 digit unik untuk produksi.");
    }
  }

  bleServer = NimBLEDevice::createServer();
  bleServer->setCallbacks(&serverCallbacks);

  NimBLEService* service = bleServer->createService(NUS_SERVICE_UUID);
  bleTxChar = service->createCharacteristic(NUS_TX_CHAR_UUID, NIMBLE_PROPERTY::NOTIFY);

  NimBLECharacteristic* rxChar = service->createCharacteristic(
    NUS_RX_CHAR_UUID,
    NIMBLE_PROPERTY::WRITE | NIMBLE_PROPERTY::WRITE_NR
  );
  rxChar->setCallbacks(&rxCallbacks);

  service->start();

  // Letakkan Flags (3B) + Complete Local Name (<=17B) di Primary ADV (<=31B)
  // agar nama "Sarama_IoT-XXXX" langsung terdeteksi semua HP Android & passive scanner.
  // 128-bit NUS UUID (18B) ditempatkan di Scan Response packet agar tidak mendorong nama keluar dari Primary ADV.
  NimBLEAdvertisementData advData;
  advData.setFlags(BLE_HS_ADV_F_DISC_GEN | BLE_HS_ADV_F_BREDR_UNSUP);
  advData.setName(uniqueName);

  NimBLEAdvertisementData scanRespData;
  scanRespData.setCompleteServices(NimBLEUUID(NUS_SERVICE_UUID));

  NimBLEAdvertising* adv = NimBLEDevice::getAdvertising();
  adv->setAdvertisementData(advData);
  adv->setScanResponseData(scanRespData);
  adv->setScanResponse(true);
  adv->setMinPreferred(0x06);
  adv->setMaxPreferred(0x12);
  adv->start();

  bleReady = true;
  Serial.printf("NimBLE GATT NUS AKTIF: %s | Free Heap: %u bytes\n",
                uniqueName, ESP.getFreeHeap());
}

void sendBtStatus(uint8_t i) {
  if (!isBtClientConnected() || i >= RELAY_COUNT) return;
  char line[16];
  int len = snprintf(line, sizeof(line), "S,%u,%u\n", (unsigned)i, relayState[i] ? 1U : 0U);
  if (len > 0) {
    notifyRawBytes(line, (size_t)len);
  }
}

void sendBtLine(const char* line) {
  if (!isBtClientConnected() || !line) return;
  char buf[160];
  int len = snprintf(buf, sizeof(buf), "%s\n", line);
  if (len > 0) {
    size_t actual = ((size_t)len < sizeof(buf)) ? (size_t)len : (sizeof(buf) - 1);
    notifyRawBytes(buf, actual);
  }
}

void sendBtLineFlush(const char* line) {
  sendBtLine(line);
}

static void sendBtDiagnostics() {
  char line[160];
  int rssi = wifiConnectedFlag ? (int)WiFi.RSSI() : 0;
  snprintf(
    line, sizeof(line),
    "DIAG:heap=%u,min=%u,max=%u,rssi=%d,up=%lu,rst=%s,time=%u,blynk=%u,otaVer=%u",
    (unsigned)ESP.getFreeHeap(),
    (unsigned)ESP.getMinFreeHeap(),
    (unsigned)ESP.getMaxAllocHeap(),
    rssi,
    (unsigned long)(millis() / 1000UL),
    getResetReasonStr(),
    isDeviceTimeValid() ? 1U : 0U,
    isBlynkConnected() ? 1U : 0U,
    isOtaPendingVerify() ? 1U : 0U
  );
  sendBtLine(line);
}

void readBT() {
  if (systemState != STATE_NORMAL || !bleReady || otaActive) return;

  if (bleRestartAdv) {
    bleRestartAdv = false;
    if (!bleConnected) {
      NimBLEDevice::startAdvertising();
    }
  }

  static bool readingTimeLine = false;
  static uint32_t timeLineStartMs = 0;
  static char timeBuf[32];
  static uint8_t timeLen = 0;

  if (readingTimeLine && (!bleConnected || (millis() - timeLineStartMs) >= BT_TIME_FRAME_TIMEOUT_MS)) {
    readingTimeLine = false;
    timeLen = 0;
  }

  uint8_t processed = 0;
  char c = 0;
  while (processed < BT_MAX_BYTES_PER_LOOP && rxRing.pop(c)) {
    processed++;

    if (readingTimeLine) {
      if (c == '\n' || c == '\r') {
        timeBuf[timeLen] = '\0';
        readingTimeLine = false;
        timeLen = 0;

        const char* numPtr = (timeBuf[0] == ':') ? (timeBuf + 1) : timeBuf;
        char* endPtr = nullptr;
        uint32_t epoch = (uint32_t)strtoul(numPtr, &endPtr, 10);
        bool formatValid = (endPtr != numPtr);
        if (formatValid && *endPtr == ':') {
          char* tzEnd = nullptr;
          long tzVal = strtol(endPtr + 1, &tzEnd, 10);
          if (tzEnd != (endPtr + 1) && *tzEnd == '\0' &&
              tzVal >= MIN_TZ_OFFSET_MIN && tzVal <= MAX_TZ_OFFSET_MIN) {
            setDeviceTimezoneOffsetMin((int16_t)tzVal, true);
          } else {
            formatValid = false;
          }
        } else if (formatValid && *endPtr != '\0') {
          formatValid = false;
        }

        if (formatValid && setDeviceEpoch(epoch)) {
          char okLine[48];
          snprintf(okLine, sizeof(okLine), "TIME_OK:%u:%s", epoch, getDeviceTimezoneLabel());
          sendBtLine(okLine);
        } else {
          sendBtLine("TIME_ERR:invalid_epoch");
        }
        continue;
      }

      if (timeLen < sizeof(timeBuf) - 1 && (c == ':' || c == '-' || (c >= '0' && c <= '9'))) {
        timeBuf[timeLen++] = c;
        continue;
      }

      readingTimeLine = false;
      timeLen = 0;
    }

    if (c == 'T') {
      readingTimeLine = true;
      timeLineStartMs = millis();
      timeLen = 0;
    } else if (c == 'R') {
      for (uint8_t i = 0; i < RELAY_COUNT; i++) {
        sendBtStatus(i);
      }
    } else if (c == 'M') {
      char fwLine[32];
      snprintf(fwLine, sizeof(fwLine), "MENU_FW:%s", FW_VERSION);
      sendBtLine(fwLine);
    } else if (c == 'I') {
      char ipLine[28];
      if (wifiConnectedFlag) {
        IPAddress ip = WiFi.localIP();
        snprintf(ipLine, sizeof(ipLine), "IP:%u.%u.%u.%u", ip[0], ip[1], ip[2], ip[3]);
      } else {
        strlcpy(ipLine, "IP:0.0.0.0", sizeof(ipLine));
      }
      sendBtLine(ipLine);
    } else if (c == '?') {
      sendBtDiagnostics();
    } else if (c == 'Z') {
      setAllRelay(true);
    } else if (c == 'z') {
      setAllRelay(false);
    } else if (c >= 'A' && c <= 'H') {
      setRelayState((uint8_t)(c - 'A'), true, SRC_BT);
    } else if (c >= 'a' && c <= 'h') {
      setRelayState((uint8_t)(c - 'a'), false, SRC_BT);
    } else if (c == 'X') {
      requestReboot("BLUETOOTH");
    } else if (c == 'W') {
      requestWifiSetup("BLUETOOTH");
    }
  }
}
