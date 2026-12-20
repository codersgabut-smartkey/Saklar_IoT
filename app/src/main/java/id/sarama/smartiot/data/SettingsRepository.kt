package id.sarama.smartiot.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import id.sarama.smartiot.model.ControlMode
import id.sarama.smartiot.model.DailySchedule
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
    val smartAutoSwitch: Boolean = true,
    val blynkToken: String = "",
    val blynkHost: String = "sgp1.blynk.cloud",
    val lastBtAddress: String = "",
    val lastBtName: String = "",
    val lastOtaHost: String = FirmwareSpec.DEFAULT_OTA_HOST,
    val channelConfigs: List<StoredChannelConfig> = List(FirmwareSpec.RELAY_COUNT) { idx ->
        StoredChannelConfig(
            name = FirmwareSpec.defaultChannelName(idx),
            iconType = FirmwareSpec.defaultIconType(idx),
            room = FirmwareSpec.defaultRoom(idx)
        )
    },
    val scenes: List<SmartScene> = FirmwareSpec.defaultScenes(),
    val dailySchedules: List<DailySchedule> = emptyList()
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val CONTROL_MODE = stringPreferencesKey("control_mode")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val SMART_AUTO_SWITCH = booleanPreferencesKey("smart_auto_switch")
        val BLYNK_TOKEN = stringPreferencesKey("blynk_token")
        val BLYNK_HOST = stringPreferencesKey("blynk_host")
        val LAST_BT_ADDRESS = stringPreferencesKey("last_bt_address")
        val LAST_BT_NAME = stringPreferencesKey("last_bt_name")
        val LAST_OTA_HOST = stringPreferencesKey("last_ota_host")
        val SCENES_JSON = stringPreferencesKey("smart_scenes_json")
        val DAILY_SCHEDULES_JSON = stringPreferencesKey("daily_schedules_json")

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

        AppPreferences(
            controlMode = mode,
            themeMode = theme,
            smartAutoSwitch = prefs[Keys.SMART_AUTO_SWITCH] ?: true,
            blynkToken = TokenCrypto.decrypt(prefs[Keys.BLYNK_TOKEN].orEmpty()),
            blynkHost = prefs[Keys.BLYNK_HOST]?.takeIf { it.isNotBlank() } ?: "sgp1.blynk.cloud",
            lastBtAddress = prefs[Keys.LAST_BT_ADDRESS].orEmpty(),
            lastBtName = prefs[Keys.LAST_BT_NAME].orEmpty(),
            lastOtaHost = prefs[Keys.LAST_OTA_HOST]?.takeIf { it.isNotBlank() } ?: FirmwareSpec.DEFAULT_OTA_HOST,
            channelConfigs = configs,
            scenes = parsedScenes,
            dailySchedules = parsedSchedules
        )
    }

    suspend fun setControlMode(mode: ControlMode) {
        context.smartSwitchDataStore.edit { it[Keys.CONTROL_MODE] = mode.name }
    }

    suspend fun setThemeMode(theme: ThemeMode) {
        context.smartSwitchDataStore.edit { it[Keys.THEME_MODE] = theme.name }
    }

    suspend fun setSmartAutoSwitch(enabled: Boolean) {
        context.smartSwitchDataStore.edit { it[Keys.SMART_AUTO_SWITCH] = enabled }
    }

    suspend fun saveBlynkConfig(host: String, token: String) {
        context.smartSwitchDataStore.edit {
            it[Keys.BLYNK_HOST] = host.trim().ifBlank { "sgp1.blynk.cloud" }
            it[Keys.BLYNK_TOKEN] = TokenCrypto.encrypt(token)
        }
    }

    suspend fun saveLastBtDevice(address: String, name: String) {
        context.smartSwitchDataStore.edit {
            it[Keys.LAST_BT_ADDRESS] = address
            it[Keys.LAST_BT_NAME] = name
        }
    }

    suspend fun clearLastBtDevice() {
        context.smartSwitchDataStore.edit {
            it.remove(Keys.LAST_BT_ADDRESS)
            it.remove(Keys.LAST_BT_NAME)
        }
    }

    suspend fun saveLastOtaHost(host: String) {
        val clean = host.trim()
        if (clean.isEmpty()) return
        context.smartSwitchDataStore.edit {
            it[Keys.LAST_OTA_HOST] = clean
        }
    }

    suspend fun updateChannelConfig(
        index: Int,
        name: String,
        iconType: RelayIconType,
        room: RelayRoom
    ) {
        if (index !in 0 until FirmwareSpec.RELAY_COUNT) return
        context.smartSwitchDataStore.edit {
            it[Keys.channelName(index)] = name.trim().ifBlank {
                FirmwareSpec.defaultChannelName(index)
            }
            it[Keys.channelIcon(index)] = iconType.key
            it[Keys.channelRoom(index)] = room.key
        }
    }

    suspend fun saveScenes(scenes: List<SmartScene>) {
        context.smartSwitchDataStore.edit {
            it[Keys.SCENES_JSON] = encodeScenes(scenes)
        }
    }

    suspend fun saveDailySchedules(schedules: List<DailySchedule>) {
        context.smartSwitchDataStore.edit {
            it[Keys.DAILY_SCHEDULES_JSON] = encodeDailySchedules(schedules)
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

    private fun decodeDailySchedules(raw: String): List<DailySchedule>? = try {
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
