package id.sarama.smartiot.data

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.security.MessageDigest
import java.util.Locale

/**
 * Shared release parsing, semantic version comparison, digest verification,
 * GitHub release domain allowlisting, and ESP32 binary validation helpers
 * used across [AppUpdateClient], [FirmwareUpdateClient], and [LocalOtaClient].
 */
internal object ReleaseUtils {
    const val MIN_ESP32_FIRMWARE_BYTES = 32 * 1024
    const val MAX_ESP32_FIRMWARE_BYTES = 4 * 1024 * 1024
    const val ESP32_IMAGE_MAGIC_BYTE = 0xE9

    private val SEMVER_REGEX = Regex("""v?(\d+\.\d+(?:\.\d+)?)""")
    private val SHA256_HEX_REGEX = Regex("""^(?:sha256:)?([0-9a-fA-F]{64})$""")
    private val HEX_CHARS = "0123456789abcdef".toCharArray()

    fun extractVersion(text: String): String? =
        SEMVER_REGEX.find(text.trim())?.groupValues?.getOrNull(1)

    fun parseSemVerParts(raw: String): List<Int>? {
        val ver = extractVersion(raw) ?: return null
        return ver.split(".").map { it.toIntOrNull() ?: return null }.takeIf { it.isNotEmpty() }
    }

    fun compareSemVer(remote: String, local: String): Int {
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

    fun isNewerSemVer(remote: String, current: String): Boolean {
        val rParts = parseSemVerParts(remote) ?: return false
        val cParts = parseSemVerParts(current) ?: return true
        val maxLen = maxOf(rParts.size, cParts.size)
        for (i in 0 until maxLen) {
            val r = rParts.getOrElse(i) { 0 }
            val c = cParts.getOrElse(i) { 0 }
            if (r != c) return r > c
        }
        return false
    }

    fun extractSha256Hex(raw: String): String? =
        SHA256_HEX_REGEX.matchEntire(raw.trim())?.groupValues?.getOrNull(1)?.lowercase(Locale.US)

    fun verifySha256Match(expectedHex: String, actualHex: String): Boolean {
        val a = extractSha256Hex(expectedHex)?.toByteArray(Charsets.US_ASCII) ?: return false
        val b = extractSha256Hex(actualHex)?.toByteArray(Charsets.US_ASCII) ?: return false
        return MessageDigest.isEqual(a, b)
    }

    fun ByteArray.toHexLower(): String {
        val out = CharArray(size * 2)
        for (i in indices) {
            val v = this[i].toInt() and 0xFF
            out[i * 2] = HEX_CHARS[v ushr 4]
            out[i * 2 + 1] = HEX_CHARS[v and 0x0F]
        }
        return String(out)
    }

    fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).toHexLower()

    fun md5Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("MD5").digest(bytes).toHexLower()

    fun validateOfficialGithubReleaseUrl(
        rawUrl: String,
        owner: String,
        repo: String
    ): String? {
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

    fun validateEsp32FirmwareBinary(fileName: String, bytes: ByteArray): Result<Unit> {
        if (bytes.size < MIN_ESP32_FIRMWARE_BYTES) {
            return Result.failure(
                IllegalArgumentException("Ukuran berkas terlalu kecil (${bytes.size} byte) untuk perangkat ini.")
            )
        }
        if (bytes.size > MAX_ESP32_FIRMWARE_BYTES) {
            return Result.failure(
                IllegalArgumentException("Ukuran berkas melebihi batas maksimum 4 MB.")
            )
        }
        val magic = bytes[0].toInt() and 0xFF
        if (magic != ESP32_IMAGE_MAGIC_BYTE) {
            return Result.failure(
                IllegalArgumentException(
                    "Berkas \"$fileName\" bukan berkas pembaruan (.bin) yang valid (magic != 0xE9)."
                )
            )
        }
        return Result.success(Unit)
    }
}
