package com.example

import com.example.data.AppUpdateClient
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
        // Same versionCode, installed recently after asset update -> up to date
        assertFalse(
            client.isUpdateAvailable(
                release,
                currentVersionCode = 2,
                currentVersionName = "1.0",
                installedLastUpdateTimeMs = release.updatedAtEpochMs + 10_000L
            )
        )
        // Same versionCode, rolling CI build uploaded 1 hour after local APK install -> update available
        assertTrue(
            client.isUpdateAvailable(
                release,
                currentVersionCode = 2,
                currentVersionName = "1.0",
                installedLastUpdateTimeMs = release.updatedAtEpochMs - 3_600_000L
            )
        )
    }
}
