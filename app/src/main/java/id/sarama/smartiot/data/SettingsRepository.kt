package id.sarama.smartiot.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import id.sarama.smartiot.model.AppStylePreset
import id.sarama.smartiot.model.BluetoothTransportType
import id.sarama.smartiot.model.ChannelConfigProfile
import id.sarama.smartiot.model.ControlMode
import id.sarama.smartiot.model.DailySchedule
import id.sarama.smartiot.model.DeviceProfile
import id.sarama.smartiot.model.FirmwareSpec
import id.sarama.smartiot.model.RelayIconType
import id.sarama.smartiot.model.RelayRoom
import id.sarama.smartiot.model.SmartScene
import id.sarama.smartiot.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.smartSwitchDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "sarama_smart_switch_prefs"
)

data class StoredChannelConfig(
    val name: String,
    val iconType: RelayIconType,
    val room: RelayRoom
)

data class AppPreferences(
    val controlMode: ControlMode = ControlMode.BLUETOOTH,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val stylePreset: AppStylePreset = AppStylePreset.COCKPIT,
    val smartAutoSwitch: Boolean = true,
    val blynkToken: String = "",
    val blynkHost: String = "sgp1.blynk.cloud",
    val lastBtAddress: String = "",
    val lastBtName: String = "",
    val lastBtTransportType: BluetoothTransportType? = null,
    val lastOtaHost: String = FirmwareSpec.DEFAULT_OTA_HOST,
    val otaToken: String = "",
    val lastFirmwareVersion: String = "",
    val channelConfigs: List<StoredChannelConfig> = defaultStoredChannelConfigs(),
    val scenes: List<SmartScene> = FirmwareSpec.defaultScenes(),
    val dailySchedules: List<DailySchedule> = emptyList(),
    val devices: List<DeviceProfile> = listOf(DeviceProfile(id = "dev_1", name = "Modul 1")),
    val activeDeviceId: String = "dev_1"
)

private fun defaultStoredChannelConfigs(): List<StoredChannelConfig> =
    List(FirmwareSpec.RELAY_COUNT) { idx ->
        StoredChannelConfig(
            name = FirmwareSpec.defaultChannelName(idx),
            iconType = FirmwareSpec.defaultIconType(idx),
            room = FirmwareSpec.defaultRoom(idx)
        )
    }

class SettingsRepository(private val context: Context) {

    private object Keys {
        val CONTROL_MODE = stringPreferencesKey("control_mode")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val STYLE_PRESET = stringPreferencesKey("style_preset")
        val SMART_AUTO_SWITCH = booleanPreferencesKey("smart_auto_switch")
        val BLYNK_TOKEN = stringPreferencesKey("blynk_token")
        val BLYNK_HOST = stringPreferencesKey("blynk_host")
        val LAST_BT_ADDRESS = stringPreferencesKey("last_bt_address")
        val LAST_BT_NAME = stringPreferencesKey("last_bt_name")
        val LAST_BT_TRANSPORT = stringPreferencesKey("last_bt_transport")
        val LAST_OTA_HOST = stringPreferencesKey("last_ota_host")
        val SCENES_JSON = stringPreferencesKey("smart_scenes_json")
        val DAILY_SCHEDULES_JSON = stringPreferencesKey("daily_schedules_json")
        val DEVICES_JSON = stringPreferencesKey("device_profiles_json")
        val ACTIVE_DEVICE_ID = stringPreferencesKey("active_device_id")

        fun channelName(index: Int) = stringPreferencesKey("channel_${index}_name")
        fun channelIcon(index: Int) = stringPreferencesKey("channel_${index}_icon")
        fun channelRoom(index: Int) = stringPreferencesKey("channel_${index}_room")
    }

