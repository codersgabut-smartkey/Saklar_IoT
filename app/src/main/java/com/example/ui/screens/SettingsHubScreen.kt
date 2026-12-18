package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SettingsInputAntenna
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.AppUpdateState
import com.example.model.BluetoothDeviceInfo
import com.example.model.ControlMode
import com.example.model.FirmwareSpec
import com.example.model.ThemeMode
import com.example.ui.components.AppUpdateLayer
import com.example.ui.components.OemMonoBadge
import com.example.ui.components.OemSegmentItem
import com.example.ui.components.OemSegmentedRail
import com.example.ui.components.TwoStepSystemActionDialog
import com.example.ui.components.tactilePressScale
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalOemPalette
import com.example.viewmodel.SmartSwitchUiState

enum class SettingsSection {
    CONNECTIVITY,
    SYSTEM,
    APP_UPDATE
}

@Composable
fun SettingsHubScreen(
    state: SmartSwitchUiState,
    selectedSection: SettingsSection,
    onSelectSection: (SettingsSection) -> Unit,
    onThemeChange: (ThemeMode) -> Unit,
    onRebootRequest: () -> Unit,
    onWifiSetupRequest: () -> Unit,
    onCheckAppUpdate: () -> Unit,
    onRequestBtPermissions: () -> Unit,
    onRefreshPairedDevices: () -> Unit,
    onStartBtScan: () -> Unit,
    onStopBtScan: () -> Unit,
    onConnectBt: (BluetoothDeviceInfo) -> Unit,
    onReconnectLastBt: () -> Unit,
    onForgetSavedBt: () -> Unit,
    onDisconnectBt: () -> Unit,
    onSaveBlynkConfig: (String, String) -> Unit,
    onScanApWifi: () -> Unit,
    onSubmitApConfig: (String, String, String) -> Unit,
    onResetApState: () -> Unit,
    onToggleSmartAutoSwitch: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val hasAppUpdate = state.appUpdateState is AppUpdateState.UpdateAvailable
    val topGlowTarget = when (selectedSection) {
        SettingsSection.CONNECTIVITY -> cs.primary.copy(alpha = 0.08f)
        SettingsSection.SYSTEM -> cs.tertiary.copy(alpha = 0.07f)
        SettingsSection.APP_UPDATE -> cs.secondary.copy(alpha = 0.08f)
    }
    val topGlow by animateColorAsState(targetValue = topGlowTarget, label = "settings_top_glow")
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
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Pengaturan",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = cs.onBackground
                    )
                    Text(
                        text = "${FirmwareSpec.DEVICE_HOSTNAME} • Koneksi, Tema, Sistem & Pembaruan",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OemMonoBadge(
                    text = "v${state.detectedFirmwareVersion ?: FirmwareSpec.DEFAULT_FW_VERSION}",
                    containerColor = cs.surfaceContainerHigh,
                    contentColor = cs.primary,
                    borderColor = cs.outlineVariant
                )
            }

            OemSegmentedRail(
                items = listOf(
                    OemSegmentItem(
                        value = SettingsSection.CONNECTIVITY,
                        label = "Koneksi",
                        icon = Icons.Rounded.SettingsInputAntenna,
                        testTag = "settings_tab_connectivity"
                    ),
                    OemSegmentItem(
                        value = SettingsSection.SYSTEM,
                        label = "Sistem",
                        icon = Icons.Rounded.Tune,
                        testTag = "settings_tab_system"
                    ),
                    OemSegmentItem(
                        value = SettingsSection.APP_UPDATE,
                        label = "Aplikasi",
                        icon = Icons.Rounded.Android,
                        hasBadgeDot = hasAppUpdate,
                        testTag = "settings_tab_app_update"
                    )
                ),
                selected = selectedSection,
                onSelect = onSelectSection
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                when (selectedSection) {
                    SettingsSection.CONNECTIVITY -> ConnectSetupScreen(
                        state = state,
                        onRequestBtPermissions = onRequestBtPermissions,
                        onRefreshPairedDevices = onRefreshPairedDevices,
                        onStartBtScan = onStartBtScan,
                        onStopBtScan = onStopBtScan,
                        onConnectBt = onConnectBt,
                        onReconnectLastBt = onReconnectLastBt,
                        onForgetSavedBt = onForgetSavedBt,
                        onDisconnectBt = onDisconnectBt,
                        onSaveBlynkConfig = onSaveBlynkConfig,
                        onScanApWifi = onScanApWifi,
                        onSubmitApConfig = onSubmitApConfig,
                        onResetApState = onResetApState,
                        onRequestWifiSetup = onWifiSetupRequest,
                        onToggleSmartAutoSwitch = onToggleSmartAutoSwitch
                    )

                    SettingsSection.SYSTEM -> SystemAndThemeLayer(
                        state = state,
                        onThemeChange = onThemeChange,
                        onRebootRequest = onRebootRequest,
                        onWifiSetupRequest = onWifiSetupRequest
                    )

                    SettingsSection.APP_UPDATE -> AppUpdateLayer(
                        currentVersionName = state.appVersionName,
                        currentVersionCode = state.appVersionCode,
                        updateState = state.appUpdateState,
                        onCheckUpdate = onCheckAppUpdate
                    )
                }
            }
        }
    }
}

