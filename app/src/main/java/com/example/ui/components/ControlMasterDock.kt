package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ControlMode
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalOemPalette
import com.example.viewmodel.SmartSwitchUiState

@Composable
fun ControlMasterDock(
    state: SmartSwitchUiState,
    safetyLocked: Boolean,
    lockHintHighlighted: Boolean,
    onToggleSafetyLock: () -> Unit,
    onLockedMasterAttempt: () -> Unit,
    onAllOn: () -> Unit,
    onAllOff: () -> Unit,
    onSync: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val isDark = LocalOemPalette.current.isDark
    val isBlynk = state.controlMode == ControlMode.CLOUD
    val isBusy = state.isSequencing || state.isSystemActionRunning
    val modeAccent = if (isBlynk) cs.secondary else cs.primary
    val modeOnAccent = if (isBlynk) cs.onSecondary else cs.onPrimary

    // Tactile horizontal shake when user taps a locked master switch
    val lockShakeX = remember { Animatable(0f) }
    LaunchedEffect(lockHintHighlighted) {
        if (lockHintHighlighted) {
            listOf(-10f, 10f, -7f, 7f, -4f, 0f).forEach { target ->
                lockShakeX.animateTo(target, animationSpec = tween(durationMillis = 48))
            }
        }
    }

    val lockInteraction = remember { MutableInteractionSource() }
    val lockBg by animateColorAsState(
        targetValue = when {
            lockHintHighlighted -> cs.tertiary
            safetyLocked -> cs.tertiaryContainer.copy(alpha = if (isDark) 0.88f else 0.95f)
            else -> cs.secondaryContainer.copy(alpha = if (isDark) 0.72f else 0.85f)
        },
        label = "oem_lock_bg"
    )
    val lockFg by animateColorAsState(
        targetValue = when {
            lockHintHighlighted -> cs.onTertiary
            safetyLocked -> cs.tertiary
            else -> cs.secondary
        },
        label = "oem_lock_fg"
    )
    val lockBorder by animateColorAsState(
        targetValue = if (safetyLocked || lockHintHighlighted) {
            cs.tertiary.copy(alpha = 0.82f)
        } else {
            cs.secondary.copy(alpha = 0.65f)
        },
        label = "oem_lock_border"
    )

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = cs.surface,
        border = BorderStroke(1.dp, modeAccent.copy(alpha = if (isDark) 0.35f else 0.28f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            // Compact Transport Distinction Strip (BT/BLE Lokal vs Blynk Cloud Internet)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(modeAccent.copy(alpha = if (isDark) 0.13f else 0.10f))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (isBlynk) Icons.Rounded.Cloud else Icons.Rounded.Bluetooth,
                        contentDescription = null,
                        tint = modeAccent,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = if (isBlynk) {
                            "Mode Blynk Cloud • Kontrol jarak jauh (Internet)"
                        } else {
                            "Mode Bluetooth / BLE • Kontrol jarak dekat (Tanpa internet)"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = modeAccent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Telemetry Strip: X/8 nyala + 8-LED spectrum + Kunci Pengaman + Sinkron
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        modeAccent.copy(alpha = if (isDark) 0.22f else 0.16f),
                                        modeAccent.copy(alpha = if (isDark) 0.08f else 0.06f)
                                    )
                                )
                            )
                            .border(1.dp, modeAccent.copy(alpha = 0.42f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                    ) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = "${state.activeRelayCount}",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = modeAccent
                            )
                            Text(
                                text = "/8",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = cs.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 2.dp)
                            )
                        }
                    }

                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = when {
                                lockHintHighlighted -> "Buka Kunci Pengaman dulu"
                                state.isSystemActionRunning -> "Perintah sistem berjalan…"
                                state.activeSceneLabel != null -> "Skenario: ${state.activeSceneLabel}"
                                state.isSequencing -> "Menjalankan berurutan…"
                                !state.isActiveTransportConnected -> "Belum Terhubung"
                                state.activeRelayCount == 0 -> "Semua Saklar Mati"
                                state.activeRelayCount == 8 -> "Semua Saklar Nyala"
                                else -> "${state.activeRelayCount} Saklar Menyala"
                            },
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = when {
                                lockHintHighlighted -> cs.tertiary
                                isBusy -> modeAccent
                                else -> cs.onSurface
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            state.channels.forEach { ch ->
                                val chAccent = remember(ch.iconType, ch.index, isDark) {
                                    relayAccentFor(ch.iconType, ch.index, isDark).accent
                                }
                                val ledColor by animateColorAsState(
                                    targetValue = if (ch.isOn) chAccent else cs.outlineVariant.copy(alpha = 0.7f),
                                    label = "dock_led_${ch.index}"
                                )
                                Box(
                                    modifier = Modifier
                                        .size(width = 11.dp, height = 4.dp)
                                        .clip(CircleShape)
                                        .background(ledColor)
                                )
                            }
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    // Sculpted Capsule Safety Lock Toggle with shake feedback
                    Box(
                        modifier = Modifier
                            .graphicsLayer { translationX = lockShakeX.value }
                            .tactilePressScale(lockInteraction, pressedScale = 0.94f)
                            .height(48.dp)
                            .clip(CircleShape)
                            .background(lockBg)
                            .border(1.2.dp, lockBorder, CircleShape)
                            .clickable(
                                interactionSource = lockInteraction,
                                indication = ripple(color = lockFg),
                                role = Role.Switch,
                                onClick = onToggleSafetyLock
                            )
                            .padding(start = 5.dp, end = 10.dp)
                            .testTag("safety_lock_toggle"),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (lockHintHighlighted) cs.onTertiary.copy(alpha = 0.18f)
                                        else lockFg.copy(alpha = 0.16f)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (safetyLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                                    contentDescription = if (safetyLocked) {
                                        "Buka kunci tombol master"
                                    } else {
                                        "Kunci tombol master"
                                    },
                                    tint = lockFg,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                            Text(
                                text = if (safetyLocked) "Terkunci" else "Terbuka",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = lockFg,
                                maxLines = 1
                            )
                        }
                    }

                    IconButton(
                        onClick = onSync,
                        modifier = Modifier.testTag("sync_relays_button")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(cs.surfaceContainerHigh)
                                .border(1.dp, cs.outlineVariant, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            if (state.isSyncing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = modeAccent
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = stringResource(R.string.cd_sync_relays),
                                    tint = cs.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))

            // Distinct Industrial Master Switchgear: Nyalakan Semua (Z/V9) vs Matikan Semua (z/V10)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MasterSwitchgearButton(
                    label = "Nyalakan Semua",
                    codeBadge = if (isBlynk) "V9" else "Z",
                    icon = Icons.Rounded.Bolt,
                    accentColor = modeAccent,
                    onAccentColor = modeOnAccent,
                    isEnergize = true,
                    safetyLocked = safetyLocked,
                    enabled = !isBusy,
                    isDark = isDark,
                    onClick = if (safetyLocked) onLockedMasterAttempt else onAllOn,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("all_on_button")
                )

                MasterSwitchgearButton(
                    label = "Matikan Semua",
                    codeBadge = if (isBlynk) "V10" else "z",
                    icon = Icons.Rounded.PowerSettingsNew,
                    accentColor = cs.error,
                    onAccentColor = cs.onError,
                    isEnergize = false,
                    safetyLocked = safetyLocked,
                    enabled = !isBusy,
                    isDark = isDark,
                    onClick = if (safetyLocked) onLockedMasterAttempt else onAllOff,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("all_off_button")
                )
            }
        }
    }
}

