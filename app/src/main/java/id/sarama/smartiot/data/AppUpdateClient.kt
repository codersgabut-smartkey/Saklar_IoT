package id.sarama.smartiot.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import id.sarama.smartiot.model.AppReleaseInfo
import id.sarama.smartiot.model.FirmwareSpec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

sealed interface InstallLaunchResult {
    data object Launched : InstallLaunchResult
    data object PermissionRequired : InstallLaunchResult
    data class Failed(val message: String) : InstallLaunchResult
}

/**
 * GitHub Releases updater for direct APK distribution of Smart Switch Android.
 *
 * Security guarantees:
 * - Uses HTTPS-only requests to api.github.com and strictly allowlists initial & redirected
 *   download URLs to official GitHub release domains for this repository.
 * - Verifies ZIP/APK magic header bytes (`PK\x03\x04`) and saves exclusively inside app cache.
 * - Launches the Android system package installer securely via FileProvider.
 */
class AppUpdateClient(
    private val owner: String = FirmwareSpec.GITHUB_OWNER,
    private val repo: String = FirmwareSpec.GITHUB_REPO,
    private val releaseTag: String = FirmwareSpec.GITHUB_RELEASE_TAG
) {

    companion object {
        private val VERSION_CODE_REGEX = Regex("""(?i)\bversionCode\s*[:=]\s*(\d+)""")
        private val VERSION_NAME_REGEX = Regex("""(?i)\bversionName\s*[:=]\s*v?([0-9]+(?:\.[0-9]+){1,2})""")
        private val SEMVER_REGEX = Regex("""v?(\d+\.\d+(?:\.\d+)?)""")
        private val SHA256_HEX_REGEX = Regex("""^(?:sha256:)?([0-9a-fA-F]{64})$""")
    }

    private val client: OkHttpClient by lazy {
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
            .writeTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    private val redirectClient: OkHttpClient by lazy {
        SharedHttpClient.base.newBuilder()
            .connectTimeout(7, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }

    suspend fun fetchLatestRelease(): Result<AppReleaseInfo> = withContext(Dispatchers.IO) {
        val tagUrl = "https://api.github.com/repos/$owner/$repo/releases/tags/$releaseTag"
        val latestUrl = "https://api.github.com/repos/$owner/$repo/releases/latest"

        val primary = fetchReleaseFromEndpoint(tagUrl)
        if (primary.isSuccess) {
            return@withContext primary
        }

        // Fallback to GitHub's /releases/latest in case a tagged semver release is published instead
        val fallback = fetchReleaseFromEndpoint(latestUrl)
        if (fallback.isSuccess) {
            return@withContext fallback
        }

        // Fallback to web redirect when api.github.com is rate-limited (HTTP 403/429) on shared mobile IPs
        val webRedirect = fetchLatestReleaseViaWebRedirect()
        if (webRedirect.isSuccess) {
            return@withContext webRedirect
        }

        primary
    }

    private fun fetchLatestReleaseViaWebRedirect(): Result<AppReleaseInfo> {
        val request = Request.Builder()
            .url("https://github.com/$owner/$repo/releases/latest")
            .header("User-Agent", "SmartSwitch-Sarama-Android")
            .header("Cache-Control", "no-cache")
            .head()
            .build()

        return try {
            redirectClient.newCall(request).execute().use { response ->
                val location = response.header("Location").orEmpty()
                val parsed = parseLatestRedirectLocation(location)
                if (parsed != null) {
                    Result.success(parsed)
                } else {
                    Result.failure(IOException("Gagal membaca versi terbaru dari pengalihan GitHub."))
                }
            }
        } catch (e: Exception) {
            Result.failure(
                IOException("Tidak dapat terhubung ke server pembaruan. Periksa koneksi internet Anda.", e)
            )
        }
    }

    internal fun parseLatestRedirectLocation(location: String): AppReleaseInfo? {
        val parsed = location.trim().toHttpUrlOrNull() ?: return null
        if (!parsed.scheme.equals("https", ignoreCase = true)) return null
        if (!parsed.host.equals("github.com", ignoreCase = true)) return null
        val prefix = "/$owner/$repo/releases/tag/"
        val encodedPath = parsed.encodedPath
        if (!encodedPath.startsWith(prefix, ignoreCase = true)) return null
        val tagName = encodedPath.substring(prefix.length).trim().trimEnd('/')
        if (tagName.isBlank() || tagName.contains('/')) return null
        val versionName = extractVersionName(tagName, tagName, "")
        if (parseSemVerParts(versionName) == null) return null
        val apkFileName = "SmartSwitch-Sarama-release.apk"
        val apkDownloadUrl = validateOfficialGithubUrl(
            "https://github.com/$owner/$repo/releases/download/$tagName/$apkFileName"
        ) ?: return null
        return AppReleaseInfo(
            tagName = tagName,
            title = "Smart Switch Sarama $tagName",
            versionName = versionName,
            versionCode = null,
            apkFileName = apkFileName,
            apkSizeBytes = 0L,
            apkDownloadUrl = apkDownloadUrl,
            releasePageUrl = validateOfficialGithubUrl(location)
                ?: "https://github.com/$owner/$repo/releases",
            publishedAtUtc = "",
            updatedAtEpochMs = 0L,
            releaseNotes = "Versi terbaru $tagName tersedia.",
            sha256Digest = null
        )
    }

    private fun fetchReleaseFromEndpoint(url: String): Result<AppReleaseInfo> {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", "SmartSwitch-Sarama-Android")
            .header("Cache-Control", "no-cache")
            .get()
            .build()

        return try {
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val message = when (response.code) {
                        404 -> "Pembaruan aplikasi belum tersedia saat ini."
                        403, 429 -> "Server pembaruan sedang sibuk. Coba lagi beberapa menit lagi."
                        else -> "Gagal memeriksa pembaruan aplikasi (HTTP ${response.code})."
                    }
                    return Result.failure(IOException(message))
                }
                parseReleaseJson(body)
            }
        } catch (e: Exception) {
            Result.failure(
                IOException("Tidak dapat terhubung ke server pembaruan. Periksa koneksi internet Anda.", e)
            )
        }
    }

    fun parseReleaseJson(rawJson: String): Result<AppReleaseInfo> {
        return try {
            val root = JSONObject(rawJson)
            val tagName = root.optString("tag_name").trim().ifBlank { releaseTag }
            val title = root.optString("name").trim().ifBlank { "Smart Switch Release" }
            val notes = root.optString("body").trim()
            val publishedAt = root.optString("published_at").trim()
            val htmlUrl = validateOfficialGithubUrl(root.optString("html_url").trim())
                ?: "https://github.com/$owner/$repo/releases"

            val assets = root.optJSONArray("assets")
            var apkName = ""
            var apkSize = 0L
            var apkDownloadUrl: String? = null
            var apkUpdatedAt = publishedAt
            var apkSha256: String? = null

            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name").trim()
                    if (!name.endsWith(".apk", ignoreCase = true)) continue
                    val candidateUrl = validateOfficialGithubUrl(asset.optString("browser_download_url").trim())
                        ?: continue
                    apkName = name
                    apkSize = asset.optLong("size", 0L).coerceAtLeast(0L)
                    apkDownloadUrl = candidateUrl
                    apkSha256 = extractSha256Digest(asset.optString("digest").trim())
                    val assetUpdated = asset.optString("updated_at").trim()
                    if (assetUpdated.isNotBlank()) {
                        apkUpdatedAt = assetUpdated
                    }
                    break
                }
            }

            if (apkDownloadUrl.isNullOrBlank()) {
                return Result.failure(
                    IOException("Rilis ditemukan ($tagName), tetapi berkas APK belum tersedia.")
                )
            }

            val parsedVersionCode = extractVersionCode(notes)
            val parsedVersionName = extractVersionName(tagName, title, notes)
            val updatedEpochMs = parseIso8601UtcMillis(apkUpdatedAt)
                .takeIf { it > 0L }
                ?: parseIso8601UtcMillis(publishedAt)

            Result.success(
                AppReleaseInfo(
                    tagName = tagName,
                    title = title,
                    versionName = parsedVersionName,
                    versionCode = parsedVersionCode,
                    apkFileName = apkName,
                    apkSizeBytes = apkSize,
                    apkDownloadUrl = apkDownloadUrl,
                    releasePageUrl = htmlUrl,
                    publishedAtUtc = apkUpdatedAt.ifBlank { publishedAt },
                    updatedAtEpochMs = updatedEpochMs,
                    releaseNotes = notes,
                    sha256Digest = apkSha256
                )
            )
        } catch (e: Exception) {
            Result.failure(IOException("Format data pembaruan tidak valid.", e))
        }
    }

    /**
     * Determines whether [release] is newer than the currently installed app.
     * Supports both explicit semantic versions / versionCode and rolling `latest-apk` CI builds.
     */
    fun isUpdateAvailable(
        release: AppReleaseInfo,
        currentVersionCode: Int,
        currentVersionName: String,
        installedLastUpdateTimeMs: Long = 0L
    ): Boolean {
        val remoteCode = release.versionCode
        if (remoteCode != null) {
            return remoteCode > currentVersionCode
        }

        val semVerCmp = compareSemVer(release.versionName, currentVersionName)
        return semVerCmp > 0
    }

    fun validateOfficialGithubUrl(rawUrl: String): String? {
        val parsed = rawUrl.trim().toHttpUrlOrNull() ?: return null
        if (!parsed.scheme.equals("https", ignoreCase = true)) return null
        val host = parsed.host.lowercase(Locale.US)
        val expectedPrefix = "/$owner/$repo/releases"
        val isAllowedGithubPath = host == "github.com" &&
            parsed.encodedPath.startsWith(expectedPrefix, ignoreCase = true)
        val isAllowedReleaseAssetHost = host == "objects.githubusercontent.com" ||
            host == "release-assets.githubusercontent.com"
        return if (isAllowedGithubPath || isAllowedReleaseAssetHost) {
            parsed.toString()
        } else {
            null
        }
    }

    internal fun extractVersionCode(notes: String): Int? =
        VERSION_CODE_REGEX.find(notes)?.groupValues?.getOrNull(1)?.toIntOrNull()

    internal fun extractVersionName(tagName: String, title: String, notes: String): String {
        VERSION_NAME_REGEX.find(notes)?.groupValues?.getOrNull(1)?.let { return it }
        SEMVER_REGEX.find(tagName)?.groupValues?.getOrNull(1)?.let { return it }
        SEMVER_REGEX.find(title)?.groupValues?.getOrNull(1)?.let { return it }
        return tagName
    }

    internal fun compareSemVer(remote: String, local: String): Int {
        val remoteParts = parseSemVerParts(remote) ?: return 0
        val localParts = parseSemVerParts(local) ?: return 0
        val maxLen = maxOf(remoteParts.size, localParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val l = localParts.getOrElse(i) { 0 }
            if (r != l) return r.compareTo(l)
        }
        return 0
    }

    private fun parseSemVerParts(raw: String): List<Int>? {
        val match = SEMVER_REGEX.find(raw.trim())?.groupValues?.getOrNull(1) ?: return null
        return match.split(".").map { it.toIntOrNull() ?: return null }
    }

    suspend fun downloadApk(
        context: Context,
        release: AppReleaseInfo,
        onProgress: (progressPct: Int, downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        val safeUrl = validateOfficialGithubUrl(release.apkDownloadUrl)
            ?: return@withContext Result.failure(IOException("Tautan unduhan pembaruan tidak valid."))

        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        val partFile = File(updatesDir, "smart_switch_update.apk.part")
        val finalFile = File(updatesDir, "smart_switch_update.apk")
        runCatching { if (partFile.exists()) partFile.delete() }
        runCatching { if (finalFile.exists()) finalFile.delete() }

        val request = Request.Builder()
            .url(safeUrl)
            .header("Accept", "application/octet-stream")
            .header("User-Agent", "SmartSwitch-Sarama-Android")
            .get()
            .build()

        try {
            downloadClient.newCall(request).execute().use { response ->
                val finalUrl = response.request.url.toString()
                if (validateOfficialGithubUrl(finalUrl) == null) {
                    return@withContext Result.failure(
                        IOException("Pengalihan unduhan ditolak karena sumber tidak dikenali.")
                    )
                }
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IOException("Gagal mengunduh berkas APK (HTTP ${response.code}).")
                    )
                }

                val body = response.body
                    ?: return@withContext Result.failure(IOException("Isi berkas APK kosong."))
                val totalBytes = body.contentLength().takeIf { it > 0L } ?: release.apkSizeBytes.coerceAtLeast(0L)

                val sha256 = MessageDigest.getInstance("SHA-256")
                var downloadedBytes = 0L
                var lastPct = -1
                var lastEmitMs = 0L
                val buffer = ByteArray(8 * 1024)

                body.byteStream().use { input ->
                    FileOutputStream(partFile).use { output ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            sha256.update(buffer, 0, read)
                            downloadedBytes += read
                            val now = System.currentTimeMillis()
                            val pct = if (totalBytes > 0L) {
                                ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
                            } else {
                                0
                            }
                            if (pct != lastPct && (now - lastEmitMs >= 100L || pct == 100)) {
                                lastPct = pct
                                lastEmitMs = now
                                onProgress(pct, downloadedBytes, totalBytes)
                            }
                        }
                        output.flush()
                    }
                }

                if (downloadedBytes <= 0L || !hasApkZipHeader(partFile)) {
                    runCatching { partFile.delete() }
                    return@withContext Result.failure(
                        IOException("Berkas yang diunduh bukan APK yang valid.")
                    )
                }

                val expectedSha = release.sha256Digest?.let { extractSha256Digest(it) }
                if (expectedSha != null) {
                    val actualSha = sha256.digest().toHexLower()
                    if (!verifySha256Match(expectedSha, actualSha)) {
                        runCatching { partFile.delete() }
                        return@withContext Result.failure(
                            IOException("Integritas berkas APK tidak cocok (SHA-256). Silakan unduh ulang.")
                        )
                    }
                }

                if (!partFile.renameTo(finalFile)) {
                    partFile.copyTo(finalFile, overwrite = true)
                    runCatching { partFile.delete() }
                }

                onProgress(100, downloadedBytes, if (totalBytes > 0L) totalBytes else downloadedBytes)
                Result.success(finalFile)
            }
        } catch (ce: CancellationException) {
            runCatching { partFile.delete() }
            throw ce
        } catch (e: Exception) {
            runCatching { partFile.delete() }
            Result.failure(
                IOException("Gagal mengunduh pembaruan APK. Periksa koneksi internet Anda.", e)
            )
        }
    }

    fun launchApkInstaller(context: Context, apkFile: File): InstallLaunchResult {
        if (!apkFile.exists() || apkFile.length() <= 0L) {
            return InstallLaunchResult.Failed("Berkas APK tidak ditemukan. Silakan unduh ulang.")
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            val openedSettings = runCatching {
                val settingsIntent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(settingsIntent)
                true
            }.getOrDefault(false)

            return if (openedSettings) {
                InstallLaunchResult.PermissionRequired
            } else {
                InstallLaunchResult.Failed(
                    "Izinkan pemasangan aplikasi tidak dikenal di pengaturan ponsel lalu ketuk Pasang Sekarang."
                )
            }
        }

        return runCatching {
            val apkUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(installIntent)
            InstallLaunchResult.Launched
        }.getOrElse {
            InstallLaunchResult.Failed("Tidak dapat membuka pemasang APK bawaan Android.")
        }
    }

    private fun hasApkZipHeader(file: File): Boolean {
        if (file.length() < 4L) return false
        return runCatching {
            val header = ByteArray(4)
            FileInputStream(file).use { it.read(header) } == 4 &&
                header[0] == 0x50.toByte() &&
                header[1] == 0x4B.toByte() &&
                header[2] == 0x03.toByte() &&
                header[3] == 0x04.toByte()
        }.getOrDefault(false)
    }

    internal fun extractSha256Digest(raw: String): String? {
        val match = SHA256_HEX_REGEX.matchEntire(raw.trim()) ?: return null
        return match.groupValues[1].lowercase(Locale.US)
    }

    internal fun verifySha256Match(expectedHex: String, actualHex: String): Boolean {
        val a = extractSha256Digest(expectedHex)?.toByteArray(Charsets.US_ASCII) ?: return false
        val b = extractSha256Digest(actualHex)?.toByteArray(Charsets.US_ASCII) ?: return false
        return MessageDigest.isEqual(a, b)
    }

    private fun ByteArray.toHexLower(): String {
        val out = CharArray(size * 2)
        val hex = "0123456789abcdef"
        for (i in indices) {
            val v = this[i].toInt() and 0xFF
            out[i * 2] = hex[v ushr 4]
            out[i * 2 + 1] = hex[v and 0x0F]
        }
        return String(out)
    }

    internal fun parseIso8601UtcMillis(isoUtc: String): Long {
        val cleaned = isoUtc.trim()
        if (cleaned.isEmpty()) return 0L
        return runCatching {
            val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            fmt.parse(cleaned)?.time ?: 0L
        }.getOrDefault(0L)
    }
}
