#pragma once

#include <stdint.h>
#include <stddef.h>
#include <string.h>
#include <stdio.h>

/**
 * Pure, platform-independent C++11 core logic shared between ESP32 firmware
 * and host-based native C++ unit tests (zero Arduino dependencies, zero heap).
 */

inline void trimCString(char* s) {
  if (!s) return;
  size_t len = strlen(s);
  size_t start = 0;
  while (start < len && (s[start] == ' ' || s[start] == '\t' || s[start] == '\r' || s[start] == '\n')) {
    start++;
  }
  while (len > start && (s[len - 1] == ' ' || s[len - 1] == '\t' || s[len - 1] == '\r' || s[len - 1] == '\n')) {
    len--;
  }
  size_t newLen = len - start;
  if (start > 0 && newLen > 0) {
    memmove(s, s + start, newLen);
  }
  s[newLen] = '\0';
}

inline bool containsControlChar(const char* s) {
  if (!s) return false;
  for (size_t i = 0; s[i] != '\0'; i++) {
    uint8_t ch = (uint8_t)s[i];
    if (ch < 0x20 || ch == 0x7F) return true;
  }
  return false;
}

inline bool constantTimeEquals(const char* a, const char* b) {
  if (!a || !b) return false;
  size_t lenA = strlen(a);
  size_t lenB = strlen(b);
  size_t maxLen = (lenA > lenB) ? lenA : lenB;
  uint8_t diff = (uint8_t)(lenA ^ lenB);
  for (size_t i = 0; i < maxLen; i++) {
    uint8_t ca = (i < lenA) ? (uint8_t)a[i] : 0;
    uint8_t cb = (i < lenB) ? (uint8_t)b[i] : 0;
    diff |= (uint8_t)(ca ^ cb);
  }
  return diff == 0;
}

inline bool isValidHexMd5(const char* md5) {
  if (!md5 || strlen(md5) != 32) return false;
  for (size_t i = 0; i < 32; i++) {
    char c = md5[i];
    bool isHex = (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
    if (!isHex) return false;
  }
  return true;
}

inline void sanitizeJsonInto(const char* src, char* dst, size_t dstSize) {
  if (!dst || dstSize == 0) return;
  if (!src) {
    dst[0] = '\0';
    return;
  }
  size_t out = 0;
  for (size_t i = 0; src[i] != '\0' && out < dstSize - 1; i++) {
    char c = src[i];
    if (c == '\\' || c == '"' || c == '\r' || c == '\n') continue;
    dst[out++] = c;
  }
  dst[out] = '\0';
}

inline void formatTimezoneStrings(
  int16_t offsetMin,
  char* posixBuf,
  size_t posixSize,
  char* labelBuf,
  size_t labelSize
) {
  if (offsetMin == 420) {
    snprintf(posixBuf, posixSize, "WIB-7");
    snprintf(labelBuf, labelSize, "WIB");
    return;
  }
  if (offsetMin == 480) {
    snprintf(posixBuf, posixSize, "WITA-8");
    snprintf(labelBuf, labelSize, "WITA");
    return;
  }
  if (offsetMin == 540) {
    snprintf(posixBuf, posixSize, "WIT-9");
    snprintf(labelBuf, labelSize, "WIT");
    return;
  }
  if (offsetMin == 0) {
    snprintf(posixBuf, posixSize, "UTC0");
    snprintf(labelBuf, labelSize, "UTC");
    return;
  }

  int absMin = (offsetMin >= 0) ? (int)offsetMin : -(int)offsetMin;
  int h = absMin / 60;
  int m = absMin % 60;
  char posixSign = (offsetMin >= 0) ? '-' : '+';
  char labelSign = (offsetMin >= 0) ? '+' : '-';
  if (m == 0) {
    snprintf(posixBuf, posixSize, "UTC%c%d", posixSign, h);
    snprintf(labelBuf, labelSize, "UTC%c%d", labelSign, h);
  } else {
    snprintf(posixBuf, posixSize, "UTC%c%d:%02d", posixSign, h, m);
    snprintf(labelBuf, labelSize, "UTC%c%d:%02d", labelSign, h, m);
  }
}

inline bool isValidScheduleTuple(int ch, int relayCount, int hour, int minute, int daysMask) {
  return ch >= 0 && ch < relayCount &&
         hour >= 0 && hour <= 23 &&
         minute >= 0 && minute <= 59 &&
         daysMask >= 0 && daysMask <= 127;
}

/* ===================== TWO-STEP SAFETY ARMER ===================== */
struct TwoStepArmer {
  bool armed = false;
  uint32_t armedAt = 0;

  // Returns true on 2nd press within windowMs (confirmed); false on 1st press (armed)
  bool armOrConfirm(uint32_t nowMs, uint32_t windowMs) {
    if (!armed || (uint32_t)(nowMs - armedAt) >= windowMs) {
      armed = true;
      armedAt = nowMs;
      return false;
    }
    armed = false;
    armedAt = 0;
    return true;
  }
};

/* ===================== BLYNK PULSE COOLDOWN GATE ===================== */
struct BlynkPulseGate {
  bool lastHigh = false;
  uint32_t lastTriggerMs = 0;

  bool trigger(int val, uint32_t nowMs, uint32_t cooldownMs) {
    if (val == 0) {
      lastHigh = false;
      return false;
    }
    if (!lastHigh || (uint32_t)(nowMs - lastTriggerMs) >= cooldownMs) {
      lastHigh = true;
      lastTriggerMs = nowMs;
      return true;
    }
    return false;
  }
};

/* ===================== HTTP AUTH BRUTE-FORCE RATE LIMITER ===================== */
struct AuthRateLimiter {
  uint8_t failedAttempts = 0;
  bool locked = false;
  uint32_t lockedAtMs = 0;
  uint32_t lockoutDurationMs = 0;

  bool isLocked(uint32_t nowMs) {
    if (!locked) return false;
    if ((uint32_t)(nowMs - lockedAtMs) >= lockoutDurationMs) {
      locked = false;
      failedAttempts = 0;
      return false;
    }
    return true;
  }

  void recordFailure(uint32_t nowMs, uint8_t maxAttempts, uint32_t lockoutMs) {
    if (failedAttempts < 255) {
      failedAttempts++;
    }
    if (failedAttempts >= maxAttempts) {
      locked = true;
      lockedAtMs = nowMs;
      lockoutDurationMs = lockoutMs;
      failedAttempts = 0;
    }
  }

  void recordSuccess() {
    failedAttempts = 0;
    locked = false;
  }
};

/* ===================== LOCK-FREE SPSC BYTE RING BUFFER ===================== */
template <uint16_t Capacity>
struct SpscByteRingBuffer {
  uint8_t buf[Capacity];
  volatile uint16_t head = 0;
  volatile uint16_t tail = 0;

  size_t pushBlock(const uint8_t* data, size_t len) {
    if (!data || len == 0) return 0;
    size_t pushed = 0;
    for (size_t i = 0; i < len; i++) {
      uint16_t next = (uint16_t)((head + 1U) % Capacity);
      if (next == tail) break; // Penuh -> jatuhkan byte berlebih (anti-flood)
      buf[head] = data[i];
      head = next;
      pushed++;
    }
    return pushed;
  }

  bool pop(char& out) {
    if (tail == head) return false;
    out = (char)buf[tail];
    tail = (uint16_t)((tail + 1U) % Capacity);
    return true;
  }

  void clear() {
    tail = head;
  }
};
