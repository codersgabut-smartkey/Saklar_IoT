package id.sarama.smartiot.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import id.sarama.smartiot.model.FirmwareSpec
import id.sarama.smartiot.model.OtaDeviceInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import org.json.JSONObject
import java.io.EOFException
import java.io.IOException
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume

/**
 * Local WiFi HTTP OTA firmware update client for the Sarama Smart Switch ESP32.
 *
 * Security & reliability guarantees:
 * - Strictly restricts cleartext HTTP OTA requests to local LAN private IPs or `.local` mDNS hosts.
 * - Validates ESP32 firmware binary header (magic byte 0xE9) and file size before flashing.
 * - Streams `.bin` payload with real-time progress reporting (0..100%).
 * - Auto-discovers `Sarama_IoT` over local WiFi via Android NsdManager (`_http._tcp.`).
 */
class LocalOtaClient {

    companion object {
        private const val UPLOAD_CHUNK_BYTES = 8 * 1024
        private const val SUBNET_TCP_PROBE_TIMEOUT_MS = 350
        private const val SUBNET_SCAN_CONCURRENCY = 48
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        internal fun isPrivateLanIpv4Address(host: String): Boolean {
            val parts = host.split(".")
            if (parts.size != 4) return false
            val nums = parts.map { it.toIntOrNull() ?: return false }
            if (nums.any { it !in 0..255 }) return false
            val a = nums[0]
            val b = nums[1]
            return when {
                a == 10 -> true
                a == 192 && b == 168 -> true
                a == 172 && b in 16..31 -> true
                a == 169 && b == 254 -> true
                else -> false
            }
        }

        internal fun extractIpv4SubnetPrefix(ip: String): String? {
            val trimmed = ip.trim()
            if (!isPrivateLanIpv4Address(trimmed)) return null
            val lastDot = trimmed.lastIndexOf('.')
            if (lastDot <= 0) return null
            return trimmed.substring(0, lastDot + 1)
        }

        internal fun buildSubnetScanCandidates(localIp: String, skipHost: String = ""): List<String> {
            val prefix = extractIpv4SubnetPrefix(localIp) ?: return emptyList()
            val cleanLocal = localIp.trim()
            val cleanSkip = skipHost.trim()
            return buildList(253) {
                for (octet in 2..254) {
                    val candidate = "$prefix$octet"
                    if (candidate != cleanLocal && candidate != cleanSkip) {
                        add(candidate)
                    }
                }
            }
        }

        internal fun isSaramaOtaDevice(info: OtaDeviceInfo): Boolean {
            if (info.firmwareVersion.isBlank()) return false
            return info.deviceId.contains("SMART_SWITCH", ignoreCase = true) ||
                info.deviceId.contains("SRM", ignoreCase = true) ||
                info.hostname.contains("sarama", ignoreCase = true) ||
                info.hostname.contains("smartswitch", ignoreCase = true)
        }

        internal fun parseOtaInfoJson(body: String, fallbackHost: String): OtaDeviceInfo {
            val json = JSONObject(body)
            return OtaDeviceInfo(
                deviceId = json.optString("device", FirmwareSpec.DEVICE_ID),
                hostname = json.optString("hostname", FirmwareSpec.DEVICE_HOSTNAME),
                firmwareVersion = json.optString("fw", "").trim(),
                ipAddress = json.optString("ip", fallbackHost),
                freeHeap = json.optLong("heap", 0L),
                authRequired = json.optBoolean("authRequired", false),
                serial = json.optString("serial", ""),
                powerMode = json.optInt("powerMode", 0),
                maxAllocHeap = json.optLong("maxAllocHeap", 0L),
                minFreeHeap = json.optLong("minHeap", 0L),
                rssi = if (json.has("rssi")) json.optInt("rssi") else null,
                uptimeSec = json.optLong("uptimeSec", 0L),
                resetReason = json.optString("resetReason", ""),
                otaPendingVerify = json.optBoolean("otaPendingVerify", false),
                bleActive = json.optBoolean("ble", false),
                blynkTls = json.optBoolean("blynkTls", false)
            )
        }

        internal fun parseLocalRelaysJson(body: String): Map<Int, Boolean>? = runCatching {
            val json = JSONObject(body)
            val arr = json.optJSONArray("relays") ?: return@runCatching null
            val out = LinkedHashMap<Int, Boolean>(FirmwareSpec.RELAY_COUNT)
            for (i in 0 until minOf(arr.length(), FirmwareSpec.RELAY_COUNT)) {
                out[i] = arr.optBoolean(i, false)
            }
            out.takeIf { it.isNotEmpty() }
        }.getOrNull()
    }

