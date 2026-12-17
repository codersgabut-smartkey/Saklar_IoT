#pragma once

#include <Arduino.h>
#include "config.h"
#include <BlynkSimpleEsp32.h>

void startNormal();
void handleWiFi();
void readBT();
void handleOTA();
void ledTask();

void notifyRelayChanged(uint8_t i, bool state);
void notifyRebootArmed();
void notifyRebootExecuting();
