#pragma once

#include "config.h"

void startBT(const char* pin);
void readBT();
bool isBtReady();
bool isBtClientConnected();
void sendBtStatus(uint8_t i);
void sendBtLine(const char* line);
void sendBtLineFlush(const char* line);
