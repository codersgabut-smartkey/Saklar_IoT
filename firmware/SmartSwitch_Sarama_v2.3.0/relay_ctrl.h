#pragma once

#include "config.h"

void initRelayHardware();
uint8_t getPowerOnMode();
bool setPowerOnMode(uint8_t mode);
uint8_t getRelayBitmask();
bool setRelayState(uint8_t i, bool s, RelaySource source);
void setAllRelay(bool s);
void processSeq();
void processRelayNvsSave();
void flushRelayNvsNow();
void readSwitch();
void handleBoot();
void requestReboot(const char* source);
void scheduleDeviceRestart(uint32_t delayMs);
void processPendingRestart();