    private val infoClient: OkHttpClient by lazy {
        SharedHttpClient.base.newBuilder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .writeTimeout(5, TimeUnit.SECONDS)
            .build()
    }

    private val lanClient: OkHttpClient by lazy {
        SharedHttpClient.base.newBuilder()
            .connectTimeout(1500, TimeUnit.MILLISECONDS)
            .readTimeout(2500, TimeUnit.MILLISECONDS)
            .writeTimeout(2500, TimeUnit.MILLISECONDS)
            .build()
    }

    fun isDeviceOnWifi(context: Context): Boolean = runCatching {
        val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return@runCatching false
        val activeNetwork = cm.activeNetwork ?: return@runCatching false
        val caps = cm.getNetworkCapabilities(activeNetwork) ?: return@runCatching false
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }.getOrDefault(false)

    private val uploadClient: OkHttpClient by lazy {
        SharedHttpClient.base.newBuilder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(90, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .build()
    }

    fun sanitizeAndValidateLocalHost(rawHost: String): Result<String> {
        val cleaned = rawHost.trim()
            .removePrefix("http://")
            .removePrefix("https://")
            .substringBefore("/")
            .substringBefore(":")
            .trim()

        if (cleaned.isEmpty()) {
            return Result.failure(
                IllegalArgumentException("Masukkan alamat IP perangkat atau ${FirmwareSpec.DEFAULT_OTA_HOST}")
            )
        }

        val isMdnsLocal = cleaned.endsWith(".local", ignoreCase = true) && cleaned.length > 6
        val isPrivateIpv4 = isPrivateLanIpv4(cleaned)

        if (!isMdnsLocal && !isPrivateIpv4) {
            return Result.failure(
                IllegalArgumentException(
                    "Alamat harus berupa IP Wi-Fi lokal (misal 192.168.1.45) atau ${FirmwareSpec.DEFAULT_OTA_HOST}"
                )
            )
        }
        return Result.success(cleaned)
    }

    fun validateFirmwareBinary(fileName: String, bytes: ByteArray): Result<Unit> =
        ReleaseUtils.validateEsp32FirmwareBinary(fileName, bytes)

    fun buildDiscoveryFallbackHosts(
        lastKnownHost: String,
        lastKnownHostname: String
    ): List<String> {
        val unique = LinkedHashMap<String, String>()
        fun addCandidate(raw: String) {
            val valid = sanitizeAndValidateLocalHost(raw).getOrNull() ?: return
            unique.putIfAbsent(valid.lowercase(), valid)
        }
        if (lastKnownHost.isNotBlank()) {
            addCandidate(lastKnownHost)
        }
        val cleanHostname = lastKnownHostname.trim()
        if (cleanHostname.isNotBlank()) {
            val mdnsHost = if (cleanHostname.endsWith(".local", ignoreCase = true)) {
                cleanHostname
            } else {
                "$cleanHostname.local"
            }
            addCandidate(mdnsHost)
        }
        addCandidate(FirmwareSpec.DEFAULT_OTA_HOST)
        return unique.values.toList()
    }

    suspend fun discoverEsp32OnWifi(
        context: Context,
        timeoutMs: Long = 3_000L,
        lastKnownHost: String = "",
        lastKnownHostname: String = "",
        skipLastKnown: Boolean = false
    ): Result<String> = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext

        // 1. NSD/mDNS discovery + live /ota/info verification (ignores stale Android NSD cache)
        val nsdIp = discoverViaNsd(appCtx, timeoutMs)
        if (!nsdIp.isNullOrBlank()) {
            val verified = checkDeviceInfo(nsdIp, fastProbe = true).getOrNull()
            if (verified != null && isSaramaOtaDevice(verified)) {
                return@withContext Result.success(verified.ipAddress.ifBlank { nsdIp })
            }
        }

        // 2. Fallback: probe unique hostname .local, default hostname, and last known IP (if not already failed)
        val candidates = buildDiscoveryFallbackHosts(
            lastKnownHost = if (skipLastKnown) "" else lastKnownHost,
            lastKnownHostname = lastKnownHostname
        )
        for (candidate in candidates) {
            val probe = checkDeviceInfo(candidate, fastProbe = true)
            if (probe.isSuccess) {
                val info = probe.getOrThrow()
                if (isSaramaOtaDevice(info)) {
                    return@withContext Result.success(info.ipAddress.ifBlank { candidate })
                }
            }
        }

        // 3. Fast parallel /24 Wi-Fi subnet scan for routers that block mDNS multicast or changed DHCP IP
        val localWifiIp = getLocalWifiIpv4(appCtx)
        if (!localWifiIp.isNullOrBlank()) {
            val scannedIp = scanSubnetForEsp32(
                localIp = localWifiIp,
                skipHost = if (skipLastKnown) lastKnownHost else ""
            )
            if (!scannedIp.isNullOrBlank()) {
                return@withContext Result.success(scannedIp)
            }
        }

        Result.failure(
            IOException(
                "Perangkat belum ditemukan otomatis di Wi-Fi ini. Pastikan ponsel dan perangkat di Wi-Fi yang sama, atau ketik alamat IP secara manual."
            )
        )
    }

