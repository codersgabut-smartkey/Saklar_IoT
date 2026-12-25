package id.sarama.smartiot

import id.sarama.smartiot.data.DeviceScheduleSyncClient
import id.sarama.smartiot.model.DailySchedule
import org.json.JSONArray
import org.json.JSONObject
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

    @Test
    fun formatTimezoneLabel_formatsIndonesianAndGeneralOffsets() {
        assertEquals("WIB", DeviceScheduleSyncClient.formatTimezoneLabel(420))
        assertEquals("WITA", DeviceScheduleSyncClient.formatTimezoneLabel(480))
        assertEquals("WIT", DeviceScheduleSyncClient.formatTimezoneLabel(540))
        assertEquals("UTC", DeviceScheduleSyncClient.formatTimezoneLabel(0))
        assertEquals("UTC+5:30", DeviceScheduleSyncClient.formatTimezoneLabel(330))
        assertEquals("UTC-5", DeviceScheduleSyncClient.formatTimezoneLabel(-300))
    }

    @Test
    fun encodeSyncPayloadJson_includesTimezoneEpochAndLegacyArray() {
        val schedules = listOf(
            DailySchedule(
                id = "s1",
                label = "Teras",
                channelIndex = 0,
                targetOn = true,
                hour = 19,
                minute = 0,
                daysOfWeek = setOf(1, 2),
                enabled = true
            )
        )
        val raw = client.encodeSyncPayloadJson(
            schedules = schedules,
            tzOffsetMin = 480,
            epochSec = 1_766_650_000L
        )
        val root = JSONObject(raw)
        assertEquals(480, root.getInt("tzOffsetMin"))
        assertEquals(1_766_650_000L, root.getLong("epoch"))
        val arr = root.getJSONArray("schedules")
        assertEquals(1, arr.length())
        assertEquals(19, arr.getJSONObject(0).getInt("h"))
        // Ensure legacy v2.3.8 firmware slicing between '[' and ']' still gets valid array
        val sliced = raw.substring(raw.indexOf('['), raw.lastIndexOf(']') + 1)
        assertEquals(1, JSONArray(sliced).length())
    }

    @Test
    fun parseSyncResponse_detectsNewAndLegacyFirmwareTimezone() {
        val v239 = client.parseSyncResponse(
            """{"tz":"WITA","tzOffsetMin":480,"timeValid":true,"schedules":[]}""",
            fallbackCount = 3
        )
        assertEquals(3, v239.syncedCount)
        assertEquals("WITA", v239.deviceTimezoneLabel)
        assertEquals(480, v239.deviceTimezoneOffsetMin)

        val v238 = client.parseSyncResponse(
            """{"tz":"WIB","timeValid":true,"schedules":[]}""",
            fallbackCount = 2
        )
        assertEquals(2, v238.syncedCount)
        assertEquals("WIB", v238.deviceTimezoneLabel)
        assertEquals(null, v238.deviceTimezoneOffsetMin)

        val empty = client.parseSyncResponse("", fallbackCount = 1)
        assertEquals(1, empty.syncedCount)
        assertEquals(null, empty.deviceTimezoneLabel)
        assertEquals(null, empty.deviceTimezoneOffsetMin)
    }
}
