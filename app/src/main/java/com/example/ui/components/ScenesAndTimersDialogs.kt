package com.example.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.DoorFront
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Weekend
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.ChannelTimer
import com.example.model.RelayChannel
import com.example.model.SmartScene

fun sceneIconFor(key: String): ImageVector = when (key) {
    "night" -> Icons.Rounded.Bedtime
    "away" -> Icons.Rounded.DoorFront
    "relax" -> Icons.Rounded.Weekend
    else -> Icons.Rounded.AutoAwesome
}

@Composable
fun SceneEditorDialog(
    initialScene: SmartScene?,
    channels: List<RelayChannel>,
    onDismiss: () -> Unit,
    onSave: (SmartScene) -> Unit,
    onDelete: ((String) -> Unit)? = null
) {
    val cs = MaterialTheme.colorScheme
    var name by remember(initialScene?.id) {
        mutableStateOf(initialScene?.name ?: "Preset Baru")
    }
    var iconKey by remember(initialScene?.id) {
        mutableStateOf(initialScene?.iconKey ?: "spark")
    }
    val channelStates = remember(initialScene?.id) {
        mutableStateMapOf<Int, Boolean>().apply {
            channels.forEach { ch ->
                put(ch.index, initialScene?.channelStates?.get(ch.index) ?: ch.isOn)
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = cs.primary
            )
        },
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (initialScene == null) "Buat Preset" else "Ubah Preset",
                    style = MaterialTheme.typography.titleLarge
                )
                if (initialScene != null && onDelete != null) {
                    IconButton(
                        onClick = { onDelete(initialScene.id) },
                        modifier = Modifier.testTag("delete_scene_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = "Hapus preset",
                            tint = cs.error
                        )
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 24) name = it },
                    label = { Text("Nama Preset") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("scene_name_input")
                )

                Text(
                    text = "Target Status 8 Saklar",
                    style = MaterialTheme.typography.labelLarge,
                    color = cs.onSurface
                )

                channels.forEach { ch ->
                    val checked = channelStates[ch.index] == true
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = ch.name,
                                style = MaterialTheme.typography.bodyMedium,
                                color = cs.onSurface
                            )
                            Text(
                                text = "CH${ch.channelNumber} • ${ch.virtualPinLabel}",
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = checked,
                            onCheckedChange = { channelStates[ch.index] = it }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = name.trim().ifBlank { "Preset Kustom" }
                    val id = initialScene?.id ?: "scene_${System.currentTimeMillis()}"
                    onSave(
                        SmartScene(
                            id = id,
                            name = trimmed,
                            subtitle = "${channelStates.count { it.value }} saklar ON",
                            iconKey = iconKey,
                            channelStates = channelStates.toMap()
                        )
                    )
                },
                modifier = Modifier.testTag("save_scene_button")
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}

@Composable
fun ChannelTimerDialog(
    channel: RelayChannel,
    activeTimer: ChannelTimer?,
    onDismiss: () -> Unit,
    onSetTimer: (minutes: Int, targetOn: Boolean) -> Unit,
    onCancelTimer: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    var targetOn by remember(channel.index) { mutableStateOf(!channel.isOn) }
    var selectedMinutes by remember(channel.index) { mutableStateOf(15) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = if (activeTimer != null) Icons.Rounded.Timer else Icons.Outlined.Timer,
                contentDescription = null,
                tint = cs.primary
            )
        },
        title = {
            Text(
                text = "Timer • ${channel.name}",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (activeTimer != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = cs.tertiaryContainer.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Timer Aktif: Auto-${if (activeTimer.targetOn) "ON" else "OFF"}",
                                style = MaterialTheme.typography.titleSmall,
                                color = cs.onSurface
                            )
                            Text(
                                text = "Sisa waktu: ${activeTimer.formattedRemaining}",
                                style = MaterialTheme.typography.labelLarge,
                                color = cs.tertiary
                            )
                            OutlinedButton(
                                onClick = {
                                    onCancelTimer()
                                    onDismiss()
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("cancel_timer_button")
                            ) {
                                Text("Batalkan Timer")
                            }
                        }
                    }
                }

                Text(
                    text = "Aksi Saat Waktu Habis",
                    style = MaterialTheme.typography.labelLarge,
                    color = cs.onSurface
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = !targetOn,
                        onClick = { targetOn = false },
                        label = { Text("Matikan (OFF)") },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    )
                    FilterChip(
                        selected = targetOn,
                        onClick = { targetOn = true },
                        label = { Text("Nyalakan (ON)") },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    )
                }

                Text(
                    text = "Durasi Hitung Mundur",
                    style = MaterialTheme.typography.labelLarge,
                    color = cs.onSurface
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(1, 5, 15, 30, 60, 120).forEach { mins ->
                        FilterChip(
                            selected = selectedMinutes == mins,
                            onClick = { selectedMinutes = mins },
                            label = {
                                Text(if (mins >= 60) "${mins / 60} Jam" else "$mins Mnt")
                            },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("timer_preset_${mins}m")
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSetTimer(selectedMinutes, targetOn)
                    onDismiss()
                },
                modifier = Modifier.testTag("start_timer_button")
            ) {
                Text("Mulai Timer")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Tutup")
            }
        }
    )
}
