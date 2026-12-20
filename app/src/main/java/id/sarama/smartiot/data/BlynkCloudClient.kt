package id.sarama.smartiot.data

import id.sarama.smartiot.model.FirmwareSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException

/**
 * Real Blynk Cloud HTTP REST API client for controlling and syncing
 * the ESP32 Smart Switch over the Internet using V1..V12.
 */
class BlynkCloudClient {

    private val client: OkHttpClient
        get() = SharedHttpClient.base

    suspend fun isHardwareConnected(host: String, token: String): Result<Boolean> =
        withContext(Dispatchers.IO) {
            val cleanToken = token.trim()
            if (cleanToken.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("Kunci Akses Blynk belum diisi"))
            }

            val url = HttpUrl.Builder()
                .scheme("https")
                .host(sanitizeHost(host))
                .addPathSegments("external/api/isHardwareConnected")
                .addQueryParameter("token", cleanToken)
                .build()

            executeGet(url).map { body ->
                body.trim().equals("true", ignoreCase = true)
            }
        }

    suspend fun getAllRelayStates(host: String, token: String): Result<Map<Int, Boolean>> =
        withContext(Dispatchers.IO) {
            val cleanToken = token.trim()
            if (cleanToken.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("Kunci Akses Blynk belum diisi"))
            }

            val urlBuilder = HttpUrl.Builder()
                .scheme("https")
                .host(sanitizeHost(host))
                .addPathSegments("external/api/get")
                .addQueryParameter("token", cleanToken)

            for (i in 1..FirmwareSpec.RELAY_COUNT) {
                urlBuilder.addQueryParameter("v$i", null)
            }

            executeGet(urlBuilder.build()).mapCatching { body ->
                val result = mutableMapOf<Int, Boolean>()
                val trimmed = body.trim()
                if (trimmed.startsWith("{")) {
                    val json = JSONObject(trimmed)
                    for (idx in 0 until FirmwareSpec.RELAY_COUNT) {
                        val keyLower = "v${idx + 1}"
                        val keyUpper = "V${idx + 1}"
                        val raw = when {
                            json.has(keyLower) -> json.opt(keyLower)
                            json.has(keyUpper) -> json.opt(keyUpper)
                            else -> null
                        }
                        if (raw != null) {
                            result[idx] = parsePinBoolean(raw)
                        }
                    }
                }
                result
            }
        }

    suspend fun setRelay(
        host: String,
        token: String,
        channelIndex: Int,
        isOn: Boolean
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val cleanToken = token.trim()
        if (cleanToken.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Kunci Akses Blynk belum diisi"))
        }
        val pinName = "v${channelIndex + 1}"
        val value = if (isOn) "1" else "0"

        val url = HttpUrl.Builder()
            .scheme("https")
            .host(sanitizeHost(host))
            .addPathSegments("external/api/update")
            .addQueryParameter("token", cleanToken)
            .addQueryParameter(pinName, value)
            .build()

        executeGet(url).map { Unit }
    }

    /**
     * Sends a clean rising-edge pulse (0 -> 1 -> 600ms -> 0) to match firmware BLYNK_WRITE
     * edge detection for V9 (ALL ON), V10 (ALL OFF), V11 (REBOOT), and V12 (WIFI SETUP).
     */
    suspend fun pulseVirtualPin(
        host: String,
        token: String,
        virtualPinNumber: Int,
        skipPreLow: Boolean = false
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val cleanToken = token.trim()
        if (cleanToken.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Kunci Akses Blynk belum diisi"))
        }
        val pinName = "v$virtualPinNumber"
        val safeHost = sanitizeHost(host)

        val lowUrl = HttpUrl.Builder()
            .scheme("https")
            .host(safeHost)
            .addPathSegments("external/api/update")
            .addQueryParameter("token", cleanToken)
            .addQueryParameter(pinName, "0")
            .build()

        val highUrl = HttpUrl.Builder()
            .scheme("https")
            .host(safeHost)
            .addPathSegments("external/api/update")
            .addQueryParameter("token", cleanToken)
            .addQueryParameter(pinName, "1")
            .build()

        if (!skipPreLow) {
            // Ensure pin starts LOW before raising HIGH so firmware `if (now && !last)` always fires
            val preLowResult = executeGet(lowUrl)
            if (preLowResult.isFailure) return@withContext preLowResult.map { Unit }
            delay(120)
        }

        val highResult = executeGet(highUrl)
        if (highResult.isFailure) return@withContext highResult.map { Unit }

        delay(500)

        executeGet(lowUrl).map { Unit }
    }

    private fun executeGet(url: HttpUrl): Result<String> {
        val request = Request.Builder().url(url).get().build()
        return try {
            client.newCall(request).execute().use { response ->
                val bodyStr = response.body?.string().orEmpty()
                if (response.isSuccessful) {
                    Result.success(bodyStr)
                } else {
                    val errorMsg = extractErrorMessage(bodyStr, response.code)
                    Result.failure(IOException(errorMsg))
                }
            }
        } catch (e: IOException) {
            Result.failure(IOException("Gangguan jaringan: ${e.message ?: "Tidak dapat terhubung ke layanan Blynk"}", e))
        }
    }

    private fun parsePinBoolean(raw: Any): Boolean = when (raw) {
        is Boolean -> raw
        is Number -> raw.toInt() != 0
        is String -> raw.trim() == "1" || raw.trim().equals("true", ignoreCase = true)
        else -> false
    }

    private fun extractErrorMessage(body: String, code: Int): String {
        return try {
            val json = JSONObject(body)
            val errObj = json.optJSONObject("error")
            errObj?.optString("message")?.takeIf { it.isNotBlank() }
                ?: "Blynk HTTP $code"
        } catch (_: Exception) {
            if (code == 400) "Kunci Akses Blynk atau wilayah layanan tidak valid"
            else "Layanan Blynk gagal merespons (HTTP $code)"
        }
    }

    private fun sanitizeHost(host: String): String {
        val cleaned = host.trim()
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore("/")
        return cleaned.ifBlank { "blynk.cloud" }
    }
}
