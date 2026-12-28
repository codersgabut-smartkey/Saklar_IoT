package id.sarama.smartiot

import id.sarama.smartiot.data.BtCommand
import id.sarama.smartiot.data.BtProtocolCodec
import id.sarama.smartiot.data.BtStreamFramer
import id.sarama.smartiot.model.BtProtocolEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BtProtocolCodecTest {

    @Test
    fun `encode relay ON and OFF commands match A-H and a-h`() {
        val expectedOn = listOf('A', 'B', 'C', 'D', 'E', 'F', 'G', 'H')
        val expectedOff = listOf('a', 'b', 'c', 'd', 'e', 'f', 'g', 'h')

        for (i in 0 until 8) {
            assertEquals(expectedOn[i], BtProtocolCodec.encode(BtCommand.SetRelay(i, true)))
            assertEquals(expectedOff[i], BtProtocolCodec.encode(BtCommand.SetRelay(i, false)))
        }
    }

    @Test
    fun `encode global commands match ESP32 firmware`() {
        assertEquals('Z', BtProtocolCodec.encode(BtCommand.AllOn))
        assertEquals('z', BtProtocolCodec.encode(BtCommand.AllOff))
        assertEquals('X', BtProtocolCodec.encode(BtCommand.Reboot))
        assertEquals('W', BtProtocolCodec.encode(BtCommand.WifiSetup))
        assertEquals('R', BtProtocolCodec.encode(BtCommand.RefreshStatus))
        assertEquals('M', BtProtocolCodec.encode(BtCommand.QueryFirmware))
        assertEquals('I', BtProtocolCodec.encode(BtCommand.QueryLocalIp))
        assertEquals('?', BtProtocolCodec.encode(BtCommand.QueryDiagnostics))
        // Regression guard: 'D' must remain Relay 4 ON and never collide with diagnostics
        assertEquals('D', BtProtocolCodec.encode(BtCommand.SetRelay(3, true)))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `reject out of range relay index`() {
        BtCommand.SetRelay(index = 8, turnOn = true)
    }

    @Test
    fun `parse incoming status packets and firmware responses`() {
        assertEquals(
            BtProtocolEvent.RelayUpdate(index = 0, isOn = true),
            BtProtocolCodec.parseLine("S,0,1")
        )
        assertEquals(
            BtProtocolEvent.RelayUpdate(index = 7, isOn = false),
            BtProtocolCodec.parseLine("S,7,0")
        )
        assertEquals(
            BtProtocolEvent.FirmwareVersion("2.1.0"),
            BtProtocolCodec.parseLine("MENU_FW:2.1.0")
        )
        assertEquals(
            BtProtocolEvent.RebootArmed,
            BtProtocolCodec.parseLine("REBOOT ARMED (press again)")
        )
        assertEquals(
            BtProtocolEvent.WifiSetupArmed,
            BtProtocolCodec.parseLine("WIFI SETUP ARMED (press again)")
        )
        assertEquals(
            BtProtocolEvent.LocalIp("192.168.1.45"),
            BtProtocolCodec.parseLine("IP:192.168.1.45")
        )
        assertNull(BtProtocolCodec.parseLine("IP:0.0.0.0"))
        assertEquals(
            BtProtocolEvent.TimeSyncOk(epoch = 1735400000L, timezoneLabel = "UTC+7"),
            BtProtocolCodec.parseLine("TIME_OK:1735400000:UTC+7")
        )
        assertEquals(
            BtProtocolEvent.Diagnostics(
                freeHeap = 184320L,
                minFreeHeap = 160000L,
                maxAllocHeap = 110592L,
                rssi = -58,
                uptimeSec = 7325L,
                resetReason = "POWERON",
                timeValid = true,
                blynkConnected = true,
                otaPendingVerify = false
            ),
            BtProtocolCodec.parseLine(
                "DIAG:heap=184320,min=160000,max=110592,rssi=-58,up=7325,rst=POWERON,time=1,blynk=1,otaVer=0"
            )
        )
    }

    @Test
    fun `ignore malformed or out-of-range status packets safely`() {
        assertNull(BtProtocolCodec.parseLine("S,8,1"))
        assertNull(BtProtocolCodec.parseLine("S,-1,0"))
        assertNull(BtProtocolCodec.parseLine("S,2,2"))
        assertNull(BtProtocolCodec.parseLine("S,abc,1"))
        assertNull(BtProtocolCodec.parseLine("UNKNOWN_LINE"))
    }

    @Test
    fun `stream framer reconstructs fragmented and coalesced RFCOMM chunks`() {
        val framer = BtStreamFramer()

        val chunk1 = "S,0,1\r\nS,1,".toByteArray()
        val lines1 = framer.appendChunk(chunk1, chunk1.size)
        assertEquals(listOf("S,0,1"), lines1)

        val chunk2 = "0\nMENU_FW:2.1.0\nREBOOT ARMED (press again)\n".toByteArray()
        val lines2 = framer.appendChunk(chunk2, chunk2.size)
        assertEquals(
            listOf("S,1,0", "MENU_FW:2.1.0", "REBOOT ARMED (press again)"),
            lines2
        )
    }

    @Test
    fun `outbound command validator allows only firmware-defined characters`() {
        assertTrue(BtProtocolCodec.isValidOutboundCommand('A'))
        assertTrue(BtProtocolCodec.isValidOutboundCommand('h'))
        assertTrue(BtProtocolCodec.isValidOutboundCommand('Z'))
        assertTrue(BtProtocolCodec.isValidOutboundCommand('z'))
        assertTrue(BtProtocolCodec.isValidOutboundCommand('X'))
        assertTrue(BtProtocolCodec.isValidOutboundCommand('W'))
        assertTrue(BtProtocolCodec.isValidOutboundCommand('I'))
        assertTrue(BtProtocolCodec.isValidOutboundCommand('?'))
        assertFalse(BtProtocolCodec.isValidOutboundCommand('Q'))
        assertFalse(BtProtocolCodec.isValidOutboundCommand('9'))
    }
}
