package id.sarama.smartiot.viewmodel

import android.app.Application
import android.content.pm.PackageManager
import android.os.Build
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
import id.sarama.smartiot.data.InstallLaunchResult
import id.sarama.smartiot.data.LocalOtaClient
import id.sarama.smartiot.data.SettingsRepository
import id.sarama.smartiot.model.ApProvisioningState
import id.sarama.smartiot.model.AppReleaseInfo
import id.sarama.smartiot.model.AppUpdateState
import java.io.File
import id.sarama.smartiot.model.BluetoothDeviceInfo
import id.sarama.smartiot.model.BtProtocolEvent
import id.sarama.smartiot.model.ChannelTimer
import id.sarama.smartiot.model.ConnectionState
import id.sarama.smartiot.model.ConsoleLogEntry
import id.sarama.smartiot.model.ControlMode
import id.sarama.smartiot.model.DailySchedule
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

    private val logIdCounter = AtomicLong(1L)
    private val timeFormatter = SimpleDateFormat("HH:mm:ss", Locale.US)

    private var cloudPollJob: Job? = null
    private var sequencingIndicatorJob: Job? = null
    private var autoConnectJob: Job? = null
    private var autoFallbackJob: Job? = null
    private var btReturnProbeJob: Job? = null
    private val timerJobs = mutableMapOf<Int, Job>()
    private val lastScheduleTriggerMinute = mutableMapOf<String, String>()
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
            "Konsol ${FirmwareSpec.PROJECT_NAME} siap (${FirmwareSpec.DEVICE_ID} v${FirmwareSpec.DEFAULT_FW_VERSION})"
        )
        checkForAppUpdate(manual = false)
        startDailyScheduleChecker()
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

        val refreshedPaired = if (_uiState.value.hasBtPermission && _uiState.value.isBluetoothEnabled) {
            btManager.getPairedDevices(prefs.lastBtAddress)
        } else {
            _uiState.value.pairedDevices
        }

        _uiState.update { state ->
            val updatedChannels = state.channels.mapIndexed { idx, existing ->
                val cfg = prefs.channelConfigs.getOrNull(idx)
                if (cfg != null) {
                    existing.copy(name = cfg.name, iconType = cfg.iconType, room = cfg.room)
                } else {
                    existing
                }
            }
            state.copy(
                controlMode = prefs.controlMode,
                themeMode = prefs.themeMode,
                smartAutoSwitch = prefs.smartAutoSwitch,
                blynkToken = prefs.blynkToken,
                blynkHost = prefs.blynkHost,
                lastBtAddress = prefs.lastBtAddress,
                lastBtName = prefs.lastBtName,
                otaHost = prefs.lastOtaHost,
                pairedDevices = refreshedPaired,
                channels = updatedChannels,
                scenes = prefs.scenes,
                dailySchedules = prefs.dailySchedules
            )
        }

        DailyScheduleAlarmScheduler.syncAlarms(getApplication(), prefs.dailySchedules)

        if (prefs.controlMode == ControlMode.CLOUD) {
            if (previousMode != ControlMode.CLOUD ||
                previousToken != prefs.blynkToken ||
                previousHost != prefs.blynkHost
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
                        // Sync phone clock to ESP32 over BT as fallback for offline schedules (WIB)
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
                        }
                        updateChannelState(event.index, event.isOn)
                    }
                    is BtProtocolEvent.FirmwareVersion -> {
                        _uiState.update { it.copy(detectedFirmwareVersion = event.version) }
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
                    if (state.blynkToken.isNotBlank()) {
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
        }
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
        autoConnectJob = viewModelScope.launch {
            appendLog(LogDirection.SYS, "BT", "Menghubungkan otomatis ke $targetName…")
            btManager.connect(
                address = targetAddr,
                displayName = targetName,
                autoSyncOnConnect = true,
                retryOnFailure = true
            )
        }
    }

    fun setControlMode(mode: ControlMode) {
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
            if (mode == ControlMode.BLUETOOTH) {
                refreshBluetoothEnvironment()
                if (_uiState.value.btConnectionState is ConnectionState.Connected) {
                    btManager.sendTypedCommand(BtCommand.RefreshStatus)
                }
            }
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
                val st = _uiState.value
                if (st.controlMode == ControlMode.BLUETOOTH &&
                    st.btConnectionState !is ConnectionState.Connected &&
                    st.blynkToken.isNotBlank()
                ) {
                    scheduleAutoFallbackToCloud(delayMs = 1_500L)
                } else if (st.controlMode == ControlMode.CLOUD &&
                    st.lastBtAddress.isNotBlank() &&
                    st.isBluetoothEnabled &&
                    st.hasBtPermission
                ) {
                    startBtReturnProbe(immediateFirstAttempt = true)
                }
            } else {
                _snackbarMessages.tryEmit("Pindah Jalur Otomatis nonaktif")
            }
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
                if (cur.btConnectionState !is ConnectionState.Connected &&
                    cur.btConnectionState !is ConnectionState.Connecting
                ) {
                    val res = btManager.connect(
                        address = cur.lastBtAddress,
                        displayName = cur.lastBtName.ifBlank { cur.lastBtAddress },
                        autoSyncOnConnect = true,
                        retryOnFailure = false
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

    fun executeScene(scene: SmartScene) {
        val state = _uiState.value
        if (state.isSequencing) {
            _snackbarMessages.tryEmit("Sedang memproses saklar secara bertahap…")
            return
        }

        if (state.controlMode == ControlMode.BLUETOOTH && state.btConnectionState !is ConnectionState.Connected) {
            _snackbarMessages.tryEmit("Hubungkan perangkat Bluetooth di menu Koneksi terlebih dahulu")
            return
        }
        if (state.controlMode == ControlMode.CLOUD && state.blynkToken.isBlank()) {
            _snackbarMessages.tryEmit("Masukkan Kunci Akses Blynk di menu Koneksi terlebih dahulu")
            return
        }

        // If scene targets all 8 ON or all 8 OFF, leverage native firmware Z / z / V9 / V10
        if (scene.channelStates.size == FirmwareSpec.RELAY_COUNT) {
            if (scene.channelStates.values.all { it }) {
                setAllRelays(true)
                return
            }
            if (scene.channelStates.values.all { !it }) {
                setAllRelays(false)
                return
            }
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSequencing = true, activeSceneLabel = scene.name) }
            appendLog(LogDirection.SYS, "SKENARIO", "Menjalankan skenario \"${scene.name}\" (berurutan 220ms)")

            var failures = 0
            val orderedTargets = scene.channelStates.entries.sortedBy { it.key }

            for ((idx, targetOn) in orderedTargets) {
                if (idx !in 0 until FirmwareSpec.RELAY_COUNT) continue
                val current = _uiState.value.channels.getOrNull(idx) ?: continue
                if (current.isOn == targetOn) continue

                val ok = sendSingleRelayCommand(idx, targetOn)
                if (!ok) failures++
                // 220ms anti-inrush pacing aligned with firmware SEQ_DELAY = 200ms
                delay(FirmwareSpec.SEQ_DELAY_MS + 20L)
            }

            _uiState.update { it.copy(isSequencing = false, activeSceneLabel = null) }
            if (failures == 0) {
                _snackbarMessages.tryEmit("Skenario \"${scene.name}\" aktif")
            } else {
                _snackbarMessages.tryEmit("Skenario \"${scene.name}\" selesai dengan $failures gagal")
            }
        }
    }

    fun saveScene(scene: SmartScene) {
        viewModelScope.launch {
            val current = _uiState.value.scenes.toMutableList()
            val existingIdx = current.indexOfFirst { it.id == scene.id }
            if (existingIdx >= 0) {
                current[existingIdx] = scene
            } else {
                current.add(scene)
            }
            settingsRepository.saveScenes(current)
            _snackbarMessages.tryEmit("Skenario \"${scene.name}\" disimpan")
        }
    }

    fun deleteScene(sceneId: String) {
        viewModelScope.launch {
            val updated = _uiState.value.scenes.filterNot { it.id == sceneId }
            settingsRepository.saveScenes(updated)
            _snackbarMessages.tryEmit("Skenario dihapus")
        }
    }

    // ==================== PER-CHANNEL COUNTDOWN AUTO-TIMERS ====================

    fun setChannelTimer(channelIndex: Int, durationMinutes: Int, targetOn: Boolean) {
        if (channelIndex !in 0 until FirmwareSpec.RELAY_COUNT || durationMinutes <= 0) return
        val totalSeconds = durationMinutes * 60
        cancelChannelTimer(channelIndex, silent = true)

        val channelName = _uiState.value.channels.getOrNull(channelIndex)?.name ?: "Saklar ${channelIndex + 1}"
        val actionWord = if (targetOn) "Nyala" else "Mati"
        appendLog(LogDirection.SYS, "PEWAKTU", "$channelName -> Otomatis $actionWord dalam ${durationMinutes}m")
        _snackbarMessages.tryEmit("Pewaktu $channelName: Otomatis $actionWord dalam $durationMinutes menit")

        timerJobs[channelIndex] = viewModelScope.launch {
            for (secLeft in totalSeconds downTo 1) {
                _uiState.update { state ->
                    state.copy(
                        activeTimers = state.activeTimers + (
                            channelIndex to ChannelTimer(
                                channelIndex = channelIndex,
                                targetOn = targetOn,
                                remainingSeconds = secLeft
                            )
                            )
                    )
                }
                delay(1000L)
            }

            _uiState.update { state ->
                state.copy(activeTimers = state.activeTimers - channelIndex)
            }
            timerJobs.remove(channelIndex)

            val ok = sendSingleRelayCommand(channelIndex, targetOn)
            if (ok) {
                appendLog(LogDirection.SYS, "PEWAKTU", "Pewaktu selesai: $channelName -> $actionWord")
                _snackbarMessages.tryEmit("Pewaktu selesai: $channelName diatur $actionWord")
            } else {
                appendLog(LogDirection.ERR, "PEWAKTU", "Pewaktu $channelName gagal kirim (tidak terhubung)")
                _snackbarMessages.tryEmit("Pewaktu $channelName berakhir, tetapi perangkat tidak terhubung")
            }
        }
    }

    fun cancelChannelTimer(channelIndex: Int, silent: Boolean = false) {
        timerJobs.remove(channelIndex)?.cancel()
        _uiState.update { state ->
            state.copy(activeTimers = state.activeTimers - channelIndex)
        }
        if (!silent) {
            _snackbarMessages.tryEmit("Pewaktu Saklar ${channelIndex + 1} dibatalkan")
        }
    }

    // ==================== RECURRING DAILY SCHEDULES ====================

    fun saveDailySchedule(schedule: DailySchedule) {
        viewModelScope.launch {
            val current = _uiState.value.dailySchedules.toMutableList()
            val idx = current.indexOfFirst { it.id == schedule.id }
            if (idx >= 0) {
                current[idx] = schedule
            } else {
                current.add(schedule)
            }
            val sorted = current.sortedWith(compareBy({ it.hour }, { it.minute }, { it.channelIndex }))
            settingsRepository.saveDailySchedules(sorted)
            DailyScheduleAlarmScheduler.syncAlarms(getApplication(), sorted)
            lastScheduleTriggerMinute.remove(schedule.id)
            val actionWord = if (schedule.targetOn) "Nyala" else "Mati"
            val chName = _uiState.value.channels.getOrNull(schedule.channelIndex)?.name
                ?: "Saklar ${schedule.channelIndex + 1}"
            _snackbarMessages.tryEmit("Jadwal disimpan: $chName $actionWord pukul ${schedule.formattedTime}")
        }
    }

    fun toggleDailySchedule(scheduleId: String, enabled: Boolean) {
        viewModelScope.launch {
            val updated = _uiState.value.dailySchedules.map { item ->
                if (item.id == scheduleId) item.copy(enabled = enabled) else item
            }
            settingsRepository.saveDailySchedules(updated)
            DailyScheduleAlarmScheduler.syncAlarms(getApplication(), updated)
            if (enabled) lastScheduleTriggerMinute.remove(scheduleId)
        }
    }

    fun deleteDailySchedule(scheduleId: String) {
        viewModelScope.launch {
            val updated = _uiState.value.dailySchedules.filterNot { it.id == scheduleId }
            settingsRepository.saveDailySchedules(updated)
            DailyScheduleAlarmScheduler.syncAlarms(getApplication(), updated)
            lastScheduleTriggerMinute.remove(scheduleId)
            _snackbarMessages.tryEmit("Jadwal harian dihapus")
        }
    }

    fun syncSchedulesToDevice(otaToken: String = "") {
        viewModelScope.launch {
            val host = _uiState.value.otaHost.ifBlank { FirmwareSpec.DEFAULT_OTA_HOST }
            val schedules = _uiState.value.dailySchedules
            appendLog(LogDirection.TX, "SCHED", "POST http://$host/schedules (${schedules.size} jadwal)")
            val res = scheduleSyncClient.pushSchedules(
                hostOrIp = host,
                schedules = schedules,
                otaToken = otaToken
            )
            res.onSuccess { count ->
                val msg = "$count jadwal disinkronkan ke memori alat (WIB offline)"
                appendLog(LogDirection.SYS, "SCHED", msg)
                _snackbarMessages.tryEmit(msg)
            }.onFailure { err ->
                val msg = err.message ?: "Gagal mengirim jadwal ke alat"
                appendLog(LogDirection.ERR, "SCHED", msg)
                _snackbarMessages.tryEmit(msg)
            }
        }
    }

    private fun startDailyScheduleChecker() {
        viewModelScope.launch {
            while (isActive) {
                val cal = Calendar.getInstance()
                val year = cal.get(Calendar.YEAR)
                val dayOfYear = cal.get(Calendar.DAY_OF_YEAR)
                val hour = cal.get(Calendar.HOUR_OF_DAY)
                val minute = cal.get(Calendar.MINUTE)
                val calDay = cal.get(Calendar.DAY_OF_WEEK)
                val isoDay = if (calDay == Calendar.SUNDAY) 7 else calDay - 1
                val minuteKey = "$year-$dayOfYear-$hour-$minute"

                val due = _uiState.value.dailySchedules.filter { s ->
                    s.enabled &&
                        isoDay in s.daysOfWeek &&
                        s.hour == hour &&
                        s.minute == minute &&
                        lastScheduleTriggerMinute[s.id] != minuteKey
                }

                due.forEach { schedule ->
                    lastScheduleTriggerMinute[schedule.id] = minuteKey
                    if (!DailyScheduleAlarmScheduler.markTriggeredIfNew(getApplication(), schedule.id, minuteKey)) {
                        return@forEach
                    }
                    val chName = _uiState.value.channels.getOrNull(schedule.channelIndex)?.name
                        ?: "Saklar ${schedule.channelIndex + 1}"
                    val actionWord = if (schedule.targetOn) "Nyala" else "Mati"
                    val title = schedule.label.ifBlank { chName }
                    val ok = sendSingleRelayCommand(schedule.channelIndex, schedule.targetOn)
                    if (ok) {
                        appendLog(
                            LogDirection.SYS,
                            "JADWAL",
                            "$title (${schedule.formattedTime}) -> $chName $actionWord"
                        )
                        _snackbarMessages.tryEmit(
                            "Jadwal ${schedule.formattedTime}: $chName diatur $actionWord"
                        )
                    } else {
                        appendLog(
                            LogDirection.ERR,
                            "JADWAL",
                            "$title (${schedule.formattedTime}) gagal dikirim: alat tidak terhubung"
                        )
                        _snackbarMessages.tryEmit(
                            "Jadwal ${schedule.formattedTime} gagal: perangkat tidak terhubung"
                        )
                    }
                }

                delay(15_000L)
            }
        }
    }

    // ==================== BLUETOOTH ACTIONS ====================

    fun connectBluetoothDevice(device: BluetoothDeviceInfo) {
        userManuallyDisconnectedBt = false
        autoConnectJob?.cancel()
        btManager.stopScan()
        viewModelScope.launch {
            settingsRepository.saveLastBtDevice(device.address, device.name)
            val result = btManager.connect(
                address = device.address,
                displayName = device.name,
                preferredTransport = device.transportType
            )
            result.onSuccess {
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
                isSavedDevice = true
            )
        )
    }

    fun disconnectBluetooth() {
        userManuallyDisconnectedBt = true
        autoConnectJob?.cancel()
        viewModelScope.launch {
            btManager.disconnect()
            appendLog(LogDirection.SYS, "BT", "Koneksi Bluetooth diputus")
            _snackbarMessages.tryEmit("Bluetooth terputus")
        }
    }

    fun forgetSavedBluetoothDevice() {
        userManuallyDisconnectedBt = true
        autoConnectJob?.cancel()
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

    private suspend fun syncBlynkCloudSuspend(
        hostOverride: String? = null,
        tokenOverride: String? = null,
        showFeedback: Boolean = false,
        checkHardwareOnline: Boolean = true
    ): Boolean {
        val host = hostOverride ?: _uiState.value.blynkHost
        val token = tokenOverride ?: _uiState.value.blynkToken
        if (token.isBlank()) {
            _uiState.update {
                it.copy(
                    cloudConnectionState = ConnectionState.Disconnected,
                    cloudHardwareOnline = null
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
                    !state.isSyncing
                ) {
                    state
                } else {
                    state.copy(
                        channels = updated,
                        cloudHardwareOnline = hwOnline,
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
            val errMsg = onlineRes?.exceptionOrNull()?.message
                ?: statesRes.exceptionOrNull()?.message
                ?: "Gagal terhubung ke layanan Blynk"
            _uiState.update {
                it.copy(
                    cloudConnectionState = ConnectionState.Error(errMsg),
                    cloudHardwareOnline = null,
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
        if (token.isBlank()) {
            _uiState.update {
                it.copy(
                    cloudConnectionState = ConnectionState.Disconnected,
                    cloudHardwareOnline = null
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
        if (state.controlMode == ControlMode.CLOUD && state.blynkToken.isBlank()) {
            _snackbarMessages.tryEmit("Masukkan Kunci Akses Blynk terlebih dahulu di menu Koneksi")
            return
        }

        viewModelScope.launch {
            sendSingleRelayCommand(index, targetOn)
        }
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
                updateChannelState(index, targetOn)

                val sent = sendBtCommand(BtCommand.SetRelay(index, targetOn))
                if (!sent) {
                    localOverrideUntilMs[index] = 0L
                    updateChannelState(index, previousOn)
                }
                sent
            }
            ControlMode.CLOUD -> {
                if (state.blynkToken.isBlank()) return false
                // Optimistic instant UI feedback + guard against stale in-flight poll overwrite
                mutationCounter.incrementAndGet()
                localOverrideUntilMs[index] = System.currentTimeMillis() + 2500L
                updateChannelState(index, targetOn)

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
                if (state.blynkToken.isBlank()) {
                    _snackbarMessages.tryEmit("Atur Kunci Akses Blynk di menu Koneksi terlebih dahulu")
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

    fun requestEsp32Reboot() {
        val state = _uiState.value
        if (state.isSystemActionRunning || state.isSequencing) return

        when (state.controlMode) {
            ControlMode.BLUETOOTH -> {
                if (state.btConnectionState !is ConnectionState.Connected) {
                    _snackbarMessages.tryEmit("Hubungkan BT terlebih dahulu untuk memulai ulang perangkat")
                    return
                }
                viewModelScope.launch {
                    _uiState.update { it.copy(isSystemActionRunning = true) }
                    val firstOk = sendBtCommand(BtCommand.Reboot)
                    if (firstOk) {
                        // Automatically send 2nd confirmation byte within firmware's 5s safety window
                        delay(450L)
                        if (_uiState.value.btConnectionState is ConnectionState.Connected) {
                            btManager.sendTypedCommand(BtCommand.Reboot)
                        }
                        appendLog(LogDirection.SYS, "BT", "Perintah mulai ulang perangkat dikirim")
                        _snackbarMessages.tryEmit("Perangkat sedang memulai ulang…")
                    }
                    _uiState.update { it.copy(isSystemActionRunning = false) }
                }
            }
            ControlMode.CLOUD -> {
                if (state.blynkToken.isBlank()) {
                    _snackbarMessages.tryEmit("Atur Kunci Akses Blynk terlebih dahulu")
                    return
                }
                viewModelScope.launch {
                    _uiState.update { it.copy(isSystemActionRunning = true) }
                    appendLog(LogDirection.TX, "BLYNK", "Mengirim perintah mulai ulang perangkat")
                    val firstRes = blynkClient.pulseVirtualPin(
                        state.blynkHost,
                        state.blynkToken,
                        FirmwareSpec.VPIN_REBOOT
                    )
                    if (firstRes.isSuccess) {
                        delay(350L)
                        val secondRes = blynkClient.pulseVirtualPin(
                            state.blynkHost,
                            state.blynkToken,
                            FirmwareSpec.VPIN_REBOOT,
                            skipPreLow = true
                        )
                        secondRes.onSuccess {
                            appendLog(LogDirection.SYS, "BLYNK", "Perintah mulai ulang perangkat dikonfirmasi")
                            _snackbarMessages.tryEmit("Perangkat sedang memulai ulang lewat Blynk…")
                        }.onFailure { err ->
                            appendLog(LogDirection.ERR, "BLYNK", err.message ?: "Mulai ulang lewat Blynk gagal")
                            _snackbarMessages.tryEmit(err.message ?: "Mulai ulang lewat Blynk gagal")
                        }
                    } else {
                        val errMsg = firstRes.exceptionOrNull()?.message ?: "Mulai ulang lewat Blynk gagal"
                        appendLog(LogDirection.ERR, "BLYNK", errMsg)
                        _snackbarMessages.tryEmit(errMsg)
                    }
                    _uiState.update { it.copy(isSystemActionRunning = false) }
                }
            }
        }
    }

    fun requestEsp32WifiSetup() {
        val state = _uiState.value
        if (state.isSystemActionRunning || state.isSequencing) return

        when (state.controlMode) {
            ControlMode.BLUETOOTH -> {
                if (state.btConnectionState !is ConnectionState.Connected) {
                    _snackbarMessages.tryEmit("Hubungkan BT terlebih dahulu untuk membuka atur Wi-Fi ${FirmwareSpec.AP_SSID}")
                    return
                }
                viewModelScope.launch {
                    _uiState.update { it.copy(isSystemActionRunning = true) }
                    val firstOk = sendBtCommand(BtCommand.WifiSetup)
                    if (firstOk) {
                        // Automatically send 2nd confirmation byte within firmware's 5s safety window
                        delay(450L)
                        if (_uiState.value.btConnectionState is ConnectionState.Connected) {
                            btManager.sendTypedCommand(BtCommand.WifiSetup)
                        }
                        appendLog(LogDirection.SYS, "BT", "Perangkat membuka jaringan ${FirmwareSpec.AP_SSID}")
                        _snackbarMessages.tryEmit("Perangkat membuka jaringan ${FirmwareSpec.AP_SSID}. Hubungkan ponsel ke Wi-Fi ${FirmwareSpec.AP_SSID}.")
                    }
                    _uiState.update { it.copy(isSystemActionRunning = false) }
                }
            }
            ControlMode.CLOUD -> {
                if (state.blynkToken.isBlank()) {
                    _snackbarMessages.tryEmit("Atur Kunci Akses Blynk terlebih dahulu untuk membuka ${FirmwareSpec.AP_SSID}")
                    return
                }
                viewModelScope.launch {
                    _uiState.update { it.copy(isSystemActionRunning = true) }
                    appendLog(LogDirection.TX, "BLYNK", "Mengirim perintah atur ulang Wi-Fi")
                    val firstRes = blynkClient.pulseVirtualPin(
                        state.blynkHost,
                        state.blynkToken,
                        FirmwareSpec.VPIN_WIFI_SETUP
                    )
                    if (firstRes.isSuccess) {
                        delay(350L)
                        val secondRes = blynkClient.pulseVirtualPin(
                            state.blynkHost,
                            state.blynkToken,
                            FirmwareSpec.VPIN_WIFI_SETUP,
                            skipPreLow = true
                        )
                        secondRes.onSuccess {
                            appendLog(LogDirection.SYS, "BLYNK", "Perangkat membuka jaringan ${FirmwareSpec.AP_SSID}")
                            _snackbarMessages.tryEmit("Perangkat membuka jaringan ${FirmwareSpec.AP_SSID}. Hubungkan ponsel ke Wi-Fi ${FirmwareSpec.AP_SSID}.")
                        }.onFailure { err ->
                            appendLog(LogDirection.ERR, "BLYNK", err.message ?: "Perintah penyiapan Wi-Fi lewat Blynk gagal")
                            _snackbarMessages.tryEmit(err.message ?: "Perintah penyiapan Wi-Fi lewat Blynk gagal")
                        }
                    } else {
                        val errMsg = firstRes.exceptionOrNull()?.message ?: "Perintah penyiapan Wi-Fi lewat Blynk gagal"
                        appendLog(LogDirection.ERR, "BLYNK", errMsg)
                        _snackbarMessages.tryEmit(errMsg)
                    }
                    _uiState.update { it.copy(isSystemActionRunning = false) }
                }
            }
        }
    }

    // ==================== AP PROVISIONING (192.168.4.1) ====================

    fun scanApWifiNetworks() {
        viewModelScope.launch {
            _uiState.update { it.copy(apState = ApProvisioningState.Scanning) }
            appendLog(LogDirection.TX, "AP", "GET ${FirmwareSpec.AP_BASE_URL}/scan")
            val res = apClient.scanWifiNetworks()
            res.onSuccess { list ->
                _uiState.update { it.copy(apState = ApProvisioningState.Scanned(list)) }
                appendLog(LogDirection.RX, "AP", "Ditemukan ${list.size} jaringan Wi-Fi")
            }.onFailure { err ->
                val msg = err.message ?: "Gagal memindai Wi-Fi dari alat"
                _uiState.update { it.copy(apState = ApProvisioningState.Error(msg)) }
                appendLog(LogDirection.ERR, "AP", msg)
            }
        }
    }

    fun submitApProvisioning(ssid: String, password: String, blynkToken: String) {
        val cleanSsid = ssid.trim()
        val cleanToken = blynkToken.trim()
        if (cleanSsid.isEmpty()) {
            _uiState.update { it.copy(apState = ApProvisioningState.Error("Pilih atau ketik nama Wi-Fi rumah")) }
            return
        }
        if (cleanToken.length != 32) {
            _uiState.update {
                it.copy(apState = ApProvisioningState.Error("Kunci Akses Blynk harus tepat 32 karakter"))
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(apState = ApProvisioningState.Saving) }
            appendLog(LogDirection.TX, "AP", "POST ${FirmwareSpec.AP_BASE_URL}/save (ssid=$cleanSsid)")
            val res = apClient.saveConfiguration(cleanSsid, password, cleanToken)
            res.onSuccess {
                settingsRepository.saveBlynkConfig(_uiState.value.blynkHost, cleanToken)
                _uiState.update { it.copy(apState = ApProvisioningState.Saved) }
                appendLog(LogDirection.SYS, "AP", "Pengaturan tersimpan! Perangkat memulai ulang ke mode normal.")
                _snackbarMessages.tryEmit("Pengaturan tersimpan! Hubungkan kembali ponsel ke Wi-Fi rumah.")
            }.onFailure { err ->
                val msg = err.message ?: "Gagal mengirim pengaturan ke alat"
                _uiState.update { it.copy(apState = ApProvisioningState.Error(msg)) }
                appendLog(LogDirection.ERR, "AP", msg)
            }
        }
    }

    fun resetApProvisioningState() {
        _uiState.update { it.copy(apState = ApProvisioningState.Idle) }
    }

    // ==================== LOCAL WIFI OTA FIRMWARE UPDATE ====================

    fun discoverLocalOtaDevice() {
        if (_uiState.value.otaState is OtaUpdateState.Uploading) return
        viewModelScope.launch {
            val hostBeforeDiscovery = _uiState.value.otaHost
            _uiState.update { it.copy(otaState = OtaUpdateState.Discovering) }
            // Also request live local IP via Bluetooth if connected
            if (_uiState.value.btConnectionState is ConnectionState.Connected) {
                btManager.sendTypedCommand(BtCommand.QueryLocalIp)
            }
            appendLog(LogDirection.SYS, "OTA", "Mencari perangkat (${FirmwareSpec.DEFAULT_OTA_HOST}) di Wi-Fi rumah…")
            val discovered = localOtaClient.discoverEsp32OnWifi(getApplication())
            discovered.onSuccess { ipOrHost ->
                settingsRepository.saveLastOtaHost(ipOrHost)
                _uiState.update { it.copy(otaHost = ipOrHost) }
                checkLocalOtaDevice(ipOrHost, allowAutoRediscover = false)
            }.onFailure { err ->
                // If Bluetooth just returned a fresh live LAN IP during discovery, verify it directly
                val btUpdatedHost = _uiState.value.otaHost
                if (btUpdatedHost.isNotBlank() &&
                    btUpdatedHost != hostBeforeDiscovery &&
                    btUpdatedHost != FirmwareSpec.DEFAULT_OTA_HOST
                ) {
                    checkLocalOtaDevice(btUpdatedHost, allowAutoRediscover = false)
                } else {
                    val msg = err.message ?: "Perangkat belum ditemukan di Wi-Fi lokal"
                    _uiState.update { it.copy(otaState = OtaUpdateState.Error(msg)) }
                    appendLog(LogDirection.ERR, "OTA", msg)
                }
            }
        }
    }

    fun checkLocalOtaDevice(
        hostOverride: String? = null,
        allowAutoRediscover: Boolean = true
    ) {
        if (_uiState.value.otaState is OtaUpdateState.Uploading) return
        val targetHost = (hostOverride ?: _uiState.value.otaHost).trim()
        viewModelScope.launch {
            _uiState.update { it.copy(otaState = OtaUpdateState.Checking) }
            appendLog(LogDirection.TX, "OTA", "GET http://$targetHost/ota/info")
            var res = localOtaClient.checkDeviceInfo(targetHost)
            var activeHost = targetHost

            // If dynamic DHCP IP changed (or .local needs NSD resolution), automatically rediscover
            if (res.isFailure && allowAutoRediscover) {
                appendLog(
                    LogDirection.SYS,
                    "OTA",
                    "$targetHost tidak merespons, mencari alamat IP perangkat otomatis…"
                )
                val hostBeforeBt = _uiState.value.otaHost
                if (_uiState.value.btConnectionState is ConnectionState.Connected) {
                    btManager.sendTypedCommand(BtCommand.QueryLocalIp)
                }
                val rediscovered = localOtaClient.discoverEsp32OnWifi(getApplication()).getOrNull()
                val btFreshIp = _uiState.value.otaHost.takeIf {
                    it.isNotBlank() && it != hostBeforeBt && it != targetHost
                }
                val fallbackHost = rediscovered?.takeIf { it != targetHost } ?: btFreshIp
                if (!fallbackHost.isNullOrBlank()) {
                    activeHost = fallbackHost
                    appendLog(LogDirection.TX, "OTA", "GET http://$activeHost/ota/info")
                    res = localOtaClient.checkDeviceInfo(activeHost)
                }
            }

            res.onSuccess { info ->
                val resolvedHost = info.ipAddress.ifBlank { activeHost }
                settingsRepository.saveLastOtaHost(resolvedHost)
                _uiState.update {
                    it.copy(
                        otaHost = resolvedHost,
                        detectedFirmwareVersion = info.firmwareVersion,
                        otaState = OtaUpdateState.Ready(info)
                    )
                }
                appendLog(LogDirection.RX, "OTA", "Siap diperbarui: ${info.hostname} v${info.firmwareVersion} (${info.ipAddress})")
                _snackbarMessages.tryEmit("Perangkat terdeteksi di Wi-Fi (${info.ipAddress} • v${info.firmwareVersion})")
            }.onFailure { err ->
                val msg = err.message ?: "Gagal menghubungi perangkat di Wi-Fi lokal"
                _uiState.update { it.copy(otaState = OtaUpdateState.Error(msg)) }
                appendLog(LogDirection.ERR, "OTA", msg)
            }
        }
    }

    fun uploadLocalOtaFirmware(
        hostOrIp: String,
        fileName: String,
        bytes: ByteArray,
        otaToken: String = ""
    ) {
        if (_uiState.value.otaState is OtaUpdateState.Uploading) return
        val targetHost = hostOrIp.trim()
        viewModelScope.launch {
            val validation = localOtaClient.validateFirmwareBinary(fileName, bytes)
            if (validation.isFailure) {
                val msg = validation.exceptionOrNull()?.message ?: "Berkas pembaruan tidak valid"
                _uiState.update { it.copy(otaState = OtaUpdateState.Error(msg)) }
                _snackbarMessages.tryEmit(msg)
                return@launch
            }

            settingsRepository.saveLastOtaHost(targetHost)
            _uiState.update {
                it.copy(
                    otaHost = targetHost,
                    otaState = OtaUpdateState.Uploading(progressPct = 0, fileName = fileName)
                )
            }
            appendLog(LogDirection.TX, "OTA", "POST http://$targetHost/ota/update ($fileName, ${bytes.size / 1024} KB)")

            val res = localOtaClient.uploadFirmware(
                hostOrIp = targetHost,
                fileName = fileName,
                bytes = bytes,
                otaToken = otaToken,
                onProgress = { pct ->
                    _uiState.update { state ->
                        if (state.otaState is OtaUpdateState.Uploading) {
                            state.copy(otaState = OtaUpdateState.Uploading(pct, fileName))
                        } else {
                            state
                        }
                    }
                }
            )

            res.onSuccess { msg ->
                _uiState.update { it.copy(otaState = OtaUpdateState.Success(msg)) }
                appendLog(LogDirection.SYS, "OTA", msg)
                _snackbarMessages.tryEmit(msg)
            }.onFailure { err ->
                val msg = err.message ?: "Pembaruan sistem alat gagal"
                _uiState.update { it.copy(otaState = OtaUpdateState.Error(msg)) }
                appendLog(LogDirection.ERR, "OTA", msg)
                _snackbarMessages.tryEmit(msg)
            }
        }
    }

    fun resetLocalOtaState() {
        if (_uiState.value.otaState is OtaUpdateState.Uploading) return
        _uiState.update { it.copy(otaState = OtaUpdateState.Idle) }
    }

    fun checkCloudFirmwareUpdate() {
        if (_uiState.value.firmwareCloudState is FirmwareCloudUpdateState.Checking ||
            _uiState.value.firmwareCloudState is FirmwareCloudUpdateState.Downloading
        ) return

        viewModelScope.launch {
            _uiState.update { it.copy(firmwareCloudState = FirmwareCloudUpdateState.Checking) }
            val currentFw = (_uiState.value.otaState as? OtaUpdateState.Ready)?.info?.firmwareVersion
                ?: _uiState.value.detectedFirmwareVersion
                ?: FirmwareSpec.DEFAULT_FW_VERSION

            val res = firmwareUpdateClient.fetchLatestFirmware()
            res.onSuccess { release ->
                if (firmwareUpdateClient.isNewerVersion(release.version, currentFw)) {
                    _uiState.update { it.copy(firmwareCloudState = FirmwareCloudUpdateState.Available(release)) }
                    appendLog(LogDirection.SYS, "FW-CLOUD", "Firmware baru tersedia: v${release.version} (${release.fileName})")
                } else {
                    _uiState.update { it.copy(firmwareCloudState = FirmwareCloudUpdateState.UpToDate(release.version)) }
                    appendLog(LogDirection.SYS, "FW-CLOUD", "Firmware sudah terbaru (v$currentFw)")
                }
            }.onFailure { err ->
                val msg = err.message ?: "Gagal memeriksa pembaruan firmware"
                _uiState.update { it.copy(firmwareCloudState = FirmwareCloudUpdateState.Error(msg)) }
                appendLog(LogDirection.ERR, "FW-CLOUD", msg)
            }
        }
    }

    fun downloadAndFlashCloudFirmware(hostOrIp: String, release: FirmwareReleaseInfo, otaToken: String = "") {
        if (_uiState.value.otaState is OtaUpdateState.Uploading ||
            _uiState.value.firmwareCloudState is FirmwareCloudUpdateState.Downloading
        ) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(firmwareCloudState = FirmwareCloudUpdateState.Downloading(0, release.fileName))
            }
            appendLog(LogDirection.TX, "FW-CLOUD", "Mengunduh ${release.fileName}…")
            val dl = firmwareUpdateClient.downloadFirmware(release) { pct ->
                _uiState.update { st ->
                    if (st.firmwareCloudState is FirmwareCloudUpdateState.Downloading) {
                        st.copy(firmwareCloudState = FirmwareCloudUpdateState.Downloading(pct, release.fileName))
                    } else st
                }
            }
            dl.onSuccess { bytes ->
                _uiState.update { it.copy(firmwareCloudState = FirmwareCloudUpdateState.Idle) }
                appendLog(LogDirection.SYS, "FW-CLOUD", "Unduhan selesai (${bytes.size / 1024} KB), memulai flash OTA…")
                uploadLocalOtaFirmware(
                    hostOrIp = hostOrIp,
                    fileName = release.fileName,
                    bytes = bytes,
                    otaToken = otaToken
                )
            }.onFailure { err ->
                val msg = err.message ?: "Gagal mengunduh firmware"
                _uiState.update { it.copy(firmwareCloudState = FirmwareCloudUpdateState.Error(msg)) }
                appendLog(LogDirection.ERR, "FW-CLOUD", msg)
                _snackbarMessages.tryEmit(msg)
            }
        }
    }

    // ==================== ANDROID APP UPDATE (GITHUB RELEASES) ====================

    fun checkForAppUpdate(manual: Boolean = true) {
        val current = _uiState.value.appUpdateState
        if (current is AppUpdateState.Checking || current is AppUpdateState.Downloading) return
        viewModelScope.launch {
            if (manual) {
                _uiState.update { it.copy(appUpdateState = AppUpdateState.Checking) }
                appendLog(LogDirection.TX, "APLIKASI", "Memeriksa pembaruan APK…")
            }

            val result = appUpdateClient.fetchLatestRelease()
            result.onSuccess { release ->
                val installedUpdateMs = resolveInstalledLastUpdateTimeMs()
                val updateAvailable = appUpdateClient.isUpdateAvailable(
                    release = release,
                    currentVersionCode = BuildConfig.VERSION_CODE,
                    currentVersionName = BuildConfig.VERSION_NAME,
                    installedLastUpdateTimeMs = installedUpdateMs
                )
                if (updateAvailable) {
                    _uiState.update { it.copy(appUpdateState = AppUpdateState.UpdateAvailable(release)) }
                    appendLog(
                        LogDirection.RX,
                        "APLIKASI",
                        "Pembaruan APK tersedia: ${release.apkFileName} (${release.versionName})"
                    )
                    if (manual) {
                        _snackbarMessages.tryEmit("Versi aplikasi baru tersedia.")
                    }
                } else {
                    _uiState.update { it.copy(appUpdateState = AppUpdateState.UpToDate(release)) }
                    if (manual) {
                        appendLog(LogDirection.RX, "APLIKASI", "Aplikasi sudah versi terbaru (v${BuildConfig.VERSION_NAME})")
                        _snackbarMessages.tryEmit("Aplikasi sudah menggunakan versi terbaru.")
                    }
                }
            }.onFailure { err ->
                if (manual) {
                    val msg = err.message ?: "Gagal memeriksa pembaruan aplikasi"
                    _uiState.update { it.copy(appUpdateState = AppUpdateState.Error(msg)) }
                    appendLog(LogDirection.ERR, "APLIKASI", msg)
                    _snackbarMessages.tryEmit(msg)
                }
            }
        }
    }

    fun downloadAndInstallAppUpdate(release: AppReleaseInfo) {
        if (_uiState.value.appUpdateState is AppUpdateState.Downloading) return
        val isNewer = appUpdateClient.isUpdateAvailable(
            release = release,
            currentVersionCode = BuildConfig.VERSION_CODE,
            currentVersionName = BuildConfig.VERSION_NAME
        )
        if (!isNewer) {
            _uiState.update { it.copy(appUpdateState = AppUpdateState.UpToDate(release)) }
            _snackbarMessages.tryEmit("Aplikasi sudah menggunakan versi terbaru (v${BuildConfig.VERSION_NAME}).")
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    appUpdateState = AppUpdateState.Downloading(
                        release = release,
                        progressPct = 0,
                        downloadedBytes = 0L,
                        totalBytes = release.apkSizeBytes.coerceAtLeast(0L)
                    )
                )
            }
            appendLog(LogDirection.TX, "APLIKASI", "Mengunduh ${release.apkFileName} (v${release.versionName})…")

            val result = appUpdateClient.downloadApk(
                context = getApplication(),
                release = release,
                onProgress = { pct, downloaded, total ->
                    _uiState.update { state ->
                        if (state.appUpdateState is AppUpdateState.Downloading) {
                            state.copy(
                                appUpdateState = AppUpdateState.Downloading(
                                    release = release,
                                    progressPct = pct,
                                    downloadedBytes = downloaded,
                                    totalBytes = total
                                )
                            )
                        } else {
                            state
                        }
                    }
                }
            )

            result.onSuccess { apkFile ->
                _uiState.update {
                    it.copy(
                        appUpdateState = AppUpdateState.ReadyToInstall(
                            release = release,
                            apkPath = apkFile.absolutePath
                        )
                    )
                }
                appendLog(LogDirection.SYS, "APLIKASI", "Unduhan selesai (${apkFile.length() / 1024} KB), membuka pemasang…")
                installDownloadedApk(apkFile.absolutePath)
            }.onFailure { err ->
                val msg = err.message ?: "Gagal mengunduh pembaruan APK"
                _uiState.update { it.copy(appUpdateState = AppUpdateState.Error(msg)) }
                appendLog(LogDirection.ERR, "APLIKASI", msg)
                _snackbarMessages.tryEmit(msg)
            }
        }
    }

    fun installDownloadedApk(apkPath: String) {
        val result = appUpdateClient.launchApkInstaller(getApplication(), File(apkPath))
        when (result) {
            InstallLaunchResult.Launched -> {
                appendLog(LogDirection.SYS, "APLIKASI", "Membuka pemasang APK bawaan Android")
            }
            InstallLaunchResult.PermissionRequired -> {
                val msg = "Aktifkan izin \"Pasang aplikasi tidak dikenal\", lalu kembali dan ketuk Pasang Sekarang."
                appendLog(LogDirection.SYS, "APLIKASI", msg)
                _snackbarMessages.tryEmit(msg)
            }
            is InstallLaunchResult.Failed -> {
                appendLog(LogDirection.ERR, "APLIKASI", result.message)
                _snackbarMessages.tryEmit(result.message)
            }
        }
    }

    private fun resolveInstalledLastUpdateTimeMs(): Long {
        val app = getApplication<Application>()
        return runCatching {
            val pm = app.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(app.packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(app.packageName, 0)
            }
            info.lastUpdateTime
        }.getOrDefault(0L)
    }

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
        val entry = ConsoleLogEntry(
            id = logIdCounter.getAndIncrement(),
            timestamp = timeFormatter.format(Date()),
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
        timerJobs.values.forEach { it.cancel() }
        timerJobs.clear()
        btManager.release()
    }
}
