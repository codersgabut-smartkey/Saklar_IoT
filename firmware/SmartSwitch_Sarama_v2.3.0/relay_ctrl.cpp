#include "relay_ctrl.h"
#include "net_blynk.h"
#include <esp_system.h>

Preferences pref;
Preferences factoryPref;

SystemState systemState = STATE_AP;
LedState ledState = LED_AP;

volatile bool otaActive = false;
volatile bool seqActive = false;
volatile bool wifiConnectedFlag = false;

// Pemetaan GPIO hardware tetap (tidak diubah)
const uint8_t relayPin[RELAY_COUNT] = { 23, 22, 21, 19, 18, 5, 25, 26 };
const uint8_t switchPin[RELAY_COUNT] = { 13, 12, 14, 27, 33, 32, 15, 4 };
const uint8_t vPin[RELAY_COUNT] = { 1, 2, 3, 4, 5, 6, 7, 8 };
bool relayState[RELAY_COUNT] = { false };

static char chipHexBuf[5] = "0000";
static char uniqueHostnameBuf[24] = DEVICE_HOSTNAME "-0000";
static char uniqueApSsidBuf[24] = AP_SSID_NAME "-0000";

// State machine sekuensial terpadu (ALL ON/OFF & Staggered Power-On Restore)
static bool seqTarget = false;
static uint8_t seqTargetMask = 0xFF;
static bool seqPersistNvs = true;
static int8_t seqIndex = 0;
static uint32_t seqTimer = 0;
static uint32_t seqCurrentDelayMs = SEQ_DELAY;
static bool seqImmediateFirst = false;

static bool bootPressed = false;
static uint32_t bootTime = 0;
static bool bootWifiArmedLogged = false;

static TwoStepArmer rebootArmer;

static bool restartScheduled = false;
static uint32_t restartScheduledAt = 0;
static uint32_t restartDelayMs = 0;

static const char* RELAY_MASK_NVS_KEY = "rmask";
static const char* POWER_MODE_NVS_KEY = "pwr_mode";
static bool relayNvsDirty = false;
static uint32_t relayNvsDirtyAt = 0;
static uint8_t lastSavedRelayMask = 0;

