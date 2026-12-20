package id.sarama.smartiot.viewmodel

import id.sarama.smartiot.data.ApProvisioningClient
import id.sarama.smartiot.data.SettingsRepository
import id.sarama.smartiot.model.ApProvisioningState
import id.sarama.smartiot.model.FirmwareSpec
import id.sarama.smartiot.model.LogDirection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Coordinates ESP32 SoftAP (`SWITCH_SETUP`, 192.168.4.1) Wi-Fi scanning and credential provisioning.
 */
internal class ApProvisioningController(
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<SmartSwitchUiState>,
    private val apClient: ApProvisioningClient,
    private val settingsRepository: SettingsRepository,
    private val appendLog: (LogDirection, String, String) -> Unit,
    private val emitSnackbar: (String) -> Unit
) {

    fun scanWifiNetworks() {
        scope.launch {
            uiState.update { it.copy(apState = ApProvisioningState.Scanning) }
            appendLog(LogDirection.TX, "AP", "GET ${FirmwareSpec.AP_BASE_URL}/scan")
            val res = apClient.scanWifiNetworks()
            res.onSuccess { list ->
                uiState.update { it.copy(apState = ApProvisioningState.Scanned(list)) }
                appendLog(LogDirection.RX, "AP", "Ditemukan ${list.size} jaringan Wi-Fi")
            }.onFailure { err ->
                val msg = err.message ?: "Gagal memindai Wi-Fi dari alat"
                uiState.update { it.copy(apState = ApProvisioningState.Error(msg)) }
                appendLog(LogDirection.ERR, "AP", msg)
            }
        }
    }

    fun submitProvisioning(ssid: String, password: String, blynkToken: String) {
        val cleanSsid = ssid.trim()
        val cleanToken = blynkToken.trim()
        if (cleanSsid.isEmpty()) {
            uiState.update { it.copy(apState = ApProvisioningState.Error("Pilih atau ketik nama Wi-Fi rumah")) }
            return
        }
        if (cleanToken.length != 32) {
            uiState.update {
                it.copy(apState = ApProvisioningState.Error("Kunci Akses Blynk harus tepat 32 karakter"))
            }
            return
        }

        scope.launch {
            uiState.update { it.copy(apState = ApProvisioningState.Saving) }
            appendLog(LogDirection.TX, "AP", "POST ${FirmwareSpec.AP_BASE_URL}/save (ssid=$cleanSsid)")
            val res = apClient.saveConfiguration(cleanSsid, password, cleanToken)
            res.onSuccess {
                settingsRepository.saveBlynkConfig(uiState.value.blynkHost, cleanToken)
                uiState.update { it.copy(apState = ApProvisioningState.Saved) }
                appendLog(LogDirection.SYS, "AP", "Pengaturan tersimpan! Perangkat memulai ulang ke mode normal.")
                emitSnackbar("Pengaturan tersimpan! Hubungkan kembali ponsel ke Wi-Fi rumah.")
            }.onFailure { err ->
                val msg = err.message ?: "Gagal mengirim pengaturan ke alat"
                uiState.update { it.copy(apState = ApProvisioningState.Error(msg)) }
                appendLog(LogDirection.ERR, "AP", msg)
            }
        }
    }

    fun resetState() {
        uiState.update { it.copy(apState = ApProvisioningState.Idle) }
    }
}
