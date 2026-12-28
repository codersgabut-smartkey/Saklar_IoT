package id.sarama.smartiot.model

/**
 * Hardware and protocol specification constants matching
 * SMART SWITCH - ESP32 8-CHANNEL RELAY CONTROLLER (SARAMA TECHNO).
 */
object FirmwareSpec {
    const val PROJECT_NAME = "SAKLAR PINTAR"
    const val COMPANY = "SARAMA TECHNO"
    const val AUTHOR = "Ahmad Nurdin"
    const val YEAR = "2026"
    const val DEVICE_ID = "SMART_SWITCH_V1"
    const val DEVICE_HOSTNAME = "Sarama_IoT"
    const val BT_DEFAULT_PIN = "1234"
    const val BLYNK_TEMPLATE_ID = "TMPL6eTWNwgx6"
    const val AP_SSID = "SWITCH_SETUP"
    const val AP_BASE_URL = "http://192.168.4.1"

    const val RELAY_COUNT = 8
    const val LED_STATUS_GPIO = 2
    const val BOOT_BUTTON_GPIO = 0

    const val SEQ_DELAY_MS = 200L
    const val REBOOT_ARM_WINDOW_MS = 5000L

    // Virtual pins in firmware
    const val VPIN_ALL_ON = 9
    const val VPIN_ALL_OFF = 10
    const val VPIN_REBOOT = 11
    const val VPIN_WIFI_SETUP = 12

    // Bluetooth single-char commands
    const val BT_CMD_REFRESH = 'R'
    const val BT_CMD_MENU_FW = 'M'
    const val BT_CMD_ALL_ON = 'Z'
    const val BT_CMD_ALL_OFF = 'z'
    const val BT_CMD_REBOOT = 'X'
    const val BT_CMD_WIFI_SETUP = 'W'
    const val BT_CMD_QUERY_IP = 'I'
    const val BT_CMD_DIAGNOSTICS = '?'
    const val DEFAULT_OTA_HOST = "Sarama_IoT.local"
    const val GITHUB_OWNER = "codersgabut-smartkey"
    const val GITHUB_REPO = "Saklar_IoT"
    const val GITHUB_RELEASE_TAG = "latest-apk"
    const val GITHUB_FW_RELEASE_TAG = "latest-fw"
    const val GITHUB_RELEASES_PAGE_URL = "https://github.com/$GITHUB_OWNER/$GITHUB_REPO/releases"

    // Active-LOW relay GPIOs and INPUT_PULLUP wall switch GPIOs
    val RELAY_GPIOS = listOf(23, 22, 21, 19, 18, 5, 25, 26)
    val SWITCH_GPIOS = listOf(13, 12, 14, 27, 33, 32, 15, 4)

    val BLYNK_SERVERS = listOf(
        BlynkServerOption("Singapura (ID / Asia Tenggara)", "sgp1.blynk.cloud"),
        BlynkServerOption("Otomatis (Global)", "blynk.cloud"),
        BlynkServerOption("New York (AS)", "ny3.blynk.cloud"),
        BlynkServerOption("Frankfurt (Eropa)", "fra1.blynk.cloud"),
        BlynkServerOption("London (Inggris)", "lon1.blynk.cloud"),
        BlynkServerOption("Bangalore (India)", "blr1.blynk.cloud")
    )

    fun defaultChannelName(index: Int): String = "Saklar ${index + 1}"

    fun defaultRoom(index: Int): RelayRoom = when (index) {
        0, 1 -> RelayRoom.GROUP_A
        2, 3 -> RelayRoom.GROUP_B
        4, 5 -> RelayRoom.GROUP_C
        else -> RelayRoom.GROUP_D
    }

    fun defaultIconType(index: Int): RelayIconType = RelayIconType.POWER

