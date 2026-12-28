#pragma once

#include "config.h"
#include <IPAddress.h>

void initOtaRollbackGuard();
void processOtaRollbackGuard();
bool isOtaPendingVerify();

void setOtaToken(const char* tokenStr);
void startOrRefreshNetworkOta(IPAddress currentIp);
void resetNetworkOtaIp();
void handleOTA();
