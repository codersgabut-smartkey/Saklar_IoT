package id.sarama.smartiot

import id.sarama.smartiot.data.BleSerialClient
import id.sarama.smartiot.data.SettingsRepository
import id.sarama.smartiot.model.BluetoothTransportType
import id.sarama.smartiot.ui.screens.formatUptimeCompact
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BleSerialClientTest {

    @Test
    fun computePayloadChunkSize_clampsToAttMtuBounds() {
        assertEquals(20, BleSerialClient.computePayloadChunkSize(0))
        assertEquals(20, BleSerialClient.computePayloadChunkSize(23))
        assertEquals(125, BleSerialClient.computePayloadChunkSize(128))
        assertEquals(180, BleSerialClient.computePayloadChunkSize(517))
    }

    @Test
    fun splitPayloadForMtu_preservesExactBytesAcrossChunks() {
        val message = "T:1735400000:420\nEXTRA_PAYLOAD_DATA_FOR_CHUNK_TEST".toByteArray(Charsets.UTF_8)
        val chunks = BleSerialClient.splitPayloadForMtu(message, maxChunkBytes = 20)
        assertEquals(3, chunks.size)
        assertEquals(20, chunks[0].size)
        assertEquals(20, chunks[1].size)
        assertEquals(message.size - 40, chunks[2].size)

        val reassembled = chunks.fold(ByteArray(0)) { acc, bytes -> acc + bytes }
        assertArrayEquals(message, reassembled)
    }

    @Test
    fun splitPayloadForMtu_keepsSingleChunkWhenWithinNegotiatedMtu() {
        val message = "T:1735400000:420\n".toByteArray(Charsets.UTF_8)
        val chunks = BleSerialClient.splitPayloadForMtu(message, maxChunkBytes = 125)
        assertEquals(1, chunks.size)
        assertArrayEquals(message, chunks[0])
    }

    @Test
    fun parseBtTransportType_resolvesValidAndIgnoresUnknown() {
        assertEquals(BluetoothTransportType.BLE_SERIAL, SettingsRepository.parseBtTransportType("BLE_SERIAL"))
        assertEquals(BluetoothTransportType.CLASSIC_SPP, SettingsRepository.parseBtTransportType("classic_spp"))
        assertEquals(BluetoothTransportType.DUAL, SettingsRepository.parseBtTransportType("DUAL"))
        assertNull(SettingsRepository.parseBtTransportType(""))
        assertNull(SettingsRepository.parseBtTransportType("UNKNOWN"))
        assertNull(SettingsRepository.parseBtTransportType(null))
    }

    @Test
    fun formatUptimeCompact_formatsDaysHoursMinutesSeconds() {
        assertEquals("0d", formatUptimeCompact(0L))
        assertEquals("45d", formatUptimeCompact(45L))
        assertEquals("3m 5d", formatUptimeCompact(185L))
        assertEquals("2j 2m", formatUptimeCompact(7325L))
        assertEquals("1h 2j", formatUptimeCompact(93_600L))
    }
}
