package id.sarama.smartiot

import id.sarama.smartiot.data.DeviceScheduleSyncClient
import id.sarama.smartiot.model.DailySchedule
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DeviceScheduleSyncClientTest {

    private val client = DeviceScheduleSyncClient()

    @Test
    fun encodeSchedulesJson_encodesDaysBitmaskAndFields() {
        val schedules = listOf(
            DailySchedule(
                id = "s1",
                label = "Teras",
                channelIndex = 2,
                targetOn = true,
                hour = 18,
                minute = 30,
                daysOfWeek = setOf(1, 3, 7), // Sen(1), Rab(4), Min(64) -> 69
                enabled = true
            )
        )
        val arr = JSONArray(client.encodeSchedulesJson(schedules))
        assertEquals(1, arr.length())
        val obj = arr.getJSONObject(0)
        assertEquals(2, obj.getInt("ch"))
        assertTrue(obj.getBoolean("on"))
        assertEquals(18, obj.getInt("h"))
        assertEquals(30, obj.getInt("m"))
        assertEquals(69, obj.getInt("days"))
        assertTrue(obj.getBoolean("en"))
    }

    @Test
    fun encodeSchedulesJson_capsAtMax16Schedules() {
        val many = (1..20).map { i ->
            DailySchedule(
                id = "s$i",
                label = "S$i",
                channelIndex = i % 8,
                targetOn = i % 2 == 0,
                hour = i % 24,
                minute = 0,
                daysOfWeek = DailySchedule.ALL_DAYS.toSet(),
                enabled = true
            )
        }
        val arr = JSONArray(client.encodeSchedulesJson(many))
        assertEquals(DeviceScheduleSyncClient.MAX_DEVICE_SCHEDULES, arr.length())
    }
}
