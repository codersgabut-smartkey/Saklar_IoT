package id.sarama.smartiot.data

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import id.sarama.smartiot.model.DailySchedule
import id.sarama.smartiot.model.DeviceProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * Schedules background alarms via AlarmManager so enabled DailySchedules
 * still trigger Blynk Cloud relay updates even when the app is closed.
 *
 * Uses `setAndAllowWhileIdle` so no restricted exact-alarm permission is required.
 */
data class PersistedChannelTimer(
    val deviceId: String,
    val channelIndex: Int,
    val targetOn: Boolean,
    val triggerAtMillis: Long
)

object DailyScheduleAlarmScheduler {

    private const val ACTION_TRIGGER_SCHEDULE = "id.sarama.smartiot.action.TRIGGER_DAILY_SCHEDULE"
    private const val ACTION_TRIGGER_TIMER = "id.sarama.smartiot.action.TRIGGER_CHANNEL_TIMER"
    private const val ALARM_REQUEST_CODE = 7101
    private const val TIMER_ALARM_REQUEST_CODE = 7102
    private const val TRIGGER_PREFS_NAME = "sarama_schedule_triggers"
    private const val TIMER_PREFS_NAME = "sarama_channel_timers"
    private const val KEY_TIMERS_BLOB = "pending_timers_v1"
    private const val MIN_FUTURE_DELAY_MS = 5_000L
    internal const val DEFAULT_GRACE_WINDOW_MINUTES = 15
    private val timerLock = Any()

    fun syncAlarms(context: Context, schedules: List<DailySchedule>) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pendingIntent = buildPendingIntent(context)
        val nextAtMs = computeNextTriggerMillis(schedules, System.currentTimeMillis())

