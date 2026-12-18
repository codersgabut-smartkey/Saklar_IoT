package com.example.data

import com.example.model.AppReleaseInfo
import com.example.model.FirmwareSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

/**
 * Play-Policy-compliant GitHub Releases update checker for Smart Switch Android APK.
 *
 * Security & policy guarantees:
 * - Uses HTTPS-only requests to api.github.com for the fixed repository owner/name.
 * - Strictly allowlists returned download & release page URLs to HTTPS on GitHub domains
 *   scoped to this repository before exposing them to the UI.
 * - Does NOT request REQUEST_INSTALL_PACKAGES or download/execute APK binaries inside the app;
 *   updates are opened safely via Intent.ACTION_VIEW in the system browser/installer.
 */
class AppUpdateClient(
    private val owner: String = FirmwareSpec.GITHUB_OWNER,
    private val repo: String = FirmwareSpec.GITHUB_REPO,
    private val releaseTag: String = FirmwareSpec.GITHUB_RELEASE_TAG
) {

    companion object {
        private const val UPDATE_TIME_SKEW_MS = 5 * 60 * 1000L // 5 minutes buffer for rolling CI builds
        private val VERSION_CODE_REGEX = Regex("""(?i)\bversionCode\s*[:=]\s*(\d+)""")
        private val VERSION_NAME_REGEX = Regex("""(?i)\bversionName\s*[:=]\s*v?([0-9]+(?:\.[0-9]+){1,2})""")
        private val SEMVER_REGEX = Regex("""v?(\d+\.\d+(?:\.\d+)?)""")
    }

    private val client: OkHttpClient by lazy {
        SharedHttpClient.base.newBuilder()
            .connectTimeout(7, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(7, TimeUnit.SECONDS)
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

        primary
    }

    private fun fetchReleaseFromEndpoint(url: String): Result<AppReleaseInfo> {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", "SmartSwitch-Sarama-Android")
            .get()
            .build()

        return try {
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val message = when (response.code) {
                        404 -> "Belum ada rilis APK yang dipublikasikan di GitHub Releases."
                        403, 429 -> "Batas permintaan GitHub tercapai sementara. Coba lagi beberapa menit lagi."
                        else -> "Gagal memeriksa pembaruan aplikasi (HTTP ${response.code})."
                    }
                    return Result.failure(IOException(message))
                }
                parseReleaseJson(body)
            }
        } catch (e: Exception) {
            Result.failure(
                IOException("Tidak dapat terhubung ke GitHub Releases. Periksa koneksi internet Anda.", e)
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
                    val assetUpdated = asset.optString("updated_at").trim()
                    if (assetUpdated.isNotBlank()) {
                        apkUpdatedAt = assetUpdated
                    }
                    break
                }
            }

            if (apkDownloadUrl.isNullOrBlank()) {
                return Result.failure(
                    IOException("Rilis ditemukan ($tagName), tetapi file APK belum tersedia.")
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
                    releaseNotes = notes
                )
            )
        } catch (e: Exception) {
            Result.failure(IOException("Format data rilis GitHub tidak valid.", e))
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
        if (remoteCode != null && remoteCode > currentVersionCode) {
            return true
        }
        if (remoteCode != null && remoteCode < currentVersionCode) {
            return false
        }

        val semVerCmp = compareSemVer(release.versionName, currentVersionName)
        if (semVerCmp > 0) return true
        if (semVerCmp < 0) return false

        // Rolling `latest-apk` release with identical versionCode/versionName:
        // Compare APK asset build timestamp against installed APK update time.
        if (installedLastUpdateTimeMs > 0L && release.updatedAtEpochMs > 0L) {
            return release.updatedAtEpochMs > (installedLastUpdateTimeMs + UPDATE_TIME_SKEW_MS)
        }
        return false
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
