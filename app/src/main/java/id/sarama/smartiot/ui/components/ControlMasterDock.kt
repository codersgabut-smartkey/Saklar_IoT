package id.sarama.smartiot.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.sarama.smartiot.R
import id.sarama.smartiot.model.ControlMode
import id.sarama.smartiot.ui.theme.LocalOemPalette
import id.sarama.smartiot.viewmodel.SmartSwitchUiState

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

    // Gentle horizontal shake when user taps a locked master action
    val lockShakeX = remember { Animatable(0f) }
    LaunchedEffect(lockHintHighlighted) {
        if (lockHintHighlighted) {
            listOf(-8f, 8f, -5f, 5f, -2f, 0f).forEach { target ->
                lockShakeX.animateTo(target, animationSpec = tween(durationMillis = 45))
            }
        }
    }

    val lockInteraction = remember { MutableInteractionSource() }
    val lockBg by animateColorAsState(
        targetValue = when {
            lockHintHighlighted -> cs.tertiary
            safetyLocked -> cs.surfaceContainerHigh
            else -> modeAccent.copy(alpha = if (isDark) 0.22f else 0.14f)
        },
        animationSpec = tween(200),
        label = "dock_lock_bg"
    )
    val lockFg by animateColorAsState(
        targetValue = when {
            lockHintHighlighted -> cs.onTertiary
            safetyLocked -> cs.onSurfaceVariant
            else -> modeAccent
        },
        animationSpec = tween(200),
        label = "dock_lock_fg"
    )

    val statusLabel = when {
        lockHintHighlighted -> "Buka kunci dulu"
        isBusy -> "Menjalankan…"
        !state.isActiveTransportConnected -> "Offline"
        state.activeRelayCount == 0 -> "Semua mati"
        state.activeRelayCount == state.channels.size -> "Semua nyala"
        else -> "${state.activeRelayCount}/${state.channels.size} nyala"
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cs.surfaceContainerLow,
        border = BorderStroke(0.8.dp, cs.outlineVariant.copy(alpha = 0.45f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = statusLabel,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = if (lockHintHighlighted || isBusy) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = when {
                    lockHintHighlighted -> cs.tertiary
                    isBusy -> modeAccent
                    else -> cs.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Safety lock icon toggle (34dp)
                Box(
                    modifier = Modifier
                        .graphicsLayer { translationX = lockShakeX.value }
                        .size(34.dp)
                        .tactilePressScale(lockInteraction, pressedScale = 0.92f)
                        .clip(CircleShape)
                        .background(lockBg)
                        .clickable(
                            interactionSource = lockInteraction,
                            indication = ripple(color = lockFg),
                            role = Role.Switch,
                            onClick = onToggleSafetyLock
                        )
                        .testTag("safety_lock_toggle"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (safetyLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                        contentDescription = if (safetyLocked) {
                            "Buka kunci tombol utama"
                        } else {
                            "Kunci tombol utama"
                        },
                        tint = lockFg,
                        modifier = Modifier.size(15.dp)
                    )
                }

                MinimalMasterPill(
                    label = "Nyala",
                    icon = Icons.Rounded.Bolt,
                    activeBg = modeAccent.copy(alpha = if (isDark) 0.22f else 0.14f),
                    activeFg = modeAccent,
                    mutedBg = cs.surfaceContainerHigh.copy(alpha = 0.72f),
                    mutedFg = cs.onSurfaceVariant.copy(alpha = 0.65f),
                    safetyLocked = safetyLocked,
                    enabled = !isBusy,
                    onClick = if (safetyLocked) onLockedMasterAttempt else onAllOn,
                    modifier = Modifier.testTag("all_on_button")
                )

                MinimalMasterPill(
                    label = "Mati",
                    icon = Icons.Rounded.PowerSettingsNew,
                    activeBg = cs.errorContainer.copy(alpha = if (isDark) 0.85f else 0.90f),
                    activeFg = cs.onErrorContainer,
                    mutedBg = cs.surfaceContainerHigh.copy(alpha = 0.72f),
                    mutedFg = cs.onSurfaceVariant.copy(alpha = 0.65f),
                    safetyLocked = safetyLocked,
                    enabled = !isBusy,
                    onClick = if (safetyLocked) onLockedMasterAttempt else onAllOff,
                    modifier = Modifier.testTag("all_off_button")
                )

                // Sync button (34dp)
                val syncInteraction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .tactilePressScale(syncInteraction, pressedScale = 0.92f)
                        .clip(CircleShape)
                        .background(cs.surfaceContainerHigh)
                        .clickable(
                            interactionSource = syncInteraction,
                            indication = ripple(color = modeAccent),
                            enabled = !state.isSyncing,
                            role = Role.Button,
                            onClick = onSync
                        )
                        .testTag("sync_relays_button"),
                    contentAlignment = Alignment.Center
                ) {
                    if (state.isSyncing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 1.8.dp,
                            color = modeAccent
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = stringResource(R.string.cd_sync_relays),
                            tint = cs.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MinimalMasterPill(
    label: String,
    icon: ImageVector,
    activeBg: Color,
    activeFg: Color,
    mutedBg: Color,
    mutedFg: Color,
    safetyLocked: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val bg by animateColorAsState(
        targetValue = if (safetyLocked) mutedBg else activeBg,
        animationSpec = tween(200),
        label = "master_pill_bg_$label"
    )
    val fg by animateColorAsState(
        targetValue = if (safetyLocked) mutedFg else activeFg,
        animationSpec = tween(200),
        label = "master_pill_fg_$label"
    )

    Box(
        modifier = modifier
            .height(34.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .tactilePressScale(interactionSource, pressedScale = 0.94f)
            .clip(CircleShape)
            .background(bg)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = activeFg),
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = fg,
                maxLines = 1
            )
        }
    }
}
