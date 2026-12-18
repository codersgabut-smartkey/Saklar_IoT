package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DeveloperBoard
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SystemUpdate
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AppUpdateState
import com.example.model.FirmwareSpec
import com.example.model.LogDirection
import com.example.model.ThemeMode
import com.example.ui.components.AppUpdateLayer
import com.example.ui.components.LocalOtaUpdateLayer
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.viewmodel.SmartSwitchUiState

private enum class DeviceSubTab(val label: String, val icon: ImageVector) {
    OTA("Update", Icons.Rounded.SystemUpdate),
    CONSOLE("Konsol", Icons.Rounded.Terminal),
    PINOUT("Pinout", Icons.Rounded.DeveloperBoard),
    GUIDE("Panduan", Icons.Rounded.Info)
}

private enum class UpdateSection(val label: String) {
    APP_APK("Aplikasi (APK)"),
    ESP32_FIRMWARE("Firmware (ESP32)")
}

@Composable
fun DeviceDiagnosticsScreen(
    state: SmartSwitchUiState,
    onThemeChange: (ThemeMode) -> Unit,
    onQueryFirmware: () -> Unit,
    onSyncNow: () -> Unit,
    onClearLogs: () -> Unit,
    onCheckAppUpdate: () -> Unit,
    onDiscoverOtaDevice: () -> Unit,
    onCheckOtaDevice: (String) -> Unit,
    onUploadOtaFirmware: (host: String, fileName: String, bytes: ByteArray) -> Unit,
    onResetOtaState: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedSubTab by rememberSaveable { mutableStateOf(DeviceSubTab.OTA) }
    var selectedUpdateSection by rememberSaveable { mutableStateOf(UpdateSection.APP_APK) }
    val hasAppUpdate = state.appUpdateState is AppUpdateState.UpdateAvailable
    val cs = MaterialTheme.colorScheme
    val topGlow = cs.primary.copy(alpha = 0.10f)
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
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Compact Hardware Hero Banner (88dp tall)
            CompactHardwareBanner(
                detectedVersion = state.detectedFirmwareVersion,
                onQueryFirmware = onQueryFirmware
            )

            // 3-Layer Sub-Tab Switcher
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = cs.surfaceContainer,
                border = BorderStroke(1.dp, cs.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    DeviceSubTab.entries.forEach { tab ->
                        val active = tab == selectedSubTab
                        val bg by animateColorAsState(
                            targetValue = if (active) cs.primary else Color.Transparent,
                            label = "dev_tab_bg_${tab.name}"
                        )
                        val fg by animateColorAsState(
                            targetValue = if (active) cs.onPrimary else cs.onSurfaceVariant,
                            label = "dev_tab_fg_${tab.name}"
                        )
                        Surface(
                            onClick = { selectedSubTab = tab },
                            shape = RoundedCornerShape(11.dp),
                            color = bg,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("device_subtab_${tab.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = tab.icon,
                                    contentDescription = null,
                                    tint = fg,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = fg,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Active 1-Screen Layer
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                when (selectedSubTab) {
                    DeviceSubTab.OTA -> Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            UpdateSection.entries.forEach { section ->
                                val active = selectedUpdateSection == section
                                val showDot = section == UpdateSection.APP_APK && hasAppUpdate
                                Surface(
                                    onClick = { selectedUpdateSection = section },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (active) cs.secondaryContainer else cs.surface,
                                    border = BorderStroke(
                                        1.dp,
                                        if (active) cs.secondary else cs.outlineVariant
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("update_section_${section.name.lowercase()}")
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxSize(),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = if (section == UpdateSection.APP_APK) {
                                                Icons.Rounded.Android
                                            } else {
                                                Icons.Rounded.SystemUpdate
                                            },
                                            contentDescription = null,
                                            tint = if (active) cs.onSecondaryContainer else cs.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = section.label,
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                                            ),
                                            color = if (active) cs.onSecondaryContainer else cs.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (showDot) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Box(
                                                modifier = Modifier
                                                    .size(8.dp)
                                                    .clip(CircleShape)
                                                    .background(cs.primary)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        ) {
                            when (selectedUpdateSection) {
                                UpdateSection.APP_APK -> AppUpdateLayer(
                                    currentVersionName = state.appVersionName,
                                    currentVersionCode = state.appVersionCode,
                                    updateState = state.appUpdateState,
                                    onCheckUpdate = onCheckAppUpdate
                                )

                                UpdateSection.ESP32_FIRMWARE -> LocalOtaUpdateLayer(
                                    otaHost = state.otaHost,
                                    otaState = state.otaState,
                                    onDiscoverDevice = onDiscoverOtaDevice,
                                    onCheckDevice = onCheckOtaDevice,
                                    onUploadFirmware = onUploadOtaFirmware,
                                    onResetState = onResetOtaState
                                )
                            }
                        }
                    }

                    DeviceSubTab.CONSOLE -> ProtocolConsoleLayer(
                        state = state,
                        onSyncNow = onSyncNow,
                        onQueryFirmware = onQueryFirmware,
                        onClearLogs = onClearLogs
                    )

                    DeviceSubTab.PINOUT -> HardwarePinoutLayer(state = state)

                    DeviceSubTab.GUIDE -> GuideAndThemeLayer(
                        currentTheme = state.themeMode,
                        onThemeChange = onThemeChange
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactHardwareBanner(
    detectedVersion: String?,
    onQueryFirmware: () -> Unit
) {
    val cs = MaterialTheme.colorScheme

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = cs.surface,
        border = BorderStroke(1.dp, cs.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .height(92.dp)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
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
                                Color.Black.copy(alpha = 0.86f),
                                Color.Black.copy(alpha = 0.52f)
                            )
                        )
                    )
            )
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "${FirmwareSpec.PROJECT_NAME} 8-CH",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${FirmwareSpec.DEVICE_ID} • FW v${detectedVersion ?: FirmwareSpec.DEFAULT_FW_VERSION}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF93C5FD),
                        maxLines = 1
                    )
                    Text(
                        text = "${FirmwareSpec.COMPANY} • ${FirmwareSpec.AUTHOR}",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.8f),
                        maxLines = 1
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                FilledTonalButton(
                    onClick = onQueryFirmware,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("query_firmware_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Memory,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("Cek FW")
                }
            }
        }
    }
}

@Composable
private fun ProtocolConsoleLayer(
    state: SmartSwitchUiState,
    onSyncNow: () -> Unit,
    onQueryFirmware: () -> Unit,
    onClearLogs: () -> Unit
) {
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
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onSyncNow,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("console_sync_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Sync,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Sinkron (R)")
                }

                OutlinedButton(
                    onClick = onQueryFirmware,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("console_fw_button")
                ) {
                    Text("Versi (M)")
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
                color = Color(0xFF060B16),
                border = BorderStroke(1.dp, cs.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                if (state.consoleLogs.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(14.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            text = "> Siap memantau telemetri Bluetooth SPP & Blynk Cloud.",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFF64748B)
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
                                LogDirection.TX -> Color(0xFF60A5FA)
                                LogDirection.RX -> Color(0xFF34D399)
                                LogDirection.SYS -> Color(0xFF94A3B8)
                                LogDirection.ERR -> Color(0xFFF87171)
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
private fun HardwarePinoutLayer(state: SmartSwitchUiState) {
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
                .padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text("CH", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, modifier = Modifier.weight(0.6f))
                    Text("NAMA", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, modifier = Modifier.weight(1.8f))
                    Text("RELAY", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, modifier = Modifier.weight(0.95f))
                    Text("SAKLAR", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, modifier = Modifier.weight(0.95f))
                    Text("BT / VPIN", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, modifier = Modifier.weight(1.1f))
                }
                HorizontalDivider(color = cs.outlineVariant)
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.SpaceEvenly
            ) {
                state.channels.forEach { ch ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "#${ch.channelNumber}",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (ch.isOn) cs.secondary else cs.primary,
                            modifier = Modifier.weight(0.6f)
                        )
                        Text(
                            text = ch.name,
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1.8f)
                        )
                        Text(
                            text = "IO${ch.relayGpio}",
                            style = MaterialTheme.typography.labelMedium,
                            color = cs.onSurfaceVariant,
                            modifier = Modifier.weight(0.95f)
                        )
                        Text(
                            text = "IO${ch.switchGpio}",
                            style = MaterialTheme.typography.labelMedium,
                            color = cs.onSurfaceVariant,
                            modifier = Modifier.weight(0.95f)
                        )
                        Text(
                            text = "${ch.btOnChar}/${ch.btOffChar} • ${ch.virtualPinLabel}",
                            style = MaterialTheme.typography.labelMedium,
                            color = cs.onSurface,
                            modifier = Modifier.weight(1.1f)
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = cs.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Global: Z/V9 (All ON) • z/V10 (All OFF) • X/V11 (Reboot) • W/V12 (Setup AP) • R (Sync) • M (FW)",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant,
                    modifier = Modifier.padding(8.dp)
                )
            }
        }
    }
}

