package id.sarama.smartiot.viewmodel

import android.app.Application
import id.sarama.smartiot.data.DailyScheduleAlarmScheduler
import id.sarama.smartiot.data.DeviceScheduleSyncClient
import id.sarama.smartiot.data.PersistedChannelTimer
import id.sarama.smartiot.data.SettingsRepository
import id.sarama.smartiot.model.ChannelTimer
import id.sarama.smartiot.model.ConnectionState
import id.sarama.smartiot.model.ControlMode
import id.sarama.smartiot.model.DailySchedule
import id.sarama.smartiot.model.FirmwareSpec
import id.sarama.smartiot.model.LogDirection
import id.sarama.smartiot.model.SmartScene
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.concurrent.ConcurrentHashMap

/**
 * Coordinates smart scenes, per-channel countdown auto-timers, recurring daily schedules
 * (both foreground + AlarmManager), and offline ESP32 `/schedules` syncing.
 */
internal class AutomationController(
    private val app: Application,
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<SmartSwitchUiState>,
    private val settingsRepository: SettingsRepository,
    private val scheduleSyncClient: DeviceScheduleSyncClient,
    private val sendSingleRelayCommand: suspend (Int, Boolean) -> Boolean,
    private val sendRelayForDevice: suspend (String, Int, Boolean) -> Boolean,
    private val setAllRelays: (Boolean) -> Unit,
    private val appendLog: (LogDirection, String, String) -> Unit,
    private val emitSnackbar: (String) -> Unit
) {
    private val timerJobs = ConcurrentHashMap<String, Job>()
    private val activeDeviceTimers = ConcurrentHashMap<String, PersistedChannelTimer>()
    private val lastScheduleTriggerDay = ConcurrentHashMap<String, String>()

    private fun timerKey(deviceId: String, channelIndex: Int): String = "$deviceId:$channelIndex"

    fun executeScene(scene: SmartScene) {
        val state = uiState.value
        if (state.isSequencing) {
            emitSnackbar("Sedang memproses saklar secara bertahap…")
            return
        }

        if (state.controlMode == ControlMode.BLUETOOTH && state.btConnectionState !is ConnectionState.Connected) {
            emitSnackbar("Hubungkan perangkat Bluetooth di menu Koneksi terlebih dahulu")
            return
        }
        if (state.controlMode == ControlMode.CLOUD && !state.lanControlActive && state.blynkToken.isBlank()) {
            emitSnackbar("Masukkan Kunci Akses Blynk di menu Koneksi terlebih dahulu")
            return
        }
        if (state.controlMode == ControlMode.CLOUD && !state.lanControlActive && state.cloudHardwareOnline == false) {
            emitSnackbar("Perangkat di rumah sedang offline. Periksa listrik atau Wi-Fi alat.")
            return
        }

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

        scope.launch {
            uiState.update { it.copy(isSequencing = true, activeSceneLabel = scene.name) }
            appendLog(LogDirection.SYS, "SKENARIO", "Menjalankan skenario \"${scene.name}\" (berurutan 220ms)")

            var failures = 0
            val orderedTargets = scene.channelStates.entries.sortedBy { it.key }

            for ((idx, targetOn) in orderedTargets) {
                if (idx !in 0 until FirmwareSpec.RELAY_COUNT) continue
                val current = uiState.value.channels.getOrNull(idx) ?: continue
                if (current.isOn == targetOn) continue

                val ok = sendSingleRelayCommand(idx, targetOn)
                if (!ok) failures++
                delay(FirmwareSpec.SEQ_DELAY_MS + 20L)
            }

            uiState.update { it.copy(isSequencing = false, activeSceneLabel = null) }
            if (failures == 0) {
                emitSnackbar("Skenario \"${scene.name}\" aktif")
            } else {
                emitSnackbar("Skenario \"${scene.name}\" selesai dengan $failures gagal")
            }
        }
    }

    fun saveScene(scene: SmartScene) {
        scope.launch {
            val current = uiState.value.scenes.toMutableList()
            val existingIdx = current.indexOfFirst { it.id == scene.id }
            if (existingIdx >= 0) {
                current[existingIdx] = scene
            } else {
                current.add(scene)
            }
            settingsRepository.saveScenes(current)
            emitSnackbar("Skenario \"${scene.name}\" disimpan")
        }
    }

    fun deleteScene(sceneId: String) {
        scope.launch {
            val updated = uiState.value.scenes.filterNot { it.id == sceneId }
            settingsRepository.saveScenes(updated)
            emitSnackbar("Skenario dihapus")
        }
    }

    fun setChannelTimer(channelIndex: Int, durationMinutes: Int, targetOn: Boolean) {
        if (channelIndex !in 0 until FirmwareSpec.RELAY_COUNT || durationMinutes <= 0) return
        val targetDeviceId = uiState.value.activeDeviceId
        val triggerAtMillis = System.currentTimeMillis() + durationMinutes * 60_000L
        val persisted = PersistedChannelTimer(
            deviceId = targetDeviceId,
            channelIndex = channelIndex,
            targetOn = targetOn,
            triggerAtMillis = triggerAtMillis
        )
        cancelChannelTimer(channelIndex, silent = true, deviceId = targetDeviceId)

        val channelName = uiState.value.channels.getOrNull(channelIndex)?.name ?: "Saklar ${channelIndex + 1}"
        val actionWord = if (targetOn) "Nyala" else "Mati"
        DailyScheduleAlarmScheduler.saveChannelTimer(app, persisted)
        appendLog(LogDirection.SYS, "PEWAKTU", "$channelName -> Otomatis $actionWord dalam ${durationMinutes}m")
        emitSnackbar("Pewaktu $channelName: Otomatis $actionWord dalam $durationMinutes menit")
        launchTimerJob(persisted, channelName)
    }

    private fun launchTimerJob(timer: PersistedChannelTimer, channelName: String) {
        val key = timerKey(timer.deviceId, timer.channelIndex)
        activeDeviceTimers[key] = timer
        timerJobs.remove(key)?.cancel()
        val actionWord = if (timer.targetOn) "Nyala" else "Mati"

        timerJobs[key] = scope.launch {
            while (isActive) {
                val remainingSec = ((timer.triggerAtMillis - System.currentTimeMillis() + 999L) / 1000L).toInt()
                if (remainingSec <= 0) break
                if (uiState.value.activeDeviceId == timer.deviceId) {
                    uiState.update { state ->
                        state.copy(
                            activeTimers = state.activeTimers + (
                                timer.channelIndex to ChannelTimer(
                                    channelIndex = timer.channelIndex,
                                    targetOn = timer.targetOn,
                                    remainingSeconds = remainingSec
                                )
                            )
                        )
                    }
                }
                delay(1000L)
            }

            activeDeviceTimers.remove(key)
            timerJobs.remove(key)
            if (uiState.value.activeDeviceId == timer.deviceId) {
                uiState.update { state ->
                    state.copy(activeTimers = state.activeTimers - timer.channelIndex)
                }
            }

            val claimed = DailyScheduleAlarmScheduler.consumeChannelTimer(app, timer.deviceId, timer.channelIndex)
            if (!claimed) return@launch

            val ok = sendTimerTargetRelay(timer)
            if (ok) {
                appendLog(LogDirection.SYS, "PEWAKTU", "Pewaktu selesai: $channelName -> $actionWord")
                emitSnackbar("Pewaktu selesai: $channelName diatur $actionWord")
            } else {
                appendLog(LogDirection.ERR, "PEWAKTU", "Pewaktu $channelName gagal kirim (tidak terhubung)")
                emitSnackbar("Pewaktu $channelName berakhir, tetapi perangkat tidak terhubung")
            }
        }
    }

    private suspend fun sendTimerTargetRelay(timer: PersistedChannelTimer): Boolean =
        if (uiState.value.activeDeviceId == timer.deviceId) {
            sendSingleRelayCommand(timer.channelIndex, timer.targetOn)
        } else {
            sendRelayForDevice(timer.deviceId, timer.channelIndex, timer.targetOn)
        }

    fun cancelChannelTimer(
        channelIndex: Int,
        silent: Boolean = false,
        deviceId: String = uiState.value.activeDeviceId
    ) {
        val key = timerKey(deviceId, channelIndex)
        timerJobs.remove(key)?.cancel()
        activeDeviceTimers.remove(key)
        DailyScheduleAlarmScheduler.removeChannelTimer(app, deviceId, channelIndex)
        if (uiState.value.activeDeviceId == deviceId) {
            uiState.update { state ->
                state.copy(activeTimers = state.activeTimers - channelIndex)
            }
        }
        if (!silent) {
            emitSnackbar("Pewaktu Saklar ${channelIndex + 1} dibatalkan")
        }
    }

    fun syncTimersUiForActiveDevice(deviceId: String) {
        val now = System.currentTimeMillis()
        val rebuilt = mutableMapOf<Int, ChannelTimer>()
        for (timer in activeDeviceTimers.values) {
            if (timer.deviceId != deviceId) continue
            val remainingSec = ((timer.triggerAtMillis - now + 999L) / 1000L).toInt()
            if (remainingSec > 0) {
                rebuilt[timer.channelIndex] = ChannelTimer(
                    channelIndex = timer.channelIndex,
                    targetOn = timer.targetOn,
                    remainingSeconds = remainingSec
                )
            }
        }
        uiState.update { it.copy(activeTimers = rebuilt) }
    }

    fun restorePersistedTimers() {
        val persisted = DailyScheduleAlarmScheduler.loadPersistedTimers(app)
        if (persisted.isEmpty()) return
        val now = System.currentTimeMillis()
        for (timer in persisted) {
            val chName = if (uiState.value.activeDeviceId == timer.deviceId) {
                uiState.value.channels.getOrNull(timer.channelIndex)?.name
                    ?: "Saklar ${timer.channelIndex + 1}"
            } else {
                "Saklar ${timer.channelIndex + 1}"
            }
            if (timer.triggerAtMillis <= now) {
                if (DailyScheduleAlarmScheduler.consumeChannelTimer(app, timer.deviceId, timer.channelIndex)) {
                    scope.launch {
                        val ok = sendTimerTargetRelay(timer)
                        if (ok) {
                            appendLog(LogDirection.SYS, "PEWAKTU", "Pewaktu tertunda dieksekusi: $chName")
                        }
                    }
                }
            } else {
                launchTimerJob(timer, chName)
            }
        }
        syncTimersUiForActiveDevice(uiState.value.activeDeviceId)
    }

    fun saveDailySchedule(schedule: DailySchedule) {
        scope.launch {
            val current = uiState.value.dailySchedules.toMutableList()
            val idx = current.indexOfFirst { it.id == schedule.id }
            if (idx >= 0) {
                current[idx] = schedule
            } else {
                current.add(schedule)
            }
            val sorted = current.sortedWith(compareBy({ it.hour }, { it.minute }, { it.channelIndex }))
            val triggerKey = DailyScheduleAlarmScheduler.buildTriggerKey(uiState.value.activeDeviceId, schedule.id)
            settingsRepository.saveDailySchedules(sorted)
            lastScheduleTriggerDay.remove(triggerKey)
            val actionWord = if (schedule.targetOn) "Nyala" else "Mati"
            val chName = uiState.value.channels.getOrNull(schedule.channelIndex)?.name
                ?: "Saklar ${schedule.channelIndex + 1}"
            emitSnackbar("Jadwal disimpan: $chName $actionWord pukul ${schedule.formattedTime}")
        }
    }

    fun toggleDailySchedule(scheduleId: String, enabled: Boolean) {
        scope.launch {
            val updated = uiState.value.dailySchedules.map { item ->
                if (item.id == scheduleId) item.copy(enabled = enabled) else item
            }
            val triggerKey = DailyScheduleAlarmScheduler.buildTriggerKey(uiState.value.activeDeviceId, scheduleId)
            settingsRepository.saveDailySchedules(updated)
            if (enabled) lastScheduleTriggerDay.remove(triggerKey)
        }
    }

    fun deleteDailySchedule(scheduleId: String) {
        scope.launch {
            val updated = uiState.value.dailySchedules.filterNot { it.id == scheduleId }
            val triggerKey = DailyScheduleAlarmScheduler.buildTriggerKey(uiState.value.activeDeviceId, scheduleId)
            settingsRepository.saveDailySchedules(updated)
            lastScheduleTriggerDay.remove(triggerKey)
            emitSnackbar("Jadwal harian dihapus")
        }
    }

    fun syncSchedulesToDevice(otaToken: String = "") {
        scope.launch {
            val host = uiState.value.otaHost.ifBlank { FirmwareSpec.DEFAULT_OTA_HOST }
            val resolvedToken = otaToken.ifBlank { uiState.value.otaToken }
            val schedules = uiState.value.dailySchedules
            val tzOffsetMin = DeviceScheduleSyncClient.currentTimezoneOffsetMinutes()
            val tzLabel = DeviceScheduleSyncClient.formatTimezoneLabel(tzOffsetMin)
            appendLog(LogDirection.TX, "SCHED", "POST http://$host/schedules (${schedules.size} jadwal, $tzLabel)")
            val res = scheduleSyncClient.pushSchedules(
                hostOrIp = host,
                schedules = schedules,
                otaToken = resolvedToken,
                tzOffsetMin = tzOffsetMin
            )
            res.onSuccess { syncRes ->
                settingsRepository.setOfflineSchedulesSynced(true)
                val count = syncRes.syncedCount
                val tzMatched = syncRes.deviceTimezoneOffsetMin == tzOffsetMin ||
                    (syncRes.deviceTimezoneLabel != null &&
                        syncRes.deviceTimezoneLabel.equals(tzLabel, ignoreCase = true))
                val msg = when {
                    tzMatched || syncRes.deviceTimezoneLabel == null ->
                        "$count jadwal disinkronkan ke memori alat ($tzLabel, tetap aktif tanpa internet)"
                    else ->
                        "$count jadwal disimpan, tapi alat masih zona ${syncRes.deviceTimezoneLabel} (perbarui firmware ke v2.3.9 untuk $tzLabel)"
                }
                appendLog(LogDirection.SYS, "SCHED", msg)
                emitSnackbar(msg)
            }.onFailure { err ->
                val msg = err.message ?: "Gagal mengirim jadwal ke alat"
                appendLog(LogDirection.ERR, "SCHED", msg)
                emitSnackbar(msg)
            }
        }
    }

    fun startDailyScheduleChecker() {
        scope.launch {
            while (isActive) {
                val cal = Calendar.getInstance()
                val hour = cal.get(Calendar.HOUR_OF_DAY)
                val minute = cal.get(Calendar.MINUTE)
                val calDay = cal.get(Calendar.DAY_OF_WEEK)
                val isoDay = if (calDay == Calendar.SUNDAY) 7 else calDay - 1
                // Use the same per-day key format as DailyScheduleReceiver to prevent double firing
                val dayKey = DailyScheduleAlarmScheduler.buildDayKey(cal)

                val activeDevId = uiState.value.activeDeviceId
                val activeDevice = uiState.value.devices.firstOrNull { it.id == activeDevId }
                if (activeDevice?.offlineSchedulesSynced == true) {
                    delay(15_000L)
                    continue
                }
                val due = uiState.value.dailySchedules.filter { s ->
                    val triggerKey = DailyScheduleAlarmScheduler.buildTriggerKey(activeDevId, s.id)
                    s.enabled &&
                        isoDay in s.daysOfWeek &&
                        s.hour == hour &&
                        s.minute == minute &&
                        lastScheduleTriggerDay[triggerKey] != dayKey
                }

                due.forEach { schedule ->
                    val triggerKey = DailyScheduleAlarmScheduler.buildTriggerKey(activeDevId, schedule.id)
                    lastScheduleTriggerDay[triggerKey] = dayKey
                    if (!DailyScheduleAlarmScheduler.markTriggeredIfNew(app, triggerKey, dayKey)) {
                        return@forEach
                    }
                    val chName = uiState.value.channels.getOrNull(schedule.channelIndex)?.name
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
                        emitSnackbar("Jadwal ${schedule.formattedTime}: $chName diatur $actionWord")
                    } else {
                        appendLog(
                            LogDirection.ERR,
                            "JADWAL",
                            "$title (${schedule.formattedTime}) gagal dikirim: alat tidak terhubung"
                        )
                        emitSnackbar("Jadwal ${schedule.formattedTime} gagal: perangkat tidak terhubung")
                    }
                }

                delay(15_000L)
            }
        }
    }

    fun clearTimers() {
        timerJobs.values.forEach { it.cancel() }
        timerJobs.clear()
    }
}
