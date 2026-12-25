package id.sarama.smartiot

import id.sarama.smartiot.data.LocalOtaClient
import id.sarama.smartiot.model.OtaDeviceInfo
import id.sarama.smartiot.viewmodel.FirmwareOtaController
import id.sarama.smartiot.viewmodel.FirmwareOtaController.PostOtaVerificationOutcome
import okio.Buffer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalOtaClientTest {

    @Test
    fun esp32MultipartBody_omitsInnerContentLengthAndPreservesMagicByte() {
        val payload = byteArrayOf(0xE9.toByte(), 0x01, 0x02, 0x03, 0x04)
        var lastPct = -1
        val body = LocalOtaClient.Esp32MultipartRequestBody(
            fileName = "SmartSwitch_Sarama-v2.3.7.bin",
            data = payload,
            boundary = "TestBoundary123",
            onProgress = { lastPct = it }
        )

        val buffer = Buffer()
        body.writeTo(buffer)
        val raw = buffer.readByteArray()

        assertEquals(raw.size.toLong(), body.contentLength())
        assertEquals("multipart/form-data; boundary=TestBoundary123", body.contentType().toString())
        assertEquals(98, lastPct)

        val expectedPrefix = (
            "--TestBoundary123\r\n" +
                "Content-Disposition: form-data; name=\"firmware\"; filename=\"SmartSwitch_Sarama-v2.3.7.bin\"\r\n" +
                "Content-Type: application/octet-stream\r\n" +
                "\r\n"
            ).toByteArray(Charsets.UTF_8)
        val expectedSuffix = "\r\n--TestBoundary123--\r\n".toByteArray(Charsets.UTF_8)

        val prefixStr = String(expectedPrefix, Charsets.UTF_8)
        assertFalse(prefixStr.contains("Content-Length", ignoreCase = true))

        assertArrayEquals(expectedPrefix, raw.copyOfRange(0, expectedPrefix.size))
        val payloadStart = expectedPrefix.size
        val payloadEnd = payloadStart + payload.size
        assertArrayEquals(payload, raw.copyOfRange(payloadStart, payloadEnd))
        assertArrayEquals(expectedSuffix, raw.copyOfRange(payloadEnd, raw.size))
        assertTrue(raw[payloadStart] == 0xE9.toByte())
    }

    @Test
    fun buildDiscoveryFallbackHosts_prioritizesLastIpUniqueHostnameAndDefault() {
        val client = LocalOtaClient()
        val hosts = client.buildDiscoveryFallbackHosts(
            lastKnownHost = "192.168.1.18",
            lastKnownHostname = "Sarama_IoT-2178"
        )
        assertEquals(
            listOf("192.168.1.18", "Sarama_IoT-2178.local", "Sarama_IoT.local"),
            hosts
        )
    }

    @Test
    fun buildDiscoveryFallbackHosts_deduplicatesAndFiltersInvalidHosts() {
        val client = LocalOtaClient()
        val hosts = client.buildDiscoveryFallbackHosts(
            lastKnownHost = "sarama_iot.local",
            lastKnownHostname = "Sarama_IoT.local"
        )
        assertEquals(listOf("sarama_iot.local"), hosts)

        val filtered = client.buildDiscoveryFallbackHosts(
            lastKnownHost = "8.8.8.8",
            lastKnownHostname = "   "
        )
        assertEquals(listOf("Sarama_IoT.local"), filtered)
    }

    @Test
    fun evaluatePostOtaVersion_detectsVerifiedUnchangedAndUnreachable() {
        val isNewer: (String, String) -> Boolean = { latest, current ->
            val l = latest.split(".").map { it.toIntOrNull() ?: 0 }
            val c = current.split(".").map { it.toIntOrNull() ?: 0 }
            val maxLen = maxOf(l.size, c.size)
            var res = false
            for (i in 0 until maxLen) {
                val lv = l.getOrElse(i) { 0 }
                val cv = c.getOrElse(i) { 0 }
                if (lv != cv) {
                    res = lv > cv
                    break
                }
            }
            res
        }

        assertEquals(
            PostOtaVerificationOutcome.VERIFIED,
            FirmwareOtaController.evaluatePostOtaVersion("2.3.8", "2.3.11", "2.3.11", isNewer)
        )
        assertEquals(
            PostOtaVerificationOutcome.UNCHANGED,
            FirmwareOtaController.evaluatePostOtaVersion("2.3.8", "2.3.11", "2.3.8", isNewer)
        )
        assertEquals(
            PostOtaVerificationOutcome.UNREACHABLE,
            FirmwareOtaController.evaluatePostOtaVersion("2.3.8", "2.3.11", null, isNewer)
        )
        assertEquals(
            PostOtaVerificationOutcome.UNCHANGED,
            FirmwareOtaController.evaluatePostOtaVersion("2.3.8", null, "2.3.8", isNewer)
        )
        assertEquals(
            PostOtaVerificationOutcome.VERIFIED,
            FirmwareOtaController.evaluatePostOtaVersion("2.3.8", null, "2.3.11", isNewer)
        )
    }

    @Test
    fun otaDeviceInfo_isLowHeapForOta_respectsMaxAllocAndFreeHeapThresholds() {
        fun info(freeKb: Long, maxAllocKb: Long) = OtaDeviceInfo(
            deviceId = "SRM-2178",
            hostname = "Sarama_IoT-2178",
            firmwareVersion = "2.3.11",
            ipAddress = "192.168.1.18",
            freeHeap = freeKb * 1024L,
            maxAllocHeap = maxAllocKb * 1024L
        )

        assertFalse(info(freeKb = 28, maxAllocKb = 18).isLowHeapForOta)
        assertTrue(info(freeKb = 28, maxAllocKb = 8).isLowHeapForOta)
        assertTrue(info(freeKb = 18, maxAllocKb = 12).isLowHeapForOta)
        assertFalse(info(freeKb = 27, maxAllocKb = 0).isLowHeapForOta)
        assertTrue(info(freeKb = 19, maxAllocKb = 0).isLowHeapForOta)
        assertFalse(info(freeKb = 20, maxAllocKb = 10).isLowHeapForOta)
        assertFalse(info(freeKb = 0, maxAllocKb = 0).isLowHeapForOta)
    }
}