@Composable
private fun GuideAndThemeLayer(
    currentTheme: ThemeMode,
    onThemeChange: (ThemeMode) -> Unit
) {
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
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Theme Switcher
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Palette,
                    contentDescription = null,
                    tint = cs.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Tema Tampilan",
                    style = MaterialTheme.typography.titleSmall,
                    color = cs.onSurface
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ThemeMode.entries.forEach { mode ->
                    val selected = mode == currentTheme
                    Surface(
                        onClick = { onThemeChange(mode) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) cs.primary else cs.surfaceContainer,
                        border = BorderStroke(
                            1.dp,
                            if (selected) cs.primary else cs.outlineVariant
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("theme_mode_${mode.name.lowercase()}")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = mode.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) cs.onPrimary else cs.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = cs.outlineVariant)

            Text(
                text = "Status LED (GPIO ${FirmwareSpec.LED_STATUS_GPIO})",
                style = MaterialTheme.typography.titleSmall,
                color = cs.onSurface
            )

            CompactGuideRow(cs.primary, "Kedip 1.0 dtk", "Mode AP (${FirmwareSpec.AP_SSID})")
            CompactGuideRow(cs.tertiary, "Kedip 300 ms", "Menghubungkan WiFi (retry 15 dtk)")
            CompactGuideRow(cs.secondary, "Menyala Stabil", "Online (Blynk + ArduinoOTA aktif)")
            CompactGuideRow(cs.error, "Kedip 100 ms", "Update firmware OTA berjalan")

            HorizontalDivider(color = cs.outlineVariant)

            Text(
                text = "Tombol Fisik BOOT (GPIO ${FirmwareSpec.BOOT_BUTTON_GPIO})",
                style = MaterialTheme.typography.titleSmall,
                color = cs.onSurface
            )
            Text(
                text = "• Dari aplikasi: tekan tombol Atur WiFi lalu pilih Ya untuk membuka hotspot \"${FirmwareSpec.AP_SSID}\".\n• Tahan tombol fisik BOOT 3 detik: reset WiFi dan buka hotspot \"${FirmwareSpec.AP_SSID}\".\n• Tahan tombol fisik BOOT 8 detik: reset pabrik (hapus semua setelan tersimpan).",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant
            )

            Spacer(modifier = Modifier.weight(1f))

            Text(
                text = "${FirmwareSpec.PROJECT_NAME} v${FirmwareSpec.DEFAULT_FW_VERSION} • ${FirmwareSpec.AUTHOR} (${FirmwareSpec.COMPANY}) © ${FirmwareSpec.YEAR}",
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun CompactGuideRow(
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
