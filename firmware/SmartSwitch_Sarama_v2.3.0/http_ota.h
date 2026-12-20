#pragma once

#include "config.h"
#include <IPAddress.h>

void setOtaToken(const char* tokenStr);
void startOrRefreshNetworkOta(IPAddress currentIp);
void resetNetworkOtaIp();
void handleOTA();
