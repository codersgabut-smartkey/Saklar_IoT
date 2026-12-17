package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ControlMode
import com.example.viewmodel.SmartSwitchUiState

@Composable
fun ControlMasterDock(
    state: SmartSwitchUiState,
    onAllOn: () -> Unit,
    onAllOff: () -> Unit,
    onRebootRequest: () -> Unit,
    onWifiSetupRequest: () -> Unit,
    onSync: () -> Unit,
    onOpenScenes: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val isBlynk = state.controlMode == ControlMode.CLOUD
    val isBusy = state.isSequencing || state.isSystemActionRunning

    val modeAccent = if (isBlynk) cs.secondary else cs.primary
    val modeOnAccent = if (isBlynk) cs.onSecondary else cs.onPrimary
    val modeAccentContainer = if (isBlynk) cs.secondaryContainer else cs.primaryContainer
    val modeOnContainer = if (isBlynk) cs.onSecondaryContainer else cs.onPrimaryContainer

    val dockShape = if (isBlynk) RoundedCornerShape(22.dp) else RoundedCornerShape(16.dp)
    val btnShape = if (isBlynk) RoundedCornerShape(14.dp) else RoundedCornerShape(11.dp)

    val dockGradient = remember(isBlynk, cs.surfaceContainerHigh, cs.surface, modeAccent) {
        Brush.verticalGradient(
            colors = listOf(
                modeAccent.copy(alpha = 0.08f),
                cs.surfaceContainerHigh,
                cs.surface
            )
        )
    }
    val dockBorder = remember(isBlynk, modeAccent, cs.outlineVariant) {
        Brush.verticalGradient(
            colors = listOf(
                modeAccent.copy(alpha = 0.42f),
                cs.outlineVariant.copy(alpha = 0.42f)
            )
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(dockShape)
            .background(dockGradient)
            .border(1.dp, dockBorder, dockShape)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Compact Status Row: Active summary + 8 status LEDs + Preset + Sync
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = when {
                            state.isSystemActionRunning -> "Mengirim perintah…"
                            state.activeSceneLabel != null -> "Preset: ${state.activeSceneLabel}"
                            state.isSequencing -> "Memproses bertahap…"
                            else -> "${state.activeRelayCount} dari 8 Menyala"
                        },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (isBusy) modeAccent else cs.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        state.channels.forEach { ch ->
                            val ledColor by animateColorAsState(
                                targetValue = if (ch.isOn) modeAccent else cs.outline.copy(alpha = 0.42f),
                                label = "dock_led_${ch.index}"
                            )
                            Box(
                                modifier = Modifier
                                    .size(
                                        width = if (isBlynk) 7.dp else 10.dp,
                                        height = if (isBlynk) 7.dp else 4.5.dp
                                    )
                                    .clip(if (isBlynk) CircleShape else RoundedCornerShape(2.dp))
                                    .background(ledColor)
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Surface(
                        onClick = onOpenScenes,
                        shape = RoundedCornerShape(11.dp),
                        color = modeAccentContainer.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, modeAccent.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("open_scenes_sheet_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = modeAccent,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Preset",
                                style = MaterialTheme.typography.labelLarge,
                                color = modeOnContainer
                            )
                        }
                    }

                    IconButton(
                        onClick = onSync,
                        modifier = Modifier.testTag("sync_relays_button")
                    ) {
                        if (state.isSyncing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = modeAccent
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = stringResource(R.string.cd_sync_relays),
                                tint = modeAccent
                            )
                        }
                    }
                }
            }

            // Ultra-Compact Retail Action Rail: 4 clear, unambiguous master buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CompactDockButton(
                    label = "Semua ON",
                    icon = Icons.Rounded.Bolt,
                    containerColor = modeAccent,
                    contentColor = modeOnAccent,
                    borderColor = modeAccent,
                    shape = btnShape,
                    enabled = !isBusy,
                    onClick = onAllOn,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("all_on_button")
                )

                CompactDockButton(
                    label = "Semua OFF",
                    icon = Icons.Rounded.PowerSettingsNew,
                    containerColor = cs.surfaceVariant,
                    contentColor = cs.onSurface,
                    borderColor = cs.outlineVariant,
                    shape = btnShape,
                    enabled = !isBusy,
                    onClick = onAllOff,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("all_off_button")
                )

                CompactDockButton(
                    label = "Restart",
                    icon = Icons.Rounded.RestartAlt,
                    containerColor = cs.errorContainer.copy(alpha = 0.36f),
                    contentColor = cs.error,
                    borderColor = cs.error.copy(alpha = 0.42f),
                    shape = btnShape,
                    enabled = !isBusy,
                    onClick = onRebootRequest,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("reboot_esp32_button")
                )

                CompactDockButton(
                    label = "Atur WiFi",
                    icon = Icons.Rounded.Wifi,
                    containerColor = cs.surfaceContainerHigh,
                    contentColor = cs.onSurface,
                    borderColor = cs.outlineVariant,
                    shape = btnShape,
                    enabled = !isBusy,
                    onClick = onWifiSetupRequest,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("dock_wifi_setup_button")
                )
            }
        }
    }
}

@Composable
private fun CompactDockButton(
    label: String,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    borderColor: Color,
    shape: RoundedCornerShape,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = shape,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier.height(48.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
