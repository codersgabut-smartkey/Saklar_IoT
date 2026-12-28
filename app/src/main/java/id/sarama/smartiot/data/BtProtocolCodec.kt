package id.sarama.smartiot.data

import id.sarama.smartiot.model.BtProtocolEvent
import id.sarama.smartiot.model.FirmwareSpec

/**
 * Strongly-typed command set matching Sarama Techno ESP32 firmware v2.3.0 (`readBT()`).
 */
sealed interface BtCommand {
    data class SetRelay(val index: Int, val turnOn: Boolean) : BtCommand {
        init {
            require(index in 0 until FirmwareSpec.RELAY_COUNT) {
                "Relay index must be in 0..${FirmwareSpec.RELAY_COUNT - 1}, got $index"
            }
        }
    }

    data object AllOn : BtCommand
    data object AllOff : BtCommand
    data object Reboot : BtCommand
    data object WifiSetup : BtCommand
    data object RefreshStatus : BtCommand
    data object QueryFirmware : BtCommand
    data object QueryLocalIp : BtCommand
    data object QueryDiagnostics : BtCommand
}

/**
 * Pure Kotlin encoder/decoder for the ESP32 BluetoothSerial ASCII protocol.
 *
 * Outbound single-char commands:
 * - `'A'..'H'` -> Relay 0..7 ON
 * - `'a'..'h'` -> Relay 0..7 OFF
 * - `'Z'` / `'z'` -> Sequential All ON / All OFF
 * - `'X'` -> Two-step safety reboot arm/confirm
 * - `'R'` -> Request status snapshot for all 8 relays
 * - `'M'` -> Query firmware version
 *
 * Inbound newline-terminated frames:
 * - `S,<index>,<0|1>` -> Real-time relay status update
 * - `MENU_FW:<version>` -> Firmware version string
 * - `REBOOT ARMED (press again)` -> Reboot 5-second arm confirmation
 */
object BtProtocolCodec {

    fun encode(command: BtCommand): Char = when (command) {
        is BtCommand.SetRelay -> encodeRelayCommand(command.index, command.turnOn)
        BtCommand.AllOn -> FirmwareSpec.BT_CMD_ALL_ON
        BtCommand.AllOff -> FirmwareSpec.BT_CMD_ALL_OFF
        BtCommand.Reboot -> FirmwareSpec.BT_CMD_REBOOT
        BtCommand.WifiSetup -> FirmwareSpec.BT_CMD_WIFI_SETUP
        BtCommand.RefreshStatus -> FirmwareSpec.BT_CMD_REFRESH
        BtCommand.QueryFirmware -> FirmwareSpec.BT_CMD_MENU_FW
        BtCommand.QueryLocalIp -> FirmwareSpec.BT_CMD_QUERY_IP
        BtCommand.QueryDiagnostics -> FirmwareSpec.BT_CMD_DIAGNOSTICS
    }

    fun encodeRelayCommand(index: Int, turnOn: Boolean): Char {
        require(index in 0 until FirmwareSpec.RELAY_COUNT) {
            "Relay index out of range: $index"
        }
        val base = if (turnOn) 'A'.code else 'a'.code
        return (base + index).toChar()
    }

    fun isValidOutboundCommand(cmd: Char): Boolean =
        cmd in 'A'..'H' ||
            cmd in 'a'..'h' ||
            cmd == FirmwareSpec.BT_CMD_ALL_ON ||
            cmd == FirmwareSpec.BT_CMD_ALL_OFF ||
            cmd == FirmwareSpec.BT_CMD_REBOOT ||
            cmd == FirmwareSpec.BT_CMD_WIFI_SETUP ||
            cmd == FirmwareSpec.BT_CMD_REFRESH ||
            cmd == FirmwareSpec.BT_CMD_MENU_FW ||
            cmd == FirmwareSpec.BT_CMD_QUERY_IP ||
            cmd == FirmwareSpec.BT_CMD_DIAGNOSTICS

