#pragma once

#include <Arduino.h>
#include "config.h"

void initRelayHardware();
uint8_t getPowerOnMode();
bool setPowerOnMode(uint8_t mode);
void setRelay(uint8_t i, bool s);
void setAllRelay(bool s);
void processSeq();
void processRelayNvsSave();
void flushRelayNvsNow();
void readSwitch();
void handleBoot();
void requestReboot(const char* source);
