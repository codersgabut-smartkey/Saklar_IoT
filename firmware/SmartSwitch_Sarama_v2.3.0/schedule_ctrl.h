#pragma once

#include "config.h"

struct DeviceSchedule {
  uint8_t channel;    // 0..RELAY_COUNT-1
  bool targetOn;      // true = ON, false = OFF
  uint8_t hour;       // 0..23 (waktu lokal perangkat)
  uint8_t minute;     // 0..59
  uint8_t daysMask;   // bit0=Sen(ISO1) .. bit6=Min(ISO7)
  bool enabled;
};

void initSchedules();
void startNtpSync();
void refreshNtpSync();
bool isDeviceTimeValid();
bool setDeviceEpoch(uint32_t epochSec);
bool setDeviceTimezoneOffsetMin(int16_t offsetMin, bool persist = true);
const char* getDeviceTimezoneLabel();
void processSchedules();

String getSchedulesJson();
bool saveSchedulesFromJson(const String& body, char* errorOut, size_t errorSize);
