package id.sarama.smartiot.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.sarama.smartiot.model.ApProvisioningState
import id.sarama.smartiot.model.ConnectionState
import id.sarama.smartiot.model.ControlMode
import id.sarama.smartiot.model.FirmwareSpec
import id.sarama.smartiot.ui.theme.JetBrainsMonoFontFamily
import id.sarama.smartiot.ui.theme.LocalOemPalette
import id.sarama.smartiot.viewmodel.SmartSwitchUiState

@Composable
fun ControlHeaderBar(
    state: SmartSwitchUiState,
    onModeChange: (ControlMode) -> Unit,
    onOpenConnect: () -> Unit,
    onOpenBtScanner: () -> Unit,
    onOpenDeviceSwitcher: () -> Unit = {},
    onCycleStylePreset: () -> Unit = {},
    onResumeAutoSwitch: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val isDark = LocalOemPalette.current.isDark
    val isBlynk = state.controlMode == ControlMode.CLOUD
    val isApActive = state.apState is ApProvisioningState.Scanning ||
        state.apState is ApProvisioningState.Scanned ||
        state.apState is ApProvisioningState.Saving
    val modeAccent = when {
        isApActive -> cs.tertiary
        isBlynk -> cs.secondary
        else -> cs.primary
    }

    val isConnecting = state.activeConnectionState is ConnectionState.Connecting ||
        state.isSyncing ||
        state.isBtScanning
    val pulseAlpha = if (isConnecting) {
        val pulseTransition = rememberInfiniteTransition(label = "oem_hdr_pulse")
        val animated by pulseTransition.animateFloat(
            initialValue = 1f,
            targetValue = 0.28f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 700, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "oem_hdr_alpha"
        )
        animated
    } else {
        1f
    }

    val channelTag = when {
        isApActive -> "WI-FI"
        isBlynk && state.lanControlActive -> "LAN"
        isBlynk -> "BLYNK"
        else -> "BT"
    }

    val (dotColor, statusText, isError) = when {
        isApActive -> Triple(cs.tertiary, "Jaringan ${FirmwareSpec.AP_SSID} aktif", false)
        else -> when (val conn = state.activeConnectionState) {
            is ConnectionState.Connected -> {
                if (isBlynk && state.lanControlActive) {
                    Triple(cs.secondary, "Wi-Fi Lokal • ${state.otaHost}", false)
                } else if (isBlynk && state.cloudHardwareOnline == false) {
                    Triple(cs.tertiary, "Layanan aktif • Alat belum tersambung", false)
                } else if (isBlynk) {
                    Triple(cs.secondary, "Terhubung (Internet)", false)
                } else {
                    Triple(cs.primary, "Lokal • ${conn.detail}", false)
                }
            }
            is ConnectionState.Connecting -> Triple(modeAccent, "Menghubungkan…", false)
            is ConnectionState.Error -> Triple(cs.error, "Gagal • Ketuk sambung", true)
            ConnectionState.Disconnected -> Triple(
                cs.onSurfaceVariant,
                if (isBlynk) "Belum diatur • Isi kunci akses" else "Terputus • Ketuk pindai",
                false
            )
        }
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = cs.surface,
        border = BorderStroke(1.dp, modeAccent.copy(alpha = if (isDark) 0.36f else 0.30f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                modeAccent.copy(alpha = if (isDark) 0.07f else 0.04f),
                                Color.Transparent
                            )
                        )
                    )
                    drawLine(
                        color = modeAccent.copy(alpha = if (isDark) 0.45f else 0.25f),
                        start = androidx.compose.ui.geometry.Offset(22.dp.toPx(), 1.dp.toPx()),
                        end = androidx.compose.ui.geometry.Offset(size.width - 22.dp.toPx(), 1.dp.toPx()),
                        strokeWidth = 1.dp.toPx()
                    )
                }
                .padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Identity: active device switcher + AUTO/MANUAL badge + tappable connection status pill
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 2.dp, vertical = 1.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = cs.surfaceContainerHigh,
                        border = BorderStroke(1.dp, modeAccent.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onOpenDeviceSwitcher)
                            .testTag("control_device_switcher")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.padding(start = 8.dp, end = 4.dp, top = 2.dp, bottom = 2.dp)
                        ) {
                            Text(
                                text = state.activeDeviceName,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = cs.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "Pilih modul",
                                tint = modeAccent,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    if (state.isAutoSwitchActive) {
                        OemMonoBadge(
                            text = "AUTO",
                            containerColor = modeAccent.copy(alpha = 0.14f),
                            contentColor = modeAccent,
                            borderColor = modeAccent.copy(alpha = 0.4f)
                        )
                    } else if (state.isAutoSwitchPausedByManual) {
                        OemMonoBadge(
                            text = "MANUAL",
                            containerColor = cs.surfaceContainerHigh,
                            contentColor = cs.onSurfaceVariant,
                            borderColor = cs.outline,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(role = Role.Button, onClick = onResumeAutoSwitch)
                                .testTag("resume_auto_switch_badge")
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = cs.surfaceContainerLow.copy(alpha = 0.72f),
                    border = BorderStroke(
                        1.dp,
                        (if (isError) cs.error else cs.outlineVariant).copy(alpha = 0.55f)
                    ),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(
                            role = Role.Button,
                            onClick = if (isBlynk || isApActive) onOpenConnect else onOpenBtScanner
                        )
                        .testTag("connection_status_strip")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .alpha(if (isConnecting) pulseAlpha else 1f)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                        Text(
                            text = channelTag,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = dotColor,
                            maxLines = 1
                        )
                        Text(
                            text = "• $statusText",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isError) cs.error else cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = "Atur koneksi",
                            tint = if (isError) cs.error else cs.onSurfaceVariant,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(4.dp))

            // Pintasan ganti gaya visual: Tesla Cockpit -> Neon HUD -> Matrix Pad -> Tactical
            val styleInteraction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .tactilePressScale(styleInteraction, pressedScale = 0.92f)
                    .clip(CircleShape)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(cs.surfaceContainerHigh, cs.surfaceContainer)
                        )
                    )
                    .border(1.dp, cs.outlineVariant, CircleShape)
                    .clickable(
                        interactionSource = styleInteraction,
                        indication = ripple(color = cs.primary),
                        role = Role.Button,
                        onClick = onCycleStylePreset
                    )
                    .testTag("dashboard_style_toggle_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Palette,
                    contentDescription = "Gaya visual: ${state.stylePreset.label}. Ketuk untuk mengganti gaya visual",
                    tint = cs.primary,
                    modifier = Modifier.size(19.dp)
                )
            }

            Spacer(modifier = Modifier.width(5.dp))

            // Sculpted Capsule Mode Switcher: BT/BLE (Lokal) vs Blynk (Internet)
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(cs.surfaceContainerLow, cs.surfaceContainer)
                        )
                    )
                    .border(1.dp, cs.outlineVariant, CircleShape)
                    .padding(3.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    HeaderModeCapsule(
                        selected = !isBlynk,
                        label = "BT",
                        subLabel = "Lokal",
                        icon = Icons.Rounded.Bluetooth,
                        activeBg = cs.primary,
                        activeFg = cs.onPrimary,
                        isDark = isDark,
                        onClick = { onModeChange(ControlMode.BLUETOOTH) },
                        modifier = Modifier.testTag("mode_bluetooth_button")
                    )
                    HeaderModeCapsule(
                        selected = isBlynk,
                        label = "Blynk",
                        subLabel = "Internet",
                        icon = Icons.Rounded.Cloud,
                        activeBg = cs.secondary,
                        activeFg = cs.onSecondary,
                        isDark = isDark,
                        onClick = { onModeChange(ControlMode.CLOUD) },
                        modifier = Modifier.testTag("mode_cloud_button")
                    )
                }
            }
        }
    }
}