        if (nextAtMs == null) {
            runCatching { alarmManager.cancel(pendingIntent) }
            return
        }

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextAtMs, pendingIntent)
            } else {
                alarmManager.set(AlarmManager.RTC_WAKEUP, nextAtMs, pendingIntent)
            }
        }
    }

    internal fun computeNextTriggerMillis(
        schedules: List<DailySchedule>,
        nowMillis: Long
    ): Long? {
        val enabled = schedules.filter { it.enabled && it.daysOfWeek.isNotEmpty() }
        if (enabled.isEmpty()) return null

        var earliest: Long? = null
        val threshold = nowMillis + MIN_FUTURE_DELAY_MS

        for (schedule in enabled) {
            val candidate = nextOccurrenceFor(schedule, threshold) ?: continue
            if (earliest == null || candidate < earliest) {
                earliest = candidate
            }
        }
        return earliest
    }

    internal fun nextOccurrenceFor(schedule: DailySchedule, afterMillis: Long): Long? {
        if (!schedule.enabled || schedule.daysOfWeek.isEmpty()) return null
        val base = Calendar.getInstance().apply {
            timeInMillis = afterMillis
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        for (dayOffset in 0..7) {
            val candidate = (base.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, dayOffset)
                set(Calendar.HOUR_OF_DAY, schedule.hour.coerceIn(0, 23))
                set(Calendar.MINUTE, schedule.minute.coerceIn(0, 59))
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val calDay = candidate.get(Calendar.DAY_OF_WEEK)
            val isoDay = if (calDay == Calendar.SUNDAY) 7 else calDay - 1
            if (isoDay in schedule.daysOfWeek && candidate.timeInMillis > afterMillis) {
                return candidate.timeInMillis
            }
        }
        return null
    }

    internal fun findDueSchedules(
        schedules: List<DailySchedule>,
        nowMillis: Long,
        graceMinutes: Int = DEFAULT_GRACE_WINDOW_MINUTES
    ): List<Pair<DailySchedule, String>> {
        val graceMs = graceMinutes.coerceAtLeast(0) * 60_000L
        val results = mutableListOf<Pair<DailySchedule, String>>()

        for (schedule in schedules) {
            if (!schedule.enabled || schedule.daysOfWeek.isEmpty()) continue
            val matchedKey = matchOccurrenceKey(schedule, nowMillis, graceMs)
            if (matchedKey != null) {
                results.add(schedule to matchedKey)
            }
        }
        return results
    }

    private fun matchOccurrenceKey(
        schedule: DailySchedule,
        nowMillis: Long,
        graceMs: Long
    ): String? {
        for (dayOffset in 0 downTo -1) {
            val candidate = Calendar.getInstance().apply {
                timeInMillis = nowMillis
                add(Calendar.DAY_OF_YEAR, dayOffset)
                set(Calendar.HOUR_OF_DAY, schedule.hour.coerceIn(0, 23))
                set(Calendar.MINUTE, schedule.minute.coerceIn(0, 59))
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val calDay = candidate.get(Calendar.DAY_OF_WEEK)
            val isoDay = if (calDay == Calendar.SUNDAY) 7 else calDay - 1
            val diff = nowMillis - candidate.timeInMillis
            if (isoDay in schedule.daysOfWeek && diff in 0..graceMs) {
                return buildDayKey(candidate)
            }
        }
        return null
    }

    fun buildDayKey(cal: Calendar = Calendar.getInstance()): String {
        val year = cal.get(Calendar.YEAR)
        val dayOfYear = cal.get(Calendar.DAY_OF_YEAR)
        return "$year-$dayOfYear"
    }

    fun syncAllDevices(context: Context, devices: List<DeviceProfile>) {
        val allSchedules = devices.flatMap { device ->
            SettingsRepository.decodeDailySchedules(device.dailySchedulesJson).orEmpty()
        }
        syncAlarms(context, allSchedules)
    }

    fun buildTriggerKey(deviceId: String, scheduleId: String): String =
        if (deviceId.isBlank()) scheduleId else "$deviceId:$scheduleId"

    fun markTriggeredIfNew(context: Context, scheduleId: String, occurrenceKey: String): Boolean {
        val prefs = context.getSharedPreferences(TRIGGER_PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getString(scheduleId, null) == occurrenceKey) return false
        prefs.edit().putString(scheduleId, occurrenceKey).apply()
        return true
    }

    internal fun encodePersistedTimers(timers: List<PersistedChannelTimer>): String {
        return timers.joinToString("\n") { t ->
            val cleanId = t.deviceId.replace("\t", "").replace("\r", "").replace("\n", "")
            "$cleanId\t${t.channelIndex}\t${if (t.targetOn) 1 else 0}\t${t.triggerAtMillis}"
        }
    }

    internal fun decodePersistedTimers(raw: String?): List<PersistedChannelTimer> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .mapNotNull { line ->
                val parts = line.split('\t')
                if (parts.size != 4) return@mapNotNull null
                val deviceId = parts[0]
                val channelIndex = parts[1].toIntOrNull() ?: return@mapNotNull null
                val targetOn = when (parts[2]) {
                    "1" -> true
                    "0" -> false
                    else -> return@mapNotNull null
                }
                val triggerAtMillis = parts[3].toLongOrNull() ?: return@mapNotNull null
                if (deviceId.isBlank() || channelIndex < 0 || triggerAtMillis <= 0L) return@mapNotNull null
                PersistedChannelTimer(
                    deviceId = deviceId,
                    channelIndex = channelIndex,
                    targetOn = targetOn,
                    triggerAtMillis = triggerAtMillis
                )
            }
            .toList()
    }

    fun saveChannelTimer(context: Context, timer: PersistedChannelTimer) {
        synchronized(timerLock) {
            val current = loadPersistedTimersInternal(context)
                .filterNot { it.deviceId == timer.deviceId && it.channelIndex == timer.channelIndex }
            persistTimersInternal(context, current + timer)
        }
        syncTimerAlarm(context)
    }

    fun removeChannelTimer(context: Context, deviceId: String, channelIndex: Int) {
        synchronized(timerLock) {
            val updated = loadPersistedTimersInternal(context)
                .filterNot { it.deviceId == deviceId && it.channelIndex == channelIndex }
            persistTimersInternal(context, updated)
        }
        syncTimerAlarm(context)
    }

    fun consumeChannelTimer(context: Context, deviceId: String, channelIndex: Int): Boolean {
        val removed = synchronized(timerLock) {
            val current = loadPersistedTimersInternal(context)
            val exists = current.any { it.deviceId == deviceId && it.channelIndex == channelIndex }
            if (exists) {
                val updated = current.filterNot { it.deviceId == deviceId && it.channelIndex == channelIndex }
                persistTimersInternal(context, updated)
            }
            exists
        }
        if (removed) {
            syncTimerAlarm(context)
        }
        return removed
    }

    fun loadPersistedTimers(context: Context): List<PersistedChannelTimer> {
        synchronized(timerLock) {
            return loadPersistedTimersInternal(context)
        }
    }

    fun syncTimerAlarm(context: Context, nowMillis: Long = System.currentTimeMillis()) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pendingIntent = buildTimerPendingIntent(context)
        val timers = loadPersistedTimers(context)
        val earliest = timers.minOfOrNull { it.triggerAtMillis }

        if (earliest == null) {
            runCatching { alarmManager.cancel(pendingIntent) }
            return
        }

        val triggerAt = maxOf(earliest, nowMillis + 1_000L)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            } else {
                alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            }
        }
    }

    private fun loadPersistedTimersInternal(context: Context): List<PersistedChannelTimer> {
        val prefs = context.getSharedPreferences(TIMER_PREFS_NAME, Context.MODE_PRIVATE)
        return decodePersistedTimers(prefs.getString(KEY_TIMERS_BLOB, null))
    }

    private fun persistTimersInternal(context: Context, timers: List<PersistedChannelTimer>) {
        val prefs = context.getSharedPreferences(TIMER_PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_TIMERS_BLOB, encodePersistedTimers(timers)).apply()
    }

    private fun buildPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, DailyScheduleReceiver::class.java).apply {
            action = ACTION_TRIGGER_SCHEDULE
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0
        return PendingIntent.getBroadcast(context, ALARM_REQUEST_CODE, intent, flags)
    }

    private fun buildTimerPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, DailyScheduleReceiver::class.java).apply {
            action = ACTION_TRIGGER_TIMER
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0
        return PendingIntent.getBroadcast(context, TIMER_ALARM_REQUEST_CODE, intent, flags)
    }

    fun isTriggerAction(action: String?): Boolean = action == ACTION_TRIGGER_SCHEDULE

    fun isTimerTriggerAction(action: String?): Boolean = action == ACTION_TRIGGER_TIMER
}

class DailyScheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val isSchedule = DailyScheduleAlarmScheduler.isTriggerAction(intent.action)
        val isTimer = DailyScheduleAlarmScheduler.isTimerTriggerAction(intent.action)
        if (!isSchedule && !isTimer) return
        val pendingResult = goAsync()
        val appContext = context.applicationContext

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = SettingsRepository(appContext)
                val prefs = repo.preferencesFlow.first()
                val blynk = BlynkCloudClient()
                val nowMillis = System.currentTimeMillis()

                if (isSchedule) {
                    for (device in prefs.devices) {
                        val token = device.blynkToken.trim()
                        if (token.isEmpty()) continue
                        val deviceSchedules = SettingsRepository
                            .decodeDailySchedules(device.dailySchedulesJson)
                            .orEmpty()
                        val due = DailyScheduleAlarmScheduler.findDueSchedules(
                            schedules = deviceSchedules,
                            nowMillis = nowMillis
                        )
                        for ((schedule, occurrenceDayKey) in due) {
                            val triggerKey = DailyScheduleAlarmScheduler.buildTriggerKey(device.id, schedule.id)
                            if (DailyScheduleAlarmScheduler.markTriggeredIfNew(appContext, triggerKey, occurrenceDayKey)) {
                                blynk.setRelay(
                                    host = device.blynkHost,
                                    token = token,
                                    channelIndex = schedule.channelIndex,
                                    isOn = schedule.targetOn
                                )
                            }
                        }
                    }

                    // Always re-arm the next upcoming daily schedule across all configured modules
                    DailyScheduleAlarmScheduler.syncAllDevices(appContext, prefs.devices)
                }

                if (isTimer) {
                    val dueTimers = DailyScheduleAlarmScheduler.loadPersistedTimers(appContext)
                        .filter { it.triggerAtMillis <= nowMillis + 2_000L }
                    for (timer in dueTimers) {
                        if (!DailyScheduleAlarmScheduler.consumeChannelTimer(appContext, timer.deviceId, timer.channelIndex)) {
                            continue
                        }
                        val device = prefs.devices.firstOrNull { it.id == timer.deviceId } ?: continue
                        val token = device.blynkToken.trim()
                        if (token.isNotEmpty()) {
                            blynk.setRelay(
                                host = device.blynkHost,
                                token = token,
                                channelIndex = timer.channelIndex,
                                isOn = timer.targetOn
                            )
                        }
                    }
                    DailyScheduleAlarmScheduler.syncTimerAlarm(appContext)
                }
            } catch (_: Exception) {
                // Prevent background receiver crashes on transient I/O or network errors
            } finally {
                pendingResult.finish()
            }
        }
    }
}

class DailyScheduleBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED &&
            action != Intent.ACTION_TIME_CHANGED &&
            action != Intent.ACTION_TIMEZONE_CHANGED
        ) {
            return
        }
        val pendingResult = goAsync()
        val appContext = context.applicationContext

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = SettingsRepository(appContext).preferencesFlow.first()
                DailyScheduleAlarmScheduler.syncAllDevices(appContext, prefs.devices)
                DailyScheduleAlarmScheduler.syncTimerAlarm(appContext)
            } catch (_: Exception) {
                // Prevent background receiver crashes on transient DataStore errors
            } finally {
                pendingResult.finish()
            }
        }
    }
}
