package id.sarama.smartiot.viewmodel

import id.sarama.smartiot.BuildConfig
import id.sarama.smartiot.model.ApProvisioningState
import id.sarama.smartiot.model.AppStylePreset
import id.sarama.smartiot.model.AppUpdateState
import id.sarama.smartiot.model.BluetoothDeviceInfo
import id.sarama.smartiot.model.BluetoothTransportType
import id.sarama.smartiot.model.BtProtocolEvent
import id.sarama.smartiot.model.ChannelTimer
import id.sarama.smartiot.model.ConnectionState
import id.sarama.smartiot.model.ConsoleLogEntry
import id.sarama.smartiot.model.ControlMode
import id.sarama.smartiot.model.DailySchedule
import id.sarama.smartiot.model.DeviceProfile
import id.sarama.smartiot.model.FirmwareCloudUpdateState
import id.sarama.smartiot.model.FirmwareSpec
import id.sarama.smartiot.model.OtaUpdateState
import id.sarama.smartiot.model.RelayChannel
import id.sarama.smartiot.model.SmartScene
import id.sarama.smartiot.model.ThemeMode

data class SmartSwitchUiState(
    val controlMode: ControlMode = ControlMode.BLUETOOTH,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val stylePreset: AppStylePreset = AppStylePreset.COCKPIT,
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
    val lanControlActive: Boolean = false,
    val detectedFirmwareVersion: String? = null,
    val btDiagnostics: BtProtocolEvent.Diagnostics? = null,
    val pendingRelayChannels: Set<Int> = emptySet(),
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
    val lastBtTransportType: BluetoothTransportType? = null,
    val otaHost: String = FirmwareSpec.DEFAULT_OTA_HOST,
    val otaToken: String = "",
    val otaState: OtaUpdateState = OtaUpdateState.Idle,
    val powerMode: Int = 0,
    val firmwareCloudState: FirmwareCloudUpdateState = FirmwareCloudUpdateState.Idle,
    val appVersionName: String = BuildConfig.VERSION_NAME,
    val appVersionCode: Int = BuildConfig.VERSION_CODE,
    val appUpdateState: AppUpdateState = AppUpdateState.Idle,
    val appUpdatePromptNonce: Int = 0,
    val apState: ApProvisioningState = ApProvisioningState.Idle,
    val consoleLogs: List<ConsoleLogEntry> = emptyList(),
    val devices: List<DeviceProfile> = listOf(DeviceProfile(id = "dev_1", name = "Modul 1")),
    val activeDeviceId: String = "dev_1"
) {
    val activeDeviceName: String
        get() = devices.firstOrNull { it.id == activeDeviceId }?.name ?: FirmwareSpec.DEVICE_HOSTNAME

    val isAutoSwitchActive: Boolean
        get() = smartAutoSwitch && !manualModeOverride && lastBtAddress.isNotBlank() && blynkToken.isNotBlank()

    val isAutoSwitchPausedByManual: Boolean
        get() = smartAutoSwitch && manualModeOverride && lastBtAddress.isNotBlank() && blynkToken.isNotBlank()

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
