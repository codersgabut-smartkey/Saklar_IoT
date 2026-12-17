#pragma once

#include <Arduino.h>
#include "config.h"

void startNormal();
void handleWiFi();
void handleBlynk();
bool isBlynkConnected();
void readBT();
void handleOTA();
void ledTask();

void notifyRelayChanged(uint8_t i, bool state);
void notifyRebootArmed();
void notifyRebootExecuting();
