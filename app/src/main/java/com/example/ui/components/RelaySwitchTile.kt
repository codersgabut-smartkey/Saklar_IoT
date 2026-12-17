package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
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

@Composable
fun RelaySwitchTile(
    channel: RelayChannel,
    timer: ChannelTimer?,
    controlMode: ControlMode,
    enabled: Boolean,
    onToggle: () -> Unit,
    onConfigure: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val isOn = channel.isOn
    val isBlynk = controlMode == ControlMode.CLOUD

    val activeColor = if (isBlynk) cs.secondary else cs.primary
    val onActiveColor = if (isBlynk) cs.onSecondary else cs.onPrimary
    val activeContainer = if (isBlynk) cs.secondaryContainer else cs.primaryContainer
    val tileShape = if (isBlynk) RoundedCornerShape(22.dp) else RoundedCornerShape(16.dp)

    val tileBorderColor by animateColorAsState(
        targetValue = if (isOn) activeColor.copy(alpha = 0.85f) else cs.outlineVariant.copy(alpha = 0.65f),
        label = "lux_border_${channel.index}"
    )
    val borderWidth by animateDpAsState(
        targetValue = if (isOn) 1.5.dp else 1.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "lux_bw_${channel.index}"
    )
    val medallionBg by animateColorAsState(
        targetValue = if (isOn) activeColor else cs.surfaceContainerHigh,
        label = "lux_med_bg_${channel.index}"
    )
    val medallionFg by animateColorAsState(
        targetValue = if (isOn) onActiveColor else cs.onSurfaceVariant,
        label = "lux_med_fg_${channel.index}"
    )
    val indicatorColor by animateColorAsState(
        targetValue = if (isOn) activeColor else cs.outline.copy(alpha = 0.35f),
        label = "lux_ledbar_${channel.index}"
    )

    val tileBrush = remember(isOn, isBlynk, activeColor, activeContainer, cs.surfaceContainer, cs.surface) {
        if (isOn) {
            Brush.linearGradient(
                colors = listOf(
                    activeColor.copy(alpha = 0.22f),
                    activeContainer.copy(alpha = 0.62f),
                    cs.surface
                )
            )
        } else {
            Brush.verticalGradient(
                colors = listOf(
                    cs.surfaceContainer,
                    cs.surface
                )
            )
        }
    }

    Box(
        modifier = modifier
            .clip(tileShape)
            .background(tileBrush)
            .border(borderWidth, tileBorderColor, tileShape)
            .clickable(
                enabled = enabled,
                role = Role.Switch,
                onClick = onToggle
            )
            .testTag("relay_card_${channel.index}")
    ) {
        if (isBlynk) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 5.dp)
                    .size(width = 3.5.dp, height = 34.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(indicatorColor)
            )
        } else {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 6.dp)
                    .size(width = 28.dp, height = 3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(indicatorColor)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = if (isBlynk) 14.dp else 12.dp,
                    end = 4.dp,
                    top = 8.dp,
                    bottom = 10.dp
                ),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val medallionShape = if (isBlynk) RoundedCornerShape(12.dp) else CircleShape
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(medallionShape)
                        .background(medallionBg)
                        .border(
                            1.dp,
                            if (isOn) onActiveColor.copy(alpha = 0.22f) else cs.outline.copy(alpha = 0.35f),
                            medallionShape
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

                IconButton(
                    onClick = onConfigure,
                    modifier = Modifier.testTag("edit_relay_${channel.index}")
                ) {
                    Icon(
                        imageVector = if (timer != null) Icons.Rounded.Timer else Icons.Outlined.Tune,
                        contentDescription = stringResource(R.string.cd_edit_channel),
                        tint = if (timer != null) cs.tertiary else cs.onSurfaceVariant.copy(alpha = 0.72f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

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
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = cs.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = when {
                            timer != null -> "${if (timer.targetOn) "Auto-ON" else "Auto-OFF"} • ${timer.formattedRemaining}"
                            isOn -> "Menyala"
                            else -> "Mati"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = when {
                            timer != null -> cs.tertiary
                            isOn -> activeColor
                            else -> cs.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))

                if (isBlynk) {
                    Box(
                        modifier = Modifier
                            .size(width = 38.dp, height = 22.dp)
                            .clip(CircleShape)
                            .background(if (isOn) activeColor else cs.surfaceContainerHigh)
                            .border(
                                1.dp,
                                if (isOn) activeColor else cs.outline.copy(alpha = 0.5f),
                                CircleShape
                            )
                            .padding(3.dp),
                        contentAlignment = if (isOn) Alignment.CenterEnd else Alignment.CenterStart
                    ) {
                        Box(
                            modifier = Modifier
                                .size(16.dp)
                                .clip(CircleShape)
                                .background(if (isOn) onActiveColor else cs.onSurfaceVariant)
                        )
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isOn) activeColor else cs.surfaceContainerHigh
                    ) {
                        Text(
                            text = if (isOn) "ON" else "OFF",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = if (isOn) onActiveColor else cs.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }
    }
}
