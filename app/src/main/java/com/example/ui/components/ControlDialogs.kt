package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ChannelTimer
import com.example.model.FirmwareSpec
import com.example.model.RelayChannel
import com.example.model.RelayIconType
import com.example.model.RelayRoom
import com.example.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.delay

@Composable
fun ConfirmActionDialog(
    title: String,
    message: String,
    icon: ImageVector,
    accentColor: Color,
    onConfirmText: String = "Ya",
    confirmColor: Color = accentColor,
    confirmContentColor: Color = Color.White,
    confirmTestTag: String,
    dismissTestTag: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = cs.surface,
        shape = RoundedCornerShape(24.dp),
        icon = {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = accentColor.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        },
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = cs.onSurface
            )
        },
        text = {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant
            )
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .height(48.dp)
                    .testTag(dismissTestTag)
            ) {
                Text("Batal")
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = confirmColor,
                    contentColor = confirmContentColor
                ),
                modifier = Modifier
                    .height(48.dp)
                    .testTag(confirmTestTag)
            ) {
                Text(onConfirmText)
            }
        }
    )
}

/**
 * OEM 2-step system action dialog modeling the firmware's 5-second arming window
 * (Reboot X/V11 & Wi-Fi Setup AP W/V12).
 */
@Composable
fun TwoStepSystemActionDialog(
    title: String,
    commandBadge: String,
    message: String,
    icon: ImageVector,
    accentColor: Color,
    onAccentColor: Color,
    armButtonText: String,
    confirmButtonText: String,
    confirmTestTag: String,
    dismissTestTag: String,
    onConfirmed: () -> Unit,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val windowSec = (FirmwareSpec.REBOOT_ARM_WINDOW_MS / 1000L).toInt().coerceAtLeast(5)
    var isArmed by remember { mutableStateOf(false) }
    var remainingMs by remember { mutableIntStateOf(windowSec * 1000) }

    LaunchedEffect(isArmed) {
        if (!isArmed) {
            remainingMs = windowSec * 1000
            return@LaunchedEffect
        }
        remainingMs = windowSec * 1000
        while (remainingMs > 0) {
            delay(100L)
            remainingMs = (remainingMs - 100).coerceAtLeast(0)
        }
        isArmed = false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = cs.surface,
        shape = RoundedCornerShape(24.dp),
        icon = {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = accentColor.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, accentColor.copy(alpha = 0.4f)),
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        },
        title = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OemMonoBadge(
                    text = commandBadge,
                    containerColor = accentColor.copy(alpha = 0.14f),
                    contentColor = accentColor,
                    borderColor = accentColor.copy(alpha = 0.38f)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = cs.onSurface
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant
                )

                AnimatedVisibility(visible = isArmed) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = accentColor.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Shield,
                                        contentDescription = null,
                                        tint = accentColor,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "SIAP • Tekan lagi untuk menjalankan",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = accentColor
                                    )
                                }
                                Text(
                                    text = "${(remainingMs + 999) / 1000} dtk",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = accentColor
                                )
                            }
                            LinearProgressIndicator(
                                progress = { remainingMs / (windowSec * 1000f) },
                                color = accentColor,
                                trackColor = cs.surfaceContainerHighest,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(4.dp))
                            )
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .height(48.dp)
                    .testTag(dismissTestTag)
            ) {
                Text("Batal")
            }
        },
        confirmButton = {
            if (!isArmed) {
                FilledTonalButton(
                    onClick = { isArmed = true },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("${confirmTestTag}_arm")
                ) {
                    Text(armButtonText)
                }
            } else {
                Button(
                    onClick = onConfirmed,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accentColor,
                        contentColor = onAccentColor
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag(confirmTestTag)
                ) {
                    Text(confirmButtonText)
                }
            }
        }
    )
}

@Composable
fun ChannelCustomizationDialog(
    channel: RelayChannel,
    activeTimer: ChannelTimer?,
    onDismiss: () -> Unit,
    onOpenTimer: () -> Unit,
    onSave: (String, RelayIconType, RelayRoom) -> Unit
) {
    var nameInput by remember(channel.index) { mutableStateOf(channel.name) }
    var selectedIcon by remember(channel.index) { mutableStateOf(channel.iconType) }
    var selectedRoom by remember(channel.index) { mutableStateOf(channel.room) }
    val cs = MaterialTheme.colorScheme

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = cs.surface,
        shape = RoundedCornerShape(24.dp),
        icon = {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = cs.primaryContainer,
                border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.35f)),
                modifier = Modifier.size(46.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = null,
                        tint = cs.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        },
        title = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "Ubah Saklar #${channel.channelNumber}",
                    style = MaterialTheme.typography.titleLarge,
                    color = cs.onSurface
                )
                OemMonoBadge(
                    text = "IO${channel.relayGpio} • Tombol IO${channel.switchGpio} • BT ${channel.btOnChar}/${channel.btOffChar} • Blynk ${channel.virtualPinLabel}",
                    containerColor = cs.surfaceContainerHigh,
                    contentColor = cs.onSurfaceVariant
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(
                    onClick = onOpenTimer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("timer_relay_${channel.index}")
                ) {
                    Icon(
                        imageVector = if (activeTimer != null) Icons.Rounded.Timer else Icons.Outlined.Timer,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (activeTimer != null) {
                            "Pewaktu Aktif: ${if (activeTimer.targetOn) "Nyala" else "Mati"} (${activeTimer.formattedRemaining})"
                        } else {
                            "Atur Pewaktu Otomatis"
                        }
                    )
                }

                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { if (it.length <= 24) nameInput = it },
                    label = { Text("Nama Saklar") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("channel_name_input")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    RelayRoom.entries.forEach { room ->
                        FilterChip(
                            selected = room == selectedRoom,
                            onClick = { selectedRoom = room },
                            label = { Text(room.label) },
                            modifier = Modifier.height(48.dp)
                        )
                    }
                }

                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(148.dp)
                ) {
                    items(RelayIconType.entries, key = { it.key }) { iconOption ->
                        val picked = iconOption == selectedIcon
                        Surface(
                            onClick = { selectedIcon = iconOption },
                            shape = RoundedCornerShape(12.dp),
                            color = if (picked) cs.primaryContainer else cs.surfaceContainer,
                            border = BorderStroke(
                                if (picked) 1.5.dp else 1.dp,
                                if (picked) cs.primary else cs.outlineVariant
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("icon_option_${iconOption.key}")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = relayIconFor(iconOption, active = picked),
                                    contentDescription = iconOption.label,
                                    tint = if (picked) cs.primary else cs.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(nameInput, selectedIcon, selectedRoom) },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("save_channel_button")
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.height(48.dp)
            ) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}
