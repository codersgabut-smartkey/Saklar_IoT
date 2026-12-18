package com.example.ui.screens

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
import androidx.compose.material.icons.rounded.DeveloperBoard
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
import com.example.R
import com.example.model.FirmwareSpec
import com.example.model.LogDirection
import com.example.model.OtaUpdateState
import com.example.ui.components.ConnectionAlertBanner
import com.example.ui.components.LocalOtaUpdateLayer
import com.example.ui.components.OemMonoBadge
import com.example.ui.components.OemSegmentItem
import com.example.ui.components.OemSegmentedRail
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalOemPalette
import com.example.viewmodel.SmartSwitchUiState

private enum class DiagnosticsSubTab {
    OTA,
    CONSOLE,
    PINOUT
}

@Composable
fun DeviceDiagnosticsScreen(
    state: SmartSwitchUiState,
    onQueryFirmware: () -> Unit,
    onQueryLocalIp: () -> Unit,
    onSyncNow: () -> Unit,
    onClearLogs: () -> Unit,
    onDiscoverOtaDevice: () -> Unit,
    onCheckOtaDevice: (String) -> Unit,
    onUploadOtaFirmware: (host: String, fileName: String, bytes: ByteArray) -> Unit,
    onResetOtaState: () -> Unit,
    onOpenConnect: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedSubTab by rememberSaveable { mutableStateOf(DiagnosticsSubTab.OTA) }
    val otaInfo = (state.otaState as? OtaUpdateState.Ready)?.info

    val cs = MaterialTheme.colorScheme
    val isDark = LocalOemPalette.current.isDark
    val topGlowTarget = when (selectedSubTab) {
        DiagnosticsSubTab.OTA -> cs.primary.copy(alpha = if (isDark) 0.12f else 0.08f)
        DiagnosticsSubTab.CONSOLE -> cs.secondary.copy(alpha = if (isDark) 0.12f else 0.08f)
        DiagnosticsSubTab.PINOUT -> cs.tertiary.copy(alpha = if (isDark) 0.10f else 0.07f)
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
                onAction = onOpenConnect
            )

            // OEM Hardware Telemetry Banner: FW Version, Local IP, Free Heap (from /ota/info)
            OemHardwareTelemetryCard(
                firmwareVersion = otaInfo?.firmwareVersion
                    ?: state.detectedFirmwareVersion
                    ?: FirmwareSpec.DEFAULT_FW_VERSION,
                localIp = otaInfo?.ipAddress ?: state.otaHost,
                freeHeapBytes = otaInfo?.freeHeap,
                onQueryFirmware = onQueryFirmware,
                onQueryLocalIp = onQueryLocalIp
            )

            // 3-Tab Diagnostics Rail: Perbarui | Catatan | Pin & LED
            OemSegmentedRail(
                items = listOf(
                    OemSegmentItem(
                        value = DiagnosticsSubTab.OTA,
                        label = "Perbarui",
                        icon = Icons.Rounded.SystemUpdate,
                        accentColor = cs.primary,
                        onAccentColor = cs.onPrimary,
                        testTag = "device_subtab_ota"
                    ),
                    OemSegmentItem(
                        value = DiagnosticsSubTab.CONSOLE,
                        label = "Catatan",
                        icon = Icons.Rounded.Terminal,
                        accentColor = cs.secondary,
                        onAccentColor = cs.onSecondary,
                        testTag = "device_subtab_console"
                    ),
                    OemSegmentItem(
                        value = DiagnosticsSubTab.PINOUT,
                        label = "Pin & LED",
                        icon = Icons.Rounded.DeveloperBoard,
                        accentColor = cs.tertiary,
                        onAccentColor = cs.onTertiary,
                        testTag = "device_subtab_pinout"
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
                        DiagnosticsSubTab.OTA -> LocalOtaUpdateLayer(
                            otaHost = state.otaHost,
                            otaState = state.otaState,
                            onDiscoverDevice = onDiscoverOtaDevice,
                            onCheckDevice = onCheckOtaDevice,
                            onUploadFirmware = onUploadOtaFirmware,
                            onResetState = onResetOtaState
                        )

                        DiagnosticsSubTab.CONSOLE -> ProtocolConsoleLayer(
                            state = state,
                            onSyncNow = onSyncNow,
                            onQueryFirmware = onQueryFirmware,
                            onQueryLocalIp = onQueryLocalIp,
                            onClearLogs = onClearLogs
                        )

                        DiagnosticsSubTab.PINOUT -> HardwarePinoutAndGuideLayer(state = state)
                    }
                }
            }
        }
    }
}