    fun defaultScenes(): List<SmartScene> = listOf(
        SmartScene(
            id = "scene_preset_1",
            name = "Skenario 1",
            subtitle = "Saklar 1–4 menyala",
            iconKey = "spark",
            channelStates = mapOf(
                0 to true, 1 to true, 2 to true, 3 to true,
                4 to false, 5 to false, 6 to false, 7 to false
            )
        ),
        SmartScene(
            id = "scene_preset_2",
            name = "Skenario 2",
            subtitle = "Saklar 5–8 menyala",
            iconKey = "spark",
            channelStates = mapOf(
                0 to false, 1 to false, 2 to false, 3 to false,
                4 to true, 5 to true, 6 to true, 7 to true
            )
        ),
        SmartScene(
            id = "scene_preset_3",
            name = "Skenario 3",
            subtitle = "Saklar 1, 3, 5, 7 menyala",
            iconKey = "spark",
            channelStates = mapOf(
                0 to true, 1 to false, 2 to true, 3 to false,
                4 to true, 5 to false, 6 to true, 7 to false
            )
        )
    )
}

enum class RelayRoom(val key: String, val label: String) {
    GROUP_A("group_a", "Grup 1"),
    GROUP_B("group_b", "Grup 2"),
    GROUP_C("group_c", "Grup 3"),
    GROUP_D("group_d", "Grup 4");

    companion object {
        fun fromKey(key: String?): RelayRoom =
            entries.firstOrNull { it.key == key } ?: GROUP_A
    }
}

enum class RelayIconType(val key: String, val label: String) {
    BULB("bulb", "Lampu"),
    CEILING_LIGHT("ceiling", "Plafon"),
    FAN("fan", "Kipas"),
    AC("ac", "AC"),
    OUTLET("outlet", "Stop Kontak"),
    TV("tv", "TV / Media"),
    OUTDOOR("outdoor", "Teras"),
    PUMP("pump", "Pompa"),
    GARAGE("garage", "Garasi"),
    ROUTER("router", "Wi-Fi"),
    APPLIANCE("appliance", "Alat"),
    POWER("power", "Saklar");

    companion object {
        fun fromKey(key: String?): RelayIconType =
            entries.firstOrNull { it.key == key } ?: POWER
    }
}

data class RelayChannel(
    val index: Int,
    val name: String,
    val iconType: RelayIconType,
    val room: RelayRoom = FirmwareSpec.defaultRoom(index),
    val isOn: Boolean = false
) {
    val channelNumber: Int get() = index + 1
    val relayGpio: Int get() = FirmwareSpec.RELAY_GPIOS.getOrElse(index) { 0 }
    val switchGpio: Int get() = FirmwareSpec.SWITCH_GPIOS.getOrElse(index) { 0 }
    val virtualPinLabel: String get() = "V${index + 1}"
    val btOnChar: Char get() = ('A'.code + index).toChar()
    val btOffChar: Char get() = ('a'.code + index).toChar()
}

data class SmartScene(
    val id: String,
    val name: String,
    val subtitle: String,
    val iconKey: String,
    val channelStates: Map<Int, Boolean>
) {
    val activeCount: Int get() = channelStates.count { it.value }
}

data class ChannelTimer(
    val channelIndex: Int,
    val targetOn: Boolean,
    val remainingSeconds: Int
) {
    val formattedRemaining: String
        get() {
            val mins = remainingSeconds / 60
            val secs = remainingSeconds % 60
            return if (mins >= 60) {
                val hrs = mins / 60
                val remMins = mins % 60
                String.format("%d:%02d:%02d", hrs, remMins, secs)
            } else {
                String.format("%02d:%02d", mins, secs)
            }
        }
}

/**
 * Recurring daily schedule evaluated in local time while the app is running.
 * daysOfWeek uses ISO values: 1 = Sen, 2 = Sel, 3 = Rab, 4 = Kam, 5 = Jum, 6 = Sab, 7 = Min.
 */
