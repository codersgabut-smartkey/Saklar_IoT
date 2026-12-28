package id.sarama.smartiot

import id.sarama.smartiot.data.ReleaseUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleaseUtilsTest {

    @Test
    fun semVerComparison_handlesMajorMinorPatchAndPrefixes() {
        assertEquals(0, ReleaseUtils.compareSemVer("v2.3.11", "2.3.11"))
        assertTrue(ReleaseUtils.compareSemVer("2.3.12", "2.3.11") > 0)
        assertTrue(ReleaseUtils.compareSemVer("1.10.0", "1.9.9") > 0)
        assertTrue(ReleaseUtils.isNewerSemVer("v2.4.0", "2.3.11"))
        assertFalse(ReleaseUtils.isNewerSemVer("2.3.11", "2.3.11"))
        assertTrue(ReleaseUtils.isNewerSemVer("2.3.11", "unknown"))
    }

    @Test
    fun sha256AndMd5Helpers_validateAndCompareCaseInsensitively() {
        val sample = "SaramaSmartSwitch".toByteArray(Charsets.UTF_8)
        val sha = ReleaseUtils.sha256Hex(sample)
        val md5 = ReleaseUtils.md5Hex(sample)

        assertEquals(64, sha.length)
        assertEquals(32, md5.length)
        assertEquals(sha, ReleaseUtils.extractSha256Hex("sha256:${sha.uppercase()}"))
        assertTrue(ReleaseUtils.verifySha256Match("sha256:${sha.uppercase()}", sha))
        assertFalse(ReleaseUtils.verifySha256Match("not-a-hash", sha))
        assertNull(ReleaseUtils.extractSha256Hex("abc123"))
    }

    @Test
    fun validateEsp32FirmwareBinary_enforcesBoundsAndMagicByte() {
        val valid = ByteArray(ReleaseUtils.MIN_ESP32_FIRMWARE_BYTES)
        valid[0] = ReleaseUtils.ESP32_IMAGE_MAGIC_BYTE.toByte()
        assertTrue(ReleaseUtils.validateEsp32FirmwareBinary("fw.bin", valid).isSuccess)

        val badMagic = ByteArray(ReleaseUtils.MIN_ESP32_FIRMWARE_BYTES)
        badMagic[0] = 0x00
        assertTrue(ReleaseUtils.validateEsp32FirmwareBinary("fw.bin", badMagic).isFailure)

        val tooSmall = ByteArray(1024).apply { this[0] = 0xE9.toByte() }
        assertTrue(ReleaseUtils.validateEsp32FirmwareBinary("fw.bin", tooSmall).isFailure)
    }

    @Test
    fun validateOfficialGithubReleaseUrl_allowsOnlyRepoAndReleaseAssetHosts() {
        assertNotNull(
            ReleaseUtils.validateOfficialGithubReleaseUrl(
                "https://github.com/codersgabut-smartkey/Saklar_IoT/releases/download/latest-apk/app.apk",
                "codersgabut-smartkey",
                "Saklar_IoT"
            )
        )
        assertNotNull(
            ReleaseUtils.validateOfficialGithubReleaseUrl(
                "https://objects.githubusercontent.com/github-production-release-asset/123",
                "codersgabut-smartkey",
                "Saklar_IoT"
            )
        )
        assertNull(
            ReleaseUtils.validateOfficialGithubReleaseUrl(
                "http://github.com/codersgabut-smartkey/Saklar_IoT/releases/latest",
                "codersgabut-smartkey",
                "Saklar_IoT"
            )
        )
        assertNull(
            ReleaseUtils.validateOfficialGithubReleaseUrl(
                "https://github.com/evil/Saklar_IoT/releases/download/v1/app.apk",
                "codersgabut-smartkey",
                "Saklar_IoT"
            )
        )
    }
}
