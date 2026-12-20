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
import java.util.concurrent.TimeUnit

/**
 * Syncs daily schedules from the Android app directly to the ESP32 offline scheduler
 * (`POST http://<local-ip>/schedules`) so schedules keep running in WIB (UTC+7)
 * even when the phone is off or Blynk Cloud is unreachable.
 */
class DeviceScheduleSyncClient(
    private val hostValidator: LocalOtaClient = LocalOtaClient()
) {
    companion object {
        const val MAX_DEVICE_SCHEDULES = 16
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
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

    suspend fun pushSchedules(
        hostOrIp: String,
        schedules: List<DailySchedule>,
        otaToken: String = ""
    ): Result<Int> = withContext(Dispatchers.IO) {
        val safeHost = hostValidator.sanitizeAndValidateLocalHost(hostOrIp)
            .getOrElse { return@withContext Result.failure(it) }

        val limitedCount = minOf(schedules.size, MAX_DEVICE_SCHEDULES)
        val payload = encodeSchedulesJson(schedules)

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
                Result.success(limitedCount)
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