data class DailySchedule(
    val id: String,
    val label: String,
    val channelIndex: Int,
    val targetOn: Boolean,
    val hour: Int,
    val minute: Int,
    val daysOfWeek: Set<Int> = setOf(1, 2, 3, 4, 5, 6, 7),
    val enabled: Boolean = true
) {
    val formattedTime: String
        get() = String.format("%02d:%02d", hour.coerceIn(0, 23), minute.coerceIn(0, 59))

    val daysSummary: String
        get() {
            val sorted = daysOfWeek.filter { it in 1..7 }.sorted()
            return when {
                sorted.size == 7 -> "Setiap hari"
                sorted == listOf(1, 2, 3, 4, 5) -> "Hari kerja"
                sorted == listOf(6, 7) -> "Akhir pekan"
                sorted.isEmpty() -> "Tidak ada hari"
                else -> sorted.joinToString(", ") { dayShortLabel(it) }
            }
        }

    companion object {
        val ALL_DAYS = listOf(1, 2, 3, 4, 5, 6, 7)

        fun dayShortLabel(isoDay: Int): String = when (isoDay) {
            1 -> "Sen"
            2 -> "Sel"
            3 -> "Rab"
            4 -> "Kam"
            5 -> "Jum"
            6 -> "Sab"
            7 -> "Min"
            else -> ""
        }
    }
}

data class ChannelConfigProfile(
    val name: String,
    val iconKey: String,
    val roomKey: String
)

data class DeviceProfile(
    val id: String,
    val name: String,
    val blynkHost: String = "sgp1.blynk.cloud",
    val blynkToken: String = "",
    val btAddress: String = "",
    val btName: String = "",
    val btTransportType: BluetoothTransportType? = null,
    val otaHost: String = FirmwareSpec.DEFAULT_OTA_HOST,
    val otaToken: String = "",
    val firmwareVersion: String = "",
    val channelConfigs: List<ChannelConfigProfile> = emptyList(),
    val scenesJson: String = "",
    val dailySchedulesJson: String = "",
    val offlineSchedulesSynced: Boolean = false
)

enum class ControlMode {
    BLUETOOTH,
    CLOUD
}

enum class ThemeMode(val label: String) {
    SYSTEM("Sistem"),
    DARK("Gelap"),
    LIGHT("Terang");

    fun next(): ThemeMode = when (this) {
        DARK -> LIGHT
        LIGHT -> SYSTEM
        SYSTEM -> DARK
    }
}

enum class AppStylePreset(val label: String, val subtitle: String) {
    COCKPIT("Tesla Cockpit", "Obsidian & Cyan EV"),
    CYBER_HUD("Neon HUD", "Grid kaca futuristik"),
    CYBER_MATRIX("Matrix Pad", "Pad matriks 4×2"),
    INDUSTRIAL("Tactical", "Charcoal & Oranye");

    fun next(): AppStylePreset {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }
}

sealed interface ConnectionState {
    data object Disconnected : ConnectionState
    data class Connecting(val detail: String) : ConnectionState
    data class Connected(val detail: String) : ConnectionState
    data class Error(val message: String) : ConnectionState
}

enum class BluetoothTransportType(val badge: String) {
    CLASSIC_SPP("BT"),
    BLE_SERIAL("BT"),
    DUAL("BT")
}

data class BluetoothDeviceInfo(
    val name: String,
    val address: String,
    val isSavedDevice: Boolean = false,
    val isPaired: Boolean = true,
    val rssi: Int? = null,
    val transportType: BluetoothTransportType = BluetoothTransportType.CLASSIC_SPP
)

data class BlynkServerOption(
    val label: String,
    val host: String
)

enum class LogDirection {
    TX, RX, SYS, ERR
}

data class ConsoleLogEntry(
    val id: Long,
    val timestamp: String,
    val direction: LogDirection,
    val transport: String,
    val message: String
)

sealed interface ApProvisioningState {
    data object Idle : ApProvisioningState
    data object Scanning : ApProvisioningState
    data class Scanned(val networks: List<String>) : ApProvisioningState
    data object Saving : ApProvisioningState
    data object Saved : ApProvisioningState
    data class Error(val message: String) : ApProvisioningState
}

