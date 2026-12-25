#include "schedule_ctrl.h"
#include "relay_ctrl.h"
#include <time.h>
#include <sys/time.h>

static const time_t MIN_VALID_EPOCH = 1700000000; // Nov 2023+
static const char* SCHED_NVS_KEY = "sched_v1";
static const char* TZ_NVS_KEY = "tz_min";

static DeviceSchedule schedules[MAX_SCHEDULES];
static uint8_t scheduleCount = 0;
static int32_t lastFiredDayKey[MAX_SCHEDULES];
static bool ntpConfigured = false;
static int16_t tzOffsetMin = DEFAULT_TZ_OFFSET_MIN;
static char posixTzBuf[20] = "WIB-7";

static void resetLastFiredKeys() {
  for (uint8_t i = 0; i < MAX_SCHEDULES; i++) {
    lastFiredDayKey[i] = -1;
  }
}

static void saveSchedulesToNvs() {
  String encoded;
  encoded.reserve(scheduleCount * 20 + 4);
  for (uint8_t i = 0; i < scheduleCount; i++) {
    const DeviceSchedule& s = schedules[i];
    if (i > 0) encoded += ";";
    encoded += String(s.channel);
    encoded += ",";
    encoded += s.targetOn ? "1" : "0";
    encoded += ",";
    encoded += String(s.hour);
    encoded += ",";
    encoded += String(s.minute);
    encoded += ",";
    encoded += String(s.daysMask);
    encoded += ",";
    encoded += s.enabled ? "1" : "0";
  }
  pref.putString(SCHED_NVS_KEY, encoded);
}

static void loadSchedulesFromNvs() {
  scheduleCount = 0;
  resetLastFiredKeys();

  String encoded = pref.getString(SCHED_NVS_KEY, "");
  encoded.trim();
  if (encoded.length() == 0) return;

  int start = 0;
  while (start < (int)encoded.length() && scheduleCount < MAX_SCHEDULES) {
    int sep = encoded.indexOf(';', start);
    String entry = (sep < 0) ? encoded.substring(start) : encoded.substring(start, sep);
    entry.trim();
    if (entry.length() > 0) {
      int vals[6] = { 0 };
      int field = 0;
      int p = 0;
      while (field < 6 && p <= (int)entry.length()) {
        int comma = entry.indexOf(',', p);
        String tok = (comma < 0) ? entry.substring(p) : entry.substring(p, comma);
        vals[field++] = tok.toInt();
        if (comma < 0) break;
        p = comma + 1;
      }
      if (field == 6 &&
          vals[0] >= 0 && vals[0] < RELAY_COUNT &&
          vals[2] >= 0 && vals[2] <= 23 &&
          vals[3] >= 0 && vals[3] <= 59 &&
          vals[4] >= 0 && vals[4] <= 127) {
        DeviceSchedule& s = schedules[scheduleCount++];
        s.channel = (uint8_t)vals[0];
        s.targetOn = (vals[1] != 0);
        s.hour = (uint8_t)vals[2];
        s.minute = (uint8_t)vals[3];
        s.daysMask = (uint8_t)vals[4];
        s.enabled = (vals[5] != 0);
      }
    }
    if (sep < 0) break;
    start = sep + 1;
  }
}

static void buildPosixTzString(int16_t offsetMin, char* out, size_t outSize) {
  if (offsetMin == 420) {
    snprintf(out, outSize, "WIB-7");
  } else if (offsetMin == 480) {
    snprintf(out, outSize, "WITA-8");
  } else if (offsetMin == 540) {
    snprintf(out, outSize, "WIT-9");
  } else if (offsetMin == 0) {
    snprintf(out, outSize, "UTC0");
  } else {
    // POSIX TZ sign is inverted: UTC+7 -> "UTC-7", UTC-5 -> "UTC+5"
    char sign = (offsetMin >= 0) ? '-' : '+';
    int absMin = (offsetMin >= 0) ? offsetMin : -offsetMin;
    int h = absMin / 60;
    int m = absMin % 60;
    if (m == 0) {
      snprintf(out, outSize, "UTC%c%d", sign, h);
    } else {
      snprintf(out, outSize, "UTC%c%d:%02d", sign, h, m);
    }
  }
}

int16_t getDeviceTimezoneOffsetMin() {
  return tzOffsetMin;
}

