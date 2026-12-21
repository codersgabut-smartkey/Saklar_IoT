package id.sarama.smartiot.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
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
import id.sarama.smartiot.model.AppStylePreset
import id.sarama.smartiot.model.ConnectionState
import id.sarama.smartiot.model.ControlMode
import id.sarama.smartiot.model.FirmwareSpec
import id.sarama.smartiot.model.ThemeMode
import id.sarama.smartiot.ui.components.OemMonoBadge
import id.sarama.smartiot.ui.components.TwoStepSystemActionDialog
import id.sarama.smartiot.ui.components.tactilePressScale
import id.sarama.smartiot.ui.theme.ArchCanvasBg
import id.sarama.smartiot.ui.theme.ArchCanvasSurface
import id.sarama.smartiot.ui.theme.ArchCobaltLight
import id.sarama.smartiot.ui.theme.ArchOutlineVariantLight
import id.sarama.smartiot.ui.theme.CockpitCyanDark
import id.sarama.smartiot.ui.theme.CockpitObsidianBg
import id.sarama.smartiot.ui.theme.CockpitObsidianSurfaceContainer
import id.sarama.smartiot.ui.theme.CockpitOutlineDark
import id.sarama.smartiot.ui.theme.JetBrainsMonoFontFamily
import id.sarama.smartiot.ui.theme.LocalOemPalette
import id.sarama.smartiot.ui.theme.stylePresetSwatches
import id.sarama.smartiot.viewmodel.SmartSwitchUiState