    /**
     * Parses a single trimmed incoming line into a typed [BtProtocolEvent],
     * or returns null if the line is unrecognized/malformed (callers still emit [BtProtocolEvent.RawMessage]).
     */
    fun parseLine(rawLine: String): BtProtocolEvent? {
        val line = rawLine.trim()
        if (line.isEmpty()) return null

        return when {
            line.startsWith("S,") -> parseStatusPacket(line)
            line.startsWith("MENU_FW:") -> {
                val version = line.removePrefix("MENU_FW:").trim()
                version.takeIf { it.isNotEmpty() }?.let { BtProtocolEvent.FirmwareVersion(it) }
            }
            line.startsWith("IP:") -> {
                val ip = line.removePrefix("IP:").trim()
                ip.takeIf { it.isNotEmpty() && it != "0.0.0.0" }?.let { BtProtocolEvent.LocalIp(it) }
            }
            line.startsWith("DIAG:") -> parseDiagnosticsPacket(line)
            line.startsWith("TIME_OK:") -> parseTimeSyncOkPacket(line)
            line.contains("REBOOT ARMED", ignoreCase = true) -> BtProtocolEvent.RebootArmed
            line.contains("WIFI SETUP ARMED", ignoreCase = true) -> BtProtocolEvent.WifiSetupArmed
            else -> null
        }
    }

    private fun parseStatusPacket(line: String): BtProtocolEvent.RelayUpdate? {
        val parts = line.split(",")
        if (parts.size != 3) return null
        val index = parts[1].trim().toIntOrNull() ?: return null
        val stateVal = parts[2].trim().toIntOrNull() ?: return null
        if (index !in 0 until FirmwareSpec.RELAY_COUNT) return null
        if (stateVal != 0 && stateVal != 1) return null
        return BtProtocolEvent.RelayUpdate(index = index, isOn = stateVal == 1)
    }

    private fun parseDiagnosticsPacket(line: String): BtProtocolEvent.Diagnostics? {
        val body = line.removePrefix("DIAG:").trim()
        if (body.isEmpty()) return null
        val kv = HashMap<String, String>()
        body.split(",").forEach { token ->
            val eq = token.indexOf('=')
            if (eq > 0 && eq < token.length - 1) {
                kv[token.substring(0, eq).trim()] = token.substring(eq + 1).trim()
            }
        }
        val heap = kv["heap"]?.toLongOrNull() ?: return null
        return BtProtocolEvent.Diagnostics(
            freeHeap = heap,
            minFreeHeap = kv["min"]?.toLongOrNull() ?: 0L,
            maxAllocHeap = kv["max"]?.toLongOrNull() ?: 0L,
            rssi = kv["rssi"]?.toIntOrNull() ?: 0,
            uptimeSec = kv["up"]?.toLongOrNull() ?: 0L,
            resetReason = kv["rst"].orEmpty(),
            timeValid = kv["time"] == "1",
            blynkConnected = kv["blynk"] == "1",
            otaPendingVerify = kv["otaVer"] == "1"
        )
    }

    private fun parseTimeSyncOkPacket(line: String): BtProtocolEvent.TimeSyncOk? {
        val body = line.removePrefix("TIME_OK:").trim()
        val sep = body.indexOf(':')
        if (sep <= 0) return null
        val epoch = body.substring(0, sep).trim().toLongOrNull() ?: return null
        val tz = body.substring(sep + 1).trim()
        if (tz.isEmpty()) return null
        return BtProtocolEvent.TimeSyncOk(epoch = epoch, timezoneLabel = tz)
    }
}

/**
 * Accumulates arbitrary RFCOMM byte chunks and extracts complete newline-delimited frames,
 * safely handling fragmented packets, CRLF/LF endings, and runaway garbage buffers.
 */
class BtStreamFramer(private val maxLineLength: Int = 256) {
    private val buffer = StringBuilder()

    fun appendChunk(bytes: ByteArray, length: Int): List<String> {
        if (length <= 0) return emptyList()
        val completedLines = mutableListOf<String>()

        for (i in 0 until length) {
            val ch = (bytes[i].toInt() and 0xFF).toChar()
            when (ch) {
                '\n' -> {
                    val line = buffer.toString().trim()
                    buffer.setLength(0)
                    if (line.isNotEmpty()) {
                        completedLines.add(line)
                    }
                }
                '\r' -> {
                    // Ignore CR; LF terminates the frame
                }
                else -> {
                    if (buffer.length < maxLineLength) {
                        buffer.append(ch)
                    } else {
                        // Guard against unbounded memory growth on corrupted streams
                        buffer.setLength(0)
                    }
                }
            }
        }

        return completedLines
    }

    fun reset() {
        buffer.setLength(0)
    }
}