@Composable
private fun MasterSwitchgearButton(
    label: String,
    codeBadge: String,
    icon: ImageVector,
    accentColor: Color,
    onAccentColor: Color,
    isEnergize: Boolean,
    safetyLocked: Boolean,
    enabled: Boolean,
    isDark: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(14.dp)

    val topBg by animateColorAsState(
        targetValue = when {
            isEnergize && !safetyLocked -> accentColor
            isEnergize && safetyLocked -> accentColor.copy(alpha = if (isDark) 0.22f else 0.16f)
            !isEnergize && !safetyLocked -> if (isDark) cs.errorContainer.copy(alpha = 0.92f) else cs.errorContainer
            else -> cs.errorContainer.copy(alpha = if (isDark) 0.42f else 0.55f)
        },
        label = "master_top_bg_$codeBadge"
    )
    val botBg by animateColorAsState(
        targetValue = when {
            isEnergize && !safetyLocked -> accentColor.copy(alpha = if (isDark) 0.78f else 0.88f)
            isEnergize && safetyLocked -> cs.surfaceContainer
            !isEnergize && !safetyLocked -> if (isDark) Color(0xFF280A12) else Color(0xFFF9CDD6)
            else -> cs.surfaceContainer
        },
        label = "master_bot_bg_$codeBadge"
    )
    val contentFg by animateColorAsState(
        targetValue = when {
            isEnergize && !safetyLocked -> onAccentColor
            isEnergize && safetyLocked -> accentColor
            !isEnergize && !safetyLocked -> cs.onErrorContainer
            else -> cs.error.copy(alpha = 0.85f)
        },
        label = "master_fg_$codeBadge"
    )
    val borderColor by animateColorAsState(
        targetValue = if (!safetyLocked) accentColor.copy(alpha = 0.85f) else accentColor.copy(alpha = 0.38f),
        label = "master_border_$codeBadge"
    )
    val medallionBg = when {
        isEnergize && !safetyLocked -> onAccentColor.copy(alpha = 0.18f)
        !isEnergize && !safetyLocked -> accentColor.copy(alpha = if (isDark) 0.30f else 0.18f)
        else -> accentColor.copy(alpha = 0.16f)
    }

    Box(
        modifier = modifier
            .height(48.dp)
            .alpha(if (!enabled) 0.48f else 1f)
            .tactilePressScale(interactionSource, pressedScale = 0.96f)
            .clip(shape)
            .drawBehind {
                drawRect(
                    brush = Brush.verticalGradient(colors = listOf(topBg, botBg))
                )
                drawLine(
                    color = Color.White.copy(
                        alpha = if (!safetyLocked) (if (isDark) 0.32f else 0.52f) else 0.12f
                    ),
                    start = Offset(12.dp.toPx(), 1.dp.toPx()),
                    end = Offset(size.width - 12.dp.toPx(), 1.dp.toPx()),
                    strokeWidth = 1.dp.toPx()
                )
                drawLine(
                    color = Color.Black.copy(alpha = if (isDark) 0.38f else 0.14f),
                    start = Offset(10.dp.toPx(), size.height - 1.dp.toPx()),
                    end = Offset(size.width - 10.dp.toPx(), size.height - 1.dp.toPx()),
                    strokeWidth = 1.5.dp.toPx()
                )
            }
            .border(if (!safetyLocked) 1.3.dp else 1.dp, borderColor, shape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = accentColor),
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(medallionBg)
                        .border(1.dp, contentFg.copy(alpha = 0.25f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (safetyLocked) Icons.Rounded.Lock else icon,
                        contentDescription = null,
                        tint = contentFg,
                        modifier = Modifier.size(15.dp)
                    )
                }

                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    color = contentFg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(3.dp))

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(contentFg.copy(alpha = 0.14f))
                    .border(1.dp, contentFg.copy(alpha = 0.24f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 5.dp, vertical = 1.dp)
            ) {
                Text(
                    text = codeBadge,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = contentFg,
                    maxLines = 1
                )
            }
        }
    }
}
