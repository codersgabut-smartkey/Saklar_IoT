package id.sarama.smartiot

import id.sarama.smartiot.data.LocalOtaClient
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
}