@Composable
private fun OemHardwareTelemetryCard(
    firmwareVersion: String,
    localIp: String,
    freeHeapBytes: Long?,
    onQueryFirmware: () -> Unit,
    onQueryLocalIp: () -> Unit
) {
    val cs = MaterialTheme.colorScheme

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = cs.surface,
        border = BorderStroke(1.dp, cs.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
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
                                    Color(0xFF06090F).copy(alpha = 0.92f),
                                    Color(0xFF06090F).copy(alpha = 0.60f)
                                )
                            )
                        )
                )
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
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
                                text = FirmwareSpec.DEVICE_HOSTNAME,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            OemMonoBadge(
                                text = "8 SAKLAR",
                                containerColor = Color.White.copy(alpha = 0.14f),
                                contentColor = Color.White,
                                borderColor = Color.White.copy(alpha = 0.25f)
                            )
                        }
                        Text(
                            text = "${FirmwareSpec.DEVICE_ID} • ${FirmwareSpec.COMPANY}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = Color(0xFF93C5FD),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    FilledTonalButton(
                        onClick = onQueryFirmware,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("query_firmware_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Memory,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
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
                    value = "v$firmwareVersion",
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
                    label = "SISA RAM",
                    value = if (freeHeapBytes != null && freeHeapBytes > 0L) {
                        "${freeHeapBytes / 1024} KB"
                    } else {
                        "—"
                    },
                    accentColor = cs.secondary,
                    modifier = Modifier.weight(0.9f)
                )
            }
        }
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
                    Text("Status (R)", maxLines = 1)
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
                    Text("Versi (M)", maxLines = 1)
                }

                OutlinedButton(
                    onClick = onQueryLocalIp,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(0.9f)
                        .height(48.dp)
                        .testTag("console_ip_button")
                ) {
                    Text("IP (I)", maxLines = 1)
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
                            text = "> Siap mencatat perintah Bluetooth/BLE & Blynk (Internet).",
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

@Composable
private fun HardwarePinoutAndGuideLayer(state: SmartSwitchUiState) {
    val cs = MaterialTheme.colorScheme

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = cs.surface,
        border = BorderStroke(1.dp, cs.outlineVariant),
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    text = "Daftar Pin ESP32 (8 Saklar Aktif-Rendah)",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = cs.onSurface
                )
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text("NO", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, modifier = Modifier.weight(0.55f))
                    Text("NAMA", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, modifier = Modifier.weight(1.75f))
                    Text("RELAI", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, modifier = Modifier.weight(0.9f))
                    Text("TOMBOL", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, modifier = Modifier.weight(0.9f))
                    Text("BT / BLYNK", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, modifier = Modifier.weight(1.15f))
                }
                HorizontalDivider(color = cs.outlineVariant)
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                state.channels.forEach { ch ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "#${ch.channelNumber}",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = if (ch.isOn) cs.secondary else cs.primary,
                            modifier = Modifier.weight(0.55f)
                        )
                        Text(
                            text = ch.name,
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1.75f)
                        )
                        Text(
                            text = "IO${ch.relayGpio}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = cs.onSurfaceVariant,
                            modifier = Modifier.weight(0.9f)
                        )
                        Text(
                            text = "IO${ch.switchGpio}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = cs.onSurfaceVariant,
                            modifier = Modifier.weight(0.9f)
                        )
                        Text(
                            text = "${ch.btOnChar}/${ch.btOffChar} • ${ch.virtualPinLabel}",
                            style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = cs.onSurface,
                            modifier = Modifier.weight(1.15f)
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = cs.surfaceContainer,
                border = BorderStroke(1.dp, cs.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Perintah: Z/V9 Nyala Semua • z/V10 Mati Semua • X/V11 Mulai Ulang • W/V12 Atur Wi-Fi • R Status • M Versi • I IP",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = cs.onSurfaceVariant,
                    modifier = Modifier.padding(8.dp)
                )
            }

            HorizontalDivider(color = cs.outlineVariant)

            Text(
                text = "Arti Kedipan Lampu LED Alat (GPIO ${FirmwareSpec.LED_STATUS_GPIO})",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = cs.onSurface
            )

            LedGuideRow(cs.primary, "Kedip 1 dtk", "Penyiapan Wi-Fi (${FirmwareSpec.AP_SSID})")
            LedGuideRow(cs.tertiary, "Kedip Cepat", "Sedang mencari Wi-Fi rumah")
            LedGuideRow(cs.secondary, "Nyala Terus", "Terhubung (Wi-Fi, Blynk & pembaruan siap)")
            LedGuideRow(cs.error, "Kedip Sangat Cepat", "Pembaruan sistem alat sedang berjalan")

            HorizontalDivider(color = cs.outlineVariant)

            Text(
                text = "Tombol Fisik di Alat (GPIO ${FirmwareSpec.BOOT_BUTTON_GPIO})",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = cs.onSurface
            )
            Text(
                text = "• Tahan 3–8 dtk: setel ulang Wi-Fi & buka jaringan ${FirmwareSpec.AP_SSID}.\n• Tahan 8+ dtk: setel ulang penuh ke setelan pabrik.",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun LedGuideRow(
    dotColor: Color,
    title: String,
    detail: String
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(9.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Text(
            text = "$title — ",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = detail,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