@Composable
private fun SystemAndThemeLayer(
    state: SmartSwitchUiState,
    onThemeChange: (ThemeMode) -> Unit,
    onRebootRequest: () -> Unit,
    onWifiSetupRequest: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val isBlynk = state.controlMode == ControlMode.CLOUD
    val isBusy = state.isSystemActionRunning || state.isSequencing

    var showRebootConfirm by remember { mutableStateOf(false) }
    var showWifiSetupConfirm by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        // Theme Selector Card
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = cs.surface,
            border = BorderStroke(1.dp, cs.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(11.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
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
                    Column {
                        Text(
                            text = "Tema Tampilan",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = cs.onSurface
                        )
                        Text(
                            text = "Pilih tampilan Gelap, Terang, atau ikuti ponsel",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                }

                OemSegmentedRail(
                    items = ThemeMode.entries.map { mode ->
                        OemSegmentItem(
                            value = mode,
                            label = mode.label,
                            icon = when (mode) {
                                ThemeMode.SYSTEM -> Icons.Rounded.BrightnessAuto
                                ThemeMode.DARK -> Icons.Rounded.DarkMode
                                ThemeMode.LIGHT -> Icons.Rounded.LightMode
                            },
                            testTag = "theme_mode_${mode.name.lowercase()}"
                        )
                    },
                    selected = state.themeMode,
                    onSelect = onThemeChange
                )
            }
        }

        // 2-Step System Actions Card
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = cs.surface,
            border = BorderStroke(1.dp, cs.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(11.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Security,
                            contentDescription = null,
                            tint = cs.tertiary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Kontrol Sistem Alat",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = cs.onSurface
                        )
                    }
                    OemMonoBadge(
                        text = "KONFIRMASI 2X",
                        containerColor = cs.tertiaryContainer,
                        contentColor = cs.tertiary,
                        borderColor = cs.tertiary.copy(alpha = 0.45f)
                    )
                }

                Text(
                    text = "Butuh 2x tekan dalam 5 detik agar alat tidak mulai ulang atau menyetel ulang Wi-Fi secara tidak sengaja.",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant
                )

                SystemActionCardRow(
                    title = "Mulai Ulang Alat ESP32",
                    subtitle = "Muat ulang ${FirmwareSpec.DEVICE_HOSTNAME} lewat ${if (isBlynk) "Blynk V11" else "BT 'X'"}",
                    codeBadge = if (isBlynk) "V11" else "X",
                    icon = Icons.Rounded.RestartAlt,
                    accent = cs.error,
                    onAccent = cs.onError,
                    buttonLabel = "Mulai Ulang",
                    busy = isBusy,
                    testTag = "reboot_esp32_button",
                    onClick = { showRebootConfirm = true }
                )

                SystemActionCardRow(
                    title = "Buka Penyiapan Wi-Fi Alat",
                    subtitle = "Setel ulang Wi-Fi & buka ${FirmwareSpec.AP_SSID} lewat ${if (isBlynk) "Blynk V12" else "BT 'W'"}",
                    codeBadge = if (isBlynk) "V12" else "W",
                    icon = Icons.Rounded.Wifi,
                    accent = cs.tertiary,
                    onAccent = cs.onTertiary,
                    buttonLabel = "Atur Wi-Fi",
                    busy = isBusy,
                    testTag = "settings_wifi_setup_button",
                    onClick = { showWifiSetupConfirm = true }
                )
            }
        }

        // Device & App Info Footer
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = cs.surface,
            border = BorderStroke(1.dp, cs.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(11.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Informasi Perangkat & Aplikasi",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = cs.onSurface
                )
                HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.55f))
                IdentitySpecRow("Aplikasi", "v${state.appVersionName} (Kode ${state.appVersionCode})")
                IdentitySpecRow("Sistem Alat", "SmartSwitch_Sarama_v${FirmwareSpec.DEFAULT_FW_VERSION}")
                IdentitySpecRow("Nama & PIN BT", "${FirmwareSpec.DEVICE_HOSTNAME} • PIN ${FirmwareSpec.BT_DEFAULT_PIN}")
                IdentitySpecRow("Jaringan Wi-Fi Alat", "${FirmwareSpec.AP_SSID} (192.168.4.1)")
                IdentitySpecRow("Pengembang", "${FirmwareSpec.COMPANY} • ${FirmwareSpec.AUTHOR} © ${FirmwareSpec.YEAR}")
            }
        }
    }

    if (showRebootConfirm) {
        TwoStepSystemActionDialog(
            title = "Mulai Ulang Alat ESP32",
            commandBadge = if (isBlynk) "BLYNK V11 • KONFIRMASI 2X" else "BT 'X' • KONFIRMASI 2X",
            message = "ESP32 (${FirmwareSpec.DEVICE_HOSTNAME}) akan dimuat ulang. Tekan 2 kali dalam 5 detik untuk konfirmasi.",
            icon = Icons.Rounded.RestartAlt,
            accentColor = cs.error,
            onAccentColor = cs.onError,
            armButtonText = "1. Siapkan",
            confirmButtonText = "2. Mulai Ulang",
            confirmTestTag = "confirm_reboot_yes",
            dismissTestTag = "confirm_reboot_no",
            onConfirmed = {
                showRebootConfirm = false
                onRebootRequest()
            },
            onDismiss = { showRebootConfirm = false }
        )
    }

    if (showWifiSetupConfirm) {
        TwoStepSystemActionDialog(
            title = "Aktifkan Penyiapan Wi-Fi",
            commandBadge = if (isBlynk) "BLYNK V12 • KONFIRMASI 2X" else "BT 'W' • KONFIRMASI 2X",
            message = "Pengaturan Wi-Fi lama di alat akan disetel ulang lalu jaringan ${FirmwareSpec.AP_SSID} (192.168.4.1) akan aktif. Tekan 2 kali dalam 5 detik untuk konfirmasi.",
            icon = Icons.Rounded.Wifi,
            accentColor = cs.tertiary,
            onAccentColor = cs.onTertiary,
            armButtonText = "1. Siapkan",
            confirmButtonText = "2. Aktifkan",
            confirmTestTag = "confirm_ap_yes",
            dismissTestTag = "confirm_ap_no",
            onConfirmed = {
                showWifiSetupConfirm = false
                onWifiSetupRequest()
            },
            onDismiss = { showWifiSetupConfirm = false }
        )
    }
}