    val preferencesFlow: Flow<AppPreferences> = context.smartSwitchDataStore.data.map { prefs ->
        val mode = prefs[Keys.CONTROL_MODE]?.let { name ->
            ControlMode.entries.firstOrNull { it.name == name }
        } ?: ControlMode.BLUETOOTH

        val theme = prefs[Keys.THEME_MODE]?.let { name ->
            ThemeMode.entries.firstOrNull { it.name == name }
        } ?: ThemeMode.DARK

        val stylePreset = prefs[Keys.STYLE_PRESET]?.let { name ->
            when (name) {
                "CYBER_NEON", "CYBER_STRIP" -> AppStylePreset.CYBER_HUD
                "APPLE_MINIMAL", "CARBON_GOLD", "DYNAMIC_YOU" -> AppStylePreset.COCKPIT
                else -> AppStylePreset.entries.firstOrNull { it.name == name }
            }
        } ?: AppStylePreset.COCKPIT

        val configs = List(FirmwareSpec.RELAY_COUNT) { idx ->
            StoredChannelConfig(
                name = prefs[Keys.channelName(idx)]?.takeIf { it.isNotBlank() }
                    ?: FirmwareSpec.defaultChannelName(idx),
                iconType = RelayIconType.fromKey(
                    prefs[Keys.channelIcon(idx)] ?: FirmwareSpec.defaultIconType(idx).key
                ),
                room = RelayRoom.fromKey(
                    prefs[Keys.channelRoom(idx)] ?: FirmwareSpec.defaultRoom(idx).key
                )
            )
        }

        val parsedScenes = prefs[Keys.SCENES_JSON]?.let { decodeScenes(it) }
            ?: FirmwareSpec.defaultScenes()

        val parsedSchedules = prefs[Keys.DAILY_SCHEDULES_JSON]?.let { decodeDailySchedules(it) }
            ?: emptyList()

        val parsedDevices = resolveDeviceProfiles(prefs)

        val storedActiveId = prefs[Keys.ACTIVE_DEVICE_ID].orEmpty()
        val activeDevice = parsedDevices.firstOrNull { it.id == storedActiveId } ?: parsedDevices.first()
        val resolvedChannelConfigs = if (activeDevice.channelConfigs.size == FirmwareSpec.RELAY_COUNT) {
            activeDevice.channelConfigs.mapIndexed { idx, cp ->
                StoredChannelConfig(
                    name = cp.name.ifBlank { FirmwareSpec.defaultChannelName(idx) },
                    iconType = RelayIconType.fromKey(cp.iconKey),
                    room = RelayRoom.fromKey(cp.roomKey)
                )
            }
        } else if (activeDevice.id == "dev_1") {
            configs
        } else {
            defaultStoredChannelConfigs()
        }

        val resolvedScenes = if (activeDevice.scenesJson.isNotBlank()) {
            decodeScenes(activeDevice.scenesJson) ?: FirmwareSpec.defaultScenes()
        } else if (activeDevice.id == "dev_1") {
            parsedScenes
        } else {
            FirmwareSpec.defaultScenes()
        }

        val resolvedSchedules = if (activeDevice.dailySchedulesJson.isNotBlank()) {
            decodeDailySchedules(activeDevice.dailySchedulesJson) ?: emptyList()
        } else if (activeDevice.id == "dev_1") {
            parsedSchedules
        } else {
            emptyList()
        }

        AppPreferences(
            controlMode = mode,
            themeMode = theme,
            stylePreset = stylePreset,
            smartAutoSwitch = prefs[Keys.SMART_AUTO_SWITCH] ?: true,
            blynkToken = activeDevice.blynkToken,
            blynkHost = activeDevice.blynkHost.ifBlank { "sgp1.blynk.cloud" },
            lastBtAddress = activeDevice.btAddress,
            lastBtName = activeDevice.btName,
            lastBtTransportType = activeDevice.btTransportType,
            lastOtaHost = activeDevice.otaHost.ifBlank { FirmwareSpec.DEFAULT_OTA_HOST },
            otaToken = activeDevice.otaToken,
            lastFirmwareVersion = activeDevice.firmwareVersion,
            channelConfigs = resolvedChannelConfigs,
            scenes = resolvedScenes,
            dailySchedules = resolvedSchedules,
            devices = parsedDevices,
            activeDeviceId = activeDevice.id
        )
    }

