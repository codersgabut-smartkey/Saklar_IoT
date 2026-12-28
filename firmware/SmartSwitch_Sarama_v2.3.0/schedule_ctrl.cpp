#include "schedule_ctrl.h"
#include "relay_ctrl.h"
#include <time.h>
#include <sys/time.h>
#include <esp_sntp.h>

static const time_t MIN_VALID_EPOCH = 1700000000; // Nov 2023+
static const time_t MAX_VALID_EPOCH = 4102444800; // Tahun 2100
static const char* SCHED_NVS_KEY = "sched_v1";
static const char* TZ_NVS_KEY = "tz_min";

static DeviceSchedule schedules[MAX_SCHEDULES];
static uint8_t scheduleCount = 0;
static int32_t lastFiredDayKey[MAX_SCHEDULES];
static bool ntpConfigured = false;
static int16_t tzOffsetMin = DEFAULT_TZ_OFFSET_MIN;
static char posixTzBuf[20] = "WIB-7";
static char tzLabelBuf[16] = "WIB";

static void resetLastFiredKeys() {
  for (uint8_t i = 0; i < MAX_SCHEDULES; i++) {
    lastFiredDayKey[i] = -1;
  }
}

// Zero-heap NVS serialization menggunakan fixed stack buffer
static void saveSchedulesToNvs() {
  char buf[MAX_SCHEDULES * 20 + 8];
  size_t pos = 0;
  buf[0] = '\0';
  for (uint8_t i = 0; i < scheduleCount; i++) {
    const DeviceSchedule& s = schedules[i];
    int written = snprintf(
      buf + pos,
      sizeof(buf) - pos,
      "%s%u,%u,%u,%u,%u,%u",
      (i > 0) ? ";" : "",
      (unsigned)s.channel,
      s.targetOn ? 1U : 0U,
      (unsigned)s.hour,
      (unsigned)s.minute,
      (unsigned)s.daysMask,
      s.enabled ? 1U : 0U
    );
    if (written <= 0 || (size_t)written >= (sizeof(buf) - pos)) break;
    pos += (size_t)written;
  }
  pref.putString(SCHED_NVS_KEY, buf);
}

// Zero-heap NVS deserialization menggunakan strtok_r
static void loadSchedulesFromNvs() {
  scheduleCount = 0;
  resetLastFiredKeys();

  char buf[MAX_SCHEDULES * 20 + 8];
  buf[0] = '\0';
  pref.getString(SCHED_NVS_KEY, buf, sizeof(buf));
  trimCString(buf);
  if (buf[0] == '\0') return;

  char* saveEntry = nullptr;
  char* entry = strtok_r(buf, ";", &saveEntry);
  while (entry != nullptr && scheduleCount < MAX_SCHEDULES) {
    int vals[6] = { 0 };
    int field = 0;
    char* saveTok = nullptr;
    char* tok = strtok_r(entry, ",", &saveTok);
    while (tok != nullptr && field < 6) {
      vals[field++] = atoi(tok);
      tok = strtok_r(nullptr, ",", &saveTok);
    }
    if (field == 6 && isValidScheduleTuple(vals[0], RELAY_COUNT, vals[2], vals[3], vals[4])) {
      DeviceSchedule& s = schedules[scheduleCount++];
      s.channel = (uint8_t)vals[0];
      s.targetOn = (vals[1] != 0);
      s.hour = (uint8_t)vals[2];
      s.minute = (uint8_t)vals[3];
      s.daysMask = (uint8_t)vals[4];
      s.enabled = (vals[5] != 0);
    }
    entry = strtok_r(nullptr, ";", &saveEntry);
  }
}

static void updateTimezoneBuffers(int16_t offsetMin) {
  formatTimezoneStrings(offsetMin, posixTzBuf, sizeof(posixTzBuf), tzLabelBuf, sizeof(tzLabelBuf));
}