data class OtaDeviceInfo(
    val deviceId: String,
    val hostname: String,
    val firmwareVersion: String,
    val ipAddress: String,
    val freeHeap: Long,
    val authRequired: Boolean = false,
    val serial: String = "",
    val powerMode: Int = 0,
    val maxAllocHeap: Long = 0L,
    val minFreeHeap: Long = 0L,
    val rssi: Int? = null,
    val uptimeSec: Long = 0L,
    val resetReason: String = "",
    val otaPendingVerify: Boolean = false,
    val bleActive: Boolean = false,
    val blynkTls: Boolean = false
) {
    val isLowHeapForOta: Boolean
        get() = when {
            maxAllocHeap > 0L -> maxAllocHeap < LOW_MAX_ALLOC_HEAP_BYTES ||
                (freeHeap in 1L until LOW_FREE_HEAP_BYTES)
            freeHeap > 0L -> freeHeap < LOW_FREE_HEAP_BYTES
            else -> false
        }

    companion object {
        const val LOW_MAX_ALLOC_HEAP_BYTES: Long = 10L * 1024L
        const val LOW_FREE_HEAP_BYTES: Long = 20L * 1024L
    }
}

sealed interface OtaUpdateState {
    data object Idle : OtaUpdateState
    data object Discovering : OtaUpdateState
    data object Checking : OtaUpdateState
    data class Ready(val info: OtaDeviceInfo) : OtaUpdateState
    data class Uploading(val progressPct: Int, val fileName: String) : OtaUpdateState
    data class Verifying(val message: String) : OtaUpdateState
    data class Success(val message: String) : OtaUpdateState
    data class Error(val message: String) : OtaUpdateState
}

sealed interface BtProtocolEvent {
    data class RelayUpdate(val index: Int, val isOn: Boolean) : BtProtocolEvent
    data class FirmwareVersion(val version: String) : BtProtocolEvent
    data class LocalIp(val ipAddress: String) : BtProtocolEvent
    data class TimeSyncOk(val epoch: Long, val timezoneLabel: String) : BtProtocolEvent
    data class Diagnostics(
        val freeHeap: Long,
        val minFreeHeap: Long,
        val maxAllocHeap: Long,
        val rssi: Int,
        val uptimeSec: Long,
        val resetReason: String,
        val timeValid: Boolean,
        val blynkConnected: Boolean,
        val otaPendingVerify: Boolean
    ) : BtProtocolEvent
    data object RebootArmed : BtProtocolEvent
    data object WifiSetupArmed : BtProtocolEvent
    data class RawMessage(val line: String) : BtProtocolEvent
}

data class AppReleaseInfo(
    val tagName: String,
    val title: String,
    val versionName: String,
    val versionCode: Int?,
    val apkFileName: String,
    val apkSizeBytes: Long,
    val apkDownloadUrl: String,
    val releasePageUrl: String,
    val publishedAtUtc: String,
    val updatedAtEpochMs: Long,
    val releaseNotes: String,
    val sha256Digest: String? = null
)

sealed interface AppUpdateState {
    data object Idle : AppUpdateState
    data object Checking : AppUpdateState
    data class UpToDate(val latestRelease: AppReleaseInfo) : AppUpdateState
    data class UpdateAvailable(val release: AppReleaseInfo) : AppUpdateState
    data class Downloading(
        val release: AppReleaseInfo,
        val progressPct: Int,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : AppUpdateState
    data class ReadyToInstall(
        val release: AppReleaseInfo,
        val apkPath: String
    ) : AppUpdateState
    data class Error(val message: String) : AppUpdateState
}

data class FirmwareReleaseInfo(
    val tagName: String,
    val version: String,
    val fileName: String,
    val sizeBytes: Long,
    val downloadUrl: String,
    val releaseNotes: String,
    val sha256Digest: String? = null
)

sealed interface FirmwareCloudUpdateState {
    data object Idle : FirmwareCloudUpdateState
    data object Checking : FirmwareCloudUpdateState
    data class UpToDate(val latestVersion: String) : FirmwareCloudUpdateState
    data class Available(val release: FirmwareReleaseInfo) : FirmwareCloudUpdateState
    data class Downloading(val progressPct: Int, val fileName: String) : FirmwareCloudUpdateState
    data class Error(val message: String) : FirmwareCloudUpdateState
}