@Composable
private fun SystemActionCardRow(
    title: String,
    subtitle: String,
    codeBadge: String,
    icon: ImageVector,
    accent: Color,
    onAccent: Color,
    buttonLabel: String,
    busy: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = cs.surfaceContainer,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = accent.copy(alpha = 0.14f),
                modifier = Modifier.size(38.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.padding(9.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelLarge,
                        color = cs.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    OemMonoBadge(
                        text = codeBadge,
                        containerColor = accent.copy(alpha = 0.14f),
                        contentColor = accent,
                        borderColor = accent.copy(alpha = 0.4f)
                    )
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            val actionInteraction = remember { MutableInteractionSource() }
            val isDark = LocalOemPalette.current.isDark
            Box(
                modifier = Modifier
                    .height(48.dp)
                    .alpha(if (busy) 0.55f else 1f)
                    .tactilePressScale(actionInteraction, pressedScale = 0.94f)
                    .clip(CircleShape)
                    .drawBehind {
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(accent, accent.copy(alpha = 0.80f))
                            )
                        )
                        drawLine(
                            color = Color.White.copy(alpha = if (isDark) 0.28f else 0.45f),
                            start = Offset(12.dp.toPx(), 1.dp.toPx()),
                            end = Offset(size.width - 12.dp.toPx(), 1.dp.toPx()),
                            strokeWidth = 1.dp.toPx()
                        )
                    }
                    .border(1.dp, accent, CircleShape)
                    .clickable(
                        interactionSource = actionInteraction,
                        indication = ripple(color = onAccent),
                        enabled = !busy,
                        role = Role.Button,
                        onClick = onClick
                    )
                    .padding(horizontal = 14.dp)
                    .testTag(testTag),
                contentAlignment = Alignment.Center
            ) {
                if (busy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = onAccent
                    )
                } else {
                    Text(
                        text = buttonLabel,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = onAccent,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun IdentitySpecRow(label: String, value: String) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.SemiBold
            ),
            color = cs.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
