#include "relay_ctrl.h"
#include "net_blynk.h"

Preferences pref;
Preferences factoryPref;

SystemState systemState = STATE_AP;
LedState ledState = LED_AP;

bool otaActive = false;
bool seqActive = false;
bool wifiConnectedFlag = false;

const uint8_t relayPin[RELAY_COUNT] = { 23, 22, 21, 19, 18, 5, 25, 26 };
const uint8_t switchPin[RELAY_COUNT] = { 13, 12, 14, 27, 33, 32, 15, 4 };
const uint8_t vPin[RELAY_COUNT] = { 1, 2, 3, 4, 5, 6, 7, 8 };
bool relayState[RELAY_COUNT] = { false };

static bool seqTarget = false;
static int8_t seqIndex = 0;
static uint32_t seqTimer = 0;

static bool bootPressed = false;
static uint32_t bootTime = 0;
static bool bootWifiArmedLogged = false;
static bool bootDone = false;

static bool rebootArmed = false;
static uint32_t rebootTimer = 0;

static const char* RELAY_MASK_NVS_KEY = "rmask";
static bool relayNvsDirty = false;
static uint32_t relayNvsDirtyAt = 0;
static uint8_t lastSavedRelayMask = 0xFF;

static uint8_t computeRelayMask() {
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
  uint8_t mask = computeRelayMask();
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

static void applyRelayPin(uint8_t i) {
  digitalWrite(relayPin[i], relayState[i] ? RELAY_ON : RELAY_OFF);
}

static const char* POWER_MODE_NVS_KEY = "pwr_mode";

String getUniqueChipHex() {
  char hex[5];
  snprintf(hex, sizeof(hex), "%04X", (uint16_t)(ESP.getEfuseMac() & 0xFFFF));
  return String(hex);
}

String getUniqueHostname() {
  return String(DEVICE_HOSTNAME) + "-" + getUniqueChipHex();
}

String getUniqueApSsid() {
  return String(AP_SSID_NAME) + "-" + getUniqueChipHex();
}

uint8_t getPowerOnMode() {
  uint8_t mode = pref.getUChar(POWER_MODE_NVS_KEY, POWER_ON_RESTORE);
  return (mode <= POWER_ON_ALL_ON) ? mode : POWER_ON_RESTORE;
}

bool setPowerOnMode(uint8_t mode) {
  if (mode > POWER_ON_ALL_ON) return false;
  pref.putUChar(POWER_MODE_NVS_KEY, mode);
  Serial.printf("[RELAY] Power-On Mode diset ke %u\n", mode);
  return true;
}

void initRelayHardware() {
  uint8_t pwrMode = getPowerOnMode();
  bool hasMask = pref.isKey(RELAY_MASK_NVS_KEY);
  uint8_t storedMask = hasMask ? pref.getUChar(RELAY_MASK_NVS_KEY, 0) : 0;

  for (uint8_t i = 0; i < RELAY_COUNT; i++) {
    if (pwrMode == POWER_ON_ALL_OFF) {
      relayState[i] = false;
    } else if (pwrMode == POWER_ON_ALL_ON) {
      relayState[i] = true;
    } else if (hasMask) {
      relayState[i] = ((storedMask & (1U << i)) != 0);
    } else {
      char k[4];
      snprintf(k, sizeof(k), "R%d", i);
      relayState[i] = pref.getBool(k, false);
    }
    // Write output level BEFORE pinMode(OUTPUT) to prevent active-LOW boot glitch
    applyRelayPin(i);
    pinMode(relayPin[i], OUTPUT);
    applyRelayPin(i);
    pinMode(switchPin[i], INPUT_PULLUP);
  }
  lastSavedRelayMask = hasMask ? storedMask : computeRelayMask();
  if (!hasMask && pwrMode == POWER_ON_RESTORE) {
    pref.putUChar(RELAY_MASK_NVS_KEY, lastSavedRelayMask);
  }
  Serial.printf("[RELAY] Init selesai (Power-On Mode: %u, mask=0x%02X)\n", pwrMode, computeRelayMask());
}

void setRelay(uint8_t i, bool s) {
  if (i >= RELAY_COUNT || otaActive || seqActive) return;
  if (relayState[i] == s) return;

  relayState[i] = s;
  applyRelayPin(i);
  markRelayNvsDirty();
  notifyRelayChanged(i, s);
}

void setAllRelay(bool s) {
  if (otaActive || seqActive) return;
  seqActive = true;
  seqTarget = s;
  seqIndex = s ? 0 : RELAY_COUNT - 1;
  seqTimer = millis();
}

void processSeq() {
  if (!seqActive || otaActive) return;
  if (millis() - seqTimer < SEQ_DELAY) return;

  if (seqIndex < 0 || seqIndex >= RELAY_COUNT) {
    seqActive = false;
    return;
  }

  uint8_t idx = (uint8_t)seqIndex;
  if (relayState[idx] != seqTarget) {
    relayState[idx] = seqTarget;
    applyRelayPin(idx);
    markRelayNvsDirty();
    notifyRelayChanged(idx, seqTarget);
    seqTimer = millis();
  }

  seqIndex += seqTarget ? 1 : -1;
}

void readSwitch() {
  if (otaActive || seqActive) return;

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
      // OEM edge-toggle (hotel/two-way style): setiap perubahan saklar fisik membalik status relay
      setRelay(i, !relayState[i]);
    }
  }
}

void handleBoot() {
  bool pressed = (digitalRead(BOOT_PIN) == LOW);
  uint32_t now = millis();

  if (pressed) {
    if (!bootPressed) {
      bootPressed = true;
      bootTime = now;
      bootWifiArmedLogged = false;
      bootDone = false;
    }

    uint32_t heldMs = now - bootTime;
    if (heldMs >= FACTORY_MS && !bootDone) {
      bootDone = true;
      Serial.println("FACTORY RESET...");
      pref.clear();
      delay(300);
      ESP.restart();
    } else if (heldMs >= WIFI_RESET_MS && !bootWifiArmedLogged) {
      bootWifiArmedLogged = true;
      Serial.println("WIFI RESET READY (lepas tombol untuk Mode AP, atau tahan 8 dtk untuk Factory Reset)");
    }
    return;
  }

  // Button released: trigger WiFi Reset if held between 3s and 8s
  if (bootPressed && !bootDone) {
    uint32_t heldMs = now - bootTime;
    if (heldMs >= WIFI_RESET_MS) {
      bootDone = true;
      Serial.println("WIFI RESET -> AP MODE...");
      pref.putBool("cfg", false);
      delay(300);
      ESP.restart();
    }
  }

  bootPressed = false;
  bootTime = 0;
  bootWifiArmedLogged = false;
  bootDone = false;
}

static void restartDevice(const char* source) {
  flushRelayNvsNow();
  Serial.printf("REBOOT EXECUTED from %s (Free Heap: %u)\n", source, ESP.getFreeHeap());
  notifyRebootExecuting();
  delay(300);
  ESP.restart();
}

void requestReboot(const char* source) {
  if (otaActive || seqActive) return;

  uint32_t now = millis();
  if (rebootArmed && (now - rebootTimer >= REBOOT_ARM_WINDOW_MS)) {
    rebootArmed = false;
  }

  if (!rebootArmed) {
    rebootArmed = true;
    rebootTimer = now;
    Serial.printf("REBOOT ARMED from %s\n", source);
    notifyRebootArmed();
    return;
  }

  rebootArmed = false;
  restartDevice(source);
}
