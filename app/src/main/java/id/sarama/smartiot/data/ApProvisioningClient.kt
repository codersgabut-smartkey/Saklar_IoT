package id.sarama.smartiot.data

import id.sarama.smartiot.model.FirmwareSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.io.EOFException
import java.io.IOException
import java.net.SocketException
import java.util.concurrent.TimeUnit

/**
 * Communicates directly with the ESP32 SoftAP provisioning web server
 * ("SWITCH_SETUP" at http://192.168.4.1) using its /scan and /save endpoints.
 */
class ApProvisioningClient {

    private val client: OkHttpClient by lazy {
        SharedHttpClient.base.newBuilder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .writeTimeout(6, TimeUnit.SECONDS)
            .build()
    }

    suspend fun scanWifiNetworks(): Result<List<String>> = withContext(Dispatchers.IO) {
        val first = fetchScanListOnce()
        if (first.isSuccess && first.getOrDefault(emptyList()).isNotEmpty()) {
            return@withContext first
        }
        if (first.isFailure) return@withContext first

        // Firmware v2.3.12+ uses truly non-blocking async /scan; retry briefly if scan is still completing
        delay(1_800L)
        fetchScanListOnce()
    }

    private fun fetchScanListOnce(): Result<List<String>> {
        val request = Request.Builder()
            .url("${FirmwareSpec.AP_BASE_URL}/scan")
            .get()
            .build()

        return try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return Result.failure(
                        IOException("Gagal memindai Wi-Fi dari alat (HTTP ${response.code})")
                    )
                }
                val body = response.body?.string().orEmpty().trim()
                val jsonArray = JSONArray(body)
                val networks = buildList {
                    for (i in 0 until jsonArray.length()) {
                        val ssid = jsonArray.optString(i).trim()
                        if (ssid.isNotEmpty() && !contains(ssid)) {
                            add(ssid)
                        }
                    }
                }
                Result.success(networks)
            }
        } catch (e: Exception) {
            Result.failure(
                IOException(
                    "Tidak dapat menjangkau ${FirmwareSpec.AP_BASE_URL}. Hubungkan ponsel ke Wi-Fi \"${FirmwareSpec.AP_SSID}\" terlebih dahulu.",
                    e
                )
            )
        }
    }

    suspend fun saveConfiguration(
        ssid: String,
        password: String,
        blynkToken: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val formBody = FormBody.Builder()
            .add("ssid", ssid.trim())
            .add("pass", password)
            .add("token", blynkToken.trim())
            .build()

        val request = Request.Builder()
            .url("${FirmwareSpec.AP_BASE_URL}/save")
            .post(formBody)
            .build()

        return@withContext try {
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    Result.success(Unit)
                } else {
                    Result.failure(IOException("Gagal menyimpan pengaturan Wi-Fi alat (HTTP ${response.code})"))
                }
            }
        } catch (e: EOFException) {
            // Firmware calls ESP.restart() immediately inside /save handler,
            // which can close the socket before sending an HTTP response body.
            Result.success(Unit)
        } catch (e: SocketException) {
            if (e.message?.contains("reset", ignoreCase = true) == true ||
                e.message?.contains("closed", ignoreCase = true) == true
            ) {
                Result.success(Unit)
            } else {
                Result.failure(
                    IOException(
                        "Gagal mengirim pengaturan ke ${FirmwareSpec.AP_BASE_URL}. Pastikan ponsel terhubung ke \"${FirmwareSpec.AP_SSID}\".",
                        e
                    )
                )
            }
        } catch (e: IOException) {
            Result.failure(
                IOException(
                    "Tidak dapat menjangkau ${FirmwareSpec.AP_BASE_URL}. Hubungkan ponsel ke \"${FirmwareSpec.AP_SSID}\" terlebih dahulu.",
                    e
                )
            )
        }
    }
}
