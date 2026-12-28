package id.sarama.smartiot.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.sarama.smartiot.R
import id.sarama.smartiot.model.AppReleaseInfo
import id.sarama.smartiot.model.AppUpdateState
import id.sarama.smartiot.model.FirmwareCloudUpdateState
import id.sarama.smartiot.model.FirmwareReleaseInfo
import id.sarama.smartiot.model.FirmwareSpec
import id.sarama.smartiot.model.LogDirection
import id.sarama.smartiot.model.OtaUpdateState
import id.sarama.smartiot.ui.components.ConnectionAlertBanner
import id.sarama.smartiot.ui.components.OemMonoBadge
import id.sarama.smartiot.ui.components.OemSegmentItem
import id.sarama.smartiot.ui.components.OemSegmentedRail
import id.sarama.smartiot.ui.components.UnifiedUpdatesLayer
import id.sarama.smartiot.ui.theme.JetBrainsMonoFontFamily
import id.sarama.smartiot.ui.theme.LocalOemPalette
import id.sarama.smartiot.viewmodel.SmartSwitchUiState

private enum class DiagnosticsSubTab {
    UPDATES,
    CONSOLE
}

@Composable
fun DeviceDiagnosticsScreen(
    state: SmartSwitchUiState,
    onQueryFirmware: () -> Unit,
    onQueryLocalIp: () -> Unit,
    onQueryDiagnostics: () -> Unit = {},
    onSyncNow: () -> Unit,
    onClearLogs: () -> Unit,
    onDiscoverOtaDevice: () -> Unit,
    onCheckOtaDevice: (String) -> Unit,
    onResetOtaState: () -> Unit,
    onCheckCloudFirmware: () -> Unit = {},
    onDownloadAndFlashCloudFirmware: (host: String, release: FirmwareReleaseInfo, otaToken: String) -> Unit = { _, _, _ -> },
    onCheckAppUpdate: () -> Unit = {},
    onDownloadAndInstallApp: (AppReleaseInfo) -> Unit = {},
    onInstallReadyApk: (String) -> Unit = {},
    onRebootDevice: () -> Unit = {},
    onOpenConnect: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedSubTab by rememberSaveable { mutableStateOf(DiagnosticsSubTab.UPDATES) }
    val otaInfo = (state.otaState as? OtaUpdateState.Ready)?.info
    val hasAnyUpdate = state.appUpdateState is AppUpdateState.UpdateAvailable ||
        state.appUpdateState is AppUpdateState.ReadyToInstall ||
        state.firmwareCloudState is FirmwareCloudUpdateState.Available

    val cs = MaterialTheme.colorScheme
    val isDark = LocalOemPalette.current.isDark
    val topGlowTarget = when (selectedSubTab) {
        DiagnosticsSubTab.UPDATES -> cs.primary.copy(alpha = if (isDark) 0.12f else 0.08f)
        DiagnosticsSubTab.CONSOLE -> cs.secondary.copy(alpha = if (isDark) 0.12f else 0.08f)
    }
    val topGlow by animateColorAsState(targetValue = topGlowTarget, label = "diag_top_glow")
    val bgBrush = remember(cs.background, topGlow) {
        Brush.verticalGradient(colors = listOf(topGlow, cs.background, cs.background))
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bgBrush),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 860.dp)
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ConnectionAlertBanner(
                connectionState = state.activeConnectionState,
                controlMode = state.controlMode,
                actionLabel = "Koneksi",
                onAction = onOpenConnect,
                cloudHardwareOnline = state.cloudHardwareOnline
            )

            // Compact Device Telemetry Banner: FW Version, Local IP, Free Heap + v2.3.12 RSSI/Uptime/Reset
            val btDiag = state.btDiagnostics
            val resolvedHeap = otaInfo?.freeHeap?.takeIf { it > 0L } ?: btDiag?.freeHeap
            val resolvedRssi = otaInfo?.rssi ?: btDiag?.rssi?.takeIf { it != 0 }
            val resolvedUptime = otaInfo?.uptimeSec?.takeIf { it > 0L } ?: btDiag?.uptimeSec
            val resolvedReset = otaInfo?.resetReason?.takeIf { it.isNotBlank() }
                ?: btDiag?.resetReason?.takeIf { it.isNotBlank() }
            val resolvedPendingVerify = (otaInfo?.otaPendingVerify == true) || (btDiag?.otaPendingVerify == true)

            OemHardwareTelemetryCard(
                deviceTitle = otaInfo?.hostname?.takeIf { it.isNotBlank() } ?: state.activeDeviceName,
                firmwareVersion = otaInfo?.firmwareVersion?.takeIf { it.isNotBlank() }
                    ?: state.detectedFirmwareVersion?.takeIf { it.isNotBlank() },
                localIp = otaInfo?.ipAddress ?: state.otaHost,
                freeHeapBytes = resolvedHeap,
                isLowHeap = otaInfo?.isLowHeapForOta == true ||
                    (resolvedHeap != null && resolvedHeap in 1L until id.sarama.smartiot.model.OtaDeviceInfo.LOW_FREE_HEAP_BYTES),
                rssiDbm = resolvedRssi,
                uptimeSec = resolvedUptime,
                resetReason = resolvedReset,
                otaPendingVerify = resolvedPendingVerify,
                onQueryFirmware = onQueryFirmware,
                onQueryLocalIp = onQueryLocalIp
            )

            // Clean 2-Tab Diagnostics Rail: Pembaruan (App + Firmware) | Catatan
            OemSegmentedRail(
                items = listOf(
                    OemSegmentItem(
                        value = DiagnosticsSubTab.UPDATES,
                        label = "Pembaruan",
                        icon = Icons.Rounded.SystemUpdate,
                        accentColor = cs.primary,
                        onAccentColor = cs.onPrimary,
                        hasBadgeDot = hasAnyUpdate,
                        testTag = "device_subtab_ota"
                    ),
                    OemSegmentItem(
                        value = DiagnosticsSubTab.CONSOLE,
                        label = "Catatan",
                        icon = Icons.Rounded.Terminal,
                        accentColor = cs.secondary,
                        onAccentColor = cs.onSecondary,
                        testTag = "device_subtab_console"
                    )
                ),
                selected = selectedSubTab,
                onSelect = { selectedSubTab = it }
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                AnimatedContent(
                    targetState = selectedSubTab,
                    transitionSpec = {
                        (fadeIn(tween(180)) + slideInVertically(tween(220)) { it / 28 })
                            .togetherWith(fadeOut(tween(120)))
                    },
                    label = "diagnostics_tab_transition"
                ) { tab ->
                    when (tab) {
                        DiagnosticsSubTab.UPDATES -> UnifiedUpdatesLayer(
                            appVersionName = state.appVersionName,
                            appVersionCode = state.appVersionCode,
                            appUpdateState = state.appUpdateState,
                            onCheckAppUpdate = onCheckAppUpdate,
                            onDownloadAndInstallApp = onDownloadAndInstallApp,
                            onInstallReadyApk = onInstallReadyApk,
                            otaHost = state.otaHost,
                            savedOtaToken = state.otaToken,
                            otaState = state.otaState,
                            firmwareCloudState = state.firmwareCloudState,
                            onDiscoverDevice = onDiscoverOtaDevice,
                            onCheckDevice = onCheckOtaDevice,
                            onResetOtaState = onResetOtaState,
                            onCheckCloudFirmware = onCheckCloudFirmware,
                            onDownloadAndFlashCloudFirmware = onDownloadAndFlashCloudFirmware,
                            onRebootDevice = onRebootDevice,
                            isSystemActionRunning = state.isSystemActionRunning
                        )

                        DiagnosticsSubTab.CONSOLE -> ProtocolConsoleLayer(
                            state = state,
                            onSyncNow = onSyncNow,
                            onQueryFirmware = onQueryFirmware,
                            onQueryLocalIp = onQueryLocalIp,
                            onQueryDiagnostics = onQueryDiagnostics,
                            onClearLogs = onClearLogs
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OemHardwareTelemetryCard(
    deviceTitle: String,
    firmwareVersion: String?,
    localIp: String,
    freeHeapBytes: Long?,
    isLowHeap: Boolean = false,
    rssiDbm: Int? = null,
    uptimeSec: Long? = null,
    resetReason: String? = null,
    otaPendingVerify: Boolean = false,
    onQueryFirmware: () -> Unit,
    onQueryLocalIp: () -> Unit
) {
    val cs = MaterialTheme.colorScheme

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = cs.surface,
        border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.72f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_esp32_controller_hero_1797523013914),
                    contentDescription = stringResource(R.string.cd_hero_hardware),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    Color(0xFF05070B).copy(alpha = 0.94f),
                                    Color(0xFF05070B).copy(alpha = 0.62f)
                                )
                            )
                        )
                )
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = deviceTitle,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            OemMonoBadge(
                                text = "8 SAKLAR",
                                containerColor = Color.White.copy(alpha = 0.12f),
                                contentColor = Color.White.copy(alpha = 0.92f),
                                borderColor = Color.White.copy(alpha = 0.20f)
                            )
                        }
                        Text(
                            text = "${FirmwareSpec.DEVICE_ID} • ${FirmwareSpec.COMPANY}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = Color(0xFF7DD3FC),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    FilledTonalButton(
                        onClick = onQueryFirmware,
                        shape = RoundedCornerShape(12.dp),
                        colors = androidx.compose.material3.ButtonDefaults.filledTonalButtonColors(
                            containerColor = Color.White.copy(alpha = 0.13f),
                            contentColor = Color.White
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier
                            .height(42.dp)
                            .testTag("query_firmware_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Memory,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Cek Versi")
                    }
                }
            }

            // Authentic /ota/info diagnostic strip: Firmware Version, Local IP, Free Heap
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(cs.surfaceContainerLow)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TelemetryMetricCell(
                    label = "VERSI ALAT",
                    value = firmwareVersion?.let { "v$it" } ?: "—",
                    accentColor = cs.primary,
                    modifier = Modifier.weight(0.9f)
                )
                TelemetryMetricCell(
                    label = "ALAMAT IP",
                    value = localIp.ifBlank { FirmwareSpec.DEFAULT_OTA_HOST },
                    accentColor = cs.onSurface,
                    showActionIcon = true,
                    modifier = Modifier
                        .weight(1.4f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(
                            onClickLabel = "Cek alamat IP lewat Bluetooth",
                            onClick = onQueryLocalIp
                        )
                        .padding(horizontal = 4.dp, vertical = 6.dp)
                        .testTag("query_ip_button")
                )
                TelemetryMetricCell(
                    label = "MEMORI",
                    value = if (freeHeapBytes != null && freeHeapBytes > 0L) {
                        "${freeHeapBytes / 1024} KB"
                    } else {
                        "—"
                    },
                    accentColor = if (isLowHeap) {
                        cs.tertiary
                    } else {
                        cs.secondary
                    },
                    modifier = Modifier.weight(0.9f)
                )
            }

            if (rssiDbm != null || (uptimeSec != null && uptimeSec > 0L) || !resetReason.isNullOrBlank() || otaPendingVerify) {
                HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.45f))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(cs.surfaceContainerLow)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TelemetryMetricCell(
                        label = "SINYAL WI-FI",
                        value = rssiDbm?.let { "$it dBm" } ?: "—",
                        accentColor = when {
                            rssiDbm == null -> cs.onSurfaceVariant
                            rssiDbm >= -65 -> cs.secondary
                            rssiDbm >= -78 -> cs.primary
                            else -> cs.tertiary
                        },
                        modifier = Modifier.weight(1f)
                    )
                    TelemetryMetricCell(
                        label = "UPTIME",
                        value = uptimeSec?.takeIf { it > 0L }?.let(::formatUptimeCompact) ?: "—",
                        accentColor = cs.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    val isAlertReset = otaPendingVerify ||
                        resetReason.equals("WDT", ignoreCase = true) ||
                        resetReason.equals("BROWNOUT", ignoreCase = true) ||
                        resetReason.equals("PANIC", ignoreCase = true)
                    TelemetryMetricCell(
                        label = if (otaPendingVerify) "STATUS OTA" else "RESET TERAKHIR",
                        value = if (otaPendingVerify) "VERIFIKASI" else (resetReason ?: "—"),
                        accentColor = if (isAlertReset) cs.tertiary else cs.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

internal fun formatUptimeCompact(uptimeSec: Long): String {
    if (uptimeSec <= 0L) return "0d"
    val days = uptimeSec / 86_400L
    val hours = (uptimeSec % 86_400L) / 3_600L
    val mins = (uptimeSec % 3_600L) / 60L
    val secs = uptimeSec % 60L
    return when {
        days > 0L -> "${days}h ${hours}j"
        hours > 0L -> "${hours}j ${mins}m"
        mins > 0L -> "${mins}m ${secs}d"
        else -> "${secs}d"
    }
}

@Composable
private fun TelemetryMetricCell(
    label: String,
    value: String,
    accentColor: Color,
    modifier: Modifier = Modifier,
    showActionIcon: Boolean = false
) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant,
                maxLines = 1
            )
            if (showActionIcon) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Cek alamat IP lewat Bluetooth",
                    tint = cs.primary,
                    modifier = Modifier.size(12.dp)
                )
            }
        }
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold
            ),
            color = accentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ProtocolConsoleLayer(
    state: SmartSwitchUiState,
    onSyncNow: () -> Unit,
    onQueryFirmware: () -> Unit,
    onQueryLocalIp: () -> Unit,
    onQueryDiagnostics: () -> Unit,
    onClearLogs: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val oem = LocalOemPalette.current

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = cs.surface,
        border = BorderStroke(1.dp, cs.outlineVariant),
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onSyncNow,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1.1f)
                        .height(48.dp)
                        .testTag("console_sync_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Sync,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text("Status", maxLines = 1)
                }

                OutlinedButton(
                    onClick = onQueryFirmware,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("console_fw_button")
                ) {
                    Text("Versi", maxLines = 1)
                }

                OutlinedButton(
                    onClick = onQueryLocalIp,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(0.8f)
                        .height(48.dp)
                        .testTag("console_ip_button")
                ) {
                    Text("IP", maxLines = 1)
                }

                OutlinedButton(
                    onClick = onQueryDiagnostics,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(0.9f)
                        .height(48.dp)
                        .testTag("console_diag_button")
                ) {
                    Text("Diag", maxLines = 1)
                }

                IconButton(
                    onClick = onClearLogs,
                    modifier = Modifier.testTag("clear_console_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteSweep,
                        contentDescription = stringResource(R.string.cd_clear_console),
                        tint = cs.onSurfaceVariant
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = oem.terminalBg,
                border = BorderStroke(1.dp, cs.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                if (state.consoleLogs.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            text = "> Siap mencatat aktivitas BT & Blynk.",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = oem.terminalSys
                        )
                    }
                } else {
                    val reversed = state.consoleLogs.asReversed()
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(reversed, key = { it.id }) { entry ->
                            val dirColor = when (entry.direction) {
                                LogDirection.TX -> oem.terminalTx
                                LogDirection.RX -> oem.terminalRx
                                LogDirection.SYS -> oem.terminalSys
                                LogDirection.ERR -> oem.terminalErr
                            }
                            Text(
                                text = "${entry.timestamp} [${entry.transport}:${entry.direction.name}] ${entry.message}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily
                                ),
                                color = dirColor
                            )
                        }
                    }
                }
            }
        }
    }
}