    private fun getLocalWifiIpv4(context: Context): String? = runCatching {
        val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return@runCatching null
        val activeNetwork = cm.activeNetwork ?: return@runCatching null
        val caps = cm.getNetworkCapabilities(activeNetwork) ?: return@runCatching null
        if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return@runCatching null
        val linkProps = cm.getLinkProperties(activeNetwork) ?: return@runCatching null
        linkProps.linkAddresses
            .mapNotNull { it.address as? Inet4Address }
            .mapNotNull { it.hostAddress }
            .firstOrNull { isPrivateLanIpv4Address(it) }
    }.getOrNull()

    private suspend fun scanSubnetForEsp32(localIp: String, skipHost: String = ""): String? = coroutineScope {
        val candidates = buildSubnetScanCandidates(localIp, skipHost)
        if (candidates.isEmpty()) return@coroutineScope null

        val found = AtomicReference<String?>(null)
        val semaphore = Semaphore(SUBNET_SCAN_CONCURRENCY)

        candidates.map { ip ->
            async(Dispatchers.IO) {
                if (found.get() != null) return@async
                semaphore.withPermit {
                    if (found.get() != null) return@withPermit
                    if (!isTcpPortOpen(ip, 80, SUBNET_TCP_PROBE_TIMEOUT_MS)) return@withPermit
                    val info = checkDeviceInfo(ip, fastProbe = true).getOrNull() ?: return@withPermit
                    if (isSaramaOtaDevice(info)) {
                        found.compareAndSet(null, info.ipAddress.ifBlank { ip })
                    }
                }
            }
        }.awaitAll()

        found.get()
    }

