package com.example

import com.example.data.DailyScheduleAlarmScheduler
import com.example.model.DailySchedule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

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
}
