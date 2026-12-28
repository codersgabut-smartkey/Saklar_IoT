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
import kotlinx.coroutines.delay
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

    internal enum class PostOtaVerificationOutcome {
        VERIFIED,
        UNCHANGED,
        UNREACHABLE
    }

    companion object {
        private const val POST_OTA_INITIAL_WAIT_MS = 7_000L
        private const val POST_OTA_POLL_INTERVAL_MS = 3_000L
        private const val POST_OTA_POLL_ATTEMPTS = 5
        private const val POST_REBOOT_REFRESH_DELAY_MS = 8_000L

        internal fun evaluatePostOtaVersion(
            previousVersion: String?,
            targetVersion: String?,
            actualVersion: String?,
            isNewerVersion: (latest: String, current: String) -> Boolean
        ): PostOtaVerificationOutcome {
            if (actualVersion.isNullOrBlank()) return PostOtaVerificationOutcome.UNREACHABLE
            if (!targetVersion.isNullOrBlank()) {
                return if (actualVersion.equals(targetVersion, ignoreCase = true) ||
                    isNewerVersion(actualVersion, targetVersion)
                ) {
                    PostOtaVerificationOutcome.VERIFIED
                } else {
                    PostOtaVerificationOutcome.UNCHANGED
                }
            }
            return if (!previousVersion.isNullOrBlank() &&
                actualVersion.equals(previousVersion, ignoreCase = true)
            ) {
                PostOtaVerificationOutcome.UNCHANGED
            } else {
                PostOtaVerificationOutcome.VERIFIED
            }
        }
    }

    @Volatile
    private var lastKnownDeviceHostname: String = ""

    private suspend fun resolveLiveDevice(
        preferredHost: String,
        allowRediscover: Boolean
    ): Result<Pair<String, id.sarama.smartiot.model.OtaDeviceInfo>> {
        val cleanPreferred = preferredHost.trim()
        if (cleanPreferred.isNotEmpty()) {
            appendLog(LogDirection.TX, "OTA", "GET http://$cleanPreferred/ota/info")
            val direct = localOtaClient.checkDeviceInfo(cleanPreferred)
            if (direct.isSuccess) {
                val info = direct.getOrThrow()
                return Result.success(info.ipAddress.ifBlank { cleanPreferred } to info)
            }
            if (!allowRediscover) return Result.failure(direct.exceptionOrNull() ?: Exception("Perangkat tidak merespons"))
            appendLog(
                LogDirection.SYS,
                "OTA",
                "$cleanPreferred tidak merespons, mencari alamat IP perangkat terbaru di Wi-Fi…"
            )
        } else if (!allowRediscover) {
            return Result.failure(IllegalArgumentException("Alamat IP perangkat belum diatur"))
        }

        // 1. Jika Bluetooth sedang terhubung, tanya IP terbaru langsung dari ESP32
        val hostBeforeBt = uiState.value.otaHost
        if (uiState.value.btConnectionState is ConnectionState.Connected) {
            btManager.sendTypedCommand(BtCommand.QueryLocalIp)
            delay(500L)
            val btFreshIp = uiState.value.otaHost.trim().takeIf {
                it.isNotBlank() && it != hostBeforeBt && it != cleanPreferred && it != FirmwareSpec.DEFAULT_OTA_HOST
            }
            if (!btFreshIp.isNullOrBlank()) {
                val btCheck = localOtaClient.checkDeviceInfo(btFreshIp, fastProbe = true)
                if (btCheck.isSuccess) {
                    val info = btCheck.getOrThrow()
                    return Result.success(info.ipAddress.ifBlank { btFreshIp } to info)
                }
            }
        }

        // 2. NSD/mDNS + hostname .local + parallel /24 subnet scan
        val discovered = localOtaClient.discoverEsp32OnWifi(
            context = app,
            lastKnownHost = cleanPreferred.ifBlank { hostBeforeBt },
            lastKnownHostname = lastKnownDeviceHostname,
            skipLastKnown = cleanPreferred.isNotEmpty()
        )
        val discoveredHost = discovered.getOrElse { return Result.failure(it) }
        val verified = localOtaClient.checkDeviceInfo(discoveredHost)
        return verified.map { info -> info.ipAddress.ifBlank { discoveredHost } to info }
    }

    private suspend fun persistResolvedDeviceInfo(
        resolvedHost: String,
        info: id.sarama.smartiot.model.OtaDeviceInfo
    ) {
        val detectedFw = info.firmwareVersion.takeIf { it.isNotBlank() }
        if (info.hostname.isNotBlank()) {
            lastKnownDeviceHostname = info.hostname
        }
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
    }

    fun discoverDevice() {
        if (uiState.value.otaState is OtaUpdateState.Uploading ||
            uiState.value.otaState is OtaUpdateState.Verifying
        ) return
        scope.launch {
            uiState.update { it.copy(otaState = OtaUpdateState.Discovering) }
            appendLog(LogDirection.SYS, "OTA", "Mencari perangkat di Wi-Fi rumah…")
            resolveLiveDevice(preferredHost = "", allowRediscover = true).onSuccess { (resolvedHost, info) ->
                persistResolvedDeviceInfo(resolvedHost, info)
                val detectedFw = info.firmwareVersion.takeIf { it.isNotBlank() }
                val fwLabel = detectedFw?.let { " v$it" }.orEmpty()
                appendLog(LogDirection.RX, "OTA", "Perangkat ditemukan: ${info.hostname}$fwLabel ($resolvedHost)")
                emitSnackbar("Perangkat ditemukan di Wi-Fi ($resolvedHost${detectedFw?.let { " • v$it" }.orEmpty()})")
            }.onFailure { err ->
                val msg = err.message ?: "Perangkat belum ditemukan di Wi-Fi lokal"
                uiState.update { it.copy(otaState = OtaUpdateState.Error(msg)) }
                appendLog(LogDirection.ERR, "OTA", msg)
            }
        }
    }

    fun checkDevice(
        hostOverride: String? = null,
        allowAutoRediscover: Boolean = true
    ) {
        if (uiState.value.otaState is OtaUpdateState.Uploading ||
            uiState.value.otaState is OtaUpdateState.Verifying
        ) return
        val targetHost = (hostOverride ?: uiState.value.otaHost).trim()
        scope.launch {
            uiState.update { it.copy(otaState = OtaUpdateState.Checking) }
            resolveLiveDevice(preferredHost = targetHost, allowRediscover = allowAutoRediscover)
                .onSuccess { (resolvedHost, info) ->
                    persistResolvedDeviceInfo(resolvedHost, info)
                    val detectedFw = info.firmwareVersion.takeIf { it.isNotBlank() }
                    val fwLabel = detectedFw?.let { " v$it" }.orEmpty()
                    appendLog(LogDirection.RX, "OTA", "Siap diperbarui: ${info.hostname}$fwLabel ($resolvedHost)")
                    emitSnackbar("Perangkat terdeteksi di Wi-Fi ($resolvedHost${detectedFw?.let { " • v$it" }.orEmpty()})")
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
        targetVersion: String? = null,
        cloudRelease: FirmwareReleaseInfo? = null
    ) {
        if (uiState.value.otaState is OtaUpdateState.Uploading ||
            uiState.value.otaState is OtaUpdateState.Verifying
        ) return
        val targetHost = hostOrIp.trim()
        scope.launch {
            val validation = localOtaClient.validateFirmwareBinary(fileName, bytes)
            if (validation.isFailure) {
                val msg = validation.exceptionOrNull()?.message ?: "Berkas pembaruan tidak valid"
                uiState.update { it.copy(otaState = OtaUpdateState.Error(msg)) }
                emitSnackbar(msg)
                return@launch
            }

            val previousFw = (uiState.value.otaState as? OtaUpdateState.Ready)?.info?.firmwareVersion
                ?.takeIf { it.isNotBlank() }
                ?: uiState.value.detectedFirmwareVersion

            // Pastikan IP terbaru perangkat aktif sebelum memulai upload (mencegah gagal karena IP DHCP lama)
            uiState.update { it.copy(otaState = OtaUpdateState.Checking) }
            val resolvedPair = resolveLiveDevice(preferredHost = targetHost, allowRediscover = true).getOrNull()
            val effectiveHost = resolvedPair?.first ?: targetHost
            if (resolvedPair != null && effectiveHost != targetHost) {
                appendLog(LogDirection.SYS, "OTA", "IP perangkat berubah: $targetHost → $effectiveHost")
            }

            settingsRepository.saveLastOtaHost(effectiveHost)
            val resolvedToken = otaToken.trim().ifBlank { uiState.value.otaToken }
            if (otaToken.isNotBlank()) {
                settingsRepository.saveOtaToken(resolvedToken)
            }
            uiState.update {
                it.copy(
                    otaHost = effectiveHost,
                    otaToken = resolvedToken,
                    otaState = OtaUpdateState.Uploading(progressPct = 0, fileName = fileName)
                )
            }

            // Pause active Bluetooth link during Wi-Fi OTA to free ESP32 RAM & 2.4 GHz radio airtime
            if (btManager.connectionState.value is ConnectionState.Connected ||
                btManager.connectionState.value is ConnectionState.Connecting
            ) {
                appendLog(
                    LogDirection.SYS,
                    "OTA",
                    "Memutus Bluetooth sementara agar RAM & radio Wi-Fi alat optimal selama OTA…"
                )
                btManager.disconnect()
                delay(400L)
            }

            appendLog(LogDirection.TX, "OTA", "POST http://$effectiveHost/ota/update ($fileName, ${bytes.size / 1024} KB)")

            val res = localOtaClient.uploadFirmware(
                hostOrIp = effectiveHost,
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
                appendLog(LogDirection.SYS, "OTA", msg)
                val verifyingMsg = "Menunggu perangkat selesai restart & memverifikasi versi…"
                uiState.update {
                    it.copy(otaState = OtaUpdateState.Verifying(verifyingMsg))
                }

                delay(POST_OTA_INITIAL_WAIT_MS)
                var verifiedInfo: id.sarama.smartiot.model.OtaDeviceInfo? = null
                for (attempt in 0 until POST_OTA_POLL_ATTEMPTS) {
                    val infoRes = localOtaClient.checkDeviceInfo(effectiveHost)
                    if (infoRes.isSuccess) {
                        verifiedInfo = infoRes.getOrThrow()
                        break
                    }
                    if (attempt < POST_OTA_POLL_ATTEMPTS - 1) {
                        delay(POST_OTA_POLL_INTERVAL_MS)
                    }
                }

                val outcome = evaluatePostOtaVersion(
                    previousVersion = previousFw,
                    targetVersion = targetVersion,
                    actualVersion = verifiedInfo?.firmwareVersion,
                    isNewerVersion = { latest, current ->
                        firmwareUpdateClient.isNewerVersion(latest, current)
                    }
                )

                when (outcome) {
                    PostOtaVerificationOutcome.VERIFIED -> {
                        val info = verifiedInfo!!
                        val newFw = info.firmwareVersion
                        val resolvedIp = info.ipAddress.ifBlank { effectiveHost }
                        if (info.hostname.isNotBlank()) {
                            lastKnownDeviceHostname = info.hostname
                        }
                        settingsRepository.saveLastOtaHost(resolvedIp)
                        settingsRepository.saveLastFirmwareVersion(newFw)
                        val successMsg = "Firmware berhasil diperbarui & terverifikasi ke v$newFw!"
                        uiState.update { st ->
                            st.copy(
                                otaHost = resolvedIp,
                                detectedFirmwareVersion = newFw,
                                powerMode = info.powerMode,
                                otaState = OtaUpdateState.Success(successMsg),
                                firmwareCloudState = FirmwareCloudUpdateState.UpToDate(newFw)
                            )
                        }
                        appendLog(LogDirection.RX, "OTA", "Terverifikasi: perangkat sekarang di v$newFw")
                        emitSnackbar("Terverifikasi: perangkat sekarang di v$newFw")
                    }

                    PostOtaVerificationOutcome.UNCHANGED -> {
                        val info = verifiedInfo!!
                        val actualFw = info.firmwareVersion
                        if (info.hostname.isNotBlank()) {
                            lastKnownDeviceHostname = info.hostname
                        }
                        settingsRepository.saveLastFirmwareVersion(actualFw)
                        val targetPart = targetVersion?.takeIf { it.isNotBlank() }?.let { " (belum naik ke v$it)" }.orEmpty()
                        val errMsg = "Perangkat restart tetapi versinya masih v$actualFw$targetPart. Sisa memori ${info.freeHeap / 1024} KB — tekan \"Restart Alat\" agar memori segar lalu coba perbarui lagi."
                        uiState.update { st ->
                            st.copy(
                                detectedFirmwareVersion = actualFw,
                                powerMode = info.powerMode,
                                otaState = OtaUpdateState.Error(errMsg),
                                firmwareCloudState = if (cloudRelease != null) {
                                    FirmwareCloudUpdateState.Available(cloudRelease)
                                } else {
                                    st.firmwareCloudState
                                }
                            )
                        }
                        appendLog(LogDirection.ERR, "OTA", errMsg)
                        emitSnackbar(errMsg)
                    }

                    PostOtaVerificationOutcome.UNREACHABLE -> {
                        val fallbackMsg = "Berkas pembaruan terkirim & perangkat sedang restart. Ketuk \"Cek Firmware Terbaru\" saat alat online untuk memastikan versi baru."
                        uiState.update { st ->
                            st.copy(otaState = OtaUpdateState.Success(fallbackMsg))
                        }
                        appendLog(LogDirection.SYS, "OTA", fallbackMsg)
                        emitSnackbar(fallbackMsg)
                    }
                }
            }.onFailure { err ->
                val msg = err.message ?: "Pembaruan sistem alat gagal"
                uiState.update { it.copy(otaState = OtaUpdateState.Error(msg)) }
                appendLog(LogDirection.ERR, "OTA", msg)
                emitSnackbar(msg)
            }
        }
    }

    suspend fun tryRebootViaLocalWifi(otaToken: String = ""): Result<String> {
        val host = uiState.value.otaHost.trim()
        if (host.isBlank()) {
            return Result.failure(IllegalStateException("Alamat IP perangkat belum diatur"))
        }
        val resolvedToken = otaToken.trim().ifBlank { uiState.value.otaToken }
        appendLog(LogDirection.TX, "OTA", "POST http://$host/reboot")
        val res = localOtaClient.rebootDevice(host, resolvedToken)
        res.onSuccess { msg ->
            appendLog(LogDirection.SYS, "OTA", msg)
            emitSnackbar(msg)
            scope.launch {
                delay(POST_REBOOT_REFRESH_DELAY_MS)
                checkDevice(host, allowAutoRediscover = false)
            }
        }
        return res
    }

    fun resetState() {
        if (uiState.value.otaState is OtaUpdateState.Uploading ||
            uiState.value.otaState is OtaUpdateState.Verifying
        ) return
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
            resolveLiveDevice(preferredHost = host, allowRediscover = true).onSuccess { (resolvedHost, info) ->
                val detectedFw = info.firmwareVersion.takeIf { it.isNotBlank() }
                if (detectedFw != null) {
                    currentFw = detectedFw
                }
                persistResolvedDeviceInfo(resolvedHost, info)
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
            uiState.value.otaState is OtaUpdateState.Verifying ||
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
                    targetVersion = release.version,
                    cloudRelease = release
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
