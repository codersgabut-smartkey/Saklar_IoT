package id.sarama.smartiot.data

import id.sarama.smartiot.model.FirmwareReleaseInfo
import id.sarama.smartiot.model.FirmwareSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Checks and downloads ESP32 firmware `.bin` releases from GitHub Releases
 * so users can update firmware directly inside the app without picking files manually.
 *
 * Security guarantees:
 * - HTTPS-only requests to `api.github.com` and official GitHub release domains.
 * - Enforces ESP32 image magic byte (`0xE9`), min/max size bounds (32 KB..4 MB).
 * - Verifies SHA-256 digest when provided by the GitHub Release asset metadata.
 */
class FirmwareUpdateClient(
    private val owner: String = FirmwareSpec.GITHUB_OWNER,
    private val repo: String = FirmwareSpec.GITHUB_REPO,
    private val releaseTag: String = FirmwareSpec.GITHUB_FW_RELEASE_TAG
) {

    private val apiClient: OkHttpClient by lazy {
        SharedHttpClient.base.newBuilder()
            .connectTimeout(7, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(7, TimeUnit.SECONDS)
            .build()
    }

    private val downloadClient: OkHttpClient by lazy {
        SharedHttpClient.base.newBuilder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    suspend fun fetchLatestFirmware(): Result<FirmwareReleaseInfo> = withContext(Dispatchers.IO) {
        // 1. Prefer direct CDN manifest (no GitHub API 60 req/hr rate limit)
        val manifestUrl = "https://github.com/$owner/$repo/releases/download/$releaseTag/firmware-manifest.json"
        val manifestResult = fetchFromManifest(manifestUrl)
        if (manifestResult.isSuccess) return@withContext manifestResult

        // 2. Fallback to GitHub Releases REST API
        val tagUrl = "https://api.github.com/repos/$owner/$repo/releases/tags/$releaseTag"
        val primary = fetchFromEndpoint(tagUrl)
        if (primary.isSuccess) return@withContext primary

        val latestUrl = "https://api.github.com/repos/$owner/$repo/releases/latest"
        val fallback = fetchFromEndpoint(latestUrl)
        if (fallback.isSuccess) return@withContext fallback

        primary
    }

    private fun fetchFromManifest(url: String): Result<FirmwareReleaseInfo> {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "SmartSwitch-Sarama-Android")
            .get()
            .build()

        return try {
            downloadClient.newCall(request).execute().use { response ->
                val finalUrl = response.request.url.toString()
                if (!isAllowedDownloadUrl(finalUrl) || !response.isSuccessful) {
                    return Result.failure(IOException("Manifest firmware belum tersedia (HTTP ${response.code})."))
                }
                val body = response.body?.string().orEmpty()
                parseManifestJson(body)
            }
        } catch (e: Exception) {
            Result.failure(IOException("Gagal membaca manifest firmware.", e))
        }
    }

    internal fun parseManifestJson(rawJson: String): Result<FirmwareReleaseInfo> = runCatching {
        val json = JSONObject(rawJson)
        val fileName = json.optString("fileName").trim().ifBlank { "firmware.bin" }
        val downloadUrl = json.optString("downloadUrl").trim()
        if (!isAllowedDownloadUrl(downloadUrl)) {
            throw IOException("Tautan unduhan manifest tidak diizinkan.")
        }
        val sizeBytes = json.optLong("sizeBytes", 0L)
        if (sizeBytes > ReleaseUtils.MAX_ESP32_FIRMWARE_BYTES) {
            throw IOException("Ukuran berkas firmware melebihi batas maksimum 4 MB.")
        }
        val sha256 = ReleaseUtils.extractSha256Hex(json.optString("sha256Digest"))
        val version = json.optString("version").trim().ifBlank {
            ReleaseUtils.extractVersion(fileName) ?: releaseTag
        }
        FirmwareReleaseInfo(
            tagName = json.optString("tagName").trim().ifBlank { releaseTag },
            version = version,
            fileName = fileName,
            sizeBytes = sizeBytes,
            downloadUrl = downloadUrl,
            releaseNotes = json.optString("releaseNotes").trim(),
            sha256Digest = sha256
        )
    }

    private fun fetchFromEndpoint(url: String): Result<FirmwareReleaseInfo> {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", "SmartSwitch-Sarama-Android")
            .get()
            .build()

        return try {
            apiClient.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val msg = when (response.code) {
                        404 -> "Rilis firmware otomatis ($releaseTag) belum tersedia di GitHub."
                        403, 429 -> "Server GitHub sedang sibuk. Coba lagi beberapa menit lagi."
                        else -> "Gagal memeriksa firmware (HTTP ${response.code})."
                    }
                    return Result.failure(IOException(msg))
                }
                parseReleaseJson(body)
            }
        } catch (e: Exception) {
            Result.failure(
                IOException("Tidak dapat terhubung ke server pembaruan. Periksa koneksi internet.", e)
            )
        }
    }

    internal fun parseReleaseJson(rawJson: String): Result<FirmwareReleaseInfo> = runCatching {
        val json = JSONObject(rawJson)
        val tagName = json.optString("tag_name").trim().ifBlank { releaseTag }
        val title = json.optString("name").trim()
        val notes = json.optString("body").trim()
        val assets = json.optJSONArray("assets")
            ?: throw IOException("Rilis firmware belum memiliki berkas .bin.")

        var selectedAsset: JSONObject? = null
        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            val name = asset.optString("name")
            if (name.endsWith(".bin", ignoreCase = true)) {
                selectedAsset = asset
                break
            }
        }

        val asset = selectedAsset
            ?: throw IOException("Tidak ditemukan berkas firmware (.bin) pada rilis $tagName.")

        val fileName = asset.optString("name").trim().ifBlank { "firmware.bin" }
        val downloadUrl = asset.optString("browser_download_url").trim()
        if (!isAllowedDownloadUrl(downloadUrl)) {
            throw IOException("Tautan unduhan firmware tidak berasal dari domain GitHub resmi.")
        }

        val sizeBytes = asset.optLong("size", 0L)
        if (sizeBytes > ReleaseUtils.MAX_ESP32_FIRMWARE_BYTES) {
            throw IOException("Ukuran berkas firmware melebihi batas maksimum 4 MB.")
        }

        val sha256 = ReleaseUtils.extractSha256Hex(asset.optString("digest"))

        val version = ReleaseUtils.extractVersion(fileName)
            ?: ReleaseUtils.extractVersion(title)
            ?: ReleaseUtils.extractVersion(tagName)
            ?: tagName

        FirmwareReleaseInfo(
            tagName = tagName,
            version = version,
            fileName = fileName,
            sizeBytes = sizeBytes,
            downloadUrl = downloadUrl,
            releaseNotes = notes,
            sha256Digest = sha256
        )
    }

    suspend fun downloadFirmware(
        release: FirmwareReleaseInfo,
        onProgress: (Int) -> Unit
    ): Result<ByteArray> = withContext(Dispatchers.IO) {
        if (!isAllowedDownloadUrl(release.downloadUrl)) {
            return@withContext Result.failure(IOException("Tautan unduhan firmware tidak diizinkan."))
        }

        val request = Request.Builder()
            .url(release.downloadUrl)
            .header("User-Agent", "SmartSwitch-Sarama-Android")
            .get()
            .build()

        return@withContext try {
            downloadClient.newCall(request).execute().use { response ->
                val finalUrl = response.request.url.toString()
                if (!isAllowedDownloadUrl(finalUrl)) {
                    return@withContext Result.failure(IOException("Pengalihan unduhan bukan ke domain GitHub resmi."))
                }
                if (!response.isSuccessful) {
                    return@withContext Result.failure(IOException("Gagal mengunduh firmware (HTTP ${response.code})."))
                }
                val body = response.body
                    ?: return@withContext Result.failure(IOException("Respons unduhan firmware kosong."))

                val totalBytes = body.contentLength().takeIf { it > 0 } ?: release.sizeBytes
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(8 * 1024)
                var downloaded = 0L
                var lastPct = -1

                body.byteStream().use { input ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        downloaded += read
                        if (downloaded > ReleaseUtils.MAX_ESP32_FIRMWARE_BYTES) {
                            return@withContext Result.failure(IOException("Ukuran firmware melebihi 4 MB."))
                        }
                        output.write(buffer, 0, read)
                        if (totalBytes > 0L) {
                            val pct = ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                            if (pct != lastPct) {
                                lastPct = pct
                                onProgress(pct)
                            }
                        }
                    }
                }

                val bytes = output.toByteArray()
                ReleaseUtils.validateEsp32FirmwareBinary(release.fileName, bytes)
                    .getOrElse { return@withContext Result.failure(IOException(it.message, it)) }

                val expectedSha = release.sha256Digest
                if (!expectedSha.isNullOrBlank()) {
                    val actualSha = ReleaseUtils.sha256Hex(bytes)
                    if (!ReleaseUtils.verifySha256Match(expectedSha, actualSha)) {
                        return@withContext Result.failure(IOException("Verifikasi SHA-256 firmware gagal (berkas korup)."))
                    }
                }

                onProgress(100)
                Result.success(bytes)
            }
        } catch (e: Exception) {
            Result.failure(
                IOException("Gagal mengunduh firmware: ${e.message ?: "periksa koneksi internet"}", e)
            )
        }
    }

    internal fun isAllowedDownloadUrl(rawUrl: String): Boolean =
        ReleaseUtils.validateOfficialGithubReleaseUrl(rawUrl, owner, repo) != null

    internal fun isNewerVersion(remote: String, current: String): Boolean =
        ReleaseUtils.isNewerSemVer(remote, current)
}