String getDeviceTimezoneLabel() {
  if (tzOffsetMin == 420) return "WIB";
  if (tzOffsetMin == 480) return "WITA";
  if (tzOffsetMin == 540) return "WIT";
  if (tzOffsetMin == 0) return "UTC";
  char buf[16];
  char sign = (tzOffsetMin >= 0) ? '+' : '-';
  int absMin = (tzOffsetMin >= 0) ? tzOffsetMin : -tzOffsetMin;
  int h = absMin / 60;
  int m = absMin % 60;
  if (m == 0) {
    snprintf(buf, sizeof(buf), "UTC%c%d", sign, h);
  } else {
    snprintf(buf, sizeof(buf), "UTC%c%d:%02d", sign, h, m);
  }
  return String(buf);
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
  buildPosixTzString(tzOffsetMin, posixTzBuf, sizeof(posixTzBuf));
  setenv("TZ", posixTzBuf, 1);
  tzset();
  if (changed) {
    resetLastFiredKeys();
  }
  if (persist && changed) {
    pref.putShort(TZ_NVS_KEY, tzOffsetMin);
  }
  Serial.printf("[SCHED] Zona waktu perangkat diatur: %s (UTC%+d menit)\n",
                getDeviceTimezoneLabel().c_str(), (int)tzOffsetMin);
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
                scheduleCount, getDeviceTimezoneLabel().c_str());
}

void startNtpSync() {
  if (ntpConfigured) return;
  configTzTime(posixTzBuf, "pool.ntp.org", "time.google.com");
  ntpConfigured = true;
  Serial.printf("[SCHED] NTP sync dimulai (%s)...\n", getDeviceTimezoneLabel().c_str());
}

bool isDeviceTimeValid() {
  return time(nullptr) >= MIN_VALID_EPOCH;
}

bool setDeviceEpoch(uint32_t epochSec) {
  if ((time_t)epochSec < MIN_VALID_EPOCH) return false;
  struct timeval tv;
  tv.tv_sec = (time_t)epochSec;
  tv.tv_usec = 0;
  settimeofday(&tv, nullptr);
  Serial.printf("[SCHED] Jam perangkat disinkronkan via fallback: epoch=%u\n", epochSec);
  return true;
}

uint8_t getScheduleCount() {
  return scheduleCount;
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

    // Cek hari ini (dan kemarin untuk kasus lintas tengah malam dalam grace window)
    bool matched = false;
    int32_t matchedDayKey = -1;
    int matchedHour = s.hour;
    int matchedMinute = s.minute;

    for (int dayOffset = 0; dayOffset >= -1; dayOffset--) {
      time_t ref = now + (time_t)(dayOffset * 86400);
      struct tm ti;
      localtime_r(&ref, &ti);
      uint8_t isoIdx = (ti.tm_wday == 0) ? 6 : (uint8_t)(ti.tm_wday - 1);
      if ((s.daysMask & (1 << isoIdx)) == 0) continue;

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
    Serial.printf("[SCHED] Trigger #%u: CH%u -> %s (%02d:%02d %s)\n",
                  i, s.channel + 1, s.targetOn ? "ON" : "OFF",
                  matchedHour, matchedMinute, getDeviceTimezoneLabel().c_str());
    setRelay(s.channel, s.targetOn);
  }
}

static bool extractIntField(const String& obj, const char* key, int& outVal) {
  String needle = String("\"") + key + "\"";
  int k = obj.indexOf(needle);
  if (k < 0) return false;
  int colon = obj.indexOf(':', k + needle.length());
  if (colon < 0) return false;
  int i = colon + 1;
  while (i < (int)obj.length() && (obj[i] == ' ' || obj[i] == '\t')) i++;
  if (i >= (int)obj.length()) return false;
  int end = i;
  int numStart = i;
  if (obj[end] == '-') {
    end++;
    numStart = end;
  }
  while (end < (int)obj.length() && isDigit(obj[end])) end++;
  if (end == numStart) return false;
  outVal = obj.substring(i, end).toInt();
  return true;
}

