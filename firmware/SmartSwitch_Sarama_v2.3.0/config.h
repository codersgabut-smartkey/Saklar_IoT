#pragma once

#include <Arduino.h>
#include <Preferences.h>
#include <WebServer.h>
#include "fw_logic.h"

#define BLYNK_TEMPLATE_ID "TMPL6eTWNwgx6"
#define BLYNK_TEMPLATE_NAME "ESP32BULD"
#define DEVICE_ID "SMART_SWITCH_V1"
#define DEVICE_HOSTNAME "Sarama_IoT"
#define FW_VERSION "2.3.15"

/* ===================== SECURITY CONFIG (OPTIONAL) ===================== */
/* Set PRODUCTION_SECURITY_MODE ke 1 untuk build pabrik: wajib token OTA & SoftAP WPA2 */
#define PRODUCTION_SECURITY_MODE 0
#define AP_SSID_NAME "SWITCH_SETUP"
#define AP_SETUP_PASS ""        // Minimal 8 karakter jika ingin SoftAP pakai WPA2
#define DEFAULT_BT_PIN "1234"   // Bisa ditimpa via NVS key "bt_pin"
#define OTA_AUTH_TOKEN ""       // Bisa ditimpa via NVS key "ota_tok"
#define OTA_AUTH_MAX_FAILURES 5
#define OTA_AUTH_LOCKOUT_MS 30000UL
#define OTA_MIN_HEALTHY_HEAP_BYTES 40000U

/* ===================== HARDWARE CONFIG (PIN TETAP) ===================== */
#define RELAY_COUNT 8
#define LED_STATUS 2
#define BOOT_PIN 0

#define RELAY_ON LOW
#define RELAY_OFF HIGH

/* ===================== TIMING CONFIG ===================== */
#define DEBOUNCE_MS 40
#define SEQ_DELAY 200
#define BOOT_RESTORE_INITIAL_DELAY_MS 400
#define NVS_RELAY_SAVE_DELAY_MS 1500

#define WIFI_RESET_MS 3000
#define FACTORY_MS 8000
#define REBOOT_ARM_WINDOW_MS 5000
#define AP_AUTO_EXIT_TIMEOUT_MS 900000UL // 15 menit auto-kembali ke normal jika sudah pernah dikonfigurasi

#define WIFI_RETRY_INTERVAL_MS 15000
#define WIFI_RETRY_MAX_MS 60000
#define WIFI_RETRY_BT_ACTIVE_MS 90000
#define BLYNK_RETRY_INTERVAL_MS 10000
#define BLYNK_RETRY_MAX_MS 60000
#define BLYNK_CONNECT_TIMEOUT_MS 4500
#define BLYNK_WIFI_SETTLE_MS 1500
#define WIFI_FAIL_RESTART_MS 600000
#define WDT_TIMEOUT_SEC 30
#define OTA_INACTIVITY_TIMEOUT_MS 30000
#define OTA_VERIFY_STABLE_MS 25000
#define BLYNK_PULSE_COOLDOWN_MS 350
#define HEAP_LOG_INTERVAL_MS 60000
#define BT_MAX_BYTES_PER_LOOP 64
#define BT_TIME_FRAME_TIMEOUT_MS 2000

/* ===================== OFFLINE SCHEDULE CONFIG ===================== */
#define DEFAULT_TZ_OFFSET_MIN (7 * 60) // WIB (UTC+7)
#define MIN_TZ_OFFSET_MIN (-12 * 60)
#define MAX_TZ_OFFSET_MIN (14 * 60)
#define MAX_SCHEDULES 16
#define SCHEDULE_GRACE_MINUTES 3

/* ===================== POWER-ON STATE POLICY ===================== */
enum PowerOnMode : uint8_t {
  POWER_ON_RESTORE = 0, // Kembali ke status terakhir sebelum mati listrik (default)
  POWER_ON_ALL_OFF = 1, // Semua relay mati saat listrik nyala kembali
  POWER_ON_ALL_ON = 2   // Semua relay nyala saat listrik nyala kembali
};

/* ===================== RELAY COMMAND SOURCE ===================== */
enum RelaySource : uint8_t {
  SRC_SWITCH = 0,
  SRC_BT = 1,
  SRC_BLYNK = 2,
  SRC_SCHEDULE = 3,
  SRC_SEQ = 4,
  SRC_HTTP = 5
};

/* ===================== BLYNK VIRTUAL PINS ===================== */
/* Numeric constants match Blynk V9..V12 without pulling BlynkSimpleEsp32_SSL.h into shared headers */
#define VPIN_ALL_ON 9
#define VPIN_ALL_OFF 10
#define VPIN_REBOOT 11
#define VPIN_WIFI_SETUP 12

/* ===================== SYSTEM STATES ===================== */
enum SystemState : uint8_t {
  STATE_AP,
  STATE_NORMAL
};

enum LedState : uint8_t {
  LED_AP,
  LED_CONNECTING,
  LED_ONLINE,
  LED_OTA
};

extern Preferences pref;
extern Preferences factoryPref;
extern WebServer httpServer;

extern SystemState systemState;
extern LedState ledState;

extern volatile bool otaActive;
extern volatile bool seqActive;
extern volatile bool wifiConnectedFlag;

extern const uint8_t relayPin[RELAY_COUNT];
extern const uint8_t switchPin[RELAY_COUNT];
extern const uint8_t vPin[RELAY_COUNT];
extern bool relayState[RELAY_COUNT];

void initDeviceIdentity();
const char* getUniqueChipHex();
const char* getUniqueHostname();
const char* getUniqueApSsid();
size_t getFactoryOrSysString(const char* key, const char* fallback, char* out, size_t outSize);
const char* getResetReasonStr();