const char* getDeviceTimezoneLabel() {
  return tzLabelBuf;
}

bool setDeviceTimezoneOffsetMin(int16_t offsetMin, bool persist) {
  if (offsetMin < MIN_TZ_OFFSET_MIN || offsetMin > MAX_TZ_OFFSET_MIN) {
    return false;
  }
  bool changed = (offsetMin != tzOffsetMin);
  if (!changed && persist) {
    return true;
  }
  tzOffsetMin = offsetMin;
  updateTimezoneBuffers(tzOffsetMin);
  setenv("TZ", posixTzBuf, 1);
  tzset();
  if (changed) {
    resetLastFiredKeys();
  }
  if (persist && changed) {
    pref.putShort(TZ_NVS_KEY, tzOffsetMin);
  }
  Serial.printf("[SCHED] Zona waktu perangkat diatur: %s (UTC%+d menit)\n",
                tzLabelBuf, (int)tzOffsetMin);
  return true;
}

void initSchedules() {
  int16_t savedTz = pref.getShort(TZ_NVS_KEY, DEFAULT_TZ_OFFSET_MIN);
  if (savedTz < MIN_TZ_OFFSET_MIN || savedTz > MAX_TZ_OFFSET_MIN) {
    savedTz = DEFAULT_TZ_OFFSET_MIN;
  }
  setDeviceTimezoneOffsetMin(savedTz, false);
  loadSchedulesFromNvs();
  Serial.printf("[SCHED] Loaded %u offline schedule(s) from NVS (TZ: %s)\n",
                scheduleCount, tzLabelBuf);
}

void startNtpSync() {
  if (ntpConfigured) return;
  configTzTime(posixTzBuf, "pool.ntp.org", "time.google.com");
  ntpConfigured = true;
  Serial.printf("[SCHED] NTP sync dimulai (%s)...\n", tzLabelBuf);
}

void refreshNtpSync() {
  if (!ntpConfigured) {
    startNtpSync();
    return;
  }
  sntp_restart();
  Serial.printf("[SCHED] NTP resync dipicu setelah Wi-Fi pulih (%s)\n", tzLabelBuf);
}

bool isDeviceTimeValid() {
  time_t now = time(nullptr);
  return now >= MIN_VALID_EPOCH && now <= MAX_VALID_EPOCH;
}

bool setDeviceEpoch(uint32_t epochSec) {
  if ((time_t)epochSec < MIN_VALID_EPOCH || (time_t)epochSec > MAX_VALID_EPOCH) {
    return false;
  }
  struct timeval tv;
  tv.tv_sec = (time_t)epochSec;
  tv.tv_usec = 0;
  settimeofday(&tv, nullptr);
  Serial.printf("[SCHED] Jam perangkat disinkronkan via fallback: epoch=%u\n", epochSec);
  return true;
}

void processSchedules() {
  if (otaActive || seqActive || scheduleCount == 0) return;

  static uint32_t lastCheckMs = 0;
  uint32_t nowMs = millis();
  if ((nowMs - lastCheckMs) < 1000) return;
  lastCheckMs = nowMs;

  if (!isDeviceTimeValid()) return;

  time_t now = time(nullptr);

  for (uint8_t i = 0; i < scheduleCount; i++) {
    const DeviceSchedule& s = schedules[i];
    if (!s.enabled || s.channel >= RELAY_COUNT) continue;

    bool matched = false;
    int32_t matchedDayKey = -1;

    for (int dayOffset = 0; dayOffset >= -1; dayOffset--) {
      time_t ref = now + (time_t)(dayOffset * 86400);
      struct tm ti;
      localtime_r(&ref, &ti);
      uint8_t isoIdx = (ti.tm_wday == 0) ? 6 : (uint8_t)(ti.tm_wday - 1);
      if ((s.daysMask & (1U << isoIdx)) == 0) continue;

      ti.tm_hour = s.hour;
      ti.tm_min = s.minute;
      ti.tm_sec = 0;
      ti.tm_isdst = 0;
      time_t schedEpoch = mktime(&ti);
      long diffSec = (long)(now - schedEpoch);
      if (diffSec >= 0 && diffSec <= (SCHEDULE_GRACE_MINUTES * 60L)) {
        matched = true;
        matchedDayKey = (int32_t)ti.tm_year * 400 + ti.tm_yday;
        break;
      }
    }

    if (!matched || lastFiredDayKey[i] == matchedDayKey) continue;

    lastFiredDayKey[i] = matchedDayKey;
    Serial.printf("[SCHED] Trigger #%u: CH%u -> %s (%02u:%02u %s)\n",
                  i, s.channel + 1, s.targetOn ? "ON" : "OFF",
                  s.hour, s.minute, tzLabelBuf);
    setRelayState(s.channel, s.targetOn, SRC_SCHEDULE);
  }
}

