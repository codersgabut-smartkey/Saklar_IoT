package id.sarama.smartiot.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.sarama.smartiot.model.AppReleaseInfo
import id.sarama.smartiot.model.AppUpdateState
import id.sarama.smartiot.model.FirmwareCloudUpdateState
import id.sarama.smartiot.model.FirmwareReleaseInfo
import id.sarama.smartiot.model.FirmwareSpec
import id.sarama.smartiot.model.OtaUpdateState
import id.sarama.smartiot.ui.theme.JetBrainsMonoFontFamily

/**
 * Single unified update cockpit combining:
 * 1) Android App self-update (`latest-apk` on GitHub Releases)
 * 2) ESP32 Firmware OTA auto-update (`latest-fw` on GitHub Releases -> local Wi-Fi flash)
 */
@Composable
fun UnifiedUpdatesLayer(
    appVersionName: String,
    appVersionCode: Int,
    appUpdateState: AppUpdateState,
    onCheckAppUpdate: () -> Unit,
    onDownloadAndInstallApp: (AppReleaseInfo) -> Unit,
    onInstallReadyApk: (String) -> Unit,
    otaHost: String,
    savedOtaToken: String = "",
    otaState: OtaUpdateState,
    firmwareCloudState: FirmwareCloudUpdateState,
    onDiscoverDevice: () -> Unit,
    onCheckDevice: (String) -> Unit,
    onResetOtaState: () -> Unit,
    onCheckCloudFirmware: () -> Unit,
    onDownloadAndFlashCloudFirmware: (host: String, release: FirmwareReleaseInfo, otaToken: String) -> Unit,
    onRebootDevice: () -> Unit = {},
    isSystemActionRunning: Boolean = false,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme

    var hostInput by rememberSaveable { mutableStateOf(otaHost) }
    var otaTokenInput by rememberSaveable { mutableStateOf(savedOtaToken) }
    var showOtaToken by rememberSaveable { mutableStateOf(false) }
    var showAdvancedOta by rememberSaveable { mutableStateOf(false) }
    var showRebootConfirm by remember { mutableStateOf(false) }
    var pendingRelease by remember { mutableStateOf<FirmwareReleaseInfo?>(null) }

    val authRequired = (otaState as? OtaUpdateState.Ready)?.info?.authRequired == true

    LaunchedEffect(savedOtaToken) {
        if (otaTokenInput != savedOtaToken) {
            otaTokenInput = savedOtaToken
        }
    }

    LaunchedEffect(authRequired) {
        if (authRequired) {
            showAdvancedOta = true
        }
    }

    LaunchedEffect(otaHost) {
        if (otaHost.isNotBlank() && hostInput != otaHost) {
            hostInput = otaHost
        }
    }

    val appBusy = appUpdateState is AppUpdateState.Checking || appUpdateState is AppUpdateState.Downloading
    val isUploading = otaState is OtaUpdateState.Uploading || otaState is OtaUpdateState.Verifying
    val fwCloudBusy = firmwareCloudState is FirmwareCloudUpdateState.Checking ||
        firmwareCloudState is FirmwareCloudUpdateState.Downloading
    val fwBusy = isUploading || fwCloudBusy || isSystemActionRunning ||
        otaState is OtaUpdateState.Discovering || otaState is OtaUpdateState.Checking

    val appStatusPill = when (appUpdateState) {
        is AppUpdateState.Idle -> Triple("Siap", cs.surfaceContainerHigh, cs.onSurfaceVariant)
        is AppUpdateState.Checking -> Triple("Cek…", cs.tertiaryContainer, cs.tertiary)
        is AppUpdateState.Downloading -> Triple("Unduh", cs.primaryContainer, cs.primary)
        is AppUpdateState.ReadyToInstall -> Triple("Pasang", cs.secondaryContainer, cs.secondary)
        is AppUpdateState.UpdateAvailable -> Triple("Baru", cs.primaryContainer, cs.primary)
        is AppUpdateState.UpToDate -> Triple("Terbaru", cs.secondaryContainer, cs.secondary)
        is AppUpdateState.Error -> Triple("Gagal", cs.errorContainer, cs.error)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // ==================== 1. ANDROID APP UPDATE ====================
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = cs.surface,
            border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.72f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = cs.secondaryContainer,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PhoneAndroid,
                            contentDescription = null,
                            tint = cs.secondary,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Aplikasi Android",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = cs.onSurface
                        )
                        Text(
                            text = "Versi $appVersionName (build $appVersionCode)",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = cs.onSurfaceVariant
                        )
                    }
                    OemMonoBadge(
                        text = appStatusPill.first,
                        containerColor = appStatusPill.second,
                        contentColor = appStatusPill.third
                    )
                }

                when (appUpdateState) {
                    is AppUpdateState.Downloading -> DownloadProgressCard(appUpdateState)
                    is AppUpdateState.ReadyToInstall -> ReadyToInstallCard(
                        release = appUpdateState.release,
                        onInstall = { onInstallReadyApk(appUpdateState.apkPath) }
                    )
                    is AppUpdateState.UpdateAvailable -> ReleaseDetailCard(
                        currentVersionName = appVersionName,
                        release = appUpdateState.release,
                        isNewer = true,
                        onDownloadApk = { onDownloadAndInstallApp(appUpdateState.release) }
                    )
                    is AppUpdateState.UpToDate -> {
                        Text(
                            text = "Aplikasi sudah menggunakan versi terbaru (v$appVersionName).",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.secondary
                        )
                    }
                    is AppUpdateState.Error -> {
                        OemStatusBanner(
                            state = OemVisualState.ERROR,
                            title = "Gagal Memeriksa Aplikasi",
                            subtitle = appUpdateState.message,
                            icon = Icons.Rounded.ErrorOutline
                        )
                    }
                    else -> Unit
                }

                FilledTonalButton(
                    onClick = onCheckAppUpdate,
                    enabled = !appBusy,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = cs.surfaceContainerHigh,
                        contentColor = cs.onSurface
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .testTag("check_app_update_button")
                ) {
                    if (appUpdateState is AppUpdateState.Checking) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Memeriksa Aplikasi…")
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            tint = cs.primary,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Cek Update Aplikasi")
                    }
                }
            }
        }

        // ==================== 2. FIRMWARE ESP32 AUTO-UPDATE ====================
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = cs.surface,
            border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.72f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = cs.primaryContainer,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Memory,
                            contentDescription = null,
                            tint = cs.primary,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Firmware Perangkat",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = cs.onSurface
                        )
                        Text(
                            text = "Pembaruan otomatis & pasang melalui Wi-Fi lokal",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OemMonoBadge(
                        text = "OTA",
                        containerColor = cs.surfaceContainerHigh,
                        contentColor = cs.primary
                    )
                }

                // Expandable advanced options (Cari/Cek Alat, IP & Token OTA) to keep main UI 1-button clean
                TextButton(
                    onClick = { showAdvancedOta = !showAdvancedOta },
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                    modifier = Modifier
                        .height(36.dp)
                        .testTag("ota_advanced_toggle")
                ) {
                    Icon(
                        imageVector = if (showAdvancedOta) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (authRequired) "Pengaturan Lanjutan (Token Wajib)" else "Pengaturan Lanjutan",
                        style = MaterialTheme.typography.labelMedium
                    )
                }

                AnimatedVisibility(visible = showAdvancedOta) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalButton(
                                onClick = onDiscoverDevice,
                                enabled = !fwBusy,
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .testTag("ota_discover_button")
                            ) {
                                if (otaState is OtaUpdateState.Discovering) {
                                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                                } else {
                                    Icon(Icons.Rounded.Radar, contentDescription = null, modifier = Modifier.size(17.dp))
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Cari Alat", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }

                            OutlinedButton(
                                onClick = { onCheckDevice(hostInput) },
                                enabled = !fwBusy && hostInput.isNotBlank(),
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .testTag("ota_check_button")
                            ) {
                                if (otaState is OtaUpdateState.Checking) {
                                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                                } else {
                                    Icon(Icons.Rounded.Router, contentDescription = null, modifier = Modifier.size(17.dp))
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Cek Alat", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }

                        OutlinedTextField(
                            value = hostInput,
                            onValueChange = { hostInput = it },
                            enabled = !isUploading,
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            label = { Text("IP Lokal / Nama Perangkat") },
                            placeholder = { Text(FirmwareSpec.DEFAULT_OTA_HOST) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ota_host_input")
                        )

                        OutlinedTextField(
                            value = otaTokenInput,
                            onValueChange = { otaTokenInput = it },
                            enabled = !isUploading,
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            isError = authRequired && otaTokenInput.isBlank(),
                            visualTransformation = if (showOtaToken) VisualTransformation.None else PasswordVisualTransformation(),
                            label = { Text(if (authRequired) "Token OTA (Wajib)" else "Token OTA (Opsional)") },
                            placeholder = { Text("Kosongkan jika tanpa token") },
                            trailingIcon = {
                                IconButton(onClick = { showOtaToken = !showOtaToken }) {
                                    Icon(
                                        imageVector = if (showOtaToken) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = if (showOtaToken) "Sembunyikan token" else "Tampilkan token"
                                    )
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ota_token_input")
                        )

                        OutlinedButton(
                            onClick = { showRebootConfirm = true },
                            enabled = !fwBusy,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp)
                                .testTag("ota_advanced_reboot_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RestartAlt,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Restart Alat")
                        }
                    }
                }

                when (otaState) {
                    is OtaUpdateState.Ready -> {
                        val isLowHeap = otaState.info.isLowHeapForOta
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = cs.secondaryContainer.copy(alpha = 0.45f),
                            border = BorderStroke(
                                1.dp,
                                if (isLowHeap) cs.tertiary.copy(alpha = 0.55f) else cs.secondary.copy(alpha = 0.45f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = cs.secondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    val identityLabel = otaState.info.serial.ifBlank { otaState.info.hostname }
                                    val fwPart = otaState.info.firmwareVersion
                                        .takeIf { it.isNotBlank() }
                                        ?.let { " • v$it" }
                                        .orEmpty()
                                    Text(
                                        text = "$identityLabel$fwPart • ${otaState.info.ipAddress}",
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = cs.onSecondaryContainer,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (isLowHeap) {
                                    val heapSummary = if (otaState.info.maxAllocHeap > 0L) {
                                        "sisa ${otaState.info.freeHeap / 1024} KB, blok terbesar ${otaState.info.maxAllocHeap / 1024} KB"
                                    } else {
                                        "${otaState.info.freeHeap / 1024} KB"
                                    }
                                    Text(
                                        text = "Memori tipis ($heapSummary) — disarankan restart alat sebelum OTA.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = cs.tertiary
                                    )
                                    OutlinedButton(
                                        onClick = { showRebootConfirm = true },
                                        enabled = !fwBusy,
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(40.dp)
                                            .testTag("ota_low_heap_reboot_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.RestartAlt,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Restart Alat")
                                    }
                                }
                            }
                        }
                    }

                    is OtaUpdateState.Uploading -> {
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Memasang ${otaState.fileName}…",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = cs.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${otaState.progressPct}%",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = cs.tertiary
                                )
                            }
                            LinearProgressIndicator(
                                progress = { otaState.progressPct / 100f },
                                color = cs.tertiary,
                                trackColor = cs.surfaceContainerHighest,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(4.dp))
                            )
                            Text(
                                text = "Jangan matikan daya hingga perangkat selesai memulai ulang.",
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant
                            )
                        }
                    }

                    is OtaUpdateState.Verifying -> {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = otaState.message,
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.primary
                            )
                            LinearProgressIndicator(
                                color = cs.primary,
                                trackColor = cs.surfaceContainerHighest,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(4.dp))
                            )
                        }
                    }

                    is OtaUpdateState.Success -> OemStatusBanner(
                        state = OemVisualState.ACTIVE,
                        title = "Pembaruan Firmware Berhasil",
                        subtitle = otaState.message,
                        icon = Icons.Rounded.CheckCircle
                    )

                    is OtaUpdateState.Error -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OemStatusBanner(
                            state = OemVisualState.ERROR,
                            title = "Pembaruan Firmware Gagal",
                            subtitle = otaState.message,
                            icon = Icons.Rounded.ErrorOutline
                        )
                        OutlinedButton(
                            onClick = { showRebootConfirm = true },
                            enabled = !fwBusy,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(42.dp)
                                .testTag("ota_error_reboot_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RestartAlt,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Restart Alat")
                        }
                    }

                    else -> Unit
                }

                FilledTonalButton(
                    onClick = {
                        onResetOtaState()
                        onCheckCloudFirmware()
                    },
                    enabled = !isUploading && !fwCloudBusy,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = cs.surfaceContainerHigh,
                        contentColor = cs.onSurface
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .testTag("ota_check_cloud_fw_button")
                ) {
                    if (firmwareCloudState is FirmwareCloudUpdateState.Checking) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = cs.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Memeriksa Firmware…")
                    } else {
                        Icon(
                            Icons.Rounded.SystemUpdate,
                            contentDescription = null,
                            tint = cs.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Cek Firmware Terbaru")
                    }
                }

                when (firmwareCloudState) {
                    is FirmwareCloudUpdateState.Available -> {
                        val rel = firmwareCloudState.release
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = cs.primaryContainer.copy(alpha = 0.36f),
                            border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Tersedia v${rel.version} (${rel.sizeBytes / 1024} KB)",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = cs.onPrimaryContainer
                                )
                                Text(
                                    text = rel.fileName,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = cs.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Button(
                                    onClick = { pendingRelease = rel },
                                    enabled = !fwBusy && hostInput.isNotBlank() && (!authRequired || otaTokenInput.isNotBlank()),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = cs.primary,
                                        contentColor = cs.onPrimary
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(46.dp)
                                        .testTag("ota_download_flash_cloud_fw_button")
                                ) {
                                    Text(
                                        text = "Unduh & Pasang ke Alat",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                    )
                                }
                            }
                        }
                    }

                    is FirmwareCloudUpdateState.Downloading -> {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Mengunduh ${firmwareCloudState.fileName} (${firmwareCloudState.progressPct}%)…",
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant
                            )
                            LinearProgressIndicator(
                                progress = { firmwareCloudState.progressPct / 100f },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(4.dp))
                            )
                        }
                    }

                    is FirmwareCloudUpdateState.UpToDate -> Text(
                        text = "Firmware alat sudah versi terbaru (v${firmwareCloudState.latestVersion}).",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.secondary
                    )

                    is FirmwareCloudUpdateState.Error -> Text(
                        text = firmwareCloudState.message,
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.error
                    )

                    else -> Unit
                }
            }
        }
    }

    if (showRebootConfirm) {
        ConfirmActionDialog(
            title = "Mulai Ulang Perangkat?",
            message = "Perangkat akan dimulai ulang untuk menyegarkan memori RAM sebelum pembaruan OTA. Tunggu sekitar 10 detik hingga kembali online.",
            icon = Icons.Rounded.RestartAlt,
            accentColor = cs.tertiary,
            onConfirmText = "Ya, Restart Alat",
            confirmColor = cs.tertiary,
            confirmContentColor = cs.onTertiary,
            confirmTestTag = "confirm_ota_reboot_yes",
            dismissTestTag = "confirm_ota_reboot_no",
            onConfirm = {
                showRebootConfirm = false
                onRebootDevice()
            },
            onDismiss = { showRebootConfirm = false }
        )
    }

    pendingRelease?.let { release ->
        ConfirmActionDialog(
            title = "Mulai Pembaruan Perangkat?",
            message = "Firmware v${release.version} (${release.fileName}) akan diunduh dari server resmi lalu dipasang ke $hostInput. Semua saklar terkunci sementara hingga perangkat selesai memulai ulang.",
            icon = Icons.Rounded.SystemUpdate,
            accentColor = cs.primary,
            onConfirmText = "Ya, Unduh & Pasang",
            confirmColor = cs.primary,
            confirmContentColor = cs.onPrimary,
            confirmTestTag = "confirm_ota_yes",
            dismissTestTag = "confirm_ota_no",
            onConfirm = {
                pendingRelease = null
                onDownloadAndFlashCloudFirmware(hostInput, release, otaTokenInput)
            },
            onDismiss = { pendingRelease = null }
        )
    }
}