    suspend fun setControlMode(mode: ControlMode) {
        context.smartSwitchDataStore.edit { it[Keys.CONTROL_MODE] = mode.name }
    }

    suspend fun setThemeMode(theme: ThemeMode) {
        context.smartSwitchDataStore.edit { it[Keys.THEME_MODE] = theme.name }
    }

    suspend fun setStylePreset(preset: AppStylePreset) {
        context.smartSwitchDataStore.edit { it[Keys.STYLE_PRESET] = preset.name }
    }

    suspend fun setSmartAutoSwitch(enabled: Boolean) {
        context.smartSwitchDataStore.edit { it[Keys.SMART_AUTO_SWITCH] = enabled }
    }

    suspend fun saveBlynkConfig(host: String, token: String) {
        val cleanHost = host.trim().ifBlank { "sgp1.blynk.cloud" }
        val cleanToken = token.trim()
        context.smartSwitchDataStore.edit { prefs ->
            prefs[Keys.BLYNK_HOST] = cleanHost
            prefs[Keys.BLYNK_TOKEN] = TokenCrypto.encrypt(cleanToken)
            updateActiveDeviceInPrefs(prefs) { it.copy(blynkHost = cleanHost, blynkToken = cleanToken) }
        }
    }

    suspend fun saveLastBtDevice(
        address: String,
        name: String,
        transportType: BluetoothTransportType? = null
    ) {
        context.smartSwitchDataStore.edit { prefs ->
            prefs[Keys.LAST_BT_ADDRESS] = address
            prefs[Keys.LAST_BT_NAME] = name
            if (transportType != null) {
                prefs[Keys.LAST_BT_TRANSPORT] = transportType.name
            } else {
                prefs.remove(Keys.LAST_BT_TRANSPORT)
            }
            updateActiveDeviceInPrefs(prefs) {
                it.copy(
                    btAddress = address,
                    btName = name,
                    btTransportType = transportType ?: it.btTransportType
                )
            }
        }
    }

    suspend fun clearLastBtDevice() {
        context.smartSwitchDataStore.edit { prefs ->
            prefs.remove(Keys.LAST_BT_ADDRESS)
            prefs.remove(Keys.LAST_BT_NAME)
            prefs.remove(Keys.LAST_BT_TRANSPORT)
            updateActiveDeviceInPrefs(prefs) {
                it.copy(btAddress = "", btName = "", btTransportType = null)
            }
        }
    }

    suspend fun saveLastOtaHost(host: String) {
        val clean = host.trim()
        if (clean.isEmpty()) return
        context.smartSwitchDataStore.edit { prefs ->
            prefs[Keys.LAST_OTA_HOST] = clean
            updateActiveDeviceInPrefs(prefs) { it.copy(otaHost = clean) }
        }
    }

    suspend fun saveOtaToken(token: String) {
        val clean = token.trim()
        context.smartSwitchDataStore.edit { prefs ->
            updateActiveDeviceInPrefs(prefs) { it.copy(otaToken = clean) }
        }
    }

    suspend fun saveLastFirmwareVersion(version: String) {
        val clean = version.trim()
        if (clean.isEmpty()) return
        context.smartSwitchDataStore.edit { prefs ->
            updateActiveDeviceInPrefs(prefs) { it.copy(firmwareVersion = clean) }
        }
    }

    suspend fun saveDevices(devices: List<DeviceProfile>, activeDeviceId: String? = null) {
        if (devices.isEmpty()) return
        context.smartSwitchDataStore.edit { prefs ->
            prefs[Keys.DEVICES_JSON] = encodeDevices(devices)
            val resolvedId = activeDeviceId?.takeIf { id -> devices.any { it.id == id } }
                ?: prefs[Keys.ACTIVE_DEVICE_ID]?.takeIf { id -> devices.any { it.id == id } }
                ?: devices.first().id
            prefs[Keys.ACTIVE_DEVICE_ID] = resolvedId
        }
    }

