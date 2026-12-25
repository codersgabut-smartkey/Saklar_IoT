#pragma once

#include <Arduino.h>
#include <Preferences.h>

#define BLYNK_TEMPLATE_ID "TMPL6eTWNwgx6"
#define BLYNK_TEMPLATE_NAME "ESP32BULD"
#define DEVICE_ID "SMART_SWITCH_V1"
#define DEVICE_HOSTNAME "Sarama_IoT"
#define FW_VERSION "2.3.11"

/* ===================== SECURITY CONFIG (OPTIONAL) ===================== */
/* Biarkan kosong untuk kompatibilitas default, atau isi untuk proteksi tambahan */
#define AP_SSID_NAME "SWITCH_SETUP"
#define AP_SETUP_PASS ""        // Minimal 8 karakter jika ingin SoftAP pakai WPA2
#define DEFAULT_BT_PIN "1234"   // Bisa ditimpa via NVS key "bt_pin"
#define OTA_AUTH_TOKEN ""       // Bisa ditimpa via NVS key "ota_tok"

/* ===================== HARDWARE CONFIG ===================== */
#define RELAY_COUNT 8
#define LED_STATUS 2
#define BOOT_PIN 0

#define RELAY_ON LOW
#define RELAY_OFF HIGH

/* ===================== TIMING CONFIG ===================== */
#define DEBOUNCE_MS 40
#define SEQ_DELAY 200
#define NVS_RELAY_SAVE_DELAY_MS 1500

#define WIFI_RESET_MS 3000
#define FACTORY_MS 8000
#define REBOOT_ARM_WINDOW_MS 5000

#define WIFI_RETRY_INTERVAL_MS 15000
#define WIFI_RETRY_MAX_MS 60000
#define WIFI_RETRY_BT_ACTIVE_MS 90000
#define BLYNK_RETRY_INTERVAL_MS 30000
#define BLYNK_RETRY_MAX_MS 120000
#define WIFI_FAIL_RESTART_MS 600000
#define WDT_TIMEOUT_SEC 30
#define OTA_INACTIVITY_TIMEOUT_MS 30000
#define BLYNK_PULSE_COOLDOWN_MS 350
#define HEAP_LOG_INTERVAL_MS 60000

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

/* ===================== BLYNK VIRTUAL PINS ===================== */
/* Numeric constants match Blynk V9..V12 without pulling BlynkSimpleEsp32.h into shared headers */
#define VPIN_ALL_ON 9
#define VPIN_ALL_OFF 10
#define VPIN_REBOOT 11
#define VPIN_WIFI_SETUP 12

/* ===================== SYSTEM STATES ===================== */
enum SystemState { STATE_AP,
                   STATE_NORMAL };
enum LedState { LED_AP,
                LED_CONNECTING,
                LED_ONLINE,
                LED_OTA };

extern Preferences pref;
extern Preferences factoryPref;

extern SystemState systemState;
extern LedState ledState;

extern bool otaActive;
extern bool seqActive;
extern bool wifiConnectedFlag;

extern const uint8_t relayPin[RELAY_COUNT];
extern const uint8_t switchPin[RELAY_COUNT];
extern const uint8_t vPin[RELAY_COUNT];
extern bool relayState[RELAY_COUNT];

String getUniqueChipHex();
String getUniqueHostname();
String getUniqueApSsid();
