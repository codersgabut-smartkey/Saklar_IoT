package id.sarama.smartiot.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BluetoothDisabled
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.ui.draw.alpha
import id.sarama.smartiot.model.ConnectionState
import id.sarama.smartiot.model.ControlMode
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.sarama.smartiot.ui.theme.JetBrainsMonoFontFamily
import id.sarama.smartiot.ui.theme.LocalOemPalette

/**
 * Standardized 5-state OEM visual feedback grammar across all screens & layers.
 */
enum class OemVisualState {
    IDLE,
    ACTIVE,
    PENDING,
    ERROR,
    OFFLINE
}

/**
 * Spring-damped tactile press depression so hardware switches & buttons feel physically clickable.
 */
fun Modifier.tactilePressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.96f
): Modifier = composed {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "tactile_press_scale"
    )
    graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

@Composable
fun oemStateColors(state: OemVisualState): Triple<Color, Color, Color> {
    val cs = MaterialTheme.colorScheme
    return when (state) {
        OemVisualState.IDLE -> Triple(cs.surfaceContainer, cs.onSurfaceVariant, cs.outlineVariant)
        OemVisualState.ACTIVE -> Triple(cs.secondaryContainer.copy(alpha = 0.55f), cs.secondary, cs.secondary.copy(alpha = 0.5f))
        OemVisualState.PENDING -> Triple(cs.tertiaryContainer.copy(alpha = 0.58f), cs.tertiary, cs.tertiary.copy(alpha = 0.55f))
        OemVisualState.ERROR -> Triple(cs.errorContainer.copy(alpha = 0.62f), cs.error, cs.error.copy(alpha = 0.55f))
        OemVisualState.OFFLINE -> Triple(cs.surfaceContainerLow, cs.onSurfaceVariant.copy(alpha = 0.72f), cs.outlineVariant)
    }
}

@Composable
fun OemMonoBadge(
    text: String,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    contentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(7.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold
            ),
            color = contentColor,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
fun OemStatusBanner(
    state: OemVisualState,
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val (bg, accent, border) = oemStateColors(state)
    val titleColor = when (state) {
        OemVisualState.ERROR -> cs.onErrorContainer
        OemVisualState.ACTIVE -> cs.onSecondaryContainer
        OemVisualState.PENDING -> cs.onTertiaryContainer
        else -> cs.onSurface
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bg,
        border = BorderStroke(1.dp, border),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = titleColor
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                }
            }
        }
    }
}

data class OemSegmentItem<T>(
    val value: T,
    val label: String,
    val icon: ImageVector? = null,
    val accentColor: Color? = null,
    val onAccentColor: Color? = null,
    val hasBadgeDot: Boolean = false,
    val testTag: String
)

