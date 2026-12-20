package id.sarama.smartiot

import id.sarama.smartiot.data.FirmwareUpdateClient
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FirmwareUpdateClientTest {

    private val client = FirmwareUpdateClient()

    @Test
    fun isNewerVersion_comparesSemverCorrectly() {
        assertTrue(client.isNewerVersion("2.3.1", "2.3.0"))
        assertTrue(client.isNewerVersion("v2.4.0", "2.3.9"))
        assertTrue(client.isNewerVersion("3.0.0", "2.9.9"))
        assertFalse(client.isNewerVersion("2.3.0", "2.3.0"))
        assertFalse(client.isNewerVersion("2.2.9", "2.3.0"))
    }

    @Test
    fun isAllowedDownloadUrl_restrictsToOfficialGithubHttps() {
        assertTrue(client.isAllowedDownloadUrl("https://github.com/codersgabut-smartkey/Saklar_IoT/releases/download/latest-fw/fw.bin"))
        assertTrue(client.isAllowedDownloadUrl("https://objects.githubusercontent.com/github-production-release-asset/fw.bin"))
        assertFalse(client.isAllowedDownloadUrl("http://github.com/codersgabut-smartkey/Saklar_IoT/releases/download/latest-fw/fw.bin"))
        assertFalse(client.isAllowedDownloadUrl("https://evil-github.com/fw.bin"))
    }
}
