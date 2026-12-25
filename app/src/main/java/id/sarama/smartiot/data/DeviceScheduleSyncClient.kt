package id.sarama.smartiot.data

import id.sarama.smartiot.model.DailySchedule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.TimeZone
import java.util.concurrent.TimeUnit

data class ScheduleSyncResult(
    val syncedCount: Int,
    val deviceTimezoneLabel: String?,
    val deviceTimezoneOffsetMin: Int?
)

/**
 * Syncs daily schedules and timezone offset (WIB/WITA/WIT or any UTC offset) from the Android
 * app directly to the ESP32 offline scheduler (`POST http://<local-ip>/schedules`) so schedules
 * keep running accurately even when the phone is off or Blynk Cloud is unreachable.
 */
class DeviceScheduleSyncClient(
    private val hostValidator: LocalOtaClient = LocalOtaClient()
) {
    companion object {
        const val MAX_DEVICE_SCHEDULES = 16
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        fun currentTimezoneOffsetMinutes(
            timeZone: TimeZone = TimeZone.getDefault(),
            nowMillis: Long = System.currentTimeMillis()
        ): Int = (timeZone.getOffset(nowMillis) / 60_000).coerceIn(-720, 840)

        fun formatTimezoneLabel(offsetMinutes: Int): String = when (offsetMinutes) {
            420 -> "WIB"
            480 -> "WITA"
            540 -> "WIT"
            0 -> "UTC"
            else -> {
                val sign = if (offsetMinutes >= 0) "+" else "-"
                val absMin = kotlin.math.abs(offsetMinutes)
                val h = absMin / 60
                val m = absMin % 60
                if (m == 0) "UTC$sign$h" else String.format(java.util.Locale.US, "UTC%s%d:%02d", sign, h, m)
            }
        }
    }

    private val client: OkHttpClient by lazy {
        SharedHttpClient.base.newBuilder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .writeTimeout(6, TimeUnit.SECONDS)
            .build()
    }

    fun encodeSchedulesJson(schedules: List<DailySchedule>): String {
        val array = JSONArray()
        schedules.take(MAX_DEVICE_SCHEDULES).forEach { s ->
            var daysMask = 0
            s.daysOfWeek.forEach { isoDay ->
                if (isoDay in 1..7) {
                    daysMask = daysMask or (1 shl (isoDay - 1))
                }
            }
            val obj = JSONObject().apply {
                put("ch", s.channelIndex)
                put("on", s.targetOn)
                put("h", s.hour.coerceIn(0, 23))
                put("m", s.minute.coerceIn(0, 59))
                put("days", daysMask)
                put("en", s.enabled)
            }
            array.put(obj)
        }
        return array.toString()
    }

    /**
     * Wraps the schedule array in an object containing `tzOffsetMin` and `epoch`.
     * Older firmware (v2.3.8) extracts `[...]` directly, keeping backward compatibility.
     */
    fun encodeSyncPayloadJson(
        schedules: List<DailySchedule>,
        tzOffsetMin: Int = currentTimezoneOffsetMinutes(),
        epochSec: Long = System.currentTimeMillis() / 1000L
    ): String {
        val schedulesArray = JSONArray(encodeSchedulesJson(schedules))
        return JSONObject().apply {
            put("tzOffsetMin", tzOffsetMin)
            put("epoch", epochSec)
            put("schedules", schedulesArray)
        }.toString()
    }

    internal fun parseSyncResponse(body: String, fallbackCount: Int): ScheduleSyncResult {
        if (body.isBlank()) {
            return ScheduleSyncResult(
                syncedCount = fallbackCount,
                deviceTimezoneLabel = null,
                deviceTimezoneOffsetMin = null
            )
        }
        return runCatching {
            val root = JSONObject(body)
            val tzLabel = root.optString("tz").trim().takeIf { it.isNotEmpty() }
            val tzOffset = if (root.has("tzOffsetMin") && !root.isNull("tzOffsetMin")) {
                root.optInt("tzOffsetMin")
            } else {
                null
            }
            ScheduleSyncResult(
                syncedCount = fallbackCount,
                deviceTimezoneLabel = tzLabel,
                deviceTimezoneOffsetMin = tzOffset
            )
        }.getOrElse {
            ScheduleSyncResult(
                syncedCount = fallbackCount,
                deviceTimezoneLabel = null,
                deviceTimezoneOffsetMin = null
            )
        }
    }

    suspend fun pushSchedules(
        hostOrIp: String,
        schedules: List<DailySchedule>,
        otaToken: String = "",
        tzOffsetMin: Int = currentTimezoneOffsetMinutes(),
        epochSec: Long = System.currentTimeMillis() / 1000L
    ): Result<ScheduleSyncResult> = withContext(Dispatchers.IO) {
        val safeHost = hostValidator.sanitizeAndValidateLocalHost(hostOrIp)
            .getOrElse { return@withContext Result.failure(it) }

        val limitedCount = minOf(schedules.size, MAX_DEVICE_SCHEDULES)
        val payload = encodeSyncPayloadJson(
            schedules = schedules,
            tzOffsetMin = tzOffsetMin,
            epochSec = epochSec
        )

        val requestBuilder = Request.Builder()
            .url("http://$safeHost/schedules")
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))

        val cleanToken = otaToken.trim()
        if (cleanToken.isNotEmpty()) {
            requestBuilder.header("X-OTA-Token", cleanToken)
        }

        return@withContext try {
            client.newCall(requestBuilder.build()).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val errMsg = runCatching {
                        JSONObject(body).optString("error")
                    }.getOrNull()?.takeIf { it.isNotBlank() }
                        ?: "Sinkronisasi jadwal gagal (HTTP ${response.code})"
                    return@withContext Result.failure(IOException(errMsg))
                }
                Result.success(parseSyncResponse(body, limitedCount))
            }
        } catch (e: Exception) {
            Result.failure(
                IOException(
                    "Tidak dapat menjangkau $safeHost. Pastikan ponsel dan alat di Wi-Fi yang sama.",
                    e
                )
            )
        }
    }
}