@Composable
fun <T> OemSegmentedRail(
    items: List<OemSegmentItem<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val isDark = LocalOemPalette.current.isDark
    val trackShape = RoundedCornerShape(28.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(trackShape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        cs.surfaceContainerLow,
                        cs.surface
                    )
                )
            )
            .border(1.dp, cs.outlineVariant.copy(alpha = if (isDark) 0.75f else 0.9f), trackShape)
            .padding(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items.forEach { item ->
                val isSelected = item.value == selected
                val activeBg = item.accentColor ?: cs.primary
                val activeFg = if (isDark) activeBg else (item.onAccentColor ?: cs.onPrimary)
                val interactionSource = remember { MutableInteractionSource() }
                val fg by animateColorAsState(
                    targetValue = if (isSelected) activeFg else cs.onSurfaceVariant,
                    label = "oem_seg_fg_${item.testTag}"
                )
                val pillShape = RoundedCornerShape(24.dp)

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                        .tactilePressScale(interactionSource, pressedScale = 0.96f)
                        .clip(pillShape)
                        .drawBehind {
                            if (isSelected) {
                                if (isDark) {
                                    drawRoundRect(
                                        brush = Brush.verticalGradient(
                                            colors = listOf(
                                                activeBg.copy(alpha = 0.22f),
                                                activeBg.copy(alpha = 0.10f)
                                            )
                                        ),
                                        cornerRadius = CornerRadius(24.dp.toPx())
                                    )
                                    drawLine(
                                        color = activeBg.copy(alpha = 0.55f),
                                        start = Offset(18.dp.toPx(), 1.dp.toPx()),
                                        end = Offset(size.width - 18.dp.toPx(), 1.dp.toPx()),
                                        strokeWidth = 1.dp.toPx()
                                    )
                                } else {
                                    drawRoundRect(
                                        brush = Brush.verticalGradient(
                                            colors = listOf(
                                                activeBg,
                                                activeBg.copy(alpha = 0.88f)
                                            )
                                        ),
                                        cornerRadius = CornerRadius(24.dp.toPx())
                                    )
                                    drawLine(
                                        color = Color.White.copy(alpha = 0.42f),
                                        start = Offset(18.dp.toPx(), 1.dp.toPx()),
                                        end = Offset(size.width - 18.dp.toPx(), 1.dp.toPx()),
                                        strokeWidth = 1.dp.toPx()
                                    )
                                }
                            }
                        }
                        .then(
                            if (isSelected && isDark) {
                                Modifier.border(1.dp, activeBg.copy(alpha = 0.55f), pillShape)
                            } else {
                                Modifier
                            }
                        )
                        .clickable(
                            interactionSource = interactionSource,
                            indication = ripple(color = activeBg),
                            role = Role.Tab,
                            onClick = { onSelect(item.value) }
                        )
                        .testTag(item.testTag),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (item.icon != null) {
                            Icon(
                                imageVector = item.icon,
                                contentDescription = null,
                                tint = fg,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                        }
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = fg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (item.hasBadgeDot) {
                            Spacer(modifier = Modifier.width(5.dp))
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (isSelected) activeFg else cs.error)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Shared prominent warning banner displayed across primary tabs whenever the active transport
 * is disconnected, reconnecting, or reporting a signal/connection error.
 */
@Composable
fun ConnectionAlertBanner(
    connectionState: ConnectionState,
    controlMode: ControlMode,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    cloudHardwareOnline: Boolean? = null,
    modifier: Modifier = Modifier
) {
    val isCloudHardwareOffline = controlMode == ControlMode.CLOUD &&
        connectionState is ConnectionState.Connected &&
        cloudHardwareOnline == false
    val visible = connectionState !is ConnectionState.Connected || isCloudHardwareOffline
    val cs = MaterialTheme.colorScheme
    val isDark = LocalOemPalette.current.isDark

    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(tween(220)) + fadeIn(tween(180)),
        exit = shrinkVertically(tween(180)) + fadeOut(tween(140)),
        modifier = modifier
    ) {
        val isConnecting = connectionState is ConnectionState.Connecting
        val isError = connectionState is ConnectionState.Error
        val accent = when {
            isCloudHardwareOffline -> cs.tertiary
            isError -> cs.error
            isConnecting -> cs.tertiary
            else -> cs.error
        }
        val bg = when {
            isCloudHardwareOffline -> cs.tertiaryContainer.copy(alpha = if (isDark) 0.56f else 0.78f)
            isError -> cs.errorContainer.copy(alpha = if (isDark) 0.55f else 0.72f)
            isConnecting -> cs.tertiaryContainer.copy(alpha = if (isDark) 0.52f else 0.70f)
            else -> cs.errorContainer.copy(alpha = if (isDark) 0.36f else 0.48f)
        }
        val onAccent = when {
            isCloudHardwareOffline -> cs.onTertiary
            isError -> cs.onError
            isConnecting -> cs.onTertiary
            else -> cs.onError
        }
        val title = when {
            isCloudHardwareOffline -> "Perangkat di Rumah Offline"
            connectionState is ConnectionState.Connecting -> if (controlMode == ControlMode.CLOUD) {
                "Menghubungkan ke Blynk…"
            } else {
                "Menghubungkan Bluetooth…"
            }
            connectionState is ConnectionState.Error -> if (controlMode == ControlMode.CLOUD) {
                "Koneksi Blynk Bermasalah"
            } else {
                "Sinyal Bluetooth Terputus"
            }
            else -> if (controlMode == ControlMode.CLOUD) {
                "Blynk Belum Terhubung"
            } else {
                "Bluetooth Tidak Terhubung"
            }
        }
        val subtitle = when {
            isCloudHardwareOffline -> "Server Blynk aktif, tetapi modul ESP32 tidak terhubung ke Wi-Fi/listrik."
            connectionState is ConnectionState.Connecting -> connectionState.detail.ifBlank { "Mohon tunggu sebentar." }
            connectionState is ConnectionState.Error -> connectionState.message
            else -> if (controlMode == ControlMode.CLOUD) {
                "Periksa kunci akses Blynk dan internet ponsel."
            } else {
                "Pastikan Bluetooth aktif dan Anda berada dekat alat."
            }
        }
        val icon = when {
            isCloudHardwareOffline -> Icons.Rounded.CloudOff
            isError -> Icons.Rounded.ErrorOutline
            isConnecting -> Icons.Rounded.Sync
            controlMode == ControlMode.CLOUD -> Icons.Rounded.CloudOff
            else -> Icons.Rounded.BluetoothDisabled
        }

        val pulse = rememberInfiniteTransition(label = "conn_alert_pulse")
        val pulseAlpha by pulse.animateFloat(
            initialValue = 1f,
            targetValue = 0.45f,
            animationSpec = infiniteRepeatable(
                animation = tween(700, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "conn_alert_alpha"
        )

        Surface(
            shape = RoundedCornerShape(18.dp),
            color = bg,
            border = BorderStroke(1.dp, accent.copy(alpha = if (isDark) 0.52f else 0.45f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("connection_alert_banner")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 10.dp, end = if (actionLabel != null && onAction != null) 6.dp else 10.dp, top = 4.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = accent.copy(alpha = 0.16f),
                    modifier = Modifier
                        .size(32.dp)
                        .alpha(if (isConnecting) pulseAlpha else 1f)
                ) {
                    if (isConnecting) {
                        Box(contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = accent,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    } else {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.padding(7.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = cs.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (!actionLabel.isNullOrBlank() && onAction != null && !isConnecting) {
                    val interaction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .height(48.dp)
                            .tactilePressScale(interaction, pressedScale = 0.94f)
                            .clip(CircleShape)
                            .background(accent)
                            .clickable(
                                interactionSource = interaction,
                                indication = ripple(color = onAccent),
                                role = Role.Button,
                                onClick = onAction
                            )
                            .padding(horizontal = 12.dp)
                            .testTag("connection_alert_action"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = actionLabel,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = onAccent,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun OemSectionHeader(
    icon: ImageVector,
    title: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = modifier.padding(horizontal = 4.dp, vertical = 2.dp),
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
