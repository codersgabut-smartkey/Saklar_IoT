package id.sarama.smartiot.viewmodel

import android.app.Application
import android.content.pm.PackageManager
import android.os.Build
import id.sarama.smartiot.BuildConfig
import id.sarama.smartiot.data.AppUpdateClient
import id.sarama.smartiot.data.InstallLaunchResult
import id.sarama.smartiot.model.AppReleaseInfo
import id.sarama.smartiot.model.AppUpdateState
import id.sarama.smartiot.model.LogDirection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

/**
 * Coordinates Android APK self-update checks, downloads, and installer launches
 * via GitHub Releases (`latest-apk`).
 */
internal class AppUpdateController(
    private val app: Application,
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<SmartSwitchUiState>,
    private val appUpdateClient: AppUpdateClient,
    private val appendLog: (LogDirection, String, String) -> Unit,
    private val emitSnackbar: (String) -> Unit
) {

    fun checkForUpdate(manual: Boolean = true) {
        val current = uiState.value.appUpdateState
        if (current is AppUpdateState.Checking || current is AppUpdateState.Downloading) return
        scope.launch {
            if (manual) {
                uiState.update { it.copy(appUpdateState = AppUpdateState.Checking) }
                appendLog(LogDirection.TX, "APLIKASI", "Memeriksa pembaruan APK…")
            }

            val result = appUpdateClient.fetchLatestRelease()
            result.onSuccess { release ->
                val installedUpdateMs = resolveInstalledLastUpdateTimeMs()
                val updateAvailable = appUpdateClient.isUpdateAvailable(
                    release = release,
                    currentVersionCode = BuildConfig.VERSION_CODE,
                    currentVersionName = BuildConfig.VERSION_NAME,
                    installedLastUpdateTimeMs = installedUpdateMs
                )
                if (updateAvailable) {
                    uiState.update { it.copy(appUpdateState = AppUpdateState.UpdateAvailable(release)) }
                    appendLog(
                        LogDirection.RX,
                        "APLIKASI",
                        "Pembaruan APK tersedia: ${release.apkFileName} (${release.versionName})"
                    )
                    if (manual) {
                        emitSnackbar("Versi aplikasi baru tersedia.")
                    }
                } else {
                    uiState.update { it.copy(appUpdateState = AppUpdateState.UpToDate(release)) }
                    if (manual) {
                        appendLog(LogDirection.RX, "APLIKASI", "Aplikasi sudah versi terbaru (v${BuildConfig.VERSION_NAME})")
                        emitSnackbar("Aplikasi sudah menggunakan versi terbaru.")
                    }
                }
            }.onFailure { err ->
                if (manual) {
                    val msg = err.message ?: "Gagal memeriksa pembaruan aplikasi"
                    uiState.update { it.copy(appUpdateState = AppUpdateState.Error(msg)) }
                    appendLog(LogDirection.ERR, "APLIKASI", msg)
                    emitSnackbar(msg)
                }
            }
        }
    }

    fun downloadAndInstall(release: AppReleaseInfo) {
        if (uiState.value.appUpdateState is AppUpdateState.Downloading) return
        val isNewer = appUpdateClient.isUpdateAvailable(
            release = release,
            currentVersionCode = BuildConfig.VERSION_CODE,
            currentVersionName = BuildConfig.VERSION_NAME
        )
        if (!isNewer) {
            uiState.update { it.copy(appUpdateState = AppUpdateState.UpToDate(release)) }
            emitSnackbar("Aplikasi sudah menggunakan versi terbaru (v${BuildConfig.VERSION_NAME}).")
            return
        }
        scope.launch {
            uiState.update {
                it.copy(
                    appUpdateState = AppUpdateState.Downloading(
                        release = release,
                        progressPct = 0,
                        downloadedBytes = 0L,
                        totalBytes = release.apkSizeBytes.coerceAtLeast(0L)
                    )
                )
            }
            appendLog(LogDirection.TX, "APLIKASI", "Mengunduh ${release.apkFileName} (v${release.versionName})…")

            val result = appUpdateClient.downloadApk(
                context = app,
                release = release,
                onProgress = { pct, downloaded, total ->
                    uiState.update { state ->
                        if (state.appUpdateState is AppUpdateState.Downloading) {
                            state.copy(
                                appUpdateState = AppUpdateState.Downloading(
                                    release = release,
                                    progressPct = pct,
                                    downloadedBytes = downloaded,
                                    totalBytes = total
                                )
                            )
                        } else {
                            state
                        }
                    }
                }
            )

            result.onSuccess { apkFile ->
                uiState.update {
                    it.copy(
                        appUpdateState = AppUpdateState.ReadyToInstall(
                            release = release,
                            apkPath = apkFile.absolutePath
                        )
                    )
                }
                appendLog(LogDirection.SYS, "APLIKASI", "Unduhan selesai (${apkFile.length() / 1024} KB), membuka pemasang…")
                installDownloadedApk(apkFile.absolutePath)
            }.onFailure { err ->
                val msg = err.message ?: "Gagal mengunduh pembaruan APK"
                uiState.update { it.copy(appUpdateState = AppUpdateState.Error(msg)) }
                appendLog(LogDirection.ERR, "APLIKASI", msg)
                emitSnackbar(msg)
            }
        }
    }

    fun installDownloadedApk(apkPath: String) {
        val result = appUpdateClient.launchApkInstaller(app, File(apkPath))
        when (result) {
            InstallLaunchResult.Launched -> {
                appendLog(LogDirection.SYS, "APLIKASI", "Membuka pemasang APK bawaan Android")
            }
            InstallLaunchResult.PermissionRequired -> {
                val msg = "Aktifkan izin \"Pasang aplikasi tidak dikenal\", lalu kembali dan ketuk Pasang Sekarang."
                appendLog(LogDirection.SYS, "APLIKASI", msg)
                emitSnackbar(msg)
            }
            is InstallLaunchResult.Failed -> {
                appendLog(LogDirection.ERR, "APLIKASI", result.message)
                emitSnackbar(result.message)
            }
        }
    }

    private fun resolveInstalledLastUpdateTimeMs(): Long {
        return runCatching {
            val pm = app.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(app.packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(app.packageName, 0)
            }
            info.lastUpdateTime
        }.getOrDefault(0L)
    }
}