static int findJsonValueStart(const String& obj, const char* key) {
  char needle[24];
  snprintf(needle, sizeof(needle), "\"%s\"", key);
  int k = obj.indexOf(needle);
  if (k < 0) return -1;
  int colon = obj.indexOf(':', k + (int)strlen(needle));
  if (colon < 0) return -1;
  int i = colon + 1;
  while (i < (int)obj.length() && (obj[i] == ' ' || obj[i] == '\t')) i++;
  return (i < (int)obj.length()) ? i : -1;
}

static bool extractIntField(const String& obj, const char* key, int& outVal) {
  int i = findJsonValueStart(obj, key);
  if (i < 0) return false;
  int end = i;
  int numStart = i;
  if (obj[end] == '-') {
    end++;
    numStart = end;
  }
  while (end < (int)obj.length() && isDigit(obj[end])) end++;
  if (end == numStart) return false;
  outVal = atoi(obj.c_str() + i);
  return true;
}

static bool extractDaysField(const String& obj, int& outMask) {
  int i = findJsonValueStart(obj, "days");
  if (i < 0) return false;

  if (obj[i] == '[') {
    int endBracket = obj.indexOf(']', i + 1);
    if (endBracket < 0) return false;
    int mask = 0;
    int p = i + 1;
    while (p < endBracket) {
      while (p < endBracket && !isDigit(obj[p])) p++;
      if (p >= endBracket) break;
      int isoDay = atoi(obj.c_str() + p);
      while (p < endBracket && isDigit(obj[p])) p++;
      if (isoDay >= 1 && isoDay <= 7) {
        mask |= (1 << (isoDay - 1));
      }
    }
    outMask = mask;
    return true;
  }

  return extractIntField(obj, "days", outMask);
}

static bool extractBoolField(const String& obj, const char* key, bool& outVal) {
  int i = findJsonValueStart(obj, key);
  if (i < 0) return false;
  if (obj.startsWith("true", i))  { outVal = true;  return true; }
  if (obj.startsWith("false", i)) { outVal = false; return true; }
  if (obj[i] == '1' || obj[i] == '0') { outVal = (obj[i] == '1'); return true; }
  return false;
}

static bool extractUInt32Field(const String& obj, const char* key, uint32_t& outVal) {
  int i = findJsonValueStart(obj, key);
  if (i < 0 || !isDigit(obj[i])) return false;
  outVal = (uint32_t)strtoul(obj.c_str() + i, nullptr, 10);
  return true;
}