@Composable
private fun HeaderModeCapsule(
    selected: Boolean,
    label: String,
    subLabel: String,
    icon: ImageVector,
    activeBg: Color,
    activeFg: Color,
    isDark: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val fg by animateColorAsState(
        targetValue = if (selected) activeFg else cs.onSurfaceVariant,
        label = "hdr_mode_fg_$label"
    )

    Box(
        modifier = modifier
            .height(48.dp)
            .tactilePressScale(interactionSource, pressedScale = 0.94f)
            .clip(CircleShape)
            .drawBehind {
                if (selected) {
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                activeBg,
                                activeBg.copy(alpha = if (isDark) 0.78f else 0.88f)
                            )
                        ),
                        cornerRadius = CornerRadius(size.height / 2f)
                    )
                    drawLine(
                        color = Color.White.copy(alpha = if (isDark) 0.30f else 0.45f),
                        start = Offset(12.dp.toPx(), 1.dp.toPx()),
                        end = Offset(size.width - 12.dp.toPx(), 1.dp.toPx()),
                        strokeWidth = 1.dp.toPx()
                    )
                }
            }
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = activeBg),
                role = Role.Tab,
                onClick = onClick
            )
            .padding(horizontal = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = "$label ($subLabel)",
                tint = fg,
                modifier = Modifier.size(15.dp)
            )
            Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold
                    ),
                    color = fg,
                    maxLines = 1
                )
                Text(
                    text = subLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = fg.copy(alpha = if (selected) 0.85f else 0.65f),
                    maxLines = 1
                )
            }
        }
    }
}
