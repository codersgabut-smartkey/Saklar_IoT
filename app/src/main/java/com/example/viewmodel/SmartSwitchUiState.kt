package com.example.viewmodel

import com.example.BuildConfig
import com.example.model.ApProvisioningState
import com.example.model.AppUpdateState
import com.example.model.BluetoothDeviceInfo
import com.example.model.ChannelTimer
import com.example.model.ConnectionState
import com.example.model.ConsoleLogEntry
import com.example.model.ControlMode
import com.example.model.DailySchedule
import com.example.model.FirmwareSpec
import com.example.model.OtaUpdateState
import com.example.model.RelayChannel
import com.example.model.SmartScene
import com.example.model.ThemeMode

data class SmartSwitchUiState(
    val controlMode: ControlMode = ControlMode.BLUETOOTH,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val smartAutoSwitch: Boolean = true,
    val manualModeOverride: Boolean = false,
    val channels: List<RelayChannel> = List(FirmwareSpec.RELAY_COUNT) { idx ->
        RelayChannel(
            index = idx,
            name = FirmwareSpec.defaultChannelName(idx),
            iconType = FirmwareSpec.defaultIconType(idx),
            room = FirmwareSpec.defaultRoom(idx),
            isOn = false
        )
    },
    val scenes: List<SmartScene> = FirmwareSpec.defaultScenes(),
    val dailySchedules: List<DailySchedule> = emptyList(),
    val activeTimers: Map<Int, ChannelTimer> = emptyMap(),
    val btConnectionState: ConnectionState = ConnectionState.Disconnected,
    val cloudConnectionState: ConnectionState = ConnectionState.Disconnected,
    val cloudHardwareOnline: Boolean? = null,
    val detectedFirmwareVersion: String? = null,
    val isSequencing: Boolean = false,
    val activeSceneLabel: String? = null,
    val isSyncing: Boolean = false,
    val isSystemActionRunning: Boolean = false,
    val pairedDevices: List<BluetoothDeviceInfo> = emptyList(),
    val discoveredDevices: List<BluetoothDeviceInfo> = emptyList(),
    val isBtScanning: Boolean = false,
    val hasBtPermission: Boolean = false,
    val hasBtScanPermission: Boolean = false,
    val isBluetoothSupported: Boolean = true,
    val isBluetoothEnabled: Boolean = false,
    val blynkToken: String = "",
    val blynkHost: String = "sgp1.blynk.cloud",
    val lastBtAddress: String = "",
    val lastBtName: String = "",
    val otaHost: String = FirmwareSpec.DEFAULT_OTA_HOST,
    val otaState: OtaUpdateState = OtaUpdateState.Idle,
    val appVersionName: String = BuildConfig.VERSION_NAME,
    val appVersionCode: Int = BuildConfig.VERSION_CODE,
    val appUpdateState: AppUpdateState = AppUpdateState.Idle,
    val apState: ApProvisioningState = ApProvisioningState.Idle,
    val consoleLogs: List<ConsoleLogEntry> = emptyList()
) {
    val isAutoSwitchActive: Boolean
        get() = smartAutoSwitch && !manualModeOverride && lastBtAddress.isNotBlank() && blynkToken.isNotBlank()

    val activeConnectionState: ConnectionState
        get() = when (controlMode) {
            ControlMode.BLUETOOTH -> btConnectionState
            ControlMode.CLOUD -> cloudConnectionState
        }

    val isActiveTransportConnected: Boolean
        get() = activeConnectionState is ConnectionState.Connected

    val activeRelayCount: Int
        get() = channels.count { it.isOn }
}
