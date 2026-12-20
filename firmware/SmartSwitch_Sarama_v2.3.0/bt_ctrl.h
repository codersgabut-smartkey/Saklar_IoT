#pragma once

#include "config.h"

void startBT(const char* pin);
void readBT();
void sendBtStatus(uint8_t i);
void sendBtLine(const char* line);
void sendBtLineFlush(const char* line);
