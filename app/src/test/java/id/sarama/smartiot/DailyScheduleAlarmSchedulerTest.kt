package id.sarama.smartiot

import id.sarama.smartiot.data.DailyScheduleAlarmScheduler
import id.sarama.smartiot.model.DailySchedule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DailyScheduleAlarmSchedulerTest {

    @Test
    fun computeNextTriggerMillis_returnsNullWhenAllDisabled() {
        val disabled = listOf(
            DailySchedule(
                id = "d1",
                label = "Malam",
                channelIndex = 0,
                targetOn = true,
                hour = 18,
                minute = 0,
                daysOfWeek = setOf(1, 2, 3, 4, 5),
                enabled = false
            )
        )
        assertNull(DailyScheduleAlarmScheduler.computeNextTriggerMillis(disabled, System.currentTimeMillis()))
    }

    @Test
    fun nextOccurrenceFor_picksUpcomingTimeSameDayOrNextValidDay() {
        val base = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 18, 10, 0, 0) // Friday -> ISO 5
            set(Calendar.MILLISECOND, 0)
        }
        val laterToday = DailySchedule(
            id = "s1",
            label = "Siang",
            channelIndex = 0,
            targetOn = true,
            hour = 12,
            minute = 30,
            daysOfWeek = setOf(5),
            enabled = true
        )
        val nextMs = DailyScheduleAlarmScheduler.nextOccurrenceFor(laterToday, base.timeInMillis)
        assertNotNull(nextMs)
        val resultCal = Calendar.getInstance().apply { timeInMillis = nextMs!! }
        assertEquals(18, resultCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(12, resultCal.get(Calendar.HOUR_OF_DAY))
        assertEquals(30, resultCal.get(Calendar.MINUTE))

        val earlierToday = laterToday.copy(id = "s2", hour = 9, minute = 0)
        val nextWeekMs = DailyScheduleAlarmScheduler.nextOccurrenceFor(earlierToday, base.timeInMillis)
        assertNotNull(nextWeekMs)
        assertTrue(nextWeekMs!! > base.timeInMillis)
        val weekCal = Calendar.getInstance().apply { timeInMillis = nextWeekMs }
        assertEquals(25, weekCal.get(Calendar.DAY_OF_MONTH))
        assertEquals(9, weekCal.get(Calendar.HOUR_OF_DAY))
    }

    @Test
    fun findDueSchedules_handlesDozeDelayWithinGraceWindow() {
        val schedule = DailySchedule(
            id = "s_doze",
            label = "Lampu Teras",
            channelIndex = 0,
            targetOn = true,
            hour = 18,
            minute = 0,
            daysOfWeek = setOf(5), // Friday
            enabled = true
        )

        // Exact time (18:00)
        val exactCal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 18, 18, 0, 10)
            set(Calendar.MILLISECOND, 0)
        }
        val exactDue = DailyScheduleAlarmScheduler.findDueSchedules(listOf(schedule), exactCal.timeInMillis)
        assertEquals(1, exactDue.size)
        assertEquals("s_doze", exactDue[0].first.id)

        // Delayed by 7 minutes due to Doze mode (18:07)
        val delayedCal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 18, 18, 7, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val delayedDue = DailyScheduleAlarmScheduler.findDueSchedules(listOf(schedule), delayedCal.timeInMillis)
        assertEquals(1, delayedDue.size)
        assertEquals(exactDue[0].second, delayedDue[0].second)

        // Outside 15-minute grace window (18:16)
        val tooLateCal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 18, 18, 16, 0)
            set(Calendar.MILLISECOND, 0)
        }
        assertTrue(DailyScheduleAlarmScheduler.findDueSchedules(listOf(schedule), tooLateCal.timeInMillis).isEmpty())
    }

    @Test
    fun findDueSchedules_handlesMidnightWrapAround() {
        val lateNight = DailySchedule(
            id = "s_midnight",
            label = "Malam",
            channelIndex = 1,
            targetOn = false,
            hour = 23,
            minute = 55,
            daysOfWeek = setOf(5), // Friday
            enabled = true
        )

        // Woke up Saturday 00:03 (8 minutes after Friday 23:55)
        val saturdayEarly = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 19, 0, 3, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val due = DailyScheduleAlarmScheduler.findDueSchedules(listOf(lateNight), saturdayEarly.timeInMillis)
        assertEquals(1, due.size)
        assertEquals("s_midnight", due[0].first.id)
        val expectedFridayKey = DailyScheduleAlarmScheduler.buildDayKey(
            Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 18, 23, 55, 0) }
        )
        assertEquals(expectedFridayKey, due[0].second)
    }

    @Test
    fun buildTriggerKey_scopesScheduleIdByDeviceId() {
        assertEquals(
            "dev_1:sched_a",
            DailyScheduleAlarmScheduler.buildTriggerKey("dev_1", "sched_a")
        )
        assertEquals(
            "dev_2:sched_a",
            DailyScheduleAlarmScheduler.buildTriggerKey("dev_2", "sched_a")
        )
        assertEquals(
            "sched_a",
            DailyScheduleAlarmScheduler.buildTriggerKey("", "sched_a")
        )
    }

    @Test
    fun persistedChannelTimers_roundTripEncodeDecodePreservesDeviceIdAndFields() {
        val sample = listOf(
            id.sarama.smartiot.data.PersistedChannelTimer(
                deviceId = "dev_1",
                channelIndex = 0,
                targetOn = true,
                triggerAtMillis = 1_760_000_000_000L
            ),
            id.sarama.smartiot.data.PersistedChannelTimer(
                deviceId = "dev_2",
                channelIndex = 5,
                targetOn = false,
                triggerAtMillis = 1_760_000_120_000L
            )
        )
        val encoded = DailyScheduleAlarmScheduler.encodePersistedTimers(sample)
        val decoded = DailyScheduleAlarmScheduler.decodePersistedTimers("$encoded\nbad\tline\n\n")
        assertEquals(sample, decoded)
        assertTrue(DailyScheduleAlarmScheduler.decodePersistedTimers("").isEmpty())
    }

    @Test
    fun collectAlarmManagedSchedules_skipsOfflineSyncedDevicesWhileKeepingUnsyncedModules() {
        val schedJson = """[{"id":"s1","label":"Lampu","channelIndex":0,"targetOn":true,"hour":18,"minute":0,"days":[1,2,3,4,5,6,7],"enabled":true}]"""
        val devices = listOf(
            id.sarama.smartiot.model.DeviceProfile(
                id = "dev_1",
                name = "Modul 1",
                dailySchedulesJson = schedJson,
                offlineSchedulesSynced = true
            ),
            id.sarama.smartiot.model.DeviceProfile(
                id = "dev_2",
                name = "Modul 2",
                dailySchedulesJson = schedJson,
                offlineSchedulesSynced = false
            )
        )
        val managed = DailyScheduleAlarmScheduler.collectAlarmManagedSchedules(devices)
        assertEquals(1, managed.size)
        assertEquals("s1", managed[0].id)
    }
}
