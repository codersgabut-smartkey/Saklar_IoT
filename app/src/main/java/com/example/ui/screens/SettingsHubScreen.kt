package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeveloperBoard
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Router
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.AppReleaseInfo
import com.example.model.AppUpdateState
import com.example.model.BluetoothDeviceInfo
import com.example.model.ConnectionState
import com.example.model.ControlMode
import com.example.model.FirmwareSpec
import com.example.model.ThemeMode
import com.example.ui.components.AppUpdateLayer
import com.example.ui.components.OemMonoBadge
import com.example.ui.components.OemSegmentItem
import com.example.ui.components.OemSegmentedRail
import com.example.ui.components.TwoStepSystemActionDialog
import com.example.ui.components.tactilePressScale
import com.example.ui.theme.ArchCanvasBg
import com.example.ui.theme.ArchCanvasSurface
import com.example.ui.theme.ArchCobaltLight
import com.example.ui.theme.ArchOutlineVariantLight
import com.example.ui.theme.CockpitCyanDark
import com.example.ui.theme.CockpitObsidianBg
import com.example.ui.theme.CockpitObsidianSurfaceContainer
import com.example.ui.theme.CockpitOutlineDark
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
    onDownloadAndInstallApp: (AppReleaseInfo) -> Unit,
    onInstallReadyApk: (String) -> Unit,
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
    val palette = LocalOemPalette.current
    val hasAppUpdate = state.appUpdateState is AppUpdateState.UpdateAvailable ||
        state.appUpdateState is AppUpdateState.ReadyToInstall
    val topGlowTarget = when (selectedSection) {
        SettingsSection.CONNECTIVITY -> cs.primary.copy(alpha = if (palette.isDark) 0.12f else 0.08f)
        SettingsSection.SYSTEM -> cs.tertiary.copy(alpha = if (palette.isDark) 0.10f else 0.07f)
        SettingsSection.APP_UPDATE -> cs.secondary.copy(alpha = if (palette.isDark) 0.12f else 0.08f)
    }
    val topGlow by animateColorAsState(targetValue = topGlowTarget, label = "settings_top_glow")
    val bgBrush = remember(cs.background, topGlow) {
        Brush.verticalGradient(
            colors = listOf(topGlow, cs.background, cs.background)
        )
    }

    val isConnected = state.isActiveTransportConnected
    val isConnecting = state.activeConnectionState is ConnectionState.Connecting
    val statusDotColor = when {
        isConnected -> palette.activeLed
        isConnecting -> palette.pendingLed
        state.activeConnectionState is ConnectionState.Error -> cs.error
        else -> palette.offlineLed
    }
    val modeLabel = when (state.controlMode) {
        ControlMode.BLUETOOTH -> "BT Lokal"
        ControlMode.CLOUD -> "Blynk"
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
            // Elevated Header Row with live transport pill
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Pengaturan",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = cs.onBackground
                    )
                    Text(
                        text = when (selectedSection) {
                            SettingsSection.CONNECTIVITY -> "Jalur Bluetooth, Blynk & penyiapan Wi-Fi alat"
                            SettingsSection.SYSTEM -> "Tema antarmuka, kontrol alat & spesifikasi"
                            SettingsSection.APP_UPDATE -> "Versi terpasang & pembaruan APK otomatis"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    shape = CircleShape,
                    color = cs.surfaceContainerHigh,
                    border = BorderStroke(
                        1.dp,
                        if (isConnected) palette.activeLed.copy(alpha = 0.45f) else cs.outlineVariant
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(statusDotColor)
                        )
                        Text(
                            text = if (isConnected) modeLabel else "v${state.appVersionName}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = cs.onSurface,
                            maxLines = 1
                        )
                    }
                }
            }

            OemSegmentedRail(
                items = listOf(
                    OemSegmentItem(
                        value = SettingsSection.CONNECTIVITY,
                        label = "Koneksi",
                        icon = Icons.Rounded.SettingsInputAntenna,
                        accentColor = cs.primary,
                        onAccentColor = cs.onPrimary,
                        testTag = "settings_tab_connectivity"
                    ),
                    OemSegmentItem(
                        value = SettingsSection.SYSTEM,
                        label = "Sistem",
                        icon = Icons.Rounded.Tune,
                        accentColor = cs.tertiary,
                        onAccentColor = cs.onTertiary,
                        testTag = "settings_tab_system"
                    ),
                    OemSegmentItem(
                        value = SettingsSection.APP_UPDATE,
                        label = "Aplikasi",
                        icon = Icons.Rounded.Android,
                        accentColor = cs.secondary,
                        onAccentColor = cs.onSecondary,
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
                AnimatedContent(
                    targetState = selectedSection,
                    transitionSpec = {
                        (fadeIn(tween(180)) + slideInVertically(tween(220)) { it / 28 })
                            .togetherWith(fadeOut(tween(120)))
                    },
                    label = "settings_section_transition"
                ) { section ->
                    when (section) {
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
                            onCheckUpdate = onCheckAppUpdate,
                            onDownloadAndInstall = onDownloadAndInstallApp,
                            onInstallReadyApk = onInstallReadyApk
                        )
                    }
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
    val palette = LocalOemPalette.current
    val isBlynk = state.controlMode == ControlMode.CLOUD
    val isBusy = state.isSystemActionRunning || state.isSequencing
    val fwVersion = state.detectedFirmwareVersion ?: FirmwareSpec.DEFAULT_FW_VERSION

    var showRebootConfirm by remember { mutableStateOf(false) }
    var showWifiSetupConfirm by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Live Device Overview Strip
        val isConnected = state.isActiveTransportConnected
        val connText = when (val c = state.activeConnectionState) {
            is ConnectionState.Connected -> if (isBlynk) "Terhubung ke Blynk" else "Bluetooth Aktif"
            is ConnectionState.Connecting -> "Menyambungkan…"
            is ConnectionState.Error -> "Koneksi bermasalah"
            ConnectionState.Disconnected -> "Belum terhubung"
        }
        val connTint = when (state.activeConnectionState) {
            is ConnectionState.Connected -> palette.activeLed
            is ConnectionState.Connecting -> palette.pendingLed
            is ConnectionState.Error -> cs.error
            ConnectionState.Disconnected -> palette.offlineLed
        }

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = cs.surfaceContainerLow,
            border = BorderStroke(1.dp, cs.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                (if (isConnected) palette.activeLed else cs.primary).copy(
                                    alpha = if (palette.isDark) 0.14f else 0.08f
                                ),
                                Color.Transparent
                            )
                        )
                    )
                    .padding(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = (if (isConnected) palette.activeLed else cs.primary).copy(alpha = 0.16f),
                            border = BorderStroke(
                                1.dp,
                                (if (isConnected) palette.activeLed else cs.primary).copy(alpha = 0.35f)
                            ),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(
                                imageVector = if (isBlynk) Icons.Rounded.CloudQueue else Icons.Rounded.Bluetooth,
                                contentDescription = null,
                                tint = if (isConnected) palette.activeLed else cs.primary,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = FirmwareSpec.DEVICE_HOSTNAME,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = cs.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(connTint)
                                )
                                Text(
                                    text = "$connText • ${state.activeRelayCount}/${FirmwareSpec.RELAY_COUNT} aktif",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = cs.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    OemMonoBadge(
                        text = "FW v$fwVersion",
                        containerColor = cs.surfaceContainerHigh,
                        contentColor = cs.primary,
                        borderColor = cs.primary.copy(alpha = 0.3f)
                    )
                }
            }
        }

        // 2. Visual Theme Picker Section
        SettingsGroupHeader(
            icon = Icons.Rounded.Palette,
            title = "Tema Tampilan",
            accent = cs.primary
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ThemeMode.entries.forEach { mode ->
                ThemePreviewCard(
                    mode = mode,
                    selected = state.themeMode == mode,
                    onClick = { onThemeChange(mode) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // 3. Device Control Group (2-Step Safety Actions)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SettingsGroupHeader(
                icon = Icons.Rounded.Security,
                title = "Kontrol Sistem Alat",
                accent = cs.tertiary
            )
            OemMonoBadge(
                text = "KONFIRMASI 2X",
                containerColor = cs.tertiaryContainer,
                contentColor = cs.tertiary,
                borderColor = cs.tertiary.copy(alpha = 0.4f)
            )
        }

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = cs.surface,
            border = BorderStroke(1.dp, cs.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                SystemActionSettingRow(
                    title = "Mulai Ulang ESP32",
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

                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    color = cs.outlineVariant.copy(alpha = 0.6f)
                )

                SystemActionSettingRow(
                    title = "Penyiapan Wi-Fi Alat",
                    subtitle = "Buka jaringan ${FirmwareSpec.AP_SSID} lewat ${if (isBlynk) "Blynk V12" else "BT 'W'"}",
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

        // 4. Specification Grid (2x2 clean tonal tiles)
        SettingsGroupHeader(
            icon = Icons.Rounded.Info,
            title = "Spesifikasi Perangkat & Aplikasi",
            accent = cs.secondary
        )

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SpecTile(
                    icon = Icons.Rounded.Android,
                    label = "Versi Aplikasi",
                    value = "v${state.appVersionName} (#${state.appVersionCode})",
                    accent = cs.secondary,
                    modifier = Modifier.weight(1f)
                )
                SpecTile(
                    icon = Icons.Rounded.DeveloperBoard,
                    label = "Sistem Alat",
                    value = "FW v${FirmwareSpec.DEFAULT_FW_VERSION}",
                    accent = cs.primary,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SpecTile(
                    icon = Icons.Rounded.Password,
                    label = "PIN Bluetooth",
                    value = FirmwareSpec.BT_DEFAULT_PIN,
                    accent = cs.primary,
                    modifier = Modifier.weight(1f)
                )
                SpecTile(
                    icon = Icons.Rounded.Router,
                    label = "AP Wi-Fi Alat",
                    value = FirmwareSpec.AP_SSID,
                    accent = cs.tertiary,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Text(
            text = "${FirmwareSpec.COMPANY} • ${FirmwareSpec.AUTHOR} © ${FirmwareSpec.YEAR}\nSmartSwitch_Sarama_v${FirmwareSpec.DEFAULT_FW_VERSION} • 192.168.4.1",
            style = MaterialTheme.typography.labelSmall,
            color = cs.onSurfaceVariant.copy(alpha = 0.8f),
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, bottom = 6.dp)
        )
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
private fun SettingsGroupHeader(
    icon: ImageVector,
    title: String,
    accent: Color
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
            color = cs.onSurface
        )
    }
}

@Composable
private fun ThemePreviewCard(
    mode: ThemeMode,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val borderColor by animateColorAsState(
        targetValue = if (selected) cs.primary else cs.outlineVariant,
        label = "theme_card_border_${mode.name}"
    )
    val cardBg by animateColorAsState(
        targetValue = if (selected) cs.primaryContainer.copy(alpha = 0.35f) else cs.surface,
        label = "theme_card_bg_${mode.name}"
    )
    val interaction = remember { MutableInteractionSource() }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = cardBg,
        border = BorderStroke(if (selected) 2.dp else 1.dp, borderColor),
        modifier = modifier
            .heightIn(min = 48.dp)
            .tactilePressScale(interaction, pressedScale = 0.96f)
            .clip(RoundedCornerShape(18.dp))
            .clickable(
                interactionSource = interaction,
                indication = ripple(color = cs.primary),
                role = Role.RadioButton,
                onClick = onClick
            )
            .testTag("theme_mode_${mode.name.lowercase()}")
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Miniature UI swatch
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, cs.outlineVariant.copy(alpha = 0.8f), RoundedCornerShape(10.dp))
            ) {
                when (mode) {
                    ThemeMode.DARK -> ThemeSwatchContent(
                        bg = CockpitObsidianBg,
                        card = CockpitObsidianSurfaceContainer,
                        accent = CockpitCyanDark,
                        line = CockpitOutlineDark
                    )
                    ThemeMode.LIGHT -> ThemeSwatchContent(
                        bg = ArchCanvasBg,
                        card = ArchCanvasSurface,
                        accent = ArchCobaltLight,
                        line = ArchOutlineVariantLight
                    )
                    ThemeMode.SYSTEM -> Row(modifier = Modifier.fillMaxSize()) {
                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            ThemeSwatchContent(
                                bg = CockpitObsidianBg,
                                card = CockpitObsidianSurfaceContainer,
                                accent = CockpitCyanDark,
                                line = CockpitOutlineDark
                            )
                        }
                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            ThemeSwatchContent(
                                bg = ArchCanvasBg,
                                card = ArchCanvasSurface,
                                accent = ArchCobaltLight,
                                line = ArchOutlineVariantLight
                            )
                        }
                    }
                }

                if (selected) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = cs.primary,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp)
                            .size(16.dp)
                            .background(cs.surface, CircleShape)
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = when (mode) {
                        ThemeMode.SYSTEM -> Icons.Rounded.BrightnessAuto
                        ThemeMode.DARK -> Icons.Rounded.DarkMode
                        ThemeMode.LIGHT -> Icons.Rounded.LightMode
                    },
                    contentDescription = null,
                    tint = if (selected) cs.primary else cs.onSurfaceVariant,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = mode.label,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                    ),
                    color = if (selected) cs.primary else cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ThemeSwatchContent(
    bg: Color,
    card: Color,
    accent: Color,
    line: Color
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(bg)
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.55f)
                .height(5.dp)
                .clip(CircleShape)
                .background(accent)
        )
        Row(
            modifier = Modifier.fillMaxWidth().weight(1f),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(4.dp))
                    .background(card)
                    .border(0.5.dp, line, RoundedCornerShape(4.dp))
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(4.dp))
                    .background(card)
                    .border(0.5.dp, line, RoundedCornerShape(4.dp))
            )
        }
    }
}

@Composable
private fun SystemActionSettingRow(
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
    val isDark = LocalOemPalette.current.isDark
    val actionInteraction = remember { MutableInteractionSource() }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = CircleShape,
            color = accent.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.28f)),
            modifier = Modifier.size(42.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.padding(10.dp)
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                OemMonoBadge(
                    text = codeBadge,
                    containerColor = accent.copy(alpha = 0.12f),
                    contentColor = accent,
                    borderColor = accent.copy(alpha = 0.35f)
                )
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        Box(
            modifier = Modifier
                .height(48.dp)
                .alpha(if (busy) 0.55f else 1f)
                .tactilePressScale(actionInteraction, pressedScale = 0.94f)
                .clip(CircleShape)
                .drawBehind {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(accent, accent.copy(alpha = 0.82f))
                        )
                    )
                    drawLine(
                        color = Color.White.copy(alpha = if (isDark) 0.26f else 0.42f),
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

@Composable
private fun SpecTile(
    icon: ImageVector,
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cs.surfaceContainerLow,
        border = BorderStroke(1.dp, cs.outlineVariant),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
