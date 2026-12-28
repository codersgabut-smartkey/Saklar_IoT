#pragma once

#include "config.h"

void startNormal();
void handleWiFi();
void handleBlynk();
bool isBlynkConnected();
void disconnectBlynkForOta();
void ledTask();

void requestWifiSetup(const char* source);
void notifyRelayChanged(uint8_t i, bool state, RelaySource source);
void notifyRebootArmed();
void notifyRebootExecuting();