    suspend fun setActiveDeviceId(deviceId: String) {
        context.smartSwitchDataStore.edit { prefs ->
            prefs[Keys.ACTIVE_DEVICE_ID] = deviceId
        }
    }

    private fun resolveDeviceProfiles(prefs: Preferences): List<DeviceProfile> {
        return prefs[Keys.DEVICES_JSON]?.let { decodeDevices(it) }?.takeIf { it.isNotEmpty() }
            ?: listOf(
                DeviceProfile(
                    id = "dev_1",
                    name = "Modul 1",
                    blynkHost = prefs[Keys.BLYNK_HOST]?.takeIf { it.isNotBlank() } ?: "sgp1.blynk.cloud",
                    blynkToken = TokenCrypto.decrypt(prefs[Keys.BLYNK_TOKEN].orEmpty()),
                    btAddress = prefs[Keys.LAST_BT_ADDRESS].orEmpty(),
                    btName = prefs[Keys.LAST_BT_NAME].orEmpty(),
                    btTransportType = parseBtTransportType(prefs[Keys.LAST_BT_TRANSPORT]),
                    otaHost = prefs[Keys.LAST_OTA_HOST]?.takeIf { it.isNotBlank() } ?: FirmwareSpec.DEFAULT_OTA_HOST
                )
            )
    }

    private fun updateActiveDeviceInPrefs(
        prefs: androidx.datastore.preferences.core.MutablePreferences,
        transform: (DeviceProfile) -> DeviceProfile
    ) {
        val currentDevices = resolveDeviceProfiles(prefs)
        val activeId = prefs[Keys.ACTIVE_DEVICE_ID]?.takeIf { id -> currentDevices.any { it.id == id } }
            ?: currentDevices.first().id
        val updated = currentDevices.map { dev ->
            if (dev.id == activeId) transform(dev) else dev
        }
        prefs[Keys.DEVICES_JSON] = encodeDevices(updated)
        prefs[Keys.ACTIVE_DEVICE_ID] = activeId
    }

    private fun encodeDevices(devices: List<DeviceProfile>): String =
        Companion.encodeDevices(devices)

    private fun decodeDevices(raw: String): List<DeviceProfile>? =
        Companion.decodeDevices(raw)

    suspend fun updateChannelConfig(
        index: Int,
        name: String,
        iconType: RelayIconType,
        room: RelayRoom
    ) {
        if (index !in 0 until FirmwareSpec.RELAY_COUNT) return
        val cleanName = name.trim().ifBlank { FirmwareSpec.defaultChannelName(index) }
        context.smartSwitchDataStore.edit { prefs ->
            prefs[Keys.channelName(index)] = cleanName
            prefs[Keys.channelIcon(index)] = iconType.key
            prefs[Keys.channelRoom(index)] = room.key
            updateActiveDeviceInPrefs(prefs) { dev ->
                val baseList = if (dev.channelConfigs.size == FirmwareSpec.RELAY_COUNT) {
                    dev.channelConfigs.toMutableList()
                } else {
                    MutableList(FirmwareSpec.RELAY_COUNT) { idx ->
                        ChannelConfigProfile(
                            name = prefs[Keys.channelName(idx)]?.takeIf { it.isNotBlank() }
                                ?: FirmwareSpec.defaultChannelName(idx),
                            iconKey = prefs[Keys.channelIcon(idx)] ?: FirmwareSpec.defaultIconType(idx).key,
                            roomKey = prefs[Keys.channelRoom(idx)] ?: FirmwareSpec.defaultRoom(idx).key
                        )
                    }
                }
                baseList[index] = ChannelConfigProfile(
                    name = cleanName,
                    iconKey = iconType.key,
                    roomKey = room.key
                )
                dev.copy(channelConfigs = baseList)
            }
        }
    }

    suspend fun saveScenes(scenes: List<SmartScene>) {
        val encoded = encodeScenes(scenes)
        context.smartSwitchDataStore.edit { prefs ->
            prefs[Keys.SCENES_JSON] = encoded
            updateActiveDeviceInPrefs(prefs) { it.copy(scenesJson = encoded) }
        }
    }

