package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ChannelTimer
import com.example.model.ControlMode
import com.example.model.RelayChannel
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalOemPalette

@Composable
fun RelaySwitchTile(
    channel: RelayChannel,
    timer: ChannelTimer?,
    controlMode: ControlMode,
    enabled: Boolean,
    isPending: Boolean = false,
    isOffline: Boolean = false,
    onToggle: () -> Unit,
    onConfigure: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val isDark = LocalOemPalette.current.isDark
    val isOn = channel.isOn
    val isBlynk = controlMode == ControlMode.CLOUD

    // Distinct per-device / per-channel LED signature (never 8 monotonous boxes)
    val signature = remember(channel.iconType, channel.index, isDark) {
        relayAccentFor(channel.iconType, channel.index, isDark)
    }
    val channelAccent = signature.accent
    val onChannelAccent = signature.onAccent
    val channelTint = signature.surfaceTint

    val tileShape = RoundedCornerShape(22.dp)
    val interactionSource = remember { MutableInteractionSource() }

    val pendingPulse = rememberInfiniteTransition(label = "tile_pending_${channel.index}")
    val pendingAlpha by pendingPulse.animateFloat(
        initialValue = 1f,
        targetValue = 0.35f,
        animationSpec = infiniteRepeatable(
            animation = tween(480, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "tile_pending_alpha_${channel.index}"
    )

    val borderColor by animateColorAsState(
        targetValue = when {
            isPending -> cs.tertiary
            isOn && !isOffline -> channelAccent.copy(alpha = if (isDark) 0.85f else 0.78f)
            isOn && isOffline -> channelAccent.copy(alpha = 0.45f)
            else -> cs.outlineVariant.copy(alpha = if (isDark) 0.9f else 0.85f)
        },
        label = "oem_tile_border_${channel.index}"
    )
    val borderWidth by animateDpAsState(
        targetValue = if (isOn || isPending) 1.6.dp else 1.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "oem_tile_bw_${channel.index}"
    )
    val medallionBgTop by animateColorAsState(
        targetValue = when {
            isPending -> cs.tertiaryContainer
            isOn -> channelAccent
            else -> if (isDark) cs.surfaceContainerHighest else cs.surfaceContainerLow
        },
        label = "oem_med_top_${channel.index}"
    )
    val medallionBgBottom by animateColorAsState(
        targetValue = when {
            isPending -> cs.tertiary.copy(alpha = 0.35f)
            isOn -> channelAccent.copy(alpha = if (isDark) 0.78f else 0.88f)
            else -> if (isDark) cs.surfaceContainerLow else cs.surfaceContainer
        },
        label = "oem_med_bot_${channel.index}"
    )
    val medallionFg by animateColorAsState(
        targetValue = when {
            isPending -> cs.tertiary
            isOn -> onChannelAccent
            else -> channelAccent.copy(alpha = if (isDark) 0.88f else 0.85f)
        },
        label = "oem_med_fg_${channel.index}"
    )
    val spineColor by animateColorAsState(
        targetValue = when {
            isPending -> cs.tertiary
            isOn -> channelAccent
            else -> channelAccent.copy(alpha = if (isDark) 0.28f else 0.24f)
        },
        label = "oem_spine_${channel.index}"
    )

    val tileAlpha = when {
        !enabled -> 0.54f
        isOffline -> 0.82f
        else -> 1f
    }

    val topBevelColor = when {
        isPending -> cs.tertiary.copy(alpha = 0.55f)
        isOn -> channelAccent.copy(alpha = if (isDark) 0.65f else 0.45f)
        else -> Color.White.copy(alpha = if (isDark) 0.08f else 0.75f)
    }

    val bottomLipColor = if (isDark) {
        Color.Black.copy(alpha = 0.45f)
    } else {
        cs.outline.copy(alpha = 0.16f)
    }

    val haloColor = when {
        isPending -> cs.tertiary.copy(alpha = 0.28f * pendingAlpha)
        isOn -> signature.glow
        else -> channelAccent.copy(alpha = if (isDark) 0.05f else 0.04f)
    }

    Box(
        modifier = modifier
            .alpha(tileAlpha)
            .tactilePressScale(interactionSource, pressedScale = 0.955f)
            .clip(tileShape)
            .drawBehind {
                // Sculpted switch face plate gradient
                val plateBrush = when {
                    isPending -> Brush.verticalGradient(
                        colors = listOf(cs.tertiaryContainer.copy(alpha = 0.42f), cs.surface)
                    )
                    isOn -> Brush.linearGradient(
                        colors = listOf(
                            channelTint.copy(alpha = if (isDark) 0.92f else 0.82f),
                            cs.surface
                        ),
                        start = Offset(0f, 0f),
                        end = Offset(size.width, size.height)
                    )
                    else -> Brush.verticalGradient(
                        colors = listOf(
                            if (isDark) cs.surfaceContainer else cs.surface,
                            if (isDark) cs.surfaceContainerLow else cs.surfaceContainerLow
                        )
                    )
                }
                drawRect(brush = plateBrush)

                // Ambient backlit LED halo radiating from the circular power medallion
                val haloCenter = Offset(34.dp.toPx(), 34.dp.toPx())
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(haloColor, Color.Transparent),
                        center = haloCenter,
                        radius = size.maxDimension * 0.72f
                    ),
                    center = haloCenter,
                    radius = size.maxDimension * 0.72f
                )

                // Tactile anodized top specular rim
                drawLine(
                    color = topBevelColor,
                    start = Offset(20.dp.toPx(), 1.dp.toPx()),
                    end = Offset(size.width - 20.dp.toPx(), 1.dp.toPx()),
                    strokeWidth = 1.2.dp.toPx()
                )

                // Bottom physical recessed lip
                drawLine(
                    color = bottomLipColor,
                    start = Offset(18.dp.toPx(), size.height - 1.dp.toPx()),
                    end = Offset(size.width - 18.dp.toPx(), size.height - 1.dp.toPx()),
                    strokeWidth = 1.5.dp.toPx()
                )

                // Left vertical channel signature spine
                val spineHeight = if (isOn || isPending) size.height * 0.56f else size.height * 0.28f
                val spineTop = (size.height - spineHeight) / 2f
                drawRoundRect(
                    color = if (isPending) spineColor.copy(alpha = pendingAlpha) else spineColor,
                    topLeft = Offset(0f, spineTop),
                    size = Size(3.5.dp.toPx(), spineHeight),
                    cornerRadius = CornerRadius(3.dp.toPx())
                )
            }
            .border(borderWidth, borderColor, tileShape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = channelAccent),
                enabled = enabled,
                role = Role.Switch,
                onClick = onToggle
            )
            .testTag("relay_card_${channel.index}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 10.dp, end = 2.dp, top = 6.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Row: Sculpted Circular Power Dome + Channel/Protocol Tag + 48dp Configure/Timer Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    // Circular machined power dome with concentric bezel
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(medallionBgTop, medallionBgBottom)
                                )
                            )
                            .border(
                                width = if (isOn || isPending) 1.5.dp else 1.dp,
                                color = when {
                                    isPending -> cs.tertiary.copy(alpha = pendingAlpha)
                                    isOn -> Color.White.copy(alpha = if (isDark) 0.35f else 0.55f)
                                    else -> channelAccent.copy(alpha = if (isDark) 0.34f else 0.28f)
                                },
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = relayIconFor(channel.iconType, active = isOn),
                            contentDescription = stringResource(R.string.cd_relay_icon),
                            tint = medallionFg,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(
                                        if (isOn) channelAccent.copy(alpha = 0.18f)
                                        else channelAccent.copy(alpha = if (isDark) 0.10f else 0.08f)
                                    )
                                    .border(
                                        1.dp,
                                        channelAccent.copy(alpha = if (isOn) 0.48f else 0.22f),
                                        RoundedCornerShape(6.dp)
                                    )
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    text = "S${channel.channelNumber}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = if (isOn) channelAccent else channelAccent.copy(alpha = 0.85f),
                                    maxLines = 1
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(cs.surfaceContainerHigh.copy(alpha = if (isDark) 0.72f else 0.85f))
                                    .border(
                                        0.75.dp,
                                        cs.outlineVariant.copy(alpha = 0.7f),
                                        RoundedCornerShape(6.dp)
                                    )
                                    .padding(horizontal = 4.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    text = channel.room.label.replace("Grup ", "G"),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.SemiBold
                                    ),
                                    color = cs.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                        Text(
                            text = if (isBlynk) "Blynk ${channel.virtualPinLabel}" else "BT ${channel.btOnChar}/${channel.btOffChar}",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = cs.onSurfaceVariant.copy(alpha = 0.82f),
                            maxLines = 1
                        )
                    }
                }

                IconButton(
                    onClick = onConfigure,
                    modifier = Modifier.testTag("edit_relay_${channel.index}")
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(
                                if (timer != null) cs.tertiaryContainer.copy(alpha = 0.85f)
                                else cs.surfaceContainerHigh.copy(alpha = if (isDark) 0.7f else 0.8f)
                            )
                            .border(
                                1.dp,
                                if (timer != null) cs.tertiary.copy(alpha = 0.6f)
                                else cs.outlineVariant.copy(alpha = 0.6f),
                                CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (timer != null) Icons.Rounded.Timer else Icons.Outlined.Tune,
                            contentDescription = stringResource(R.string.cd_edit_channel),
                            tint = if (timer != null) cs.tertiary else cs.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // Bottom Row: Channel Title + Live State + Animated Hardware Toggle Rocker
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = channel.name,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = cs.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .alpha(if (isPending) pendingAlpha else 1f)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        isPending || timer != null -> cs.tertiary
                                        isOffline -> cs.onSurfaceVariant.copy(alpha = 0.55f)
                                        isOn -> channelAccent
                                        else -> cs.outline
                                    }
                                )
                        )
                        Text(
                            text = when {
                                isPending -> "Proses…"
                                timer != null -> "${if (timer.targetOn) "Nyala" else "Mati"} ${timer.formattedRemaining}"
                                isOffline -> "Terputus"
                                isOn -> "Nyala"
                                else -> "Mati"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (isOn || isPending) FontWeight.SemiBold else FontWeight.Medium
                            ),
                            color = when {
                                isPending || timer != null -> cs.tertiary
                                isOffline -> cs.onSurfaceVariant
                                isOn -> channelAccent
                                else -> cs.onSurfaceVariant
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                // Tactile sliding hardware rocker actuator
                HardwareRockerIndicator(
                    isOn = isOn,
                    isPending = isPending,
                    pendingAlpha = pendingAlpha,
                    accent = channelAccent,
                    onAccent = onChannelAccent,
                    isDark = isDark
                )
            }
        }
    }
}

