package id.sarama.smartiot.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import id.sarama.smartiot.BuildConfig
import id.sarama.smartiot.data.ApProvisioningClient
import id.sarama.smartiot.data.AppPreferences
import id.sarama.smartiot.data.AppUpdateClient
import id.sarama.smartiot.data.BluetoothRelayManager
import id.sarama.smartiot.data.BlynkCloudClient
import id.sarama.smartiot.data.BtCommand
import id.sarama.smartiot.data.BtProtocolCodec
import id.sarama.smartiot.data.DailyScheduleAlarmScheduler
import id.sarama.smartiot.data.DeviceScheduleSyncClient
import id.sarama.smartiot.data.FirmwareUpdateClient
import id.sarama.smartiot.data.LocalOtaClient
import id.sarama.smartiot.data.SettingsRepository
import id.sarama.smartiot.data.TokenCrypto
import id.sarama.smartiot.model.ApProvisioningState
import id.sarama.smartiot.model.AppReleaseInfo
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
import id.sarama.smartiot.model.FirmwareReleaseInfo
import id.sarama.smartiot.model.FirmwareSpec
import id.sarama.smartiot.model.LogDirection
import id.sarama.smartiot.model.OtaUpdateState
import id.sarama.smartiot.model.RelayChannel
import id.sarama.smartiot.model.RelayIconType
import id.sarama.smartiot.model.RelayRoom
import id.sarama.smartiot.model.SmartScene
import id.sarama.smartiot.model.ThemeMode
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

class SmartSwitchViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsRepository = SettingsRepository(application.applicationContext)
    private val btManager = BluetoothRelayManager(application.applicationContext)
    private val blynkClient = BlynkCloudClient()
    private val apClient = ApProvisioningClient()
    private val localOtaClient = LocalOtaClient()
    private val firmwareUpdateClient = FirmwareUpdateClient()
    private val scheduleSyncClient = DeviceScheduleSyncClient(localOtaClient)
    private val appUpdateClient = AppUpdateClient()

    private val _uiState = MutableStateFlow(SmartSwitchUiState())
    val uiState: StateFlow<SmartSwitchUiState> = _uiState.asStateFlow()

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

    private val firmwareOtaController by lazy {
        FirmwareOtaController(
            app = getApplication(),
            scope = viewModelScope,
            uiState = _uiState,
            localOtaClient = localOtaClient,
            firmwareUpdateClient = firmwareUpdateClient,
            btManager = btManager,
            settingsRepository = settingsRepository,
            appendLog = ::appendLog,
            emitSnackbar = { msg -> _snackbarMessages.tryEmit(msg) }
        )
    }

    private val appUpdateController by lazy {
        AppUpdateController(
            app = getApplication(),
            scope = viewModelScope,
            uiState = _uiState,
            appUpdateClient = appUpdateClient,
            appendLog = ::appendLog,
            emitSnackbar = { msg -> _snackbarMessages.tryEmit(msg) }
        )
    }

    private val automationController by lazy {
        AutomationController(
            app = getApplication(),
            scope = viewModelScope,
            uiState = _uiState,
            settingsRepository = settingsRepository,
            scheduleSyncClient = scheduleSyncClient,
            sendSingleRelayCommand = ::sendSingleRelayCommand,
            sendRelayForDevice = ::sendRelayForDevice,
            setAllRelays = ::setAllRelays,
            appendLog = ::appendLog,
            emitSnackbar = { msg -> _snackbarMessages.tryEmit(msg) }
        )
    }

    private val apProvisioningController by lazy {
        ApProvisioningController(
            scope = viewModelScope,
            uiState = _uiState,
            apClient = apClient,
            settingsRepository = settingsRepository,
            appendLog = ::appendLog,
            emitSnackbar = { msg -> _snackbarMessages.tryEmit(msg) }
        )
    }

    private val logIdCounter = AtomicLong(1L)
    private val timeFormatter = SimpleDateFormat("HH:mm:ss", Locale.US)

    private var cloudPollJob: Job? = null
    private var sequencingIndicatorJob: Job? = null
    private var autoConnectJob: Job? = null
    private var manualConnectJob: Job? = null
    private var autoFallbackJob: Job? = null
    private var btReturnProbeJob: Job? = null
    private var appUpdatePollJob: Job? = null
    private var userManuallyDisconnectedBt = false
    @Volatile
    private var manualIpQueryPending = false

    private val mutationCounter = AtomicLong(0L)
    private val localOverrideUntilMs = LongArray(FirmwareSpec.RELAY_COUNT)
    @Volatile
    private var isAppInForeground = true

    init {
        refreshBluetoothEnvironment()
        observePreferences()
        observeBluetoothAdapterState()
        observeBluetoothScanState()
        observeBluetoothConnection()
        observeBluetoothEvents()
        appendLog(
            LogDirection.SYS,
            "APP",
            "Konsol ${FirmwareSpec.PROJECT_NAME} siap (App v${BuildConfig.VERSION_NAME})"
        )
        checkForAppUpdate(manual = false)
        automationController.restorePersistedTimers()
        automationController.startDailyScheduleChecker()
    }

    private fun observeBluetoothAdapterState() {
        viewModelScope.launch {
            btManager.adapterEnabled.collect { enabled ->
                _uiState.update { it.copy(isBluetoothEnabled = enabled) }
                if (enabled) {
                    refreshBluetoothEnvironment()
                    if (_uiState.value.controlMode == ControlMode.CLOUD && _uiState.value.isAutoSwitchActive) {
                        startBtReturnProbe(immediateFirstAttempt = true)
                    }
                } else {
                    stopBtReturnProbe()
                    if (_uiState.value.controlMode == ControlMode.BLUETOOTH) {
                        scheduleAutoFallbackToCloud(delayMs = 400L)
                    }
                }
            }
        }
    }

    private fun observeBluetoothScanState() {
        viewModelScope.launch {
            btManager.isScanning.collect { scanning ->
                _uiState.update { it.copy(isBtScanning = scanning) }
            }
        }
        viewModelScope.launch {
            btManager.discoveredDevices.collect { found ->
                _uiState.update { it.copy(discoveredDevices = found) }
            }
        }
    }

    private fun observePreferences() {
        viewModelScope.launch {
            settingsRepository.preferencesFlow.collect { prefs ->
                applyPreferences(prefs)
            }
        }
    }

    private fun applyPreferences(prefs: AppPreferences) {
        val previousMode = _uiState.value.controlMode
        val previousToken = _uiState.value.blynkToken
        val previousHost = _uiState.value.blynkHost
        val previousDeviceId = _uiState.value.activeDeviceId

        val refreshedPaired = if (_uiState.value.hasBtPermission && _uiState.value.isBluetoothEnabled) {
            btManager.getPairedDevices(prefs.lastBtAddress)
        } else {
            _uiState.value.pairedDevices
        }

        val deviceChanged = previousDeviceId != prefs.activeDeviceId
        if (deviceChanged) {
            localOverrideUntilMs.fill(0L)
            mutationCounter.incrementAndGet()
        }

        _uiState.update { state ->
            val updatedChannels = state.channels.mapIndexed { idx, existing ->
                val cfg = prefs.channelConfigs.getOrNull(idx)
                val base = if (deviceChanged) existing.copy(isOn = false) else existing
                if (cfg != null) {
                    base.copy(name = cfg.name, iconType = cfg.iconType, room = cfg.room)
                } else {
                    base
                }
            }
            state.copy(
                controlMode = prefs.controlMode,
                themeMode = prefs.themeMode,
                stylePreset = prefs.stylePreset,
                smartAutoSwitch = prefs.smartAutoSwitch,
                manualModeOverride = if (deviceChanged) false else state.manualModeOverride,
                blynkToken = prefs.blynkToken,
                blynkHost = prefs.blynkHost,
                lastBtAddress = prefs.lastBtAddress,
                lastBtName = prefs.lastBtName,
                lastBtTransportType = prefs.lastBtTransportType,
                otaHost = prefs.lastOtaHost,
                otaToken = prefs.otaToken,
                otaState = if (deviceChanged) OtaUpdateState.Idle else state.otaState,
                btDiagnostics = if (deviceChanged) null else state.btDiagnostics,
                pendingRelayChannels = if (deviceChanged) emptySet() else state.pendingRelayChannels,
                detectedFirmwareVersion = if (deviceChanged) {
                    prefs.lastFirmwareVersion.takeIf { it.isNotBlank() }
                } else {
                    state.detectedFirmwareVersion ?: prefs.lastFirmwareVersion.takeIf { it.isNotBlank() }
                },
                firmwareCloudState = if (deviceChanged) FirmwareCloudUpdateState.Idle else state.firmwareCloudState,
                cloudConnectionState = if (deviceChanged) ConnectionState.Disconnected else state.cloudConnectionState,
                cloudHardwareOnline = if (deviceChanged) null else state.cloudHardwareOnline,
                lanControlActive = if (deviceChanged) false else state.lanControlActive,
                devices = prefs.devices,
                activeDeviceId = prefs.activeDeviceId,
                pairedDevices = refreshedPaired,
                channels = updatedChannels,
                scenes = prefs.scenes,
                dailySchedules = prefs.dailySchedules
            )
        }

        if (deviceChanged) {
            automationController.syncTimersUiForActiveDevice(prefs.activeDeviceId)
        }

        if (TokenCrypto.consumeDecryptFailure()) {
            val warnMsg = "Kunci akses tersimpan tidak dapat didekripsi. Silakan masukkan ulang token Blynk/OTA."
            appendLog(LogDirection.ERR, "SEC", warnMsg)
            _snackbarMessages.tryEmit(warnMsg)
        }

        DailyScheduleAlarmScheduler.syncAllDevices(getApplication(), prefs.devices)

        if (prefs.controlMode == ControlMode.CLOUD) {
            if (previousMode != ControlMode.CLOUD ||
                previousToken != prefs.blynkToken ||
                previousHost != prefs.blynkHost ||
                deviceChanged
            ) {
                restartCloudPolling()
            }
            if (_uiState.value.isAutoSwitchActive && isAppInForeground) {
                startBtReturnProbe(immediateFirstAttempt = false)
            } else {
                stopBtReturnProbe()
            }
        } else {
            stopCloudPolling()
            stopBtReturnProbe()
            maybeAutoConnectSavedBluetooth()
        }
    }

    private fun observeBluetoothConnection() {
        viewModelScope.launch {
            btManager.connectionState.collect { connState ->
                _uiState.update { it.copy(btConnectionState = connState) }
                when (connState) {
                    is ConnectionState.Connected -> {
                        autoFallbackJob?.cancel()
                        stopBtReturnProbe()
                        appendLog(LogDirection.SYS, "BT", "Terhubung ke ${connState.detail}")
                        val negotiatedTransport = btManager.currentTransportType
                        val currentSnap = _uiState.value
                        if (negotiatedTransport != null &&
                            currentSnap.lastBtAddress.isNotBlank() &&
                            negotiatedTransport != currentSnap.lastBtTransportType
                        ) {
                            viewModelScope.launch {
                                settingsRepository.saveLastBtDevice(
                                    address = currentSnap.lastBtAddress,
                                    name = currentSnap.lastBtName.ifBlank { connState.detail },
                                    transportType = negotiatedTransport
                                )
                            }
                        }
                        // Sync phone clock and timezone to ESP32 over BT as fallback for offline schedules (WIB/WITA/WIT)
                        viewModelScope.launch {
                            delay(350L)
                            btManager.sendTimeSync()
                        }
                        val st = _uiState.value
                        if (st.controlMode == ControlMode.CLOUD &&
                            st.smartAutoSwitch &&
                            !st.manualModeOverride
                        ) {
                            switchModeAutomatically(
                                target = ControlMode.BLUETOOTH,
                                reason = "Perangkat dekat • Beralih otomatis ke Bluetooth"
                            )
                        }
                    }
                    is ConnectionState.Error -> {
                        appendLog(LogDirection.ERR, "BT", connState.message)
                        scheduleAutoFallbackToCloud(delayMs = 2_200L)
                    }
                    ConnectionState.Disconnected -> {
                        _uiState.update { it.copy(isSystemActionRunning = false) }
                        scheduleAutoFallbackToCloud(delayMs = 2_200L)
                    }
                    is ConnectionState.Connecting -> {
                        appendLog(LogDirection.SYS, "BT", "Menghubungkan ke ${connState.detail}…")
                    }
                }
            }
        }
    }

    private fun observeBluetoothEvents() {
        viewModelScope.launch {
            btManager.events.collect { event ->
                when (event) {
                    is BtProtocolEvent.RawMessage -> {
                        appendLog(LogDirection.RX, "BT", event.line)
                    }
                    is BtProtocolEvent.RelayUpdate -> {
                        if (event.index in 0 until FirmwareSpec.RELAY_COUNT) {
                            localOverrideUntilMs[event.index] = 0L
                            clearPendingChannel(event.index)
                        }
                        updateChannelState(event.index, event.isOn)
                    }
                    is BtProtocolEvent.FirmwareVersion -> {
                        _uiState.update { it.copy(detectedFirmwareVersion = event.version) }
                        viewModelScope.launch {
                            settingsRepository.saveLastFirmwareVersion(event.version)
                        }
                    }
                    is BtProtocolEvent.LocalIp -> {
                        _uiState.update { it.copy(otaHost = event.ipAddress) }
                        viewModelScope.launch {
                            settingsRepository.saveLastOtaHost(event.ipAddress)
                        }
                        appendLog(LogDirection.SYS, "OTA", "IP Wi-Fi perangkat terdeteksi: ${event.ipAddress}")
                        if (manualIpQueryPending) {
                            manualIpQueryPending = false
                            val msg = if (event.ipAddress == "0.0.0.0") {
                                "Perangkat belum terhubung ke Wi-Fi rumah"
                            } else {
                                "Alamat IP perangkat: ${event.ipAddress}"
                            }
                            _snackbarMessages.tryEmit(msg)
                        }
                    }
                    is BtProtocolEvent.TimeSyncOk -> {
                        appendLog(LogDirection.SYS, "BT", "Jam alat tersinkron (${event.timezoneLabel})")
                    }
                    is BtProtocolEvent.Diagnostics -> {
                        _uiState.update { it.copy(btDiagnostics = event) }
                        val rssiText = if (event.rssi != 0) "${event.rssi} dBm" else "Wi-Fi off"
                        appendLog(
                            LogDirection.SYS,
                            "DIAG",
                            "Heap ${event.freeHeap / 1024}KB (min ${event.minFreeHeap / 1024}KB) • $rssiText • Reset ${event.resetReason.ifBlank { "-" }}"
                        )
                    }
                    BtProtocolEvent.RebootArmed -> {
                        appendLog(LogDirection.SYS, "BT", "Perangkat siap mulai ulang, mengirim konfirmasi…")
                    }
                    BtProtocolEvent.WifiSetupArmed -> {
                        appendLog(LogDirection.SYS, "BT", "Perangkat siap masuk mode atur Wi-Fi, mengirim konfirmasi…")
                    }
                }
            }
        }
    }

    fun refreshBluetoothEnvironment() {
        val supported = btManager.isBluetoothSupported()
        val enabled = btManager.isBluetoothEnabled()
        val permitted = btManager.hasRequiredPermissions()
        val scanPermitted = btManager.hasScanPermissions()
        val savedAddr = _uiState.value.lastBtAddress
        val paired = if (permitted && enabled) btManager.getPairedDevices(savedAddr) else emptyList()

        _uiState.update {
            it.copy(
                isBluetoothSupported = supported,
                isBluetoothEnabled = enabled,
                hasBtPermission = permitted,
                hasBtScanPermission = scanPermitted,
                pairedDevices = paired
            )
        }

        if (enabled && permitted) {
            maybeAutoConnectSavedBluetooth()
        }
    }

    fun startBluetoothScan() {
        val res = btManager.startScan(_uiState.value.lastBtAddress)
        res.onSuccess {
            appendLog(LogDirection.SYS, "BT", "Memindai perangkat BT…")
        }.onFailure { err ->
            val msg = err.message ?: "Gagal memulai pemindaian Bluetooth"
            appendLog(LogDirection.ERR, "BT", msg)
            _snackbarMessages.tryEmit(msg)
        }
    }

    fun stopBluetoothScan() {
        btManager.stopScan()
    }

    fun onAppForegroundChanged(inForeground: Boolean) {
        isAppInForeground = inForeground
        if (inForeground) {
            refreshBluetoothEnvironment()
            appUpdateController.onAppResumed()
            checkForAppUpdate(manual = false)
            startAppUpdatePolling()
            val state = _uiState.value
            when (state.controlMode) {
                ControlMode.BLUETOOTH -> {
                    if (state.btConnectionState is ConnectionState.Connected) {
                        viewModelScope.launch {
                            btManager.sendTypedCommand(BtCommand.RefreshStatus)
                        }
                    }
                }
                ControlMode.CLOUD -> {
                    if (state.blynkToken.isNotBlank() ||
                        (state.otaHost.isNotBlank() && localOtaClient.isDeviceOnWifi(getApplication()))
                    ) {
                        restartCloudPolling()
                    }
                    if (state.isAutoSwitchActive) {
                        startBtReturnProbe(immediateFirstAttempt = true)
                    }
                }
            }
        } else {
            btManager.stopScan()
            autoFallbackJob?.cancel()
            stopBtReturnProbe()
            stopCloudPolling()
            stopAppUpdatePolling()
        }
    }

    private fun startAppUpdatePolling() {
        appUpdatePollJob?.cancel()
        appUpdatePollJob = viewModelScope.launch {
            while (isAppInForeground) {
                delay(5 * 60_000L)
                if (!isAppInForeground) break
                checkForAppUpdate(manual = false)
            }
        }
    }

    private fun stopAppUpdatePolling() {
        appUpdatePollJob?.cancel()
        appUpdatePollJob = null
    }

    private fun maybeAutoConnectSavedBluetooth() {
        val state = _uiState.value
        if (userManuallyDisconnectedBt) return
        if (state.controlMode != ControlMode.BLUETOOTH) return
        if (state.lastBtAddress.isBlank()) return
        if (!state.hasBtPermission || !state.isBluetoothEnabled) return
        if (state.btConnectionState is ConnectionState.Connected ||
            state.btConnectionState is ConnectionState.Connecting
        ) return
        if (autoConnectJob?.isActive == true) return

        val targetAddr = state.lastBtAddress
        val targetName = state.lastBtName.ifBlank { targetAddr }
        val targetTransport = state.lastBtTransportType
        autoConnectJob = viewModelScope.launch {
            appendLog(LogDirection.SYS, "BT", "Menghubungkan otomatis ke $targetName…")
            btManager.connect(
                address = targetAddr,
                displayName = targetName,
                autoSyncOnConnect = true,
                retryOnFailure = true,
                preferredTransport = targetTransport
            )
        }
    }

    fun setControlMode(mode: ControlMode) {
        val current = _uiState.value
        val pausingAutoSwitch = current.smartAutoSwitch &&
            current.lastBtAddress.isNotBlank() &&
            current.blynkToken.isNotBlank()
        autoFallbackJob?.cancel()
        stopBtReturnProbe()
        _uiState.update { it.copy(manualModeOverride = true) }
        if (mode == ControlMode.BLUETOOTH) {
            userManuallyDisconnectedBt = false
        }
        viewModelScope.launch {
            settingsRepository.setControlMode(mode)
            appendLog(
                LogDirection.SYS,
                "MODE",
                "Jalur kontrol dipilih manual: ${if (mode == ControlMode.CLOUD) "Blynk" else "Bluetooth"}"
            )
            if (pausingAutoSwitch) {
                val modeName = if (mode == ControlMode.CLOUD) "Blynk" else "Bluetooth"
                _snackbarMessages.tryEmit("Mode manual: $modeName • Ketuk MANUAL untuk otomatis lagi")
            }
            if (mode == ControlMode.BLUETOOTH) {
                refreshBluetoothEnvironment()
                if (_uiState.value.btConnectionState is ConnectionState.Connected) {
                    btManager.sendTypedCommand(BtCommand.RefreshStatus)
                }
            }
        }
    }

    fun resumeSmartAutoSwitch() {
        autoFallbackJob?.cancel()
        stopBtReturnProbe()
        userManuallyDisconnectedBt = false
        _uiState.update { it.copy(manualModeOverride = false) }
        _snackbarMessages.tryEmit("Pindah Jalur Otomatis dilanjutkan")
        if (_uiState.value.smartAutoSwitch) {
            triggerAutoSwitchCheck(fallbackDelayMs = 1_200L)
        }
    }

    fun setSmartAutoSwitch(enabled: Boolean) {
        autoFallbackJob?.cancel()
        stopBtReturnProbe()
        _uiState.update { it.copy(manualModeOverride = false) }
        viewModelScope.launch {
            settingsRepository.setSmartAutoSwitch(enabled)
            if (enabled) {
                _snackbarMessages.tryEmit("Pindah Jalur Otomatis aktif")
                triggerAutoSwitchCheck(fallbackDelayMs = 1_500L)
            } else {
                _snackbarMessages.tryEmit("Pindah Jalur Otomatis nonaktif")
            }
        }
    }

    private fun triggerAutoSwitchCheck(fallbackDelayMs: Long) {
        val st = _uiState.value
        if (st.controlMode == ControlMode.BLUETOOTH &&
            st.btConnectionState !is ConnectionState.Connected &&
            st.blynkToken.isNotBlank()
        ) {
            scheduleAutoFallbackToCloud(delayMs = fallbackDelayMs)
        } else if (st.controlMode == ControlMode.CLOUD &&
            st.lastBtAddress.isNotBlank() &&
            st.isBluetoothEnabled &&
            st.hasBtPermission
        ) {
            startBtReturnProbe(immediateFirstAttempt = true)
        }
    }

    private fun scheduleAutoFallbackToCloud(delayMs: Long) {
        val st = _uiState.value
        if (!st.smartAutoSwitch || st.manualModeOverride || userManuallyDisconnectedBt) return
        if (st.controlMode != ControlMode.BLUETOOTH) return
        if (st.blynkToken.isBlank() || !isAppInForeground) return

        autoFallbackJob?.cancel()
        autoFallbackJob = viewModelScope.launch {
            delay(delayMs)
            val current = _uiState.value
            if (!current.smartAutoSwitch || current.manualModeOverride || userManuallyDisconnectedBt) return@launch
            if (current.controlMode != ControlMode.BLUETOOTH || current.blynkToken.isBlank()) return@launch
            if (current.btConnectionState is ConnectionState.Connected) return@launch

            switchModeAutomatically(
                target = ControlMode.CLOUD,
                reason = "Bluetooth di luar jangkauan • Beralih otomatis ke Blynk"
            )
            startBtReturnProbe(immediateFirstAttempt = false)
        }
    }

    private fun startBtReturnProbe(immediateFirstAttempt: Boolean) {
        if (btReturnProbeJob?.isActive == true) return
        val st = _uiState.value
        if (!st.isAutoSwitchActive || !st.isBluetoothEnabled || !st.hasBtPermission) return
        if (st.lastBtAddress.isBlank() || userManuallyDisconnectedBt || !isAppInForeground) return

        btReturnProbeJob = viewModelScope.launch {
            if (!immediateFirstAttempt) {
                delay(15_000L)
            }
            while (isActive) {
                val cur = _uiState.value
                if (!isAppInForeground ||
                    !cur.smartAutoSwitch ||
                    cur.manualModeOverride ||
                    userManuallyDisconnectedBt ||
                    cur.controlMode != ControlMode.CLOUD ||
                    cur.lastBtAddress.isBlank() ||
                    !cur.isBluetoothEnabled ||
                    !cur.hasBtPermission
                ) {
                    break
                }
                if (!cur.isBtScanning &&
                    cur.otaState !is OtaUpdateState.Uploading &&
                    cur.otaState !is OtaUpdateState.Verifying &&
                    cur.btConnectionState !is ConnectionState.Connected &&
                    cur.btConnectionState !is ConnectionState.Connecting
                ) {
                    val res = btManager.connect(
                        address = cur.lastBtAddress,
                        displayName = cur.lastBtName.ifBlank { cur.lastBtAddress },
                        autoSyncOnConnect = true,
                        retryOnFailure = false,
                        preferredTransport = cur.lastBtTransportType,
                        isBackgroundProbe = true
                    )
                    if (res.isSuccess) break
                }
                delay(15_000L)
            }
        }
    }

    private fun stopBtReturnProbe() {
        btReturnProbeJob?.cancel()
        btReturnProbeJob = null
    }

    private fun switchModeAutomatically(target: ControlMode, reason: String) {
        if (target == ControlMode.CLOUD) {
            btManager.stopAutoReconnect()
        }
        viewModelScope.launch {
            settingsRepository.setControlMode(target)
            appendLog(LogDirection.SYS, "AUTO", reason)
            _snackbarMessages.tryEmit(reason)
            if (target == ControlMode.BLUETOOTH &&
                _uiState.value.btConnectionState is ConnectionState.Connected
            ) {
                btManager.sendTypedCommand(BtCommand.RefreshStatus)
            }
        }
    }

    fun setThemeMode(theme: ThemeMode) {
        viewModelScope.launch {
            settingsRepository.setThemeMode(theme)
        }
    }

    fun setStylePreset(preset: AppStylePreset, showFeedback: Boolean = false) {
        viewModelScope.launch {
            settingsRepository.setStylePreset(preset)
            if (showFeedback) {
                _snackbarMessages.tryEmit("Gaya visual: ${preset.label}")
            }
        }
    }

    fun updateChannelCustomization(
        index: Int,
        name: String,
        iconType: RelayIconType,
        room: RelayRoom
    ) {
        viewModelScope.launch {
            settingsRepository.updateChannelConfig(index, name, iconType, room)
            _snackbarMessages.tryEmit("Pengaturan Saklar ${index + 1} disimpan")
        }
    }

    // ==================== SMART SCENES (FIRMWARE-SYNCED SEQUENTIAL) ====================

    // ==================== MULTI-DEVICE PROFILES ====================

    fun selectDevice(deviceId: String) {
        val target = _uiState.value.devices.firstOrNull { it.id == deviceId } ?: return
        if (target.id == _uiState.value.activeDeviceId) return
        userManuallyDisconnectedBt = false
        manualConnectJob?.cancel()
        autoConnectJob?.cancel()
        autoFallbackJob?.cancel()
        stopBtReturnProbe()
        _uiState.update { it.copy(manualModeOverride = false) }
        viewModelScope.launch {
            btManager.disconnect()
            settingsRepository.setActiveDeviceId(deviceId)
            appendLog(LogDirection.SYS, "DEVICE", "Beralih ke modul: ${target.name}")
            _snackbarMessages.tryEmit("Aktif: ${target.name}")
        }
    }

    fun addDevice(name: String) {
        val cleanName = name.trim().ifBlank { "Modul ${_uiState.value.devices.size + 1}" }
        val newId = "dev_${System.currentTimeMillis()}"
        val newDevice = DeviceProfile(id = newId, name = cleanName)
        manualConnectJob?.cancel()
        autoConnectJob?.cancel()
        stopBtReturnProbe()
        viewModelScope.launch {
            btManager.disconnect()
            val updated = _uiState.value.devices + newDevice
            settingsRepository.saveDevices(updated, activeDeviceId = newId)
            appendLog(LogDirection.SYS, "DEVICE", "Modul baru ditambahkan: $cleanName")
            _snackbarMessages.tryEmit("Modul \"$cleanName\" ditambahkan. Silakan atur BT / Blynk di Pengaturan.")
        }
    }

    fun renameDevice(deviceId: String, newName: String) {
        val clean = newName.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            val updated = _uiState.value.devices.map { d ->
                if (d.id == deviceId) d.copy(name = clean) else d
            }
            settingsRepository.saveDevices(updated)
            _snackbarMessages.tryEmit("Nama modul diubah menjadi \"$clean\"")
        }
    }

    fun deleteDevice(deviceId: String) {
        val current = _uiState.value.devices
        if (current.size <= 1) {
            _snackbarMessages.tryEmit("Minimal 1 modul harus tersimpan")
            return
        }
        val deletingActive = _uiState.value.activeDeviceId == deviceId
        if (deletingActive) {
            manualConnectJob?.cancel()
            autoConnectJob?.cancel()
            stopBtReturnProbe()
        }
        viewModelScope.launch {
            val updated = current.filterNot { it.id == deviceId }
            val nextActive = if (deletingActive) {
                btManager.disconnect()
                updated.first().id
            } else {
                _uiState.value.activeDeviceId
            }
            settingsRepository.saveDevices(updated, activeDeviceId = nextActive)
            _snackbarMessages.tryEmit("Modul dihapus")
        }
    }

    fun setPowerOnMode(mode: Int, otaToken: String = "") {
        viewModelScope.launch {
            val host = _uiState.value.otaHost.ifBlank { FirmwareSpec.DEFAULT_OTA_HOST }
            val resolvedToken = otaToken.ifBlank { _uiState.value.otaToken }
            val res = localOtaClient.setPowerOnMode(hostOrIp = host, mode = mode, otaToken = resolvedToken)
            res.onSuccess { applied ->
                _uiState.update { it.copy(powerMode = applied) }
                val label = when (applied) {
                    1 -> "Mati Semua"
                    2 -> "Nyala Semua"
                    else -> "Terakhir (Restore)"
                }
                appendLog(LogDirection.SYS, "POWER", "Mode nyala ulang listrik: $label")
                _snackbarMessages.tryEmit("Saat listrik nyala kembali: $label")
            }.onFailure { err ->
                val msg = err.message ?: "Gagal mengubah mode daya perangkat"
                appendLog(LogDirection.ERR, "POWER", msg)
                _snackbarMessages.tryEmit(msg)
            }
        }
    }

    // ==================== SCENES, TIMERS & DAILY SCHEDULES ====================

    fun executeScene(scene: SmartScene) = automationController.executeScene(scene)

    fun saveScene(scene: SmartScene) = automationController.saveScene(scene)

    fun deleteScene(sceneId: String) = automationController.deleteScene(sceneId)

    fun setChannelTimer(channelIndex: Int, durationMinutes: Int, targetOn: Boolean) =
        automationController.setChannelTimer(channelIndex, durationMinutes, targetOn)

    fun cancelChannelTimer(channelIndex: Int, silent: Boolean = false) =
        automationController.cancelChannelTimer(channelIndex, silent)

    fun saveDailySchedule(schedule: DailySchedule) = automationController.saveDailySchedule(schedule)

    fun toggleDailySchedule(scheduleId: String, enabled: Boolean) =
        automationController.toggleDailySchedule(scheduleId, enabled)

    fun deleteDailySchedule(scheduleId: String) = automationController.deleteDailySchedule(scheduleId)

    fun syncSchedulesToDevice(otaToken: String = "") =
        automationController.syncSchedulesToDevice(otaToken)

    // ==================== BLUETOOTH ACTIONS ====================

    fun connectBluetoothDevice(device: BluetoothDeviceInfo) {
        userManuallyDisconnectedBt = false
        manualConnectJob?.cancel()
        autoConnectJob?.cancel()
        autoFallbackJob?.cancel()
        stopBtReturnProbe()
        btManager.stopScan()
        manualConnectJob = viewModelScope.launch {
            settingsRepository.saveLastBtDevice(device.address, device.name, device.transportType)
            val result = btManager.connect(
                address = device.address,
                displayName = device.name,
                preferredTransport = device.transportType
            )
            result.onSuccess {
                val actualTransport = btManager.currentTransportType ?: device.transportType
                settingsRepository.saveLastBtDevice(device.address, device.name, actualTransport)
                refreshBluetoothEnvironment()
                _snackbarMessages.tryEmit("Terhubung & disimpan: ${device.name}")
            }.onFailure { err ->
                _snackbarMessages.tryEmit(err.message ?: "Koneksi Bluetooth gagal")
            }
        }
    }

    fun reconnectLastBluetooth() {
        val state = _uiState.value
        if (state.lastBtAddress.isBlank()) {
            _snackbarMessages.tryEmit("Pilih perangkat Bluetooth terlebih dahulu di menu Koneksi.")
            return
        }
        connectBluetoothDevice(
            BluetoothDeviceInfo(
                name = state.lastBtName.ifBlank { state.lastBtAddress },
                address = state.lastBtAddress,
                isSavedDevice = true,
                transportType = state.lastBtTransportType ?: BluetoothTransportType.CLASSIC_SPP
            )
        )
    }

    fun disconnectBluetooth() {
        userManuallyDisconnectedBt = true
        manualConnectJob?.cancel()
        autoConnectJob?.cancel()
        stopBtReturnProbe()
        viewModelScope.launch {
            btManager.disconnect()
            appendLog(LogDirection.SYS, "BT", "Koneksi Bluetooth diputus")
            _snackbarMessages.tryEmit("Bluetooth terputus")
        }
    }

    fun forgetSavedBluetoothDevice() {
        userManuallyDisconnectedBt = true
        manualConnectJob?.cancel()
        autoConnectJob?.cancel()
        stopBtReturnProbe()
        viewModelScope.launch {
            btManager.disconnect()
            settingsRepository.clearLastBtDevice()
            appendLog(LogDirection.SYS, "BT", "Perangkat Bluetooth tersimpan dihapus")
            _snackbarMessages.tryEmit("Perangkat Bluetooth tersimpan dihapus")
        }
    }

    fun queryFirmwareVersion() {
        if (_uiState.value.btConnectionState !is ConnectionState.Connected) {
            _snackbarMessages.tryEmit("Hubungkan Bluetooth untuk memeriksa versi sistem alat")
            return
        }
        viewModelScope.launch {
            sendBtCommand(BtCommand.QueryFirmware)
        }
    }

    fun queryLocalIp() {
        if (_uiState.value.btConnectionState !is ConnectionState.Connected) {
            _snackbarMessages.tryEmit("Hubungkan Bluetooth untuk memeriksa alamat IP alat")
            return
        }
        manualIpQueryPending = true
        viewModelScope.launch {
            val sent = sendBtCommand(BtCommand.QueryLocalIp)
            if (!sent) {
                manualIpQueryPending = false
            }
        }
    }

    fun queryDeviceDiagnostics() {
        val state = _uiState.value
        if (state.btConnectionState is ConnectionState.Connected) {
            viewModelScope.launch {
                sendBtCommand(BtCommand.QueryDiagnostics)
            }
            return
        }
        if (state.otaHost.isNotBlank()) {
            firmwareOtaController.checkDevice(hostOverride = state.otaHost, allowAutoRediscover = false)
            return
        }
        _snackbarMessages.tryEmit("Hubungkan Bluetooth atau Wi-Fi lokal untuk memeriksa diagnostik alat")
    }

    // ==================== BLYNK CLOUD ACTIONS ====================

    fun saveBlynkConfiguration(host: String, token: String) {
        val cleanToken = token.trim()
        val cleanHost = host.trim().ifBlank { "sgp1.blynk.cloud" }
        viewModelScope.launch {
            settingsRepository.saveBlynkConfig(cleanHost, cleanToken)
            appendLog(LogDirection.SYS, "BLYNK", "Layanan Blynk disimpan ($cleanHost)")
            if (cleanToken.isNotEmpty()) {
                testAndSyncBlynkCloud(cleanHost, cleanToken, showFeedback = true)
            } else {
                _uiState.update {
                    it.copy(
                        cloudConnectionState = ConnectionState.Disconnected,
                        cloudHardwareOnline = null
                    )
                }
                _snackbarMessages.tryEmit("Kunci Akses Blynk dihapus")
            }
        }
    }

    fun testAndSyncBlynkCloud(
        hostOverride: String? = null,
        tokenOverride: String? = null,
        showFeedback: Boolean = false
    ) {
        viewModelScope.launch {
            syncBlynkCloudSuspend(
                hostOverride = hostOverride,
                tokenOverride = tokenOverride,
                showFeedback = showFeedback,
                checkHardwareOnline = true
            )
        }
    }

    private suspend fun syncLocalLanSuspend(showFeedback: Boolean): Boolean {
        val lanHost = _uiState.value.otaHost.trim()
        if (lanHost.isEmpty() || !localOtaClient.isDeviceOnWifi(getApplication())) {
            return false
        }
        val pollEpoch = mutationCounter.get()
        val lanRes = localOtaClient.getLocalRelayStates(lanHost)
        if (lanRes.isFailure) {
            if (_uiState.value.lanControlActive) {
                _uiState.update { it.copy(lanControlActive = false) }
            }
            return false
        }

        val map = lanRes.getOrDefault(emptyMap())
        val nowMs = System.currentTimeMillis()
        val latestEpoch = mutationCounter.get()
        val wasLanActive = _uiState.value.lanControlActive

        _uiState.update { state ->
            val updated = state.channels.map { ch ->
                val synced = map[ch.index]
                val protectLocal = pollEpoch < latestEpoch && nowMs < localOverrideUntilMs[ch.index]
                if (synced != null && !protectLocal && synced != ch.isOn) {
                    ch.copy(isOn = synced)
                } else {
                    ch
                }
            }
            state.copy(
                channels = updated,
                lanControlActive = true,
                cloudHardwareOnline = true,
                cloudConnectionState = ConnectionState.Connected("Wi-Fi Lokal ($lanHost)"),
                isSyncing = false
            )
        }
        if (showFeedback || !wasLanActive) {
            appendLog(LogDirection.SYS, "LAN", "Kontrol Wi-Fi lokal aktif ($lanHost)")
        }
        if (showFeedback) {
            _snackbarMessages.tryEmit("Terhubung langsung lewat Wi-Fi lokal ($lanHost)")
        }
        return true
    }

    private suspend fun syncBlynkCloudSuspend(
        hostOverride: String? = null,
        tokenOverride: String? = null,
        showFeedback: Boolean = false,
        checkHardwareOnline: Boolean = true
    ): Boolean {
        val host = hostOverride ?: _uiState.value.blynkHost
        val token = tokenOverride ?: _uiState.value.blynkToken
        if (token.isBlank()) {
            if (syncLocalLanSuspend(showFeedback = showFeedback)) {
                return true
            }
            _uiState.update {
                it.copy(
                    cloudConnectionState = ConnectionState.Disconnected,
                    cloudHardwareOnline = null,
                    lanControlActive = false,
                    isSyncing = false
                )
            }
            if (showFeedback) {
                _snackbarMessages.tryEmit("Masukkan 32 karakter Kunci Akses Blynk terlebih dahulu")
            }
            return false
        }

        val pollEpoch = mutationCounter.get()
        if (showFeedback) {
            _uiState.update { it.copy(isSyncing = true) }
        }
        if (_uiState.value.cloudConnectionState !is ConnectionState.Connected) {
            _uiState.update { it.copy(cloudConnectionState = ConnectionState.Connecting(host)) }
        }

        val (onlineRes, statesRes) = coroutineScope {
            val statesDeferred = async { blynkClient.getAllRelayStates(host, token) }
            val onlineDeferred = if (checkHardwareOnline || _uiState.value.cloudHardwareOnline == null) {
                async { blynkClient.isHardwareConnected(host, token) }
            } else {
                null
            }
            val states = statesDeferred.await()
            val online = onlineDeferred?.await()
            online to states
        }

        val onlineOk = onlineRes == null || onlineRes.isSuccess
        if (onlineOk && statesRes.isSuccess) {
            val hwOnline = onlineRes?.getOrDefault(false) ?: _uiState.value.cloudHardwareOnline ?: true
            if (!hwOnline && syncLocalLanSuspend(showFeedback = showFeedback)) {
                return true
            }
            val map = statesRes.getOrDefault(emptyMap())
            val nowMs = System.currentTimeMillis()
            val latestEpoch = mutationCounter.get()

            var anyChannelChanged = false
            val previousConnection = _uiState.value.cloudConnectionState
            val previousHwOnline = _uiState.value.cloudHardwareOnline

            _uiState.update { state ->
                val updated = state.channels.map { ch ->
                    val synced = map[ch.index]
                    val protectLocal = pollEpoch < latestEpoch && nowMs < localOverrideUntilMs[ch.index]
                    if (synced != null && !protectLocal && synced != ch.isOn) {
                        anyChannelChanged = true
                        ch.copy(isOn = synced)
                    } else {
                        ch
                    }
                }
                val statusLabel = if (hwOnline) "Perangkat Terhubung ($host)" else "Layanan Aktif • Perangkat Terputus"
                val nextConn = ConnectionState.Connected(statusLabel)
                if (!anyChannelChanged &&
                    previousHwOnline == hwOnline &&
                    previousConnection == nextConn &&
                    !state.lanControlActive &&
                    !state.isSyncing
                ) {
                    state
                } else {
                    state.copy(
                        channels = updated,
                        cloudHardwareOnline = hwOnline,
                        lanControlActive = false,
                        cloudConnectionState = nextConn,
                        isSyncing = false
                    )
                }
            }

            if (showFeedback || anyChannelChanged || previousConnection !is ConnectionState.Connected) {
                appendLog(
                    LogDirection.RX,
                    "BLYNK",
                    "Sinkron saklar (${map.count { it.value }} nyala • ${if (hwOnline) "perangkat aktif" else "perangkat nonaktif"})"
                )
            }
            if (showFeedback) {
                val msg = if (hwOnline) "Terhubung ke Blynk (Perangkat Aktif)"
                else "Layanan Blynk aktif, tetapi perangkat belum terhubung"
                _snackbarMessages.tryEmit(msg)
            }
            return true
        } else {
            if (syncLocalLanSuspend(showFeedback = showFeedback)) {
                return true
            }
            val errMsg = onlineRes?.exceptionOrNull()?.message
                ?: statesRes.exceptionOrNull()?.message
                ?: "Gagal terhubung ke layanan Blynk"
            _uiState.update {
                it.copy(
                    cloudConnectionState = ConnectionState.Error(errMsg),
                    cloudHardwareOnline = null,
                    lanControlActive = false,
                    isSyncing = false
                )
            }
            appendLog(LogDirection.ERR, "BLYNK", errMsg)
            if (showFeedback) {
                _snackbarMessages.tryEmit(errMsg)
            }
            return false
        }
    }

    private fun restartCloudPolling() {
        stopCloudPolling()
        val token = _uiState.value.blynkToken
        val canTryLan = _uiState.value.otaHost.isNotBlank() && localOtaClient.isDeviceOnWifi(getApplication())
        if (token.isBlank() && !canTryLan) {
            _uiState.update {
                it.copy(
                    cloudConnectionState = ConnectionState.Disconnected,
                    cloudHardwareOnline = null,
                    lanControlActive = false
                )
            }
            return
        }
        if (!isAppInForeground) return

        cloudPollJob = viewModelScope.launch {
            var tick = 0
            var consecutiveFailures = 0
            while (isActive) {
                if (!_uiState.value.isSequencing) {
                    val ok = syncBlynkCloudSuspend(
                        showFeedback = false,
                        checkHardwareOnline = (tick % 3 == 0)
                    )
                    consecutiveFailures = if (ok) 0 else (consecutiveFailures + 1).coerceAtMost(3)
                    tick++
                }
                val delayMs = when (consecutiveFailures) {
                    0 -> 2_500L
                    1 -> 5_000L
                    2 -> 10_000L
                    else -> 15_000L
                }
                delay(delayMs)
            }
        }
    }

    private fun stopCloudPolling() {
        cloudPollJob?.cancel()
        cloudPollJob = null
        if (_uiState.value.lanControlActive) {
            _uiState.update { it.copy(lanControlActive = false) }
        }
    }

    // ==================== RELAY COMMANDS (HYBRID) ====================

    fun toggleRelay(index: Int) {
        val state = _uiState.value
        val channel = state.channels.getOrNull(index) ?: return
        if (state.isSequencing) {
            _snackbarMessages.tryEmit("Sedang memproses saklar secara bertahap…")
            return
        }
        val targetOn = !channel.isOn

        if (state.controlMode == ControlMode.BLUETOOTH && state.btConnectionState !is ConnectionState.Connected) {
            _snackbarMessages.tryEmit("Hubungkan perangkat Bluetooth terlebih dahulu di menu Koneksi")
            return
        }
        if (state.controlMode == ControlMode.CLOUD && !state.lanControlActive && state.blynkToken.isBlank()) {
            _snackbarMessages.tryEmit("Masukkan Kunci Akses Blynk terlebih dahulu di menu Koneksi")
            return
        }
        if (state.controlMode == ControlMode.CLOUD && !state.lanControlActive && state.cloudHardwareOnline == false) {
            _snackbarMessages.tryEmit("Perangkat di rumah sedang offline. Periksa listrik atau Wi-Fi alat.")
            return
        }

        viewModelScope.launch {
            sendSingleRelayCommand(index, targetOn)
        }
    }

    private suspend fun sendRelayForDevice(deviceId: String, index: Int, targetOn: Boolean): Boolean {
        val device = _uiState.value.devices.firstOrNull { it.id == deviceId } ?: return false
        val token = device.blynkToken.trim()
        if (token.isNotEmpty() && blynkClient.setRelay(device.blynkHost, token, index, targetOn).isSuccess) {
            return true
        }
        val lanHost = device.otaHost.trim()
        if (lanHost.isNotEmpty() && localOtaClient.isDeviceOnWifi(getApplication())) {
            return localOtaClient.setLocalRelay(lanHost, index, targetOn, device.otaToken).isSuccess
        }
        return false
    }

    private suspend fun sendSingleRelayCommand(index: Int, targetOn: Boolean): Boolean {
        val state = _uiState.value
        val channel = state.channels.getOrNull(index) ?: return false
        val previousOn = channel.isOn

        return when (state.controlMode) {
            ControlMode.BLUETOOTH -> {
                if (state.btConnectionState !is ConnectionState.Connected) return false
                // Optimistic instant UI feedback; ESP32 S,<idx>,<0|1> confirms authoritatively
                mutationCounter.incrementAndGet()
                localOverrideUntilMs[index] = System.currentTimeMillis() + 1800L
                markPendingChannel(index)
                updateChannelState(index, targetOn)

                val sent = sendBtCommand(BtCommand.SetRelay(index, targetOn))
                if (!sent) {
                    localOverrideUntilMs[index] = 0L
                    clearPendingChannel(index)
                    updateChannelState(index, previousOn)
                } else {
                    // Safety fallback clear if notification packet is lost
                    viewModelScope.launch {
                        delay(1_200L)
                        clearPendingChannel(index)
                    }
                }
                sent
            }
            ControlMode.CLOUD -> {
                if (!state.lanControlActive && state.blynkToken.isBlank()) return false
                // Optimistic instant UI feedback + guard against stale in-flight poll overwrite
                mutationCounter.incrementAndGet()
                localOverrideUntilMs[index] = System.currentTimeMillis() + 2500L
                markPendingChannel(index)
                updateChannelState(index, targetOn)

                try {
                    if (state.lanControlActive && state.otaHost.isNotBlank()) {
                        appendLog(LogDirection.TX, "LAN", "POST /relay ch=$index on=$targetOn")
                        val lanRes = localOtaClient.setLocalRelay(state.otaHost, index, targetOn, state.otaToken)
                        if (lanRes.isSuccess) {
                            mutationCounter.incrementAndGet()
                            localOverrideUntilMs[index] = System.currentTimeMillis() + 1400L
                            return true
                        }
                        if (state.blynkToken.isBlank()) {
                            localOverrideUntilMs[index] = 0L
                            updateChannelState(index, previousOn)
                            val err = lanRes.exceptionOrNull()?.message ?: "Gagal mengubah saklar lewat Wi-Fi lokal"
                            appendLog(LogDirection.ERR, "LAN", err)
                            _snackbarMessages.tryEmit(err)
                            return false
                        }
                    }

                    appendLog(
                        LogDirection.TX,
                        "BLYNK",
                        "GET /update?${channel.virtualPinLabel.lowercase()}=${if (targetOn) 1 else 0}"
                    )
                    val res = blynkClient.setRelay(state.blynkHost, state.blynkToken, index, targetOn)
                    if (res.isSuccess) {
                        mutationCounter.incrementAndGet()
                        localOverrideUntilMs[index] = System.currentTimeMillis() + 1400L
                        true
                    } else {
                        localOverrideUntilMs[index] = 0L
                        updateChannelState(index, previousOn)
                        val err = res.exceptionOrNull()?.message ?: "Gagal mengubah saklar lewat Blynk"
                        appendLog(LogDirection.ERR, "BLYNK", err)
                        _snackbarMessages.tryEmit(err)
                        false
                    }
                } finally {
                    clearPendingChannel(index)
                }
            }
        }
    }

    fun setAllRelays(turnOn: Boolean) {
        val state = _uiState.value
        if (state.isSequencing) return

        when (state.controlMode) {
            ControlMode.BLUETOOTH -> {
                if (state.btConnectionState !is ConnectionState.Connected) {
                    _snackbarMessages.tryEmit("Hubungkan perangkat Bluetooth di menu Koneksi dulu")
                    return
                }
                val cmd = if (turnOn) BtCommand.AllOn else BtCommand.AllOff
                viewModelScope.launch {
                    val sent = sendBtCommand(cmd)
                    if (sent) {
                        triggerSequencingIndicator(followUpBtSync = true)
                    }
                }
            }
            ControlMode.CLOUD -> {
                if (!state.lanControlActive && state.blynkToken.isBlank()) {
                    _snackbarMessages.tryEmit("Atur Kunci Akses Blynk di menu Koneksi terlebih dahulu")
                    return
                }
                if (!state.lanControlActive && state.cloudHardwareOnline == false) {
                    _snackbarMessages.tryEmit("Perangkat di rumah sedang offline. Periksa listrik atau Wi-Fi alat.")
                    return
                }
                if (state.lanControlActive && state.otaHost.isNotBlank()) {
                    val actionLabel = if (turnOn) "Nyalakan Semua" else "Matikan Semua"
                    viewModelScope.launch {
                        _uiState.update { it.copy(isSequencing = true) }
                        mutationCounter.incrementAndGet()
                        appendLog(LogDirection.TX, "LAN", "POST /all on=$turnOn ($actionLabel)")
                        val res = localOtaClient.setAllLocalRelays(state.otaHost, turnOn, state.otaToken)
                        if (res.isSuccess) {
                            for (step in 0 until 4) {
                                delay(if (step == 0) 350L else 480L)
                                val snap = localOtaClient.getLocalRelayStates(state.otaHost).getOrNull() ?: continue
                                _uiState.update { current ->
                                    current.copy(
                                        channels = current.channels.map { ch ->
                                            val synced = snap[ch.index]
                                            if (synced != null) ch.copy(isOn = synced) else ch
                                        }
                                    )
                                }
                                if (snap.size == FirmwareSpec.RELAY_COUNT && snap.values.all { it == turnOn }) break
                            }
                        } else {
                            val err = res.exceptionOrNull()?.message ?: "Gagal menjalankan $actionLabel via Wi-Fi lokal"
                            appendLog(LogDirection.ERR, "LAN", err)
                            _snackbarMessages.tryEmit(err)
                        }
                        _uiState.update { it.copy(isSequencing = false) }
                    }
                    return
                }
                val vPin = if (turnOn) FirmwareSpec.VPIN_ALL_ON else FirmwareSpec.VPIN_ALL_OFF
                val actionLabel = if (turnOn) "Nyalakan Semua" else "Matikan Semua"
                viewModelScope.launch {
                    _uiState.update { it.copy(isSequencing = true) }
                    mutationCounter.incrementAndGet()
                    appendLog(LogDirection.TX, "BLYNK", "V$vPin ($actionLabel)")

                    val pulseRes = blynkClient.pulseVirtualPin(state.blynkHost, state.blynkToken, vPin)
                    var needFallback = pulseRes.isFailure

                    if (pulseRes.isSuccess) {
                        // Stream live status updates while ESP32 executes 8 x 200ms sequence
                        var lastMap: Map<Int, Boolean> = emptyMap()
                        for (step in 0 until 4) {
                            delay(if (step == 0) 350L else 480L)
                            val verifyRes = blynkClient.getAllRelayStates(state.blynkHost, state.blynkToken)
                            if (verifyRes.isSuccess) {
                                lastMap = verifyRes.getOrDefault(emptyMap())
                                _uiState.update { current ->
                                    current.copy(
                                        channels = current.channels.map { ch ->
                                            val synced = lastMap[ch.index]
                                            if (synced != null) ch.copy(isOn = synced) else ch
                                        }
                                    )
                                }
                                if (lastMap.size == FirmwareSpec.RELAY_COUNT &&
                                    lastMap.values.all { it == turnOn }
                                ) {
                                    break
                                }
                            }
                        }
                        val allMatched = lastMap.size == FirmwareSpec.RELAY_COUNT &&
                            lastMap.values.all { it == turnOn }
                        if (!allMatched) {
                            needFallback = true
                        }
                    } else {
                        appendLog(
                            LogDirection.ERR,
                            "BLYNK",
                            "Perintah utama belum merespons (${pulseRes.exceptionOrNull()?.message ?: "gangguan"}), menjalankan cadangan"
                        )
                    }

                    if (needFallback) {
                        appendLog(LogDirection.SYS, "BLYNK", "Menjalankan bertahap ($actionLabel)")
                        var failures = 0
                        for (idx in 0 until FirmwareSpec.RELAY_COUNT) {
                            val current = _uiState.value.channels.getOrNull(idx) ?: continue
                            if (current.isOn == turnOn) continue
                            val ok = sendSingleRelayCommand(idx, turnOn)
                            if (!ok) failures++
                            delay(FirmwareSpec.SEQ_DELAY_MS + 20L)
                        }
                        if (failures > 0) {
                            _snackbarMessages.tryEmit("$actionLabel selesai dengan $failures saklar gagal")
                        }
                    }

                    _uiState.update { it.copy(isSequencing = false) }
                }
            }
        }
    }

    fun syncRelaysNow() {
        val state = _uiState.value
        when (state.controlMode) {
            ControlMode.BLUETOOTH -> {
                if (state.btConnectionState !is ConnectionState.Connected) {
                    _snackbarMessages.tryEmit("Bluetooth belum terhubung")
                    return
                }
                viewModelScope.launch {
                    sendBtCommand(BtCommand.RefreshStatus)
                }
            }
            ControlMode.CLOUD -> {
                testAndSyncBlynkCloud(showFeedback = true)
            }
        }
    }

    fun rebootDeviceFromDiagnostics() {
        val state = _uiState.value
        if (state.isSystemActionRunning ||
            state.isSequencing ||
            state.otaState is OtaUpdateState.Uploading ||
            state.otaState is OtaUpdateState.Verifying
        ) return

        viewModelScope.launch {
            _uiState.update { it.copy(isSystemActionRunning = true) }
            try {
                // 1. Prefer direct local Wi-Fi POST /reboot on FW v2.3.11+
                val detectedFw = state.detectedFirmwareVersion
                val supportsLocalReboot = detectedFw.isNullOrBlank() ||
                    !firmwareUpdateClient.isNewerVersion("2.3.11", detectedFw)
                if (state.otaHost.isNotBlank() && supportsLocalReboot) {
                    val wifiRes = firmwareOtaController.tryRebootViaLocalWifi()
                    if (wifiRes.isSuccess) return@launch
                }

                // 2. Fallback to Bluetooth Classic 'X' (works on FW v2.3.8+)
                if (state.btConnectionState is ConnectionState.Connected) {
                    val ok = sendTwoStepBtSystemCommand(
                        command = BtCommand.Reboot,
                        successLog = "Perintah mulai ulang perangkat dikirim",
                        successSnackbar = "Perangkat sedang memulai ulang lewat Bluetooth…"
                    )
                    if (ok) {
                        scheduleOtaRefreshAfterReboot()
                        return@launch
                    }
                }

                // 3. Fallback to Blynk Cloud V11 (works on FW v2.3.8+)
                if (state.blynkToken.isNotBlank()) {
                    val ok = sendTwoStepBlynkSystemCommand(
                        host = state.blynkHost,
                        token = state.blynkToken,
                        vPin = FirmwareSpec.VPIN_REBOOT,
                        startLog = "Mengirim perintah mulai ulang perangkat",
                        successLog = "Perintah mulai ulang perangkat dikonfirmasi",
                        successSnackbar = "Perangkat sedang memulai ulang lewat Blynk…",
                        failureFallback = "Mulai ulang lewat Blynk gagal"
                    )
                    if (ok) {
                        scheduleOtaRefreshAfterReboot()
                    }
                    return@launch
                }

                _snackbarMessages.tryEmit("Hubungkan Wi-Fi lokal, Bluetooth, atau Blynk terlebih dahulu untuk memulai ulang alat")
            } finally {
                _uiState.update { it.copy(isSystemActionRunning = false) }
            }
        }
    }

    private fun scheduleOtaRefreshAfterReboot() {
        val host = _uiState.value.otaHost.trim()
        if (host.isBlank()) return
        viewModelScope.launch {
            delay(9_000L)
            firmwareOtaController.checkDevice(hostOverride = host, allowAutoRediscover = false)
        }
    }

    fun requestEsp32Reboot() {
        val state = _uiState.value
        if (state.isSystemActionRunning || state.isSequencing) return

        when (state.controlMode) {
            ControlMode.BLUETOOTH -> {
                if (state.btConnectionState !is ConnectionState.Connected) {
                    if (state.otaHost.isNotBlank()) {
                        rebootDeviceFromDiagnostics()
                    } else {
                        _snackbarMessages.tryEmit("Hubungkan BT terlebih dahulu untuk memulai ulang perangkat")
                    }
                    return
                }
                launchSystemAction {
                    sendTwoStepBtSystemCommand(
                        command = BtCommand.Reboot,
                        successLog = "Perintah mulai ulang perangkat dikirim",
                        successSnackbar = "Perangkat sedang memulai ulang…"
                    )
                }
            }
            ControlMode.CLOUD -> {
                if (state.blynkToken.isBlank()) {
                    if (state.otaHost.isNotBlank()) {
                        rebootDeviceFromDiagnostics()
                    } else {
                        _snackbarMessages.tryEmit("Atur Kunci Akses Blynk terlebih dahulu")
                    }
                    return
                }
                launchSystemAction {
                    sendTwoStepBlynkSystemCommand(
                        host = state.blynkHost,
                        token = state.blynkToken,
                        vPin = FirmwareSpec.VPIN_REBOOT,
                        startLog = "Mengirim perintah mulai ulang perangkat",
                        successLog = "Perintah mulai ulang perangkat dikonfirmasi",
                        successSnackbar = "Perangkat sedang memulai ulang lewat Blynk…",
                        failureFallback = "Mulai ulang lewat Blynk gagal"
                    )
                }
            }
        }
    }

    fun requestEsp32WifiSetup() {
        val state = _uiState.value
        if (state.isSystemActionRunning || state.isSequencing) return

        val apOpenedMsg = "Perangkat membuka jaringan ${FirmwareSpec.AP_SSID}. Hubungkan ponsel ke Wi-Fi ${FirmwareSpec.AP_SSID}."
        when (state.controlMode) {
            ControlMode.BLUETOOTH -> {
                if (state.btConnectionState !is ConnectionState.Connected) {
                    _snackbarMessages.tryEmit("Hubungkan BT terlebih dahulu untuk membuka atur Wi-Fi ${FirmwareSpec.AP_SSID}")
                    return
                }
                launchSystemAction {
                    sendTwoStepBtSystemCommand(
                        command = BtCommand.WifiSetup,
                        successLog = "Perangkat membuka jaringan ${FirmwareSpec.AP_SSID}",
                        successSnackbar = apOpenedMsg
                    )
                }
            }
            ControlMode.CLOUD -> {
                if (state.blynkToken.isBlank()) {
                    _snackbarMessages.tryEmit("Atur Kunci Akses Blynk terlebih dahulu untuk membuka ${FirmwareSpec.AP_SSID}")
                    return
                }
                launchSystemAction {
                    sendTwoStepBlynkSystemCommand(
                        host = state.blynkHost,
                        token = state.blynkToken,
                        vPin = FirmwareSpec.VPIN_WIFI_SETUP,
                        startLog = "Mengirim perintah atur ulang Wi-Fi",
                        successLog = "Perangkat membuka jaringan ${FirmwareSpec.AP_SSID}",
                        successSnackbar = apOpenedMsg,
                        failureFallback = "Perintah penyiapan Wi-Fi lewat Blynk gagal"
                    )
                }
            }
        }
    }

    private fun launchSystemAction(block: suspend () -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(isSystemActionRunning = true) }
            try {
                block()
            } finally {
                _uiState.update { it.copy(isSystemActionRunning = false) }
            }
        }
    }

    private suspend fun sendTwoStepBtSystemCommand(
        command: BtCommand,
        successLog: String,
        successSnackbar: String
    ): Boolean {
        val firstOk = sendBtCommand(command)
        if (!firstOk) return false
        // Automatically send 2nd confirmation byte within firmware's 5s safety window
        delay(450L)
        if (_uiState.value.btConnectionState is ConnectionState.Connected) {
            btManager.sendTypedCommand(command)
        }
        appendLog(LogDirection.SYS, "BT", successLog)
        _snackbarMessages.tryEmit(successSnackbar)
        return true
    }

    private suspend fun sendTwoStepBlynkSystemCommand(
        host: String,
        token: String,
        vPin: Int,
        startLog: String,
        successLog: String,
        successSnackbar: String,
        failureFallback: String
    ): Boolean {
        appendLog(LogDirection.TX, "BLYNK", startLog)
        val firstRes = blynkClient.pulseVirtualPin(host, token, vPin)
        if (firstRes.isFailure) {
            val errMsg = firstRes.exceptionOrNull()?.message ?: failureFallback
            appendLog(LogDirection.ERR, "BLYNK", errMsg)
            _snackbarMessages.tryEmit(errMsg)
            return false
        }
        delay(350L)
        val secondRes = blynkClient.pulseVirtualPin(host, token, vPin, skipPreLow = true)
        return secondRes.fold(
            onSuccess = {
                appendLog(LogDirection.SYS, "BLYNK", successLog)
                _snackbarMessages.tryEmit(successSnackbar)
                true
            },
            onFailure = { err ->
                val errMsg = err.message ?: failureFallback
                appendLog(LogDirection.ERR, "BLYNK", errMsg)
                _snackbarMessages.tryEmit(errMsg)
                false
            }
        )
    }

    // ==================== AP PROVISIONING (192.168.4.1) ====================

    fun scanApWifiNetworks() = apProvisioningController.scanWifiNetworks()

    fun submitApProvisioning(ssid: String, password: String, blynkToken: String) =
        apProvisioningController.submitProvisioning(ssid, password, blynkToken)

    fun resetApProvisioningState() = apProvisioningController.resetState()

    // ==================== LOCAL WIFI OTA & CLOUD FIRMWARE UPDATE ====================

    fun discoverLocalOtaDevice() = firmwareOtaController.discoverDevice()

    fun checkLocalOtaDevice(
        hostOverride: String? = null,
        allowAutoRediscover: Boolean = true
    ) = firmwareOtaController.checkDevice(hostOverride, allowAutoRediscover)

    fun uploadLocalOtaFirmware(
        hostOrIp: String,
        fileName: String,
        bytes: ByteArray,
        otaToken: String = ""
    ) = firmwareOtaController.uploadFirmware(hostOrIp, fileName, bytes, otaToken)

    fun resetLocalOtaState() = firmwareOtaController.resetState()

    fun checkCloudFirmwareUpdate() = firmwareOtaController.checkCloudFirmware()

    fun downloadAndFlashCloudFirmware(
        hostOrIp: String,
        release: FirmwareReleaseInfo,
        otaToken: String = ""
    ) = firmwareOtaController.downloadAndFlashCloudFirmware(hostOrIp, release, otaToken)

    // ==================== ANDROID APP UPDATE (GITHUB RELEASES) ====================

    fun checkForAppUpdate(manual: Boolean = true) = appUpdateController.checkForUpdate(manual)

    fun downloadAndInstallAppUpdate(release: AppReleaseInfo) = appUpdateController.downloadAndInstall(release)

    fun installDownloadedApk(apkPath: String) = appUpdateController.installDownloadedApk(apkPath)

    // ==================== HELPERS ====================

    private suspend fun sendBtCommand(command: BtCommand): Boolean {
        val wireChar = BtProtocolCodec.encode(command)
        appendLog(LogDirection.TX, "BT", wireChar.toString())
        val result = btManager.sendTypedCommand(command)
        if (result.isFailure) {
            val msg = result.exceptionOrNull()?.message ?: "Gagal mengirim perintah Bluetooth"
            appendLog(LogDirection.ERR, "BT", msg)
            _snackbarMessages.tryEmit(msg)
            return false
        }
        return true
    }

    private fun markPendingChannel(index: Int) {
        _uiState.update { state ->
            if (index in state.pendingRelayChannels) state
            else state.copy(pendingRelayChannels = state.pendingRelayChannels + index)
        }
    }

    private fun clearPendingChannel(index: Int) {
        _uiState.update { state ->
            if (index !in state.pendingRelayChannels) state
            else state.copy(pendingRelayChannels = state.pendingRelayChannels - index)
        }
    }

    private fun updateChannelState(index: Int, isOn: Boolean) {
        if (index !in 0 until FirmwareSpec.RELAY_COUNT) return
        _uiState.update { state ->
            val updated = state.channels.map { ch ->
                if (ch.index == index) ch.copy(isOn = isOn) else ch
            }
            state.copy(channels = updated)
        }
    }

    private fun triggerSequencingIndicator(followUpBtSync: Boolean) {
        sequencingIndicatorJob?.cancel()
        sequencingIndicatorJob = viewModelScope.launch {
            _uiState.update { it.copy(isSequencing = true) }
            delay(FirmwareSpec.RELAY_COUNT * FirmwareSpec.SEQ_DELAY_MS + 350L)
            _uiState.update { it.copy(isSequencing = false) }
            if (followUpBtSync &&
                _uiState.value.controlMode == ControlMode.BLUETOOTH &&
                _uiState.value.btConnectionState is ConnectionState.Connected
            ) {
                btManager.sendTypedCommand(BtCommand.RefreshStatus)
            }
        }
    }

    fun clearConsoleLogs() {
        _uiState.update { it.copy(consoleLogs = emptyList()) }
    }

    private fun appendLog(direction: LogDirection, transport: String, message: String) {
        val timestamp = synchronized(timeFormatter) { timeFormatter.format(Date()) }
        val entry = ConsoleLogEntry(
            id = logIdCounter.getAndIncrement(),
            timestamp = timestamp,
            direction = direction,
            transport = transport,
            message = message
        )
        _uiState.update { state ->
            val next = (state.consoleLogs + entry).takeLast(60)
            state.copy(consoleLogs = next)
        }
    }

    override fun onCleared() {
        super.onCleared()
        autoConnectJob?.cancel()
        autoFallbackJob?.cancel()
        stopBtReturnProbe()
        stopCloudPolling()
        automationController.clearTimers()
        btManager.release()
    }
}
