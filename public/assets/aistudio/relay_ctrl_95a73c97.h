#pragma once

#include <Arduino.h>
#include "config.h"

void initRelayHardware();
void syncRelayOutputs(uint8_t i);
void setRelay(uint8_t i, bool s);
void setAllRelay(bool s);
void processSeq();
void readSwitch();
void handleBoot();
void restartDevice(const char* source);
void requestReboot(const char* source);
