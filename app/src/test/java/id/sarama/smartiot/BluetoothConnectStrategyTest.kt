package id.sarama.smartiot

import android.bluetooth.BluetoothDevice
import id.sarama.smartiot.data.BluetoothRelayManager
import id.sarama.smartiot.data.BluetoothRelayManager.RfcommStrategy
import id.sarama.smartiot.model.BluetoothTransportType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BluetoothConnectStrategyTest {

    @Test
    fun buildRfcommAttemptOrder_bondedDefault_triesInsecureSecureThenReflectionCh1() {
        val order = BluetoothRelayManager.buildRfcommAttemptOrder(
            isBonded = true,
            preferred = RfcommStrategy.INSECURE_SDP,
            isBackgroundProbe = false
        )
        assertEquals(
            listOf(
                RfcommStrategy.INSECURE_SDP,
                RfcommStrategy.SECURE_SDP,
                RfcommStrategy.REFLECTION_CH1
            ),
            order
        )
    }

    @Test
    fun buildRfcommAttemptOrder_bondedWithRememberedReflection_putsReflectionFirstWithoutDuplicates() {
        val order = BluetoothRelayManager.buildRfcommAttemptOrder(
            isBonded = true,
            preferred = RfcommStrategy.REFLECTION_CH1,
            isBackgroundProbe = false
        )
        assertEquals(
            listOf(
                RfcommStrategy.REFLECTION_CH1,
                RfcommStrategy.INSECURE_SDP,
                RfcommStrategy.SECURE_SDP
            ),
            order
        )
    }

    @Test
    fun buildRfcommAttemptOrder_unbonded_triesSecureFirstForPairing() {
        val order = BluetoothRelayManager.buildRfcommAttemptOrder(
            isBonded = false,
            preferred = RfcommStrategy.INSECURE_SDP,
            isBackgroundProbe = false
        )
        assertEquals(
            listOf(
                RfcommStrategy.SECURE_SDP,
                RfcommStrategy.INSECURE_SDP,
                RfcommStrategy.REFLECTION_CH1
            ),
            order
        )
    }

    @Test
    fun buildRfcommAttemptOrder_backgroundProbe_usesOnlyPreferredStrategy() {
        val order = BluetoothRelayManager.buildRfcommAttemptOrder(
            isBonded = true,
            preferred = RfcommStrategy.SECURE_SDP,
            isBackgroundProbe = true
        )
        assertEquals(listOf(RfcommStrategy.SECURE_SDP), order)
    }

    @Test
    fun shouldUseBleOnly_saramaWithCachedLeType_staysOnClassicSpp() {
        assertFalse(
            BluetoothRelayManager.shouldUseBleOnly(
                preferredTransport = null,
                deviceType = BluetoothDevice.DEVICE_TYPE_LE,
                displayName = "Sarama_IoT_A1B2"
            )
        )
    }

    @Test
    fun shouldUseBleOnly_saramaExplicitBleSerial_usesBle() {
        assertTrue(
            BluetoothRelayManager.shouldUseBleOnly(
                preferredTransport = BluetoothTransportType.BLE_SERIAL,
                deviceType = BluetoothDevice.DEVICE_TYPE_CLASSIC,
                displayName = "Sarama_IoT_A1B2"
            )
        )
    }

    @Test
    fun shouldUseBleOnly_nonSaramaLeDevice_usesBle() {
        assertTrue(
            BluetoothRelayManager.shouldUseBleOnly(
                preferredTransport = null,
                deviceType = BluetoothDevice.DEVICE_TYPE_LE,
                displayName = "HM-10-UART"
            )
        )
    }

    @Test
    fun shouldUseBleOnly_nonSaramaClassicDevice_usesClassicSpp() {
        assertFalse(
            BluetoothRelayManager.shouldUseBleOnly(
                preferredTransport = null,
                deviceType = BluetoothDevice.DEVICE_TYPE_CLASSIC,
                displayName = "HC-05"
            )
        )
    }

    @Test
    fun shouldDisplayDevice_hidesNonSaramaWhenFiltered() {
        val speaker = id.sarama.smartiot.model.BluetoothDeviceInfo(
            name = "JBL Flip 6",
            address = "11:22:33:44:55:66"
        )
        val watch = id.sarama.smartiot.model.BluetoothDeviceInfo(
            name = "Galaxy Watch",
            address = "AA:BB:CC:11:22:33"
        )
        assertFalse(BluetoothRelayManager.shouldDisplayDevice(speaker, showAllDevices = false))
        assertFalse(BluetoothRelayManager.shouldDisplayDevice(watch, showAllDevices = false))
    }

    @Test
    fun shouldDisplayDevice_keepsMultipleSaramaModulesVisible() {
        val mod1 = id.sarama.smartiot.model.BluetoothDeviceInfo(
            name = "Sarama_IoT-2178",
            address = "AA:BB:CC:DD:21:78"
        )
        val mod2 = id.sarama.smartiot.model.BluetoothDeviceInfo(
            name = "Sarama_IoT-4A9C",
            address = "AA:BB:CC:DD:4A:9C"
        )
        assertTrue(BluetoothRelayManager.shouldDisplayDevice(mod1, showAllDevices = false))
        assertTrue(BluetoothRelayManager.shouldDisplayDevice(mod2, showAllDevices = false))
    }

    @Test
    fun shouldDisplayDevice_keepsSavedAndKnownProfileAddressesEvenWithCustomName() {
        val savedCustom = id.sarama.smartiot.model.BluetoothDeviceInfo(
            name = "Relay-Lantai-1",
            address = "00:11:22:33:44:55",
            isSavedDevice = true
        )
        val profileCustom = id.sarama.smartiot.model.BluetoothDeviceInfo(
            name = "Panel-Garasi",
            address = "AA:BB:CC:DD:EE:FF"
        )
        assertTrue(BluetoothRelayManager.shouldDisplayDevice(savedCustom, showAllDevices = false))
        assertTrue(
            BluetoothRelayManager.shouldDisplayDevice(
                profileCustom,
                showAllDevices = false,
                knownProfileAddresses = setOf("aa:bb:cc:dd:ee:ff")
            )
        )
    }

    @Test
    fun shouldDisplayDevice_showsAllWhenToggleEnabled() {
        val speaker = id.sarama.smartiot.model.BluetoothDeviceInfo(
            name = "JBL Flip 6",
            address = "11:22:33:44:55:66"
        )
        assertTrue(BluetoothRelayManager.shouldDisplayDevice(speaker, showAllDevices = true))
    }

    @Test
    fun resolveDiscoveredTransport_bleScanWithUnknownDeviceType_resolvesToBleSerial() {
        assertEquals(
            BluetoothTransportType.BLE_SERIAL,
            BluetoothRelayManager.resolveDiscoveredTransport(
                seenViaBle = true,
                hasNusService = false,
                deviceType = BluetoothDevice.DEVICE_TYPE_UNKNOWN,
                existingTransport = null
            )
        )
        assertEquals(
            BluetoothTransportType.BLE_SERIAL,
            BluetoothRelayManager.resolveDiscoveredTransport(
                seenViaBle = true,
                hasNusService = true,
                deviceType = BluetoothDevice.DEVICE_TYPE_UNKNOWN,
                existingTransport = BluetoothTransportType.CLASSIC_SPP
            )
        )
        assertEquals(
            BluetoothTransportType.DUAL,
            BluetoothRelayManager.resolveDiscoveredTransport(
                seenViaBle = false,
                hasNusService = false,
                deviceType = BluetoothDevice.DEVICE_TYPE_CLASSIC,
                existingTransport = BluetoothTransportType.BLE_SERIAL
            )
        )
    }
}
