package id.sarama.smartiot

import id.sarama.smartiot.data.AppUpdateClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AppUpdateClientTest {

    private val client = AppUpdateClient(
        owner = "codersgabut-smartkey",
        repo = "Saklar_IoT",
        releaseTag = "latest-apk"
    )

    @Test
    fun parseReleaseJson_validGithubRelease_extractsApkAndMetadata() {
        val sampleJson = """
            {
              "tag_name": "latest-apk",
              "name": "Smart Switch Sarama — Latest Release APK",
              "html_url": "https://github.com/codersgabut-smartkey/Saklar_IoT/releases/tag/latest-apk",
              "published_at": "2026-12-18T10:00:00Z",
              "body": "APK Release otomatis.\nversionName: 1.2.0\nversionCode: 3",
              "assets": [
                {
                  "name": "SmartSwitch-Sarama-release.apk",
                  "size": 12582912,
                  "updated_at": "2026-12-18T11:30:00Z",
                  "browser_download_url": "https://github.com/codersgabut-smartkey/Saklar_IoT/releases/download/latest-apk/SmartSwitch-Sarama-release.apk"
                }
              ]
            }
        """.trimIndent()

        val result = client.parseReleaseJson(sampleJson)
        assertTrue(result.isSuccess)
        val info = result.getOrThrow()
        assertEquals("1.2.0", info.versionName)
        assertEquals(3, info.versionCode)
        assertEquals("SmartSwitch-Sarama-release.apk", info.apkFileName)
        assertEquals(12582912L, info.apkSizeBytes)
        assertTrue(info.apkDownloadUrl.startsWith("https://github.com/codersgabut-smartkey/Saklar_IoT/releases/"))
        assertTrue(info.updatedAtEpochMs > 0L)
    }

    @Test
    fun parseReleaseJson_rejectsUntrustedApkDownloadUrl() {
        val spoofedJson = """
            {
              "tag_name": "latest-apk",
              "name": "Spoofed",
              "html_url": "https://evil.example.com/fake",
              "assets": [
                {
                  "name": "malware.apk",
                  "size": 1024,
                  "browser_download_url": "http://evil.example.com/malware.apk"
                }
              ]
            }
        """.trimIndent()

        val result = client.parseReleaseJson(spoofedJson)
        assertTrue(result.isFailure)
        assertNull(client.validateOfficialGithubUrl("http://github.com/codersgabut-smartkey/Saklar_IoT/releases"))
        assertNull(client.validateOfficialGithubUrl("https://github.com/other-user/Saklar_IoT/releases/download/v1/app.apk"))
    }

    @Test
    fun isUpdateAvailable_detectsNewerVersionCodeSemVerAndRollingBuild() {
        val baseJson = """
            {
              "tag_name": "latest-apk",
              "name": "Smart Switch",
              "html_url": "https://github.com/codersgabut-smartkey/Saklar_IoT/releases/tag/latest-apk",
              "body": "versionName: 1.0\nversionCode: 2",
              "assets": [
                {
                  "name": "SmartSwitch-Sarama-release.apk",
                  "size": 8388608,
                  "updated_at": "2026-12-18T12:00:00Z",
                  "browser_download_url": "https://github.com/codersgabut-smartkey/Saklar_IoT/releases/download/latest-apk/SmartSwitch-Sarama-release.apk"
                }
              ]
            }
        """.trimIndent()

        val release = client.parseReleaseJson(baseJson).getOrThrow()

        // Newer versionCode
        assertTrue(client.isUpdateAvailable(release, currentVersionCode = 1, currentVersionName = "1.0"))
        // Same versionCode -> always up to date (1 update only happens 1x)
        assertFalse(
            client.isUpdateAvailable(
                release,
                currentVersionCode = 2,
                currentVersionName = "1.0",
                installedLastUpdateTimeMs = release.updatedAtEpochMs + 10_000L
            )
        )
        // Same versionCode even with newer CI asset timestamp -> must NOT re-update
        assertFalse(
            client.isUpdateAvailable(
                release,
                currentVersionCode = 2,
                currentVersionName = "1.0",
                installedLastUpdateTimeMs = release.updatedAtEpochMs - 3_600_000L
            )
        )
    }

    @Test
    fun parseReleaseJson_extractsAndVerifiesSha256Digest() {
        val validHex = "0537a45258276b762da2487512840eb9a5307c1afc94895f3ebed076be4b7187"
        val json = """
            {
              "tag_name": "v1.0.6",
              "name": "Smart Switch Sarama v1.0.6",
              "html_url": "https://github.com/codersgabut-smartkey/Saklar_IoT/releases/tag/v1.0.6",
              "body": "versionName: 1.0.6\nversionCode: 7",
              "assets": [
                {
                  "name": "SmartSwitch-Sarama-release.apk",
                  "size": 12771715,
                  "digest": "sha256:$validHex",
                  "browser_download_url": "https://github.com/codersgabut-smartkey/Saklar_IoT/releases/download/v1.0.6/SmartSwitch-Sarama-release.apk"
                }
              ]
            }
        """.trimIndent()

        val release = client.parseReleaseJson(json).getOrThrow()
        assertEquals(validHex, release.sha256Digest)
        assertTrue(client.verifySha256Match(validHex, validHex.uppercase()))
        assertFalse(client.verifySha256Match(validHex, "f".repeat(64)))
        assertNull(client.extractSha256Digest("md5:1234"))
    }

    @Test
    fun parseLatestRedirectLocation_extractsVersionAndValidatesDomain() {
        val valid = client.parseLatestRedirectLocation(
            "https://github.com/codersgabut-smartkey/Saklar_IoT/releases/tag/v1.0.30"
        )
        assertEquals("v1.0.30", valid?.tagName)
        assertEquals("1.0.30", valid?.versionName)
        assertEquals(
            "https://github.com/codersgabut-smartkey/Saklar_IoT/releases/download/v1.0.30/SmartSwitch-Sarama-release.apk",
            valid?.apkDownloadUrl
        )
        assertTrue(client.isUpdateAvailable(valid!!, currentVersionCode = 30, currentVersionName = "1.0.29"))
        assertFalse(client.isUpdateAvailable(valid, currentVersionCode = 31, currentVersionName = "1.0.30"))

        assertNull(client.parseLatestRedirectLocation("https://github.com/codersgabut-smartkey/Saklar_IoT/releases/tag/latest-fw"))
        assertNull(client.parseLatestRedirectLocation("http://github.com/codersgabut-smartkey/Saklar_IoT/releases/tag/v1.0.30"))
        assertNull(client.parseLatestRedirectLocation("https://evil.example.com/codersgabut-smartkey/Saklar_IoT/releases/tag/v1.0.30"))
    }
}
