package id.sarama.smartiot.ui.components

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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.sarama.smartiot.R
import kotlin.math.PI
import kotlin.math.sin
import id.sarama.smartiot.model.ChannelTimer
import id.sarama.smartiot.model.ControlMode
import id.sarama.smartiot.model.RelayChannel
import id.sarama.smartiot.model.RelayIconType
import id.sarama.smartiot.ui.theme.JetBrainsMonoFontFamily
import id.sarama.smartiot.ui.theme.LocalOemPalette

enum class RelayTileLayout {
    STANDARD,
    COMMAND_STRIP,
    NEON_HUD,
    MATRIX_PAD
}

@Composable
fun RelaySwitchTile(
    channel: RelayChannel,
    timer: ChannelTimer?,
    controlMode: ControlMode,
    enabled: Boolean,
    isPending: Boolean = false,
    isOffline: Boolean = false,
    layout: RelayTileLayout = RelayTileLayout.STANDARD,
    activeBreathePhase: Float = 0f,
    activeOrbitDeg: Float = 0f,
    onToggle: () -> Unit,
    onConfigure: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val isDark = LocalOemPalette.current.isDark
    val isOn = channel.isOn
    val isLiveOn = isOn && !isPending && !isOffline
    val staggeredOrbitDeg = (activeOrbitDeg + channel.index * 45f) % 360f
    val breatheFactor = if (isLiveOn) 0.72f + (activeBreathePhase * 0.28f) else 1f
    val iconKineticModifier = Modifier.graphicsLayer {
        if (isLiveOn) {
            val orbitRad = staggeredOrbitDeg * PI / 180.0
            val wave = sin(orbitRad).toFloat()
            val doubleWave = sin(orbitRad * 2.0).toFloat()
            when (channel.iconType) {
                RelayIconType.FAN -> {
                    rotationZ = (activeOrbitDeg * 2f) % 360f
                }
                RelayIconType.BULB,
                RelayIconType.CEILING_LIGHT,
                RelayIconType.OUTDOOR -> {
                    val s = 0.94f + (activeBreathePhase * 0.16f)
                    scaleX = s
                    scaleY = s
                    rotationZ = wave * 4f
                    alpha = 0.88f + (activeBreathePhase * 0.12f)
                }
                RelayIconType.AC -> {
                    val s = 0.97f + (activeBreathePhase * 0.06f)
                    scaleX = s
                    scaleY = s
                    translationX = wave * 1.5.dp.toPx()
                }
                RelayIconType.PUMP -> {
                    val s = 0.96f + (activeBreathePhase * 0.09f)
                    scaleX = s
                    scaleY = s
                    translationY = doubleWave * 1.2.dp.toPx()
                }
                RelayIconType.ROUTER -> {
                    val s = 0.95f + (activeBreathePhase * 0.11f)
                    scaleX = s
                    scaleY = s
                    alpha = 0.82f + (activeBreathePhase * 0.18f)
                }
                RelayIconType.GARAGE -> {
                    translationY = wave * 1.8.dp.toPx()
                    val s = 0.97f + (activeBreathePhase * 0.05f)
                    scaleX = s
                    scaleY = s
                }
                RelayIconType.TV -> {
                    val s = 0.97f + (activeBreathePhase * 0.07f)
                    scaleX = s
                    scaleY = s
                    alpha = 0.90f + (activeBreathePhase * 0.10f)
                }
                RelayIconType.OUTLET -> {
                    val s = 0.95f + (activeBreathePhase * 0.10f)
                    scaleX = s
                    scaleY = s
                    alpha = 0.86f + (activeBreathePhase * 0.14f)
                }
                RelayIconType.APPLIANCE -> {
                    val s = 0.97f + (activeBreathePhase * 0.06f)
                    scaleX = s
                    scaleY = s
                    rotationZ = doubleWave * 2.5f
                }
                RelayIconType.POWER -> {
                    val s = 0.94f + (activeBreathePhase * 0.12f)
                    scaleX = s
                    scaleY = s
                    alpha = 0.86f + (activeBreathePhase * 0.14f)
                }
            }
        }
    }
    val isBlynk = controlMode == ControlMode.CLOUD
    val isHudStyle = layout == RelayTileLayout.NEON_HUD || layout == RelayTileLayout.MATRIX_PAD
    val channelCode = remember(channel.index) { String.format("CH%02d", channel.channelNumber) }

    // Distinct per-device / per-channel LED signature (never 8 monotonous boxes)
    val signature = remember(channel.iconType, channel.index, isDark) {
        relayAccentFor(channel.iconType, channel.index, isDark)
    }
    val channelAccent = when {
        layout == RelayTileLayout.COMMAND_STRIP || isHudStyle -> if (isOn) cs.secondary else cs.primary
        else -> signature.accent
    }
    val onChannelAccent = when {
        layout == RelayTileLayout.COMMAND_STRIP || isHudStyle -> if (isOn) cs.onSecondary else cs.onPrimary
        else -> signature.onAccent
    }
    val channelTint = when {
        layout == RelayTileLayout.MATRIX_PAD -> cs.primaryContainer
        layout == RelayTileLayout.COMMAND_STRIP || layout == RelayTileLayout.NEON_HUD -> cs.primaryContainer
        else -> signature.surfaceTint
    }

    val tileShape = RoundedCornerShape(
        when (layout) {
            RelayTileLayout.COMMAND_STRIP -> 14.dp
            RelayTileLayout.NEON_HUD -> 16.dp
            RelayTileLayout.MATRIX_PAD -> 16.dp
            RelayTileLayout.STANDARD -> 22.dp
        }
    )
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
            isOn && !isOffline -> channelAccent.copy(alpha = if (isDark) 0.78f else 0.75f)
            isOn && isOffline -> channelAccent.copy(alpha = 0.40f)
            else -> cs.outlineVariant.copy(alpha = if (isDark) 0.58f else 0.78f)
        },
        label = "oem_tile_border_${channel.index}"
    )
    val borderWidth by animateDpAsState(
        targetValue = if (isOn || isPending) 1.4.dp else 1.dp,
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
            else -> channelAccent.copy(alpha = if (isDark) 0.22f else 0.20f)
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
        isOn -> channelAccent.copy(alpha = if (isDark) 0.75f else 0.45f)
        else -> Color.White.copy(alpha = if (isDark) 0.10f else 0.75f)
    }

    val bottomLipColor = if (isDark) {
        Color.Black.copy(alpha = 0.55f)
    } else {
        cs.outline.copy(alpha = 0.16f)
    }

    val haloColor = when {
        isPending -> cs.tertiary.copy(alpha = 0.30f * pendingAlpha)
        isOn -> signature.glow
        else -> channelAccent.copy(alpha = if (isDark) 0.04f else 0.03f)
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
                            channelTint.copy(alpha = if (isDark) 0.95f else 0.82f),
                            cs.surface
                        ),
                        start = Offset(0f, 0f),
                        end = Offset(size.width, size.height)
                    )
                    else -> Brush.verticalGradient(
                        colors = listOf(
                            if (isDark) cs.surfaceContainer else cs.surface,
                            if (isDark) cs.surface else cs.surfaceContainerLow
                        )
                    )
                }
                drawRect(brush = plateBrush)

                // Ambient backlit LED halo radiating from the circular power medallion (breathes gently when ON)
                val haloCenter = Offset(34.dp.toPx(), 34.dp.toPx())
                val haloRadius = size.maxDimension * (if (isLiveOn) 0.78f + (activeBreathePhase * 0.14f) else 0.82f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(haloColor.copy(alpha = haloColor.alpha * breatheFactor), Color.Transparent),
                        center = haloCenter,
                        radius = haloRadius
                    ),
                    center = haloCenter,
                    radius = haloRadius
                )
                if (isOn && isDark) {
                    // Subtle secondary EV cockpit floor-glow on the opposite corner
                    val ambientCenter = Offset(size.width * 0.85f, size.height * 0.85f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(channelAccent.copy(alpha = 0.08f + (activeBreathePhase * 0.07f)), Color.Transparent),
                            center = ambientCenter,
                            radius = size.maxDimension * 0.68f
                        ),
                        center = ambientCenter,
                        radius = size.maxDimension * 0.68f
                    )
                }

                // Tactile anodized top specular rim
                drawLine(
                    color = topBevelColor,
                    start = Offset(18.dp.toPx(), 1.dp.toPx()),
                    end = Offset(size.width - 18.dp.toPx(), 1.dp.toPx()),
                    strokeWidth = 1.2.dp.toPx()
                )

                // Bottom physical recessed lip
                drawLine(
                    color = bottomLipColor,
                    start = Offset(18.dp.toPx(), size.height - 1.dp.toPx()),
                    end = Offset(size.width - 18.dp.toPx(), size.height - 1.dp.toPx()),
                    strokeWidth = 1.5.dp.toPx()
                )

                // Left vertical channel signature spine or HUD corner brackets
                if (isHudStyle) {
                    val tick = 10.dp.toPx()
                    val inset = 5.dp.toPx()
                    val tickColor = if (isOn) {
                        cs.secondary.copy(alpha = 0.65f + (activeBreathePhase * 0.30f))
                    } else {
                        cs.outline.copy(alpha = 0.45f)
                    }
                    val tickW = 1.4.dp.toPx()
                    // Top-left
                    drawLine(tickColor, Offset(inset, inset), Offset(inset + tick, inset), tickW)
                    drawLine(tickColor, Offset(inset, inset), Offset(inset, inset + tick), tickW)
                    // Top-right
                    drawLine(tickColor, Offset(size.width - inset, inset), Offset(size.width - inset - tick, inset), tickW)
                    drawLine(tickColor, Offset(size.width - inset, inset), Offset(size.width - inset, inset + tick), tickW)
                    // Bottom-left
                    drawLine(tickColor, Offset(inset, size.height - inset), Offset(inset + tick, size.height - inset), tickW)
                    drawLine(tickColor, Offset(inset, size.height - inset), Offset(inset, size.height - inset - tick), tickW)
                    // Bottom-right
                    drawLine(tickColor, Offset(size.width - inset, size.height - inset), Offset(size.width - inset - tick, size.height - inset), tickW)
                    drawLine(tickColor, Offset(size.width - inset, size.height - inset), Offset(size.width - inset, size.height - inset - tick), tickW)
                } else {
                    val spineHeight = when {
                        layout == RelayTileLayout.COMMAND_STRIP -> if (isOn || isPending) size.height * 0.78f else size.height * 0.42f
                        isOn || isPending -> size.height * 0.56f
                        else -> size.height * 0.28f
                    }
                    val spineTop = (size.height - spineHeight) / 2f
                    drawRoundRect(
                        color = if (isPending) spineColor.copy(alpha = pendingAlpha) else spineColor.copy(alpha = if (isLiveOn) breatheFactor else 1f),
                        topLeft = Offset(0f, spineTop),
                        size = Size(if (layout == RelayTileLayout.COMMAND_STRIP) 4.dp.toPx() else 3.5.dp.toPx(), spineHeight),
                        cornerRadius = CornerRadius(3.dp.toPx())
                    )
                }
            }
            .border(
                width = if (isHudStyle && isOn) 1.5.dp else borderWidth,
                color = if (isHudStyle && isOn) cs.primary.copy(alpha = 0.55f) else borderColor.copy(alpha = if (isLiveOn) 0.55f else 1f),
                shape = tileShape
            )
            .drawWithContent {
                drawContent()
                if (isLiveOn) {
                    // Liquid rotating conic energy beam gliding along the stationary active switch border
                    val cornerPx = when (layout) {
                        RelayTileLayout.COMMAND_STRIP -> 14.dp.toPx()
                        RelayTileLayout.NEON_HUD,
                        RelayTileLayout.MATRIX_PAD -> 16.dp.toPx()
                        RelayTileLayout.STANDARD -> 22.dp.toPx()
                    }
                    val strokePx = if (isHudStyle) 2.dp.toPx() else 1.7.dp.toPx()
                    val halfStroke = strokePx / 2f
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val sweepColors = intArrayOf(
                        Color.Transparent.toArgb(),
                        Color.Transparent.toArgb(),
                        channelAccent.copy(alpha = 0.45f).toArgb(),
                        channelAccent.copy(alpha = 0.95f).toArgb(),
                        Color.White.copy(alpha = if (isDark) 0.85f else 0.65f).toArgb(),
                        Color.Transparent.toArgb()
                    )
                    val sweepStops = floatArrayOf(0.0f, 0.56f, 0.76f, 0.90f, 0.96f, 1.0f)
                    val shader = android.graphics.SweepGradient(cx, cy, sweepColors, sweepStops).apply {
                        val matrix = android.graphics.Matrix()
                        matrix.setRotate(staggeredOrbitDeg, cx, cy)
                        setLocalMatrix(matrix)
                    }
                    drawRoundRect(
                        brush = ShaderBrush(shader),
                        topLeft = Offset(halfStroke, halfStroke),
                        size = Size(size.width - strokePx, size.height - strokePx),
                        cornerRadius = CornerRadius(cornerPx, cornerPx),
                        style = Stroke(width = strokePx)
                    )
                }
            }
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = channelAccent),
                enabled = enabled,
                role = Role.Switch,
                onClick = onToggle
            )
            .testTag("relay_card_${channel.index}")
    ) {
        when (layout) {
            RelayTileLayout.COMMAND_STRIP -> {
                // Opsi 1: Cyber Deck 1-Column Command Strip
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 12.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                                text = channel.name,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = cs.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            OemMonoBadge(
                                text = channelCode,
                                containerColor = cs.surfaceContainerHigh.copy(alpha = 0.85f),
                                contentColor = if (isOn) cs.secondary else cs.onSurfaceVariant,
                                borderColor = if (isOn) cs.secondary.copy(alpha = 0.45f) else cs.outlineVariant
                            )
                        }
                        if (timer != null || isPending || isOffline) {
                            Text(
                                text = when {
                                    isPending -> "Proses…"
                                    timer != null -> "${if (timer.targetOn) "Nyala" else "Mati"} ${timer.formattedRemaining}"
                                    else -> "Terputus"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isPending || timer != null) cs.tertiary else cs.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }

                    Text(
                        text = if (isOn) "Nyala" else "Mati",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (isOn) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (isOn) cs.secondary else cs.onSurfaceVariant,
                        maxLines = 1
                    )

                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(
                                if (isOn) cs.primary.copy(alpha = 0.20f)
                                else cs.surfaceContainerHigh.copy(alpha = 0.7f)
                            )
                            .border(
                                width = if (isOn) 1.4.dp else 1.dp,
                                color = if (isOn) cs.primary else cs.outlineVariant,
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = relayIconFor(channel.iconType, active = isOn),
                            contentDescription = stringResource(R.string.cd_relay_icon),
                            tint = if (isOn) cs.secondary else cs.onSurfaceVariant,
                            modifier = Modifier
                                .size(18.dp)
                                .then(iconKineticModifier)
                        )
                    }

                    IconButton(
                        onClick = onConfigure,
                        modifier = Modifier
                            .size(32.dp)
                            .testTag("edit_relay_${channel.index}")
                    ) {
                        Icon(
                            imageVector = if (timer != null) Icons.Rounded.Timer else Icons.Outlined.Tune,
                            contentDescription = stringResource(R.string.cd_edit_channel),
                            tint = if (timer != null) cs.tertiary else cs.onSurfaceVariant.copy(alpha = 0.8f),
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    HardwareRockerIndicator(
                        isOn = isOn,
                        isPending = isPending,
                        pendingAlpha = pendingAlpha,
                        accent = cs.secondary,
                        onAccent = cs.onSecondary,
                        isDark = isDark
                    )
                }
            }

            RelayTileLayout.MATRIX_PAD -> {
                // Opsi 3: Cyber Matrix 4x2 Launchpad Square
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 6.dp, vertical = 7.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = channelCode,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = if (isOn) cs.onPrimaryContainer else cs.onSurfaceVariant,
                            maxLines = 1
                        )
                        IconButton(
                            onClick = onConfigure,
                            modifier = Modifier
                                .size(22.dp)
                                .testTag("edit_relay_${channel.index}")
                        ) {
                            Icon(
                                imageVector = if (timer != null) Icons.Rounded.Timer else Icons.Outlined.Tune,
                                contentDescription = stringResource(R.string.cd_edit_channel),
                                tint = if (timer != null) cs.tertiary else cs.onSurfaceVariant.copy(alpha = 0.78f),
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(
                                if (isOn) cs.secondary.copy(alpha = 0.14f + (activeBreathePhase * 0.12f))
                                else Color.Transparent
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = relayIconFor(channel.iconType, active = isOn),
                            contentDescription = stringResource(R.string.cd_relay_icon),
                            tint = when {
                                isPending -> cs.tertiary
                                isOn -> cs.secondary
                                else -> cs.onSurfaceVariant.copy(alpha = 0.72f)
                            },
                            modifier = Modifier
                                .size(26.dp)
                                .then(iconKineticModifier)
                        )
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        OemMonoBadge(
                            text = when {
                                isPending -> "..."
                                timer != null -> timer.formattedRemaining
                                isOn -> "AKTIF"
                                else -> "MATI"
                            },
                            containerColor = when {
                                isPending || timer != null -> cs.tertiaryContainer.copy(alpha = 0.85f)
                                isOn -> cs.secondary.copy(alpha = 0.22f)
                                else -> cs.surfaceContainerHigh.copy(alpha = 0.75f)
                            },
                            contentColor = when {
                                isPending || timer != null -> cs.tertiary
                                isOn -> cs.secondary
                                else -> cs.onSurfaceVariant
                            },
                            borderColor = when {
                                isOn -> cs.secondary.copy(alpha = 0.65f)
                                else -> cs.outlineVariant.copy(alpha = 0.6f)
                            }
                        )
                        Text(
                            text = channel.name,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (isOn) cs.onSurface else cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            RelayTileLayout.NEON_HUD,
            RelayTileLayout.STANDARD -> {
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
                            modifier = Modifier
                                .size(20.dp)
                                .then(iconKineticModifier)
                        )
                    }

                    if (layout == RelayTileLayout.NEON_HUD) {
                        OemMonoBadge(
                            text = channelCode,
                            containerColor = cs.surfaceContainerHigh.copy(alpha = 0.85f),
                            contentColor = if (isOn) cs.secondary else cs.onSurfaceVariant,
                            borderColor = if (isOn) cs.secondary.copy(alpha = 0.5f) else cs.outlineVariant
                        )
                    } else {
                        Text(
                            text = if (isBlynk) "Blynk" else "BT",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = if (isOn) channelAccent else cs.onSurfaceVariant.copy(alpha = 0.8f),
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