static bool extractDaysField(const String& obj, int& outMask) {
  String needle = "\"days\"";
  int k = obj.indexOf(needle);
  if (k < 0) return false;
  int colon = obj.indexOf(':', k + needle.length());
  if (colon < 0) return false;
  int i = colon + 1;
  while (i < (int)obj.length() && (obj[i] == ' ' || obj[i] == '\t')) i++;
  if (i >= (int)obj.length()) return false;

  if (obj[i] == '[') {
    int endBracket = obj.indexOf(']', i + 1);
    if (endBracket < 0) return false;
    int mask = 0;
    int p = i + 1;
    while (p < endBracket) {
      while (p < endBracket && !isDigit(obj[p])) p++;
      if (p >= endBracket) break;
      int endNum = p;
      while (endNum < endBracket && isDigit(obj[endNum])) endNum++;
      int isoDay = obj.substring(p, endNum).toInt();
      if (isoDay >= 1 && isoDay <= 7) {
        mask |= (1 << (isoDay - 1));
      }
      p = endNum;
    }
    outMask = mask;
    return true;
  }

  return extractIntField(obj, "days", outMask);
}

static bool extractBoolField(const String& obj, const char* key, bool& outVal) {
  String needle = String("\"") + key + "\"";
  int k = obj.indexOf(needle);
  if (k < 0) return false;
  int colon = obj.indexOf(':', k + needle.length());
  if (colon < 0) return false;
  int i = colon + 1;
  while (i < (int)obj.length() && (obj[i] == ' ' || obj[i] == '\t')) i++;
  if (obj.startsWith("true", i)) { outVal = true; return true; }
  if (obj.startsWith("false", i)) { outVal = false; return true; }
  if (i < (int)obj.length() && (obj[i] == '1' || obj[i] == '0')) { outVal = (obj[i] == '1'); return true; }
  return false;
}

static bool extractUInt32Field(const String& obj, const char* key, uint32_t& outVal) {
  String needle = String("\"") + key + "\"";
  int k = obj.indexOf(needle);
  if (k < 0) return false;
  int colon = obj.indexOf(':', k + needle.length());
  if (colon < 0) return false;
  int i = colon + 1;
  while (i < (int)obj.length() && (obj[i] == ' ' || obj[i] == '\t')) i++;
  if (i >= (int)obj.length() || !isDigit(obj[i])) return false;
  int end = i;
  while (end < (int)obj.length() && isDigit(obj[end])) end++;
  outVal = (uint32_t)strtoul(obj.substring(i, end).c_str(), nullptr, 10);
  return true;
}

String getSchedulesJson() {
  bool valid = isDeviceTimeValid();
  String json = "{";
  json += "\"tz\":\"" + getDeviceTimezoneLabel() + "\",";
  json += "\"tzOffsetMin\":" + String((int)tzOffsetMin) + ",";
  json += "\"timeValid\":" + String(valid ? "true" : "false") + ",";
  json += "\"epoch\":" + String(valid ? (uint32_t)time(nullptr) : 0) + ",";
  json += "\"schedules\":[";
  for (uint8_t i = 0; i < scheduleCount; i++) {
    const DeviceSchedule& s = schedules[i];
    if (i > 0) json += ",";
    json += "{\"ch\":" + String(s.channel);
    json += ",\"on\":" + String(s.targetOn ? "true" : "false");
    json += ",\"h\":" + String(s.hour);
    json += ",\"m\":" + String(s.minute);
    json += ",\"days\":" + String(s.daysMask);
    json += ",\"en\":" + String(s.enabled ? "true" : "false") + "}";
  }
  json += "]}";
  return json;
}

bool saveSchedulesFromJson(const String& body, String& errorOut) {
  int arrStart = body.indexOf('[');
  int arrEnd = body.lastIndexOf(']');
  if (arrStart < 0 || arrEnd < arrStart) {
    errorOut = "Format JSON harus memuat array jadwal [...]";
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
      errorOut = "Objek JSON jadwal tidak lengkap";
      return false;
    }
    if (parsedCount >= MAX_SCHEDULES) {
      errorOut = "Maksimal 16 jadwal offline";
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

    if (ch < 0 || ch >= RELAY_COUNT || h < 0 || h > 23 || m < 0 || m > 59 || days < 0 || days > 127) {
      errorOut = "Nilai jadwal tidak valid (ch:0-7, h:0-23, m:0-59, days:0-127)";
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
    if (extractUInt32Field(meta, "epoch", parsedEpoch) && parsedEpoch >= (uint32_t)MIN_VALID_EPOCH) {
      setDeviceEpoch(parsedEpoch);
    }
  }

  Serial.printf("[SCHED] Disimpan %u jadwal offline ke NVS (TZ: %s)\n",
                scheduleCount, getDeviceTimezoneLabel().c_str());
  return true;
}
