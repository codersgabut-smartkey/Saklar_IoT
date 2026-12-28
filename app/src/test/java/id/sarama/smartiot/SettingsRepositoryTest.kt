package id.sarama.smartiot

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import id.sarama.smartiot.data.SettingsRepository
import id.sarama.smartiot.model.BluetoothTransportType
import id.sarama.smartiot.model.ChannelConfigProfile
import id.sarama.smartiot.model.DailySchedule
import id.sarama.smartiot.model.DeviceProfile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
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
class SettingsRepositoryTest {

    @Test
    fun multiDeviceDataStoreLifecycle_isolatesProfilesAndPersistsBleTransportAndOfflineSync() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val repo = SettingsRepository(app)

        val dev1 = DeviceProfile(
            id = "dev_1",
            name = "Lantai 1",
            blynkHost = "sgp1.blynk.cloud",
            blynkToken = "token-lantai-1-0000000000000001",
            btAddress = "AA:BB:CC:DD:01:01",
            btName = "Sarama_IoT-0101",
            btTransportType = BluetoothTransportType.BLE_SERIAL,
            otaHost = "192.168.1.41",
            otaToken = "ota-secret-1",
            firmwareVersion = "2.3.12",
            offlineSchedulesSynced = true,
            channelConfigs = List(8) { idx ->
                ChannelConfigProfile(name = "L1-${idx + 1}", iconKey = "bulb", roomKey = "group_a")
            }
        )
        val dev2 = DeviceProfile(
            id = "dev_2",
            name = "Lantai 2",
            blynkHost = "blynk.cloud",
            blynkToken = "token-lantai-2-0000000000000002",
            btAddress = "AA:BB:CC:DD:02:02",
            btName = "Sarama_IoT-0202",
            btTransportType = BluetoothTransportType.CLASSIC_SPP,
            otaHost = "192.168.1.42",
            firmwareVersion = "2.3.11"
        )

        repo.saveDevices(listOf(dev1, dev2), activeDeviceId = "dev_1")
        val prefs1 = repo.preferencesFlow.first()
        assertEquals("dev_1", prefs1.activeDeviceId)
        assertEquals("token-lantai-1-0000000000000001", prefs1.blynkToken)
        assertEquals(BluetoothTransportType.BLE_SERIAL, prefs1.lastBtTransportType)
        assertEquals("192.168.1.41", prefs1.lastOtaHost)
        assertEquals("L1-1", prefs1.channelConfigs.first().name)
        assertTrue(prefs1.devices.first { it.id == "dev_1" }.offlineSchedulesSynced)

        // Switch to device 2 and verify strict isolation
        repo.setActiveDeviceId("dev_2")
        val prefs2 = repo.preferencesFlow.first()
        assertEquals("dev_2", prefs2.activeDeviceId)
        assertEquals("token-lantai-2-0000000000000002", prefs2.blynkToken)
        assertEquals(BluetoothTransportType.CLASSIC_SPP, prefs2.lastBtTransportType)
        assertEquals("192.168.1.42", prefs2.lastOtaHost)
        assertEquals("Saklar 1", prefs2.channelConfigs.first().name)

        // Update device 2 BT transport to BLE_SERIAL and ensure device 1 is untouched
        repo.saveLastBtDevice("AA:BB:CC:DD:02:02", "Sarama_IoT-0202", BluetoothTransportType.BLE_SERIAL)
        val afterBtUpdate = repo.preferencesFlow.first()
        assertEquals(BluetoothTransportType.BLE_SERIAL, afterBtUpdate.lastBtTransportType)
        assertEquals("AA:BB:CC:DD:01:01", afterBtUpdate.devices.first { it.id == "dev_1" }.btAddress)

        // Saving daily schedules resets offlineSchedulesSynced until ESP32 sync succeeds
        repo.setOfflineSchedulesSynced(true)
        assertTrue(repo.preferencesFlow.first().devices.first { it.id == "dev_2" }.offlineSchedulesSynced)
        repo.saveDailySchedules(
            listOf(
                DailySchedule(
                    id = "s1",
                    label = "Teras",
                    channelIndex = 0,
                    targetOn = true,
                    hour = 18,
                    minute = 0
                )
            )
        )
        assertFalse(repo.preferencesFlow.first().devices.first { it.id == "dev_2" }.offlineSchedulesSynced)

        // Clearing BT device clears address, name, and transport
        repo.clearLastBtDevice()
        val afterClear = repo.preferencesFlow.first()
        assertEquals("", afterClear.lastBtAddress)
        assertNull(afterClear.lastBtTransportType)
    }
}
