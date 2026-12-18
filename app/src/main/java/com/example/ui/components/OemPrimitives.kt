package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalOemPalette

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
                        cs.surfaceContainer
                    )
                )
            )
            .border(1.dp, cs.outlineVariant, trackShape)
            .padding(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            items.forEach { item ->
                val isSelected = item.value == selected
                val activeBg = item.accentColor ?: cs.primary
                val activeFg = item.onAccentColor ?: cs.onPrimary
                val interactionSource = remember { MutableInteractionSource() }
                val fg by animateColorAsState(
                    targetValue = if (isSelected) activeFg else cs.onSurfaceVariant,
                    label = "oem_seg_fg_${item.testTag}"
                )
                val pillShape = RoundedCornerShape(24.dp)

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .tactilePressScale(interactionSource, pressedScale = 0.96f)
                        .clip(pillShape)
                        .drawBehind {
                            if (isSelected) {
                                drawRoundRect(
                                    brush = Brush.verticalGradient(
                                        colors = listOf(
                                            activeBg.copy(alpha = if (isDark) 0.96f else 1f),
                                            activeBg.copy(alpha = if (isDark) 0.78f else 0.88f)
                                        )
                                    ),
                                    cornerRadius = CornerRadius(24.dp.toPx())
                                )
                                drawLine(
                                    color = Color.White.copy(alpha = if (isDark) 0.30f else 0.42f),
                                    start = Offset(18.dp.toPx(), 1.dp.toPx()),
                                    end = Offset(size.width - 18.dp.toPx(), 1.dp.toPx()),
                                    strokeWidth = 1.dp.toPx()
                                )
                            }
                        }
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
