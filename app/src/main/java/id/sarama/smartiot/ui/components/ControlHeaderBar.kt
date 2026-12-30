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
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.KeyboardArrowDown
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
    @Suppress("UNUSED_EXPRESSION")
    onCycleStylePreset
    val cs = MaterialTheme.colorScheme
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
        val pulseTransition = rememberInfiniteTransition(label = "hdr_pulse")
        val animated by pulseTransition.animateFloat(
            initialValue = 1f,
            targetValue = 0.30f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 750, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "hdr_pulse_alpha"
        )
        animated
    } else {
        1f
    }

    val (dotColor, statusText, isError) = when {
        isApActive -> Triple(cs.tertiary, "Mode AP • ${FirmwareSpec.AP_SSID}", false)
        else -> when (val conn = state.activeConnectionState) {
            is ConnectionState.Connected -> {
                if (isBlynk && state.lanControlActive) {
                    Triple(cs.secondary, "Wi-Fi Lokal", false)
                } else if (isBlynk && state.cloudHardwareOnline == false) {
                    Triple(cs.tertiary, "Alat belum online", false)
                } else if (isBlynk) {
                    Triple(cs.secondary, "Internet • Terhubung", false)
                } else {
                    Triple(cs.primary, "Bluetooth • ${conn.detail}", false)
                }
            }
            is ConnectionState.Connecting -> Triple(modeAccent, "Menghubungkan…", false)
            is ConnectionState.Error -> Triple(cs.error, "Terputus • Sambung", true)
            ConnectionState.Disconnected -> Triple(
                cs.onSurfaceVariant.copy(alpha = 0.72f),
                if (isBlynk) "Terputus • Atur kunci" else "Terputus • Sambung",
                false
            )
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 2.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left: Frameless device title + quiet inline connection status
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(
                            role = Role.Button,
                            onClick = onOpenDeviceSwitcher
                        )
                        .padding(vertical = 2.dp, horizontal = 2.dp)
                        .testTag("control_device_switcher")
                ) {
                    Text(
                        text = state.activeDeviceName,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = cs.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Pilih modul",
                        tint = cs.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(
                            role = Role.Button,
                            onClick = if (isBlynk || isApActive) onOpenConnect else onOpenBtScanner
                        )
                        .padding(vertical = 2.dp, horizontal = 2.dp)
                        .testTag("connection_status_strip")
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .alpha(if (isConnecting) pulseAlpha else 1f)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isError) cs.error else cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (state.isAutoSwitchPausedByManual) {
                    Surface(
                        shape = CircleShape,
                        color = cs.surfaceContainerHigh,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(role = Role.Button, onClick = onResumeAutoSwitch)
                            .testTag("resume_auto_switch_badge")
                    ) {
                        Text(
                            text = "MANUAL",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        // Right: Minimal 1-line segmented pill (BT / Cloud)
        Surface(
            shape = CircleShape,
            color = cs.surfaceContainerHigh,
            border = BorderStroke(0.8.dp, cs.outlineVariant.copy(alpha = 0.50f))
        ) {
            Row(
                modifier = Modifier.padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MinimalModePill(
                    selected = !isBlynk,
                    label = "BT",
                    icon = Icons.Rounded.Bluetooth,
                    activeBg = cs.surface,
                    activeFg = cs.primary,
                    onClick = { onModeChange(ControlMode.BLUETOOTH) },
                    modifier = Modifier.testTag("mode_bluetooth_button")
                )
                MinimalModePill(
                    selected = isBlynk,
                    label = "Cloud",
                    icon = Icons.Rounded.Cloud,
                    activeBg = cs.surface,
                    activeFg = cs.secondary,
                    onClick = { onModeChange(ControlMode.CLOUD) },
                    modifier = Modifier.testTag("mode_cloud_button")
                )
            }
        }
    }
}

@Composable
private fun MinimalModePill(
    selected: Boolean,
    label: String,
    icon: ImageVector,
    activeBg: Color,
    activeFg: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val bg by animateColorAsState(
        targetValue = if (selected) activeBg else Color.Transparent,
        animationSpec = tween(200),
        label = "mode_pill_bg_$label"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) activeFg else cs.onSurfaceVariant,
        animationSpec = tween(200),
        label = "mode_pill_fg_$label"
    )

    Box(
        modifier = modifier
            .height(32.dp)
            .tactilePressScale(interactionSource, pressedScale = 0.95f)
            .clip(CircleShape)
            .background(bg)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = activeFg),
                role = Role.Tab,
                onClick = onClick
            )
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = fg,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = fg,
                maxLines = 1
            )
        }
    }
}