    private fun isTcpPortOpen(ip: String, port: Int, timeoutMs: Int): Boolean {
        return try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(ip, port), timeoutMs)
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    suspend fun checkDeviceInfo(hostOrIp: String, fastProbe: Boolean = false): Result<OtaDeviceInfo> = withContext(Dispatchers.IO) {
        val safeHost = sanitizeAndValidateLocalHost(hostOrIp).getOrElse { return@withContext Result.failure(it) }
        val request = Request.Builder()
            .url("http://$safeHost/ota/info")
            .get()
            .build()

        val client = if (fastProbe) lanClient else infoClient
        return@withContext try {
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IOException("Perangkat tidak merespons layanan pembaruan (HTTP ${response.code}).")
                    )
                }
                Result.success(parseOtaInfoJson(body, safeHost))
            }
        } catch (e: Exception) {
            Result.failure(
                IOException(
                    "Tidak dapat menjangkau $safeHost. Pastikan ponsel dan perangkat terhubung ke Wi-Fi rumah yang sama.",
                    e
                )
            )
        }
    }

    private fun buildLocalPostRequest(
        safeHost: String,
        path: String,
        jsonBody: String,
        otaToken: String
    ): Request {
        val reqBuilder = Request.Builder()
            .url("http://$safeHost$path")
            .post(jsonBody.toRequestBody(JSON_MEDIA_TYPE))
        val cleanToken = otaToken.trim()
        if (cleanToken.isNotEmpty()) {
            reqBuilder.header("X-OTA-Token", cleanToken)
        }
        return reqBuilder.build()
    }

    suspend fun getLocalRelayStates(hostOrIp: String): Result<Map<Int, Boolean>> = withContext(Dispatchers.IO) {
        val safeHost = sanitizeAndValidateLocalHost(hostOrIp).getOrElse { return@withContext Result.failure(it) }
        val request = Request.Builder()
            .url("http://$safeHost/relays")
            .get()
            .build()
        return@withContext try {
            lanClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IOException("Gagal membaca status relay LAN (HTTP ${response.code})")
                    )
                }
                val parsed = parseLocalRelaysJson(body)
                    ?: return@withContext Result.failure(IOException("Format respons /relays tidak valid"))
                Result.success(parsed)
            }
        } catch (e: Exception) {
            Result.failure(IOException("Tidak dapat menjangkau $safeHost lewat Wi-Fi lokal.", e))
        }
    }

    suspend fun setLocalRelay(
        hostOrIp: String,
        index: Int,
        turnOn: Boolean,
        otaToken: String = ""
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        if (index !in 0 until FirmwareSpec.RELAY_COUNT) {
            return@withContext Result.failure(IllegalArgumentException("Index saklar tidak valid: $index"))
        }
        val safeHost = sanitizeAndValidateLocalHost(hostOrIp).getOrElse { return@withContext Result.failure(it) }
        val payload = JSONObject().put("ch", index).put("on", turnOn).toString()
        val request = buildLocalPostRequest(safeHost, "/relay", payload, otaToken)
        return@withContext try {
            lanClient.newCall(request).execute().use { response ->
                val respBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val err = runCatching { JSONObject(respBody).optString("error") }.getOrNull()
                        ?.takeIf { it.isNotBlank() }
                        ?: "Gagal mengubah saklar via Wi-Fi lokal (HTTP ${response.code})"
                    return@withContext Result.failure(IOException(err))
                }
                Result.success(turnOn)
            }
        } catch (e: Exception) {
            Result.failure(IOException("Tidak dapat menjangkau $safeHost lewat Wi-Fi lokal.", e))
        }
    }

    suspend fun setAllLocalRelays(
        hostOrIp: String,
        turnOn: Boolean,
        otaToken: String = ""
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val safeHost = sanitizeAndValidateLocalHost(hostOrIp).getOrElse { return@withContext Result.failure(it) }
        val payload = JSONObject().put("on", turnOn).toString()
        val request = buildLocalPostRequest(safeHost, "/all", payload, otaToken)
        return@withContext try {
            lanClient.newCall(request).execute().use { response ->
                val respBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val err = runCatching { JSONObject(respBody).optString("error") }.getOrNull()
                        ?.takeIf { it.isNotBlank() }
                        ?: "Gagal menjalankan perintah massal via Wi-Fi lokal (HTTP ${response.code})"
                    return@withContext Result.failure(IOException(err))
                }
                Result.success(Unit)
            }
        } catch (e: Exception) {
            Result.failure(IOException("Tidak dapat menjangkau $safeHost lewat Wi-Fi lokal.", e))
        }
    }

    suspend fun rebootDevice(
        hostOrIp: String,
        otaToken: String = ""
    ): Result<String> = withContext(Dispatchers.IO) {
        val safeHost = sanitizeAndValidateLocalHost(hostOrIp).getOrElse { return@withContext Result.failure(it) }
        val request = buildLocalPostRequest(safeHost, "/reboot", "{}", otaToken)
        return@withContext try {
            infoClient.newCall(request).execute().use { response ->
                val respBody = response.body?.string().orEmpty()
                when {
                    response.isSuccessful -> {
                        val msg = runCatching { JSONObject(respBody).optString("message") }.getOrNull()
                            ?.takeIf { it.isNotBlank() }
                            ?: "Perangkat sedang memulai ulang lewat Wi-Fi…"
                        Result.success(msg)
                    }
                    response.code == 404 -> {
                        Result.failure(
                            UnsupportedOperationException("Endpoint /reboot belum tersedia di firmware alat")
                        )
                    }
                    else -> {
                        val err = runCatching { JSONObject(respBody).optString("error") }.getOrNull()
                            ?.takeIf { it.isNotBlank() }
                            ?: "Gagal memulai ulang perangkat (HTTP ${response.code})"
                        Result.failure(IOException(err))
                    }
                }
            }
        } catch (_: EOFException) {
            Result.success("Perangkat sedang memulai ulang lewat Wi-Fi…")
        } catch (_: SocketException) {
            Result.success("Perangkat sedang memulai ulang lewat Wi-Fi…")
        } catch (e: Exception) {
            Result.failure(
                IOException("Tidak dapat menjangkau $safeHost untuk mulai ulang.", e)
            )
        }
    }

    suspend fun setPowerOnMode(
        hostOrIp: String,
        mode: Int,
        otaToken: String = ""
    ): Result<Int> = withContext(Dispatchers.IO) {
        if (mode !in 0..2) {
            return@withContext Result.failure(IllegalArgumentException("Mode harus 0, 1, atau 2"))
        }
        val safeHost = sanitizeAndValidateLocalHost(hostOrIp).getOrElse { return@withContext Result.failure(it) }
        val payload = JSONObject().put("mode", mode).toString()
        val request = buildLocalPostRequest(safeHost, "/power-mode", payload, otaToken)
        return@withContext try {
            infoClient.newCall(request).execute().use { response ->
                val respBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val err = runCatching { JSONObject(respBody).optString("error") }.getOrNull()
                        ?.takeIf { it.isNotBlank() }
                        ?: "Gagal mengatur mode daya (HTTP ${response.code})"
                    return@withContext Result.failure(IOException(err))
                }
                Result.success(mode)
            }
        } catch (e: Exception) {
            Result.failure(
                IOException("Tidak dapat menjangkau $safeHost. Pastikan ponsel & alat di Wi-Fi yang sama.", e)
            )
        }
    }

    suspend fun uploadFirmware(
        hostOrIp: String,
        fileName: String,
        bytes: ByteArray,
        otaToken: String = "",
        onProgress: (Int) -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        val safeHost = sanitizeAndValidateLocalHost(hostOrIp).getOrElse { return@withContext Result.failure(it) }
        validateFirmwareBinary(fileName, bytes).getOrElse { return@withContext Result.failure(it) }

        val md5Hex = ReleaseUtils.md5Hex(bytes)
        var lastReportedPct = 0
        val multipartBody = Esp32MultipartRequestBody(
            fileName = fileName,
            data = bytes,
            onProgress = { pct ->
                if (pct != lastReportedPct) {
                    lastReportedPct = pct
                    onProgress(pct)
                }
            }
        )

        val requestBuilder = Request.Builder()
            .url("http://$safeHost/ota/update")
            .header("Connection", "close")
            .header("X-OTA-MD5", md5Hex)
            .post(multipartBody)

        val cleanToken = otaToken.trim()
        if (cleanToken.isNotEmpty()) {
            requestBuilder.header("X-OTA-Token", cleanToken)
        }

        val request = requestBuilder.build()

        return@withContext try {
            uploadClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (response.isSuccessful) {
                    onProgress(100)
                    val msg = runCatching {
                        JSONObject(body).optString("message")
                    }.getOrNull()?.takeIf { it.isNotBlank() }
                        ?: "Pembaruan berhasil! Perangkat sedang memulai ulang…"
                    Result.success(msg)
                } else {
                    val err = runCatching {
                        JSONObject(body).optString("error")
                    }.getOrNull()?.takeIf { it.isNotBlank() }
                        ?: "Pembaruan gagal (HTTP ${response.code})"
                    Result.failure(IOException(err))
                }
            }
        } catch (e: EOFException) {
            if (lastReportedPct >= 95) {
                onProgress(100)
                Result.success("Berkas pembaruan berhasil dikirim! Perangkat sedang memulai ulang…")
            } else {
                Result.failure(IOException("Koneksi terputus saat mengirim berkas ($lastReportedPct%).", e))
            }
        } catch (e: SocketException) {
            if (lastReportedPct >= 95) {
                onProgress(100)
                Result.success("Berkas pembaruan berhasil dikirim! Perangkat sedang memulai ulang…")
            } else {
                Result.failure(IOException("Koneksi Wi-Fi ke $safeHost terputus saat pembaruan.", e))
            }
        } catch (e: Exception) {
            Result.failure(
                IOException("Gagal mengirim berkas pembaruan ke $safeHost: ${e.message ?: "periksa koneksi Wi-Fi"}", e)
            )
        }
    }

    @Suppress("DEPRECATION")
    private suspend fun discoverViaNsd(context: Context, timeoutMs: Long): String? {
        val nsdManager = context.getSystemService(Context.NSD_SERVICE) as? NsdManager ?: return null
        return withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine { cont ->
                val completed = AtomicBoolean(false)
                var discoveryListener: NsdManager.DiscoveryListener? = null

                fun finish(result: String?) {
                    if (completed.compareAndSet(false, true)) {
                        discoveryListener?.let { listener ->
                            runCatching { nsdManager.stopServiceDiscovery(listener) }
                        }
                        if (cont.isActive) {
                            cont.resume(result)
                        }
                    }
                }

                discoveryListener = object : NsdManager.DiscoveryListener {
                    override fun onDiscoveryStarted(regType: String) = Unit
                    override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) = finish(null)
                    override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
                    override fun onDiscoveryStopped(serviceType: String) = Unit
                    override fun onServiceLost(serviceInfo: NsdServiceInfo) = Unit

                    override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                        val name = serviceInfo.serviceName.orEmpty()
                        val matchesTarget = name.equals(FirmwareSpec.DEVICE_HOSTNAME, ignoreCase = true) ||
                            name.contains("sarama", ignoreCase = true) ||
                            name.contains("smartswitch", ignoreCase = true)
                        if (!matchesTarget || completed.get()) return

                        runCatching {
                            nsdManager.resolveService(
                                serviceInfo,
                                object : NsdManager.ResolveListener {
                                    override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) = Unit
                                    override fun onServiceResolved(info: NsdServiceInfo) {
                                        val ip = info.host?.hostAddress
                                        if (!ip.isNullOrBlank() && isPrivateLanIpv4(ip)) {
                                            finish(ip)
                                        }
                                    }
                                }
                            )
                        }
                    }
                }

                runCatching {
                    nsdManager.discoverServices(
                        "_http._tcp.",
                        NsdManager.PROTOCOL_DNS_SD,
                        discoveryListener
                    )
                }.onFailure {
                    finish(null)
                }

                cont.invokeOnCancellation {
                    runCatching { nsdManager.stopServiceDiscovery(discoveryListener) }
                }
            }
        }
    }

    private fun isPrivateLanIpv4(host: String): Boolean = isPrivateLanIpv4Address(host)

    /**
     * Builds a browser/`curl -F` style `multipart/form-data` body with exact outer
     * `Content-Length` and NO inner `Content-Length` part header.
     *
     * OkHttp's built-in `MultipartBody` automatically adds an inner `Content-Length` header
     * when the part's length is known, which breaks ESP32 `WebServer 2.0.x` (`Parsing.cpp`)
     * on firmware v2.3.0–v2.3.3 by shifting the line parser by 1 line and feeding `\r\n` as
     * the first bytes of the firmware binary (`0x0D != 0xE9`).
     */
    internal class Esp32MultipartRequestBody(
        fileName: String,
        private val data: ByteArray,
        private val boundary: String = "----SaramaOtaBoundary${System.currentTimeMillis()}",
        private val onProgress: (Int) -> Unit = {}
    ) : RequestBody() {
        private val safeName = fileName
            .replace("\"", "")
            .replace("\r", "")
            .replace("\n", "")
            .trim()
            .ifBlank { "firmware.bin" }

        private val prefixBytes: ByteArray = (
            "--$boundary\r\n" +
                "Content-Disposition: form-data; name=\"firmware\"; filename=\"$safeName\"\r\n" +
                "Content-Type: application/octet-stream\r\n" +
                "\r\n"
            ).toByteArray(Charsets.UTF_8)

        private val suffixBytes: ByteArray = "\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8)

        override fun contentType(): MediaType =
            "multipart/form-data; boundary=$boundary".toMediaType()

        override fun contentLength(): Long =
            prefixBytes.size.toLong() + data.size.toLong() + suffixBytes.size.toLong()

        override fun writeTo(sink: BufferedSink) {
            sink.write(prefixBytes)
            val total = data.size.toLong().coerceAtLeast(1L)
            var uploaded = 0
            while (uploaded < data.size) {
                val chunk = minOf(UPLOAD_CHUNK_BYTES, data.size - uploaded)
                sink.write(data, uploaded, chunk)
                uploaded += chunk
                val pct = ((uploaded.toLong() * 98L) / total).toInt().coerceIn(0, 98)
                onProgress(pct)
            }
            sink.write(suffixBytes)
        }
    }
}
