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
}
