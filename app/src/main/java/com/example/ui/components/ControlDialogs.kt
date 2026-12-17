package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ChannelTimer
import com.example.model.RelayChannel
import com.example.model.RelayIconType
import com.example.model.RelayRoom
import com.example.model.SmartScene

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
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accentColor
            )
        },
        title = { Text(title) },
        text = { Text(message) },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag(dismissTestTag)
            ) {
                Text("Tidak")
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = confirmColor,
                    contentColor = confirmContentColor
                ),
                modifier = Modifier.testTag(confirmTestTag)
            ) {
                Text(onConfirmText)
            }
        }
    )
}

@Composable
fun ScenesBottomSheetContent(
    scenes: List<SmartScene>,
    activeSceneLabel: String?,
    enabled: Boolean,
    onExecute: (SmartScene) -> Unit,
    onEdit: (SmartScene) -> Unit,
    onCreate: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Preset Cepat",
                    style = MaterialTheme.typography.titleLarge,
                    color = cs.onSurface
                )
                Text(
                    text = "Atur beberapa saklar sekaligus dalam satu ketukan",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant
                )
            }
            FilledTonalButton(
                onClick = onCreate,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("add_scene_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("Baru")
            }
        }

        scenes.forEach { scene ->
            val running = activeSceneLabel == scene.name
            Surface(
                onClick = { if (enabled) onExecute(scene) },
                shape = RoundedCornerShape(16.dp),
                color = if (running) cs.primaryContainer else cs.surfaceContainer,
                border = BorderStroke(
                    1.dp,
                    if (running) cs.primary else cs.outlineVariant
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("scene_card_${scene.id}")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(cs.primaryContainer.copy(alpha = 0.7f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = sceneIconFor(scene.iconKey),
                                contentDescription = null,
                                tint = cs.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column {
                            Text(
                                text = scene.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = cs.onSurface
                            )
                            Text(
                                text = "${scene.activeCount} saklar menyala • Ketuk untuk aktifkan",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant
                            )
                        }
                    }

                    IconButton(onClick = { onEdit(scene) }) {
                        Icon(
                            imageVector = Icons.Outlined.Tune,
                            contentDescription = "Ubah preset",
                            tint = cs.onSurfaceVariant
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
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
        icon = {
            Icon(
                imageVector = Icons.Rounded.Tune,
                contentDescription = null,
                tint = cs.primary
            )
        },
        title = {
            Text(
                text = "Pengaturan Saklar ${channel.channelNumber}",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                            "Timer Aktif: ${if (activeTimer.targetOn) "ON" else "OFF"} (${activeTimer.formattedRemaining})"
                        } else {
                            "Atur Timer Otomatis"
                        }
                    )
                }

                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { if (it.length <= 24) nameInput = it },
                    label = { Text("Nama Saklar") },
                    singleLine = true,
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp)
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
                modifier = Modifier.testTag("save_channel_button")
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}