@Composable
internal fun SystemAndThemeLayer(
    state: SmartSwitchUiState,
    onThemeChange: (ThemeMode) -> Unit,
    onStylePresetChange: (AppStylePreset) -> Unit = {},
    onRebootRequest: () -> Unit,
    onWifiSetupRequest: () -> Unit,
    onPowerModeChange: (Int) -> Unit = {}
) {
    val cs = MaterialTheme.colorScheme
    val palette = LocalOemPalette.current
    val isBlynk = state.controlMode == ControlMode.CLOUD
    val isBusy = state.isSystemActionRunning || state.isSequencing
    val fwBadgeText = state.detectedFirmwareVersion
        ?.takeIf { it.isNotBlank() }
        ?.let { "v$it" }
        ?: "FW —"

    var showRebootConfirm by remember { mutableStateOf(false) }
    var showWifiSetupConfirm by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val isConnected = state.isActiveTransportConnected
        val connText = when (state.activeConnectionState) {
            is ConnectionState.Connected -> if (isBlynk) "Terhubung ke Blynk" else "BT Aktif"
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
            shape = RoundedCornerShape(16.dp),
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
                    .padding(horizontal = 12.dp, vertical = 9.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(11.dp),
                            color = (if (isConnected) palette.activeLed else cs.primary).copy(alpha = 0.16f),
                            border = BorderStroke(
                                1.dp,
                                (if (isConnected) palette.activeLed else cs.primary).copy(alpha = 0.35f)
                            ),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = if (isBlynk) Icons.Rounded.CloudQueue else Icons.Rounded.Bluetooth,
                                contentDescription = null,
                                tint = if (isConnected) palette.activeLed else cs.primary,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                text = FirmwareSpec.DEVICE_HOSTNAME,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = cs.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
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
                        text = fwBadgeText,
                        containerColor = cs.surfaceContainerHigh,
                        contentColor = cs.primary,
                        borderColor = cs.primary.copy(alpha = 0.3f)
                    )
                }
            }
        }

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

        SettingsGroupHeader(
            icon = Icons.Rounded.AutoAwesome,
            title = "Gaya Visual",
            accent = cs.primary
        )

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AppStylePreset.entries.chunked(2).forEach { rowPresets ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowPresets.forEach { preset ->
                        StylePresetCard(
                            preset = preset,
                            isDarkPreview = palette.isDark,
                            selected = state.stylePreset == preset,
                            onClick = { onStylePresetChange(preset) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (rowPresets.size == 1) {
                        Box(modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        SettingsGroupHeader(
            icon = Icons.Rounded.Security,
            title = "Kontrol Perangkat",
            accent = cs.tertiary
        )

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = cs.surface,
            border = BorderStroke(1.dp, cs.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                SystemActionSettingRow(
                    title = "Mulai Ulang Perangkat",
                    subtitle = "Muat ulang ${FirmwareSpec.DEVICE_HOSTNAME} lewat ${if (isBlynk) "Blynk" else "BT"}",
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
                    title = "Atur Ulang Wi-Fi",
                    subtitle = "Buka jaringan ${FirmwareSpec.AP_SSID} lewat ${if (isBlynk) "Blynk" else "BT"}",
                    icon = Icons.Rounded.Wifi,
                    accent = cs.tertiary,
                    onAccent = cs.onTertiary,
                    buttonLabel = "Atur Wi-Fi",
                    busy = isBusy,
                    testTag = "settings_wifi_setup_button",
                    onClick = { showWifiSetupConfirm = true }
                )

                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    color = cs.outlineVariant.copy(alpha = 0.6f)
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Saat Listrik Nyala Kembali",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = cs.onSurface
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val options = listOf(
                            0 to "Terakhir",
                            1 to "Mati Semua",
                            2 to "Nyala Semua"
                        )
                        options.forEach { (mode, label) ->
                            val selected = state.powerMode == mode
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) cs.primaryContainer else cs.surfaceContainer,
                                border = BorderStroke(
                                    1.dp,
                                    if (selected) cs.primary.copy(alpha = 0.6f) else cs.outlineVariant
                                ),
                                onClick = { onPowerModeChange(mode) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = if (selected) cs.onPrimaryContainer else cs.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        SettingsGroupHeader(
            icon = Icons.Rounded.Info,
            title = "Info Perangkat",
            accent = cs.secondary
        )

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SpecTile(
                    icon = Icons.Rounded.DeveloperBoard,
                    label = "Nama Perangkat",
                    value = FirmwareSpec.DEVICE_HOSTNAME,
                    accent = cs.primary,
                    modifier = Modifier.weight(1f)
                )
                SpecTile(
                    icon = Icons.Rounded.Password,
                    label = "PIN BT",
                    value = FirmwareSpec.BT_DEFAULT_PIN,
                    accent = cs.secondary,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SpecTile(
                    icon = Icons.Rounded.Router,
                    label = "Jaringan Atur Wi-Fi",
                    value = FirmwareSpec.AP_SSID,
                    accent = cs.tertiary,
                    modifier = Modifier.weight(1f)
                )
                SpecTile(
                    icon = Icons.Rounded.DeveloperBoard,
                    label = "Kapasitas",
                    value = "${FirmwareSpec.RELAY_COUNT} Saklar",
                    accent = cs.primary,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    if (showRebootConfirm) {
        TwoStepSystemActionDialog(
            title = "Mulai Ulang Perangkat",
            commandBadge = if (isBlynk) "BLYNK" else "BT",
            message = "Perangkat (${FirmwareSpec.DEVICE_HOSTNAME}) akan dimuat ulang. Tekan 2 kali dalam 5 detik untuk konfirmasi.",
            icon = Icons.Rounded.RestartAlt,
            accentColor = cs.error,
            onAccentColor = cs.onError,
            armButtonText = "Siapkan",
            confirmButtonText = "Mulai Ulang",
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
            title = "Atur Ulang Wi-Fi",
            commandBadge = if (isBlynk) "BLYNK" else "BT",
            message = "Pengaturan Wi-Fi lama di perangkat akan disetel ulang lalu jaringan ${FirmwareSpec.AP_SSID} akan aktif. Tekan 2 kali dalam 5 detik untuk konfirmasi.",
            icon = Icons.Rounded.Wifi,
            accentColor = cs.tertiary,
            onAccentColor = cs.onTertiary,
            armButtonText = "Siapkan",
            confirmButtonText = "Aktifkan",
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
            modifier = Modifier.padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .border(1.dp, cs.outlineVariant.copy(alpha = 0.8f), RoundedCornerShape(8.dp))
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
            .padding(horizontal = 12.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = CircleShape,
            color = accent.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.28f)),
            modifier = Modifier.size(36.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.padding(8.dp)
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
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
        shape = RoundedCornerShape(13.dp),
        color = cs.surfaceContainerLow,
        border = BorderStroke(1.dp, cs.outlineVariant),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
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

@Composable
private fun StylePresetCard(
    preset: AppStylePreset,
    isDarkPreview: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val (bgSwatch, primarySwatch, secondarySwatch) = stylePresetSwatches(preset, isDarkPreview)
    val interactionSource = remember { MutableInteractionSource() }
    val borderColor by animateColorAsState(
        targetValue = if (selected) cs.primary else cs.outlineVariant.copy(alpha = 0.72f),
        label = "style_preset_border_${preset.name}"
    )
    val shape = RoundedCornerShape(14.dp)

    Surface(
        shape = shape,
        color = if (selected) cs.primaryContainer.copy(alpha = 0.28f) else cs.surface,
        border = BorderStroke(if (selected) 1.5.dp else 1.dp, borderColor),
        modifier = modifier
            .tactilePressScale(interactionSource, pressedScale = 0.96f)
            .clip(shape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = primarySwatch),
                role = Role.RadioButton,
                onClick = onClick
            )
            .testTag("style_preset_${preset.name.lowercase()}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.spacedBy(9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Mini color swatch preview pill (bg + primary & secondary accent dots)
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(bgSwatch)
                    .border(1.dp, primarySwatch.copy(alpha = 0.55f), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(primarySwatch)
                    )
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(secondarySwatch)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Text(
                    text = preset.label,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (selected) cs.primary else cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = preset.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = cs.primary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}
