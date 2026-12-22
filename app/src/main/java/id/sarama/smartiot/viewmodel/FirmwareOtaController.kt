package id.sarama.smartiot.viewmodel

import android.app.Application
import id.sarama.smartiot.data.BluetoothRelayManager
import id.sarama.smartiot.data.BtCommand
import id.sarama.smartiot.data.FirmwareUpdateClient
import id.sarama.smartiot.data.LocalOtaClient
import id.sarama.smartiot.data.SettingsRepository
import id.sarama.smartiot.model.ConnectionState
import id.sarama.smartiot.model.FirmwareCloudUpdateState
import id.sarama.smartiot.model.FirmwareReleaseInfo
import id.sarama.smartiot.model.FirmwareSpec
import id.sarama.smartiot.model.LogDirection
import id.sarama.smartiot.model.OtaUpdateState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Coordinates local Wi-Fi HTTP OTA firmware flashing and automatic firmware
 * checks/downloads from GitHub Releases (`latest-fw`).
 */
internal class FirmwareOtaController(
    private val app: Application,
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<SmartSwitchUiState>,
    private val localOtaClient: LocalOtaClient,
    private val firmwareUpdateClient: FirmwareUpdateClient,
    private val btManager: BluetoothRelayManager,
    private val settingsRepository: SettingsRepository,
    private val appendLog: (LogDirection, String, String) -> Unit,
    private val emitSnackbar: (String) -> Unit
) {

    fun discoverDevice() {
        if (uiState.value.otaState is OtaUpdateState.Uploading) return
        scope.launch {
            val hostBeforeDiscovery = uiState.value.otaHost
            uiState.update { it.copy(otaState = OtaUpdateState.Discovering) }
            if (uiState.value.btConnectionState is ConnectionState.Connected) {
                btManager.sendTypedCommand(BtCommand.QueryLocalIp)
            }
            appendLog(LogDirection.SYS, "OTA", "Mencari perangkat (${FirmwareSpec.DEFAULT_OTA_HOST}) di Wi-Fi rumah…")
            val discovered = localOtaClient.discoverEsp32OnWifi(app)
            discovered.onSuccess { ipOrHost ->
                settingsRepository.saveLastOtaHost(ipOrHost)
                uiState.update { it.copy(otaHost = ipOrHost) }
                checkDevice(ipOrHost, allowAutoRediscover = false)
            }.onFailure { err ->
                val btUpdatedHost = uiState.value.otaHost
                if (btUpdatedHost.isNotBlank() &&
                    btUpdatedHost != hostBeforeDiscovery &&
                    btUpdatedHost != FirmwareSpec.DEFAULT_OTA_HOST
                ) {
                    checkDevice(btUpdatedHost, allowAutoRediscover = false)
                } else {
                    val msg = err.message ?: "Perangkat belum ditemukan di Wi-Fi lokal"
                    uiState.update { it.copy(otaState = OtaUpdateState.Error(msg)) }
                    appendLog(LogDirection.ERR, "OTA", msg)
                }
            }
        }
    }

    fun checkDevice(
        hostOverride: String? = null,
        allowAutoRediscover: Boolean = true
    ) {
        if (uiState.value.otaState is OtaUpdateState.Uploading) return
        val targetHost = (hostOverride ?: uiState.value.otaHost).trim()
        scope.launch {
            uiState.update { it.copy(otaState = OtaUpdateState.Checking) }
            appendLog(LogDirection.TX, "OTA", "GET http://$targetHost/ota/info")
            var res = localOtaClient.checkDeviceInfo(targetHost)
            var activeHost = targetHost

            if (res.isFailure && allowAutoRediscover) {
                appendLog(
                    LogDirection.SYS,
                    "OTA",
                    "$targetHost tidak merespons, mencari alamat IP perangkat otomatis…"
                )
                val hostBeforeBt = uiState.value.otaHost
                if (uiState.value.btConnectionState is ConnectionState.Connected) {
                    btManager.sendTypedCommand(BtCommand.QueryLocalIp)
                }
                val rediscovered = localOtaClient.discoverEsp32OnWifi(app).getOrNull()
                val btFreshIp = uiState.value.otaHost.takeIf {
                    it.isNotBlank() && it != hostBeforeBt && it != targetHost
                }
                val fallbackHost = rediscovered?.takeIf { it != targetHost } ?: btFreshIp
                if (!fallbackHost.isNullOrBlank()) {
                    activeHost = fallbackHost
                    appendLog(LogDirection.TX, "OTA", "GET http://$activeHost/ota/info")
                    res = localOtaClient.checkDeviceInfo(activeHost)
                }
            }

            res.onSuccess { info ->
                val resolvedHost = info.ipAddress.ifBlank { activeHost }
                val detectedFw = info.firmwareVersion.takeIf { it.isNotBlank() }
                settingsRepository.saveLastOtaHost(resolvedHost)
                if (detectedFw != null) {
                    settingsRepository.saveLastFirmwareVersion(detectedFw)
                }
                uiState.update {
                    it.copy(
                        otaHost = resolvedHost,
                        detectedFirmwareVersion = detectedFw ?: it.detectedFirmwareVersion,
                        powerMode = info.powerMode,
                        otaState = OtaUpdateState.Ready(info)
                    )
                }
                val fwLabel = detectedFw?.let { " v$it" }.orEmpty()
                appendLog(LogDirection.RX, "OTA", "Siap diperbarui: ${info.hostname}$fwLabel (${info.ipAddress})")
                emitSnackbar("Perangkat terdeteksi di Wi-Fi (${info.ipAddress}${detectedFw?.let { " • v$it" }.orEmpty()})")
            }.onFailure { err ->
                val msg = err.message ?: "Gagal menghubungi perangkat di Wi-Fi lokal"
                uiState.update { it.copy(otaState = OtaUpdateState.Error(msg)) }
                appendLog(LogDirection.ERR, "OTA", msg)
            }
        }
    }

    fun uploadFirmware(
        hostOrIp: String,
        fileName: String,
        bytes: ByteArray,
        otaToken: String = "",
        targetVersion: String? = null
    ) {
        if (uiState.value.otaState is OtaUpdateState.Uploading) return
        val targetHost = hostOrIp.trim()
        scope.launch {
            val validation = localOtaClient.validateFirmwareBinary(fileName, bytes)
            if (validation.isFailure) {
                val msg = validation.exceptionOrNull()?.message ?: "Berkas pembaruan tidak valid"
                uiState.update { it.copy(otaState = OtaUpdateState.Error(msg)) }
                emitSnackbar(msg)
                return@launch
            }

            settingsRepository.saveLastOtaHost(targetHost)
            val resolvedToken = otaToken.trim().ifBlank { uiState.value.otaToken }
            if (otaToken.isNotBlank()) {
                settingsRepository.saveOtaToken(resolvedToken)
            }
            uiState.update {
                it.copy(
                    otaHost = targetHost,
                    otaToken = resolvedToken,
                    otaState = OtaUpdateState.Uploading(progressPct = 0, fileName = fileName)
                )
            }
            appendLog(LogDirection.TX, "OTA", "POST http://$targetHost/ota/update ($fileName, ${bytes.size / 1024} KB)")

            val res = localOtaClient.uploadFirmware(
                hostOrIp = targetHost,
                fileName = fileName,
                bytes = bytes,
                otaToken = resolvedToken,
                onProgress = { pct ->
                    uiState.update { state ->
                        if (state.otaState is OtaUpdateState.Uploading) {
                            state.copy(otaState = OtaUpdateState.Uploading(pct, fileName))
                        } else {
                            state
                        }
                    }
                }
            )

            res.onSuccess { msg ->
                val resolvedNewFw = targetVersion?.takeIf { it.isNotBlank() } ?: uiState.value.detectedFirmwareVersion
                if (!resolvedNewFw.isNullOrBlank()) {
                    settingsRepository.saveLastFirmwareVersion(resolvedNewFw)
                }
                uiState.update { st ->
                    val newFw = resolvedNewFw ?: st.detectedFirmwareVersion
                    st.copy(
                        otaState = OtaUpdateState.Success(msg),
                        detectedFirmwareVersion = newFw,
                        firmwareCloudState = if (!newFw.isNullOrBlank()) {
                            FirmwareCloudUpdateState.UpToDate(newFw)
                        } else {
                            FirmwareCloudUpdateState.Idle
                        }
                    )
                }
                appendLog(LogDirection.SYS, "OTA", msg)
                emitSnackbar(msg)
            }.onFailure { err ->
                val msg = err.message ?: "Pembaruan sistem alat gagal"
                uiState.update { it.copy(otaState = OtaUpdateState.Error(msg)) }
                appendLog(LogDirection.ERR, "OTA", msg)
                emitSnackbar(msg)
            }
        }
    }

    fun resetState() {
        if (uiState.value.otaState is OtaUpdateState.Uploading) return
        uiState.update { it.copy(otaState = OtaUpdateState.Idle) }
    }

    fun checkCloudFirmware() {
        if (uiState.value.firmwareCloudState is FirmwareCloudUpdateState.Checking ||
            uiState.value.firmwareCloudState is FirmwareCloudUpdateState.Downloading
        ) return

        scope.launch {
            uiState.update { it.copy(firmwareCloudState = FirmwareCloudUpdateState.Checking) }
            // Always query live /ota/info first so we compare against the real device firmware version
            var currentFw = (uiState.value.otaState as? OtaUpdateState.Ready)?.info?.firmwareVersion
                ?.takeIf { it.isNotBlank() }
                ?: uiState.value.detectedFirmwareVersion?.takeIf { it.isNotBlank() }

            val host = uiState.value.otaHost.trim()
            if (host.isNotBlank()) {
                localOtaClient.checkDeviceInfo(host).onSuccess { info ->
                    val detectedFw = info.firmwareVersion.takeIf { it.isNotBlank() }
                    if (detectedFw != null) {
                        currentFw = detectedFw
                        settingsRepository.saveLastFirmwareVersion(detectedFw)
                    }
                    uiState.update {
                        it.copy(
                            otaHost = info.ipAddress.ifBlank { host },
                            detectedFirmwareVersion = detectedFw ?: it.detectedFirmwareVersion,
                            powerMode = info.powerMode,
                            otaState = OtaUpdateState.Ready(info)
                        )
                    }
                }
            }

            val resolvedCurrentFw = currentFw?.takeIf { it.isNotBlank() }

            val res = firmwareUpdateClient.fetchLatestFirmware()
            res.onSuccess { release ->
                val isUpdateAvailable = resolvedCurrentFw == null ||
                    firmwareUpdateClient.isNewerVersion(release.version, resolvedCurrentFw)
                if (isUpdateAvailable) {
                    uiState.update { it.copy(firmwareCloudState = FirmwareCloudUpdateState.Available(release)) }
                    val detail = if (resolvedCurrentFw == null) {
                        "Firmware terbaru: v${release.version} (versi alat belum terdeteksi)"
                    } else {
                        "Firmware baru tersedia: v${release.version} (${release.fileName})"
                    }
                    appendLog(LogDirection.SYS, "FW-CLOUD", detail)
                } else {
                    uiState.update { it.copy(firmwareCloudState = FirmwareCloudUpdateState.UpToDate(release.version)) }
                    appendLog(LogDirection.SYS, "FW-CLOUD", "Firmware sudah terbaru (v$resolvedCurrentFw)")
                }
            }.onFailure { err ->
                val msg = err.message ?: "Gagal memeriksa pembaruan firmware"
                uiState.update { it.copy(firmwareCloudState = FirmwareCloudUpdateState.Error(msg)) }
                appendLog(LogDirection.ERR, "FW-CLOUD", msg)
            }
        }
    }

    fun downloadAndFlashCloudFirmware(
        hostOrIp: String,
        release: FirmwareReleaseInfo,
        otaToken: String = ""
    ) {
        if (uiState.value.otaState is OtaUpdateState.Uploading ||
            uiState.value.firmwareCloudState is FirmwareCloudUpdateState.Downloading
        ) return

        scope.launch {
            uiState.update {
                it.copy(firmwareCloudState = FirmwareCloudUpdateState.Downloading(0, release.fileName))
            }
            appendLog(LogDirection.TX, "FW-CLOUD", "Mengunduh ${release.fileName}…")
            val dl = firmwareUpdateClient.downloadFirmware(release) { pct ->
                uiState.update { st ->
                    if (st.firmwareCloudState is FirmwareCloudUpdateState.Downloading) {
                        st.copy(firmwareCloudState = FirmwareCloudUpdateState.Downloading(pct, release.fileName))
                    } else st
                }
            }
            dl.onSuccess { bytes ->
                uiState.update { it.copy(firmwareCloudState = FirmwareCloudUpdateState.Idle) }
                appendLog(LogDirection.SYS, "FW-CLOUD", "Unduhan selesai (${bytes.size / 1024} KB), memulai flash OTA…")
                uploadFirmware(
                    hostOrIp = hostOrIp,
                    fileName = release.fileName,
                    bytes = bytes,
                    otaToken = otaToken,
                    targetVersion = release.version
                )
            }.onFailure { err ->
                val msg = err.message ?: "Gagal mengunduh firmware"
                uiState.update { it.copy(firmwareCloudState = FirmwareCloudUpdateState.Error(msg)) }
                appendLog(LogDirection.ERR, "FW-CLOUD", msg)
                emitSnackbar(msg)
            }
        }
    }
}
