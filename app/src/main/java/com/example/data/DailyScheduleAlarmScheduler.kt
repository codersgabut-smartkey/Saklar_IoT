package com.example.data

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.model.DailySchedule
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
object DailyScheduleAlarmScheduler {

    private const val ACTION_TRIGGER_SCHEDULE = "com.example.action.TRIGGER_DAILY_SCHEDULE"
    private const val ALARM_REQUEST_CODE = 7101
    private const val TRIGGER_PREFS_NAME = "sarama_schedule_triggers"
    private const val MIN_FUTURE_DELAY_MS = 5_000L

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

    fun buildMinuteKey(cal: Calendar = Calendar.getInstance()): String {
        val year = cal.get(Calendar.YEAR)
        val dayOfYear = cal.get(Calendar.DAY_OF_YEAR)
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        return "$year-$dayOfYear-$hour-$minute"
    }

    fun markTriggeredIfNew(context: Context, scheduleId: String, minuteKey: String): Boolean {
        val prefs = context.getSharedPreferences(TRIGGER_PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getString(scheduleId, null) == minuteKey) return false
        prefs.edit().putString(scheduleId, minuteKey).apply()
        return true
    }

    private fun buildPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, DailyScheduleReceiver::class.java).apply {
            action = ACTION_TRIGGER_SCHEDULE
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0
        return PendingIntent.getBroadcast(context, ALARM_REQUEST_CODE, intent, flags)
    }

    fun isTriggerAction(action: String?): Boolean = action == ACTION_TRIGGER_SCHEDULE
}

class DailyScheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (!DailyScheduleAlarmScheduler.isTriggerAction(intent.action)) return
        val pendingResult = goAsync()
        val appContext = context.applicationContext

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = SettingsRepository(appContext)
                val prefs = repo.preferencesFlow.first()
                val cal = Calendar.getInstance()
                val hour = cal.get(Calendar.HOUR_OF_DAY)
                val minute = cal.get(Calendar.MINUTE)
                val calDay = cal.get(Calendar.DAY_OF_WEEK)
                val isoDay = if (calDay == Calendar.SUNDAY) 7 else calDay - 1
                val minuteKey = DailyScheduleAlarmScheduler.buildMinuteKey(cal)

                val token = prefs.blynkToken.trim()
                if (token.isNotEmpty()) {
                    val blynk = BlynkCloudClient()
                    val due = prefs.dailySchedules.filter { s ->
                        s.enabled &&
                            isoDay in s.daysOfWeek &&
                            s.hour == hour &&
                            s.minute == minute
                    }
                    for (schedule in due) {
                        if (DailyScheduleAlarmScheduler.markTriggeredIfNew(appContext, schedule.id, minuteKey)) {
                            blynk.setRelay(
                                host = prefs.blynkHost,
                                token = token,
                                channelIndex = schedule.channelIndex,
                                isOn = schedule.targetOn
                            )
                        }
                    }
                }

                // Always re-arm the next upcoming daily schedule
                DailyScheduleAlarmScheduler.syncAlarms(appContext, prefs.dailySchedules)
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
                DailyScheduleAlarmScheduler.syncAlarms(appContext, prefs.dailySchedules)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