    suspend fun saveDailySchedules(schedules: List<DailySchedule>) {
        val encoded = encodeDailySchedules(schedules)
        context.smartSwitchDataStore.edit { prefs ->
            prefs[Keys.DAILY_SCHEDULES_JSON] = encoded
            updateActiveDeviceInPrefs(prefs) {
                it.copy(dailySchedulesJson = encoded, offlineSchedulesSynced = false)
            }
        }
    }

    suspend fun setOfflineSchedulesSynced(synced: Boolean) {
        context.smartSwitchDataStore.edit { prefs ->
            updateActiveDeviceInPrefs(prefs) { it.copy(offlineSchedulesSynced = synced) }
        }
    }

    private fun encodeScenes(scenes: List<SmartScene>): String {
        val array = JSONArray()
        scenes.forEach { scene ->
            val obj = JSONObject().apply {
                put("id", scene.id)
                put("name", scene.name)
                put("subtitle", scene.subtitle)
                put("iconKey", scene.iconKey)
                val mapObj = JSONObject()
                scene.channelStates.forEach { (idx, isOn) ->
                    mapObj.put(idx.toString(), isOn)
                }
                put("states", mapObj)
            }
            array.put(obj)
        }
        return array.toString()
    }

    private fun decodeScenes(raw: String): List<SmartScene>? = try {
        val array = JSONArray(raw)
        buildList {
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val statesObj = obj.optJSONObject("states")
                val states = mutableMapOf<Int, Boolean>()
                if (statesObj != null) {
                    for (idx in 0 until FirmwareSpec.RELAY_COUNT) {
                        val key = idx.toString()
                        if (statesObj.has(key)) {
                            states[idx] = statesObj.optBoolean(key, false)
                        }
                    }
                }
                add(
                    SmartScene(
                        id = obj.optString("id", "scene_$i"),
                        name = obj.optString("name", "Skenario ${i + 1}"),
                        subtitle = obj.optString("subtitle", ""),
                        iconKey = obj.optString("iconKey", "spark"),
                        channelStates = states
                    )
                )
            }
        }
    } catch (_: Exception) {
        null
    }

    private fun encodeDailySchedules(schedules: List<DailySchedule>): String {
        val array = JSONArray()
        schedules.forEach { s ->
            val obj = JSONObject().apply {
                put("id", s.id)
                put("label", s.label)
                put("channelIndex", s.channelIndex)
                put("targetOn", s.targetOn)
                put("hour", s.hour)
                put("minute", s.minute)
                put("enabled", s.enabled)
                val daysArr = JSONArray()
                s.daysOfWeek.filter { it in 1..7 }.sorted().forEach { daysArr.put(it) }
                put("days", daysArr)
            }
            array.put(obj)
        }
        return array.toString()
    }

    private fun decodeDailySchedules(raw: String): List<DailySchedule>? =
        Companion.decodeDailySchedules(raw)

    companion object {
        internal fun parseBtTransportType(raw: String?): BluetoothTransportType? {
            if (raw.isNullOrBlank()) return null
            return BluetoothTransportType.entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) }
        }

        internal fun encodeDevices(devices: List<DeviceProfile>): String {
            val arr = JSONArray()
            devices.forEach { d ->
                arr.put(
                    JSONObject().apply {
                        put("id", d.id)
                        put("name", d.name)
                        put("blynkHost", d.blynkHost)
                        put("blynkToken", TokenCrypto.encrypt(d.blynkToken))
                        put("btAddress", d.btAddress)
                        put("btName", d.btName)
                        if (d.btTransportType != null) {
                            put("btTransport", d.btTransportType.name)
                        }
                        put("otaHost", d.otaHost)
                        if (d.otaToken.isNotBlank()) {
                            put("otaToken", TokenCrypto.encrypt(d.otaToken))
                        }
                        if (d.firmwareVersion.isNotBlank()) {
                            put("fwVersion", d.firmwareVersion)
                        }
                        if (d.scenesJson.isNotBlank()) {
                            put("scenesJson", d.scenesJson)
                        }
                        if (d.dailySchedulesJson.isNotBlank()) {
                            put("schedulesJson", d.dailySchedulesJson)
                        }
                        if (d.offlineSchedulesSynced) {
                            put("offlineSchedulesSynced", true)
                        }
                        if (d.channelConfigs.isNotEmpty()) {
                            val chArr = JSONArray()
                            d.channelConfigs.forEach { ch ->
                                chArr.put(
                                    JSONObject().apply {
                                        put("n", ch.name)
                                        put("i", ch.iconKey)
                                        put("r", ch.roomKey)
                                    }
                                )
                            }
                            put("channels", chArr)
                        }
                    }
                )
            }
            return arr.toString()
        }

        internal fun decodeDevices(raw: String): List<DeviceProfile>? = try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        DeviceProfile(
                            id = obj.optString("id", "dev_${i + 1}"),
                            name = obj.optString("name", "Modul ${i + 1}").ifBlank { "Modul ${i + 1}" },
                            blynkHost = obj.optString("blynkHost", "sgp1.blynk.cloud").ifBlank { "sgp1.blynk.cloud" },
                            blynkToken = TokenCrypto.decrypt(obj.optString("blynkToken", "")),
                            btAddress = obj.optString("btAddress", ""),
                            btName = obj.optString("btName", ""),
                            btTransportType = parseBtTransportType(obj.optString("btTransport", "")),
                            otaHost = obj.optString("otaHost", FirmwareSpec.DEFAULT_OTA_HOST).ifBlank { FirmwareSpec.DEFAULT_OTA_HOST },
                            otaToken = TokenCrypto.decrypt(obj.optString("otaToken", "")),
                            firmwareVersion = obj.optString("fwVersion", "").trim(),
                            scenesJson = obj.optString("scenesJson", ""),
                            dailySchedulesJson = obj.optString("schedulesJson", ""),
                            offlineSchedulesSynced = obj.optBoolean("offlineSchedulesSynced", false),
                            channelConfigs = obj.optJSONArray("channels")?.let { chArr ->
                                buildList {
                                    for (c in 0 until chArr.length()) {
                                        val cObj = chArr.optJSONObject(c) ?: continue
                                        add(
                                            ChannelConfigProfile(
                                                name = cObj.optString("n", FirmwareSpec.defaultChannelName(c)),
                                                iconKey = cObj.optString("i", FirmwareSpec.defaultIconType(c).key),
                                                roomKey = cObj.optString("r", FirmwareSpec.defaultRoom(c).key)
                                            )
                                        )
                                    }
                                }
                            }.orEmpty()
                        )
                    )
                }
            }
        } catch (_: Exception) {
            null
        }

        internal fun decodeDailySchedules(raw: String): List<DailySchedule>? {
            if (raw.isBlank()) return null
            return try {
                val array = JSONArray(raw)
                buildList {
                    for (i in 0 until array.length()) {
                        val obj = array.getJSONObject(i)
                        val daysArr = obj.optJSONArray("days")
                        val days = mutableSetOf<Int>()
                        if (daysArr != null) {
                            for (d in 0 until daysArr.length()) {
                                val dayVal = daysArr.optInt(d, -1)
                                if (dayVal in 1..7) days.add(dayVal)
                            }
                        }
                        val chIdx = obj.optInt("channelIndex", 0).coerceIn(0, FirmwareSpec.RELAY_COUNT - 1)
                        add(
                            DailySchedule(
                                id = obj.optString("id", "sched_$i"),
                                label = obj.optString("label", ""),
                                channelIndex = chIdx,
                                targetOn = obj.optBoolean("targetOn", true),
                                hour = obj.optInt("hour", 18).coerceIn(0, 23),
                                minute = obj.optInt("minute", 0).coerceIn(0, 59),
                                daysOfWeek = if (days.isEmpty()) DailySchedule.ALL_DAYS.toSet() else days,
                                enabled = obj.optBoolean("enabled", true)
                            )
                        )
                    }
                }
            } catch (_: Exception) {
                null
            }
        }
    }
}