String getSchedulesJson() {
  bool valid = isDeviceTimeValid();
  String json;
  json.reserve(96 + scheduleCount * 56);

  char hdr[128];
  snprintf(
    hdr, sizeof(hdr),
    "{\"tz\":\"%s\",\"tzOffsetMin\":%d,\"timeValid\":%s,\"epoch\":%lu,\"schedules\":[",
    tzLabelBuf,
    (int)tzOffsetMin,
    valid ? "true" : "false",
    valid ? (unsigned long)time(nullptr) : 0UL
  );
  json += hdr;

  char item[64];
  for (uint8_t i = 0; i < scheduleCount; i++) {
    const DeviceSchedule& s = schedules[i];
    snprintf(
      item, sizeof(item),
      "%s{\"ch\":%u,\"on\":%s,\"h\":%u,\"m\":%u,\"days\":%u,\"en\":%s}",
      (i > 0) ? "," : "",
      (unsigned)s.channel,
      s.targetOn ? "true" : "false",
      (unsigned)s.hour,
      (unsigned)s.minute,
      (unsigned)s.daysMask,
      s.enabled ? "true" : "false"
    );
    json += item;
  }
  json += "]}";
  return json;
}

bool saveSchedulesFromJson(const String& body, char* errorOut, size_t errorSize) {
  int arrStart = body.indexOf('[');
  int arrEnd = body.lastIndexOf(']');
  if (arrStart < 0 || arrEnd < arrStart) {
    strlcpy(errorOut, "Format JSON harus memuat array jadwal [...]", errorSize);
    return false;
  }

  DeviceSchedule parsed[MAX_SCHEDULES];
  uint8_t parsedCount = 0;

  int pos = arrStart + 1;
  while (pos < arrEnd) {
    int objStart = body.indexOf('{', pos);
    if (objStart < 0 || objStart > arrEnd) break;
    int objEnd = body.indexOf('}', objStart);
    if (objEnd < 0 || objEnd > arrEnd) {
      strlcpy(errorOut, "Objek JSON jadwal tidak lengkap", errorSize);
      return false;
    }
    if (parsedCount >= MAX_SCHEDULES) {
      strlcpy(errorOut, "Maksimal 16 jadwal offline", errorSize);
      return false;
    }

    String obj = body.substring(objStart, objEnd + 1);
    int ch = -1, h = -1, m = -1, days = 127;
    bool on = true, en = true;

    if (!extractIntField(obj, "ch", ch)) extractIntField(obj, "channelIndex", ch);
    if (!extractBoolField(obj, "on", on)) extractBoolField(obj, "targetOn", on);
    if (!extractIntField(obj, "h", h)) extractIntField(obj, "hour", h);
    if (!extractIntField(obj, "m", m)) extractIntField(obj, "minute", m);
    extractDaysField(obj, days);
    if (!extractBoolField(obj, "en", en)) extractBoolField(obj, "enabled", en);

    if (!isValidScheduleTuple(ch, RELAY_COUNT, h, m, days)) {
      strlcpy(errorOut, "Nilai jadwal tidak valid (ch:0-7, h:0-23, m:0-59, days:0-127)", errorSize);
      return false;
    }

    DeviceSchedule& s = parsed[parsedCount++];
    s.channel = (uint8_t)ch;
    s.targetOn = on;
    s.hour = (uint8_t)h;
    s.minute = (uint8_t)m;
    s.daysMask = (uint8_t)days;
    s.enabled = en;

    pos = objEnd + 1;
  }

  scheduleCount = parsedCount;
  for (uint8_t i = 0; i < scheduleCount; i++) {
    schedules[i] = parsed[i];
  }
  resetLastFiredKeys();
  saveSchedulesToNvs();

  String meta = body.substring(0, arrStart) + " " + body.substring(arrEnd + 1);
  if (meta.length() > 1) {
    int parsedTz = 0;
    if (extractIntField(meta, "tzOffsetMin", parsedTz)) {
      setDeviceTimezoneOffsetMin((int16_t)parsedTz, true);
    }
    uint32_t parsedEpoch = 0;
    if (extractUInt32Field(meta, "epoch", parsedEpoch)) {
      setDeviceEpoch(parsedEpoch);
    }
  }

  Serial.printf("[SCHED] Disimpan %u jadwal offline ke NVS (TZ: %s)\n",
                scheduleCount, tzLabelBuf);
  return true;
}
