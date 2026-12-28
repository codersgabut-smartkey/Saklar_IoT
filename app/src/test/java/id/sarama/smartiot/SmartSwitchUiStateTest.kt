package id.sarama.smartiot

import id.sarama.smartiot.data.SettingsRepository
import id.sarama.smartiot.model.BluetoothTransportType
import id.sarama.smartiot.model.ConnectionState
import id.sarama.smartiot.model.ControlMode
import id.sarama.smartiot.model.DeviceProfile
import id.sarama.smartiot.viewmodel.SmartSwitchUiState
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
class SmartSwitchUiStateTest {

    @Test
    fun encodeAndDecodeDevices_roundTripsAllMultiModuleFieldsAndHandlesCorruption() {
        val original = listOf(
            DeviceProfile(
                id = "dev_a",
                name = "Garasi",
                blynkHost = "sgp1.blynk.cloud",
                blynkToken = "tok-a",
                btAddress = "11:22:33:44:55:66",
                btName = "Sarama_IoT-5566",
                btTransportType = BluetoothTransportType.BLE_SERIAL,
                otaHost = "192.168.1.50",
                otaToken = "ota-a",
                firmwareVersion = "2.3.12",
                offlineSchedulesSynced = true
            ),
            DeviceProfile(
                id = "dev_b",
                name = "Taman",
                btTransportType = null,
                offlineSchedulesSynced = false
            )
        )

        val encoded = SettingsRepository.encodeDevices(original)
        val decoded = SettingsRepository.decodeDevices(encoded)
        assertEquals(2, decoded?.size)
        assertEquals("Garasi", decoded?.get(0)?.name)
        assertEquals(BluetoothTransportType.BLE_SERIAL, decoded?.get(0)?.btTransportType)
        assertEquals("2.3.12", decoded?.get(0)?.firmwareVersion)
        assertTrue(decoded?.get(0)?.offlineSchedulesSynced == true)
        assertNull(decoded?.get(1)?.btTransportType)
        assertFalse(decoded?.get(1)?.offlineSchedulesSynced == true)
        assertNull(SettingsRepository.decodeDevices("not-json"))
    }

    @Test
    fun uiState_computedTransportAndAutoSwitchFlagsStayConsistent() {
        val btState = SmartSwitchUiState(
            controlMode = ControlMode.BLUETOOTH,
            smartAutoSwitch = true,
            manualModeOverride = false,
            lastBtAddress = "AA:BB:CC:DD:EE:FF",
            blynkToken = "12345678901234567890123456789012",
            btConnectionState = ConnectionState.Connected("Sarama_IoT"),
            cloudConnectionState = ConnectionState.Disconnected
        )
        assertTrue(btState.isAutoSwitchActive)
        assertFalse(btState.isAutoSwitchPausedByManual)
        assertTrue(btState.isActiveTransportConnected)

        val pausedState = btState.copy(manualModeOverride = true)
        assertFalse(pausedState.isAutoSwitchActive)
        assertTrue(pausedState.isAutoSwitchPausedByManual)

        val lanFallbackState = SmartSwitchUiState(
            controlMode = ControlMode.CLOUD,
            blynkToken = "",
            lanControlActive = true,
            cloudHardwareOnline = true,
            cloudConnectionState = ConnectionState.Connected("Wi-Fi Lokal (192.168.1.45)")
        )
        assertTrue(lanFallbackState.isActiveTransportConnected)
        assertTrue(lanFallbackState.lanControlActive)
    }
}