const char* getResetReasonStr() {
  switch (esp_reset_reason()) {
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

void initDeviceIdentity() {
  snprintf(chipHexBuf, sizeof(chipHexBuf), "%04X", (uint16_t)(ESP.getEfuseMac() & 0xFFFF));
  snprintf(uniqueHostnameBuf, sizeof(uniqueHostnameBuf), "%s-%s", DEVICE_HOSTNAME, chipHexBuf);
  snprintf(uniqueApSsidBuf, sizeof(uniqueApSsidBuf), "%s-%s", AP_SSID_NAME, chipHexBuf);
}

const char* getUniqueChipHex() {
  return chipHexBuf;
}

const char* getUniqueHostname() {
  return uniqueHostnameBuf;
}

const char* getUniqueApSsid() {
  return uniqueApSsidBuf;
}

size_t getFactoryOrSysString(const char* key, const char* fallback, char* out, size_t outSize) {
  if (!out || outSize == 0) return 0;
  out[0] = '\0';
  factoryPref.getString(key, out, outSize);
  trimCString(out);
  if (out[0] == '\0') {
    pref.getString(key, out, outSize);
    trimCString(out);
  }
  if (out[0] == '\0' && fallback != nullptr) {
    strlcpy(out, fallback, outSize);
    trimCString(out);
  }
  return strlen(out);
}

uint8_t getRelayBitmask() {
  uint8_t mask = 0;
  for (uint8_t i = 0; i < RELAY_COUNT; i++) {
    if (relayState[i]) {
      mask |= (uint8_t)(1U << i);
    }
  }
  return mask;
}

static void markRelayNvsDirty() {
  relayNvsDirty = true;
  relayNvsDirtyAt = millis();
}

void flushRelayNvsNow() {
  if (!relayNvsDirty) return;
  uint8_t mask = getRelayBitmask();
  relayNvsDirty = false;
  if (mask != lastSavedRelayMask) {
    pref.putUChar(RELAY_MASK_NVS_KEY, mask);
    lastSavedRelayMask = mask;
  }
}

void processRelayNvsSave() {
  if (!relayNvsDirty || otaActive || seqActive) return;
  if ((millis() - relayNvsDirtyAt) >= NVS_RELAY_SAVE_DELAY_MS) {
    flushRelayNvsNow();
  }
}

void scheduleDeviceRestart(uint32_t delayMs) {
  flushRelayNvsNow();
  restartScheduled = true;
  restartScheduledAt = millis();
  restartDelayMs = delayMs;
}

void processPendingRestart() {
  if (!restartScheduled) return;
  if ((millis() - restartScheduledAt) >= restartDelayMs) {
    restartScheduled = false;
    ESP.restart();
  }
}

static void applyRelayPin(uint8_t i) {
  digitalWrite(relayPin[i], relayState[i] ? RELAY_ON : RELAY_OFF);
}

uint8_t getPowerOnMode() {
  uint8_t mode = pref.getUChar(POWER_MODE_NVS_KEY, POWER_ON_RESTORE);
  return (mode <= POWER_ON_ALL_ON) ? mode : POWER_ON_RESTORE;
}

bool setPowerOnMode(uint8_t mode) {
  if (mode > POWER_ON_ALL_ON) return false;
  if (getPowerOnMode() == mode) return true; // Hindari flash write jika nilai sudah sama
  pref.putUChar(POWER_MODE_NVS_KEY, mode);
  Serial.printf("[RELAY] Power-On Mode diset ke %u\n", mode);
  return true;
}

static bool applyRelayChange(uint8_t i, bool s, RelaySource source, bool persistToNvs) {
  if (i >= RELAY_COUNT || otaActive) return false;
  if (seqActive && source != SRC_SEQ) return false;
  if (relayState[i] == s) return false;

  relayState[i] = s;
  applyRelayPin(i);
  if (persistToNvs) {
    markRelayNvsDirty();
  }
  notifyRelayChanged(i, s, source);
  return true;
}

void initRelayHardware() {
  uint8_t pwrMode = getPowerOnMode();
  bool hasMask = pref.isKey(RELAY_MASK_NVS_KEY);
  uint8_t storedMask = hasMask ? pref.getUChar(RELAY_MASK_NVS_KEY, 0) : 0;

  if (!hasMask) {
    storedMask = 0;
    for (uint8_t i = 0; i < RELAY_COUNT; i++) {
      char k[4];
      snprintf(k, sizeof(k), "R%u", i);
      if (pref.getBool(k, false)) {
        storedMask |= (uint8_t)(1U << i);
      }
    }
    pref.putUChar(RELAY_MASK_NVS_KEY, storedMask);
  }

  uint8_t bootTargetMask = 0;
  if (pwrMode == POWER_ON_ALL_OFF) {
    bootTargetMask = 0x00;
  } else if (pwrMode == POWER_ON_ALL_ON) {
    bootTargetMask = 0xFF;
  } else {
    bootTargetMask = storedMask;
  }

  // Mulai semua relay dari OFF untuk mencegah lonjakan arus inrush & brownout saat boot
  for (uint8_t i = 0; i < RELAY_COUNT; i++) {
    relayState[i] = false;
    applyRelayPin(i);
    pinMode(relayPin[i], OUTPUT);
    applyRelayPin(i);
    pinMode(switchPin[i], INPUT_PULLUP);
  }

  lastSavedRelayMask = storedMask;

  // Nyalakan relay target secara bertahap (staggered 200ms) setelah PSU stabil 400ms
  if (bootTargetMask != 0) {
    seqActive = true;
    seqTarget = true;
    seqTargetMask = bootTargetMask;
    seqPersistNvs = (pwrMode != POWER_ON_RESTORE);
    seqIndex = 0;
    seqTimer = millis();
    seqCurrentDelayMs = BOOT_RESTORE_INITIAL_DELAY_MS;
    seqImmediateFirst = false;
  }

  Serial.printf("[RELAY] Init selesai (Power-On Mode: %u, targetMask=0x%02X, staggered=%s)\n",
                pwrMode, bootTargetMask, (bootTargetMask != 0) ? "ON" : "OFF");
}

// Single Source of Truth untuk semua perubahan status relay (Fisik, BLE, Blynk, HTTP, Jadwal, Sekuens)
bool setRelayState(uint8_t i, bool s, RelaySource source) {
  return applyRelayChange(i, s, source, true);
}

void setAllRelay(bool s) {
  if (otaActive || seqActive) return;
  seqActive = true;
  seqTarget = s;
  seqTargetMask = 0xFF;
  seqPersistNvs = true;
  seqIndex = s ? 0 : RELAY_COUNT - 1;
  seqTimer = millis();
  seqCurrentDelayMs = SEQ_DELAY;
  seqImmediateFirst = true;
}

void processSeq() {
  if (!seqActive || otaActive) return;
  if (!seqImmediateFirst && (millis() - seqTimer) < seqCurrentDelayMs) return;

  while (seqIndex >= 0 && seqIndex < RELAY_COUNT) {
    uint8_t idx = (uint8_t)seqIndex;
    seqIndex += seqTarget ? 1 : -1;
    if ((seqTargetMask & (1U << idx)) == 0) {
      continue;
    }
    if (applyRelayChange(idx, seqTarget, SRC_SEQ, seqPersistNvs)) {
      seqImmediateFirst = false;
      seqCurrentDelayMs = SEQ_DELAY;
      seqTimer = millis();
      if (seqIndex < 0 || seqIndex >= RELAY_COUNT) {
        seqActive = false;
      }
      return;
    }
  }
  seqActive = false;
}

void readSwitch() {
  if (otaActive) return;

  static uint8_t last[RELAY_COUNT], stable[RELAY_COUNT];
  static uint32_t db[RELAY_COUNT];
  static bool init = false;

  uint32_t now = millis();
  if (!init) {
    for (uint8_t i = 0; i < RELAY_COUNT; i++) {
      last[i] = stable[i] = digitalRead(switchPin[i]);
      db[i] = now;
    }
    init = true;
    return;
  }

  for (uint8_t i = 0; i < RELAY_COUNT; i++) {
    uint8_t r = digitalRead(switchPin[i]);
    if (r != last[i]) {
      last[i] = r;
      db[i] = now;
    }
    if ((now - db[i]) > DEBOUNCE_MS && r != stable[i]) {
      stable[i] = r;
      if (!seqActive) {
        // OEM edge-toggle (hotel/two-way style): setiap perubahan saklar fisik membalik status relay
        setRelayState(i, !relayState[i], SRC_SWITCH);
      }
    }
  }
}

void handleBoot() {
  if (restartScheduled) return;

  bool pressed = (digitalRead(BOOT_PIN) == LOW);
  uint32_t now = millis();

  if (pressed) {
    if (!bootPressed) {
      bootPressed = true;
      bootTime = now;
      bootWifiArmedLogged = false;
    }

    uint32_t heldMs = now - bootTime;
    if (heldMs >= FACTORY_MS) {
      Serial.println("FACTORY RESET...");
      pref.clear();
      scheduleDeviceRestart(300);
    } else if (heldMs >= WIFI_RESET_MS && !bootWifiArmedLogged) {
      bootWifiArmedLogged = true;
      Serial.println("WIFI RESET READY (lepas tombol untuk Mode AP, atau tahan 8 dtk untuk Factory Reset)");
    }
    return;
  }

  // Button released: trigger WiFi Reset if held between 3s and 8s
  if (bootPressed) {
    uint32_t heldMs = now - bootTime;
    if (heldMs >= WIFI_RESET_MS) {
      Serial.println("WIFI RESET -> AP MODE...");
      flushRelayNvsNow();
      pref.putBool("cfg", false);
      scheduleDeviceRestart(300);
    }
  }

  bootPressed = false;
  bootTime = 0;
  bootWifiArmedLogged = false;
}

void requestReboot(const char* source) {
  if (otaActive || seqActive || restartScheduled) return;

  if (!rebootArmer.armOrConfirm(millis(), REBOOT_ARM_WINDOW_MS)) {
    Serial.printf("REBOOT ARMED from %s\n", source);
    notifyRebootArmed();
    return;
  }

  Serial.printf("REBOOT EXECUTED from %s (Free Heap: %u)\n", source, ESP.getFreeHeap());
  notifyRebootExecuting();
  scheduleDeviceRestart(300);
}