@Composable
private fun HardwareRockerIndicator(
    isOn: Boolean,
    isPending: Boolean,
    pendingAlpha: Float,
    accent: Color,
    onAccent: Color,
    isDark: Boolean
) {
    val cs = MaterialTheme.colorScheme
    val trackWidth = 46.dp
    val trackHeight = 26.dp
    val thumbSize = 20.dp

    val thumbOffset by animateDpAsState(
        targetValue = if (isOn) trackWidth - thumbSize - 3.dp else 3.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "rocker_thumb_offset"
    )
    val trackBg by animateColorAsState(
        targetValue = when {
            isPending -> cs.tertiaryContainer
            isOn -> accent.copy(alpha = if (isDark) 0.30f else 0.24f)
            else -> if (isDark) cs.surfaceContainerLowest else cs.surfaceContainerHigh
        },
        label = "rocker_track_bg"
    )
    val trackBorder by animateColorAsState(
        targetValue = when {
            isPending -> cs.tertiary
            isOn -> accent.copy(alpha = 0.85f)
            else -> cs.outlineVariant
        },
        label = "rocker_track_border"
    )
    val thumbBg by animateColorAsState(
        targetValue = when {
            isPending -> cs.tertiary
            isOn -> accent
            else -> if (isDark) cs.surfaceContainerHighest else cs.surface
        },
        label = "rocker_thumb_bg"
    )

    Box(
        modifier = Modifier
            .size(width = trackWidth, height = trackHeight)
            .clip(CircleShape)
            .background(trackBg)
            .border(1.2.dp, trackBorder, CircleShape)
    ) {
        // Subtle I / O engraved markings on the recessed slot
        if (isOn) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 8.dp)
                    .size(width = 2.dp, height = 8.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.85f))
            )
        } else {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 7.dp)
                    .size(7.dp)
                    .border(1.2.dp, cs.onSurfaceVariant.copy(alpha = 0.45f), CircleShape)
            )
        }

        // Sliding tactile circular actuator thumb
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .offset(x = thumbOffset)
                .size(thumbSize)
                .alpha(if (isPending) pendingAlpha else 1f)
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            thumbBg,
                            thumbBg.copy(alpha = if (isOn) 0.82f else 0.92f)
                        )
                    )
                )
                .border(
                    width = 1.dp,
                    color = if (isOn || isPending) {
                        Color.White.copy(alpha = 0.45f)
                    } else {
                        cs.outline.copy(alpha = 0.45f)
                    },
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            // Luminous center LED dot inside the actuator thumb
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            isPending -> cs.onTertiary
                            isOn -> onAccent.copy(alpha = 0.9f)
                            else -> cs.onSurfaceVariant.copy(alpha = 0.4f)
                        }
                    )
            )
        }
    }
}
