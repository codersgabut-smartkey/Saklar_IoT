package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.ChannelTimer
import com.example.model.RelayChannel
import com.example.model.SmartScene
import com.example.ui.theme.JetBrainsMonoFontFamily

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
        mutableStateOf(initialScene?.name ?: "Skenario Baru")
    }
    val iconKey = initialScene?.iconKey ?: "spark"
    val channelStates = remember(initialScene?.id) {
        mutableStateMapOf<Int, Boolean>().apply {
            channels.forEach { ch ->
                put(ch.index, initialScene?.channelStates?.get(ch.index) ?: ch.isOn)
            }
        }
    }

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
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = cs.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        },
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (initialScene == null) "Buat Skenario" else "Ubah Skenario",
                    style = MaterialTheme.typography.titleLarge,
                    color = cs.onSurface
                )
                if (initialScene != null && onDelete != null) {
                    IconButton(
                        onClick = { onDelete(initialScene.id) },
                        modifier = Modifier.testTag("delete_scene_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Delete,
                            contentDescription = "Hapus skenario",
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
                    label = { Text("Nama Skenario") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("scene_name_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Pilih Saklar yang Menyala",
                        style = MaterialTheme.typography.labelLarge,
                        color = cs.onSurface
                    )
                    OemMonoBadge(
                        text = "${channelStates.count { it.value }}/8 Nyala",
                        containerColor = cs.primaryContainer,
                        contentColor = cs.primary,
                        borderColor = cs.primary.copy(alpha = 0.4f)
                    )
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = cs.surfaceContainer,
                    border = BorderStroke(1.dp, cs.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                        channels.forEachIndexed { idx, ch ->
                            val checked = channelStates[ch.index] == true
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = ch.name,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                        color = cs.onSurface
                                    )
                                    Text(
                                        text = "Saklar ${ch.channelNumber} • BT ${ch.btOnChar}/${ch.btOffChar} • Blynk ${ch.virtualPinLabel}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = cs.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = checked,
                                    onCheckedChange = { channelStates[ch.index] = it }
                                )
                            }
                            if (idx < channels.lastIndex) {
                                HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.5f))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = name.trim().ifBlank { "Skenario Khusus" }
                    val id = initialScene?.id ?: "scene_${System.currentTimeMillis()}"
                    onSave(
                        SmartScene(
                            id = id,
                            name = trimmed,
                            subtitle = "${channelStates.count { it.value }} saklar menyala",
                            iconKey = iconKey,
                            channelStates = channelStates.toMap()
                        )
                    )
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("save_scene_button")
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.height(48.dp)
            ) {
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
        containerColor = cs.surface,
        shape = RoundedCornerShape(24.dp),
        icon = {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = cs.tertiaryContainer.copy(alpha = 0.7f),
                border = BorderStroke(1.dp, cs.tertiary.copy(alpha = 0.4f)),
                modifier = Modifier.size(46.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (activeTimer != null) Icons.Rounded.Timer else Icons.Outlined.Timer,
                        contentDescription = null,
                        tint = cs.tertiary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        },
        title = {
            Text(
                text = "Pewaktu • ${channel.name}",
                style = MaterialTheme.typography.titleLarge,
                color = cs.onSurface
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                if (activeTimer != null) {
                    OemStatusBanner(
                        state = OemVisualState.PENDING,
                        title = "Pewaktu Aktif: Otomatis ${if (activeTimer.targetOn) "Nyala" else "Mati"}",
                        subtitle = "Sisa waktu: ${activeTimer.formattedRemaining}",
                        icon = Icons.Rounded.Timer
                    )
                    OutlinedButton(
                        onClick = {
                            onCancelTimer()
                            onDismiss()
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("cancel_timer_button")
                    ) {
                        Text("Batalkan Pewaktu")
                    }
                }

                Text(
                    text = "Saat Waktu Habis",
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
                        label = { Text("Matikan") },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    )
                    FilterChip(
                        selected = targetOn,
                        onClick = { targetOn = true },
                        label = { Text("Nyalakan") },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    )
                }

                Text(
                    text = "Waktu Tunggu",
                    style = MaterialTheme.typography.labelLarge,
                    color = cs.onSurface
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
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
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("start_timer_button")
            ) {
                Text("Mulai Pewaktu")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.height(48.dp)
            ) {
                Text("Tutup")
            }
        }
    )
}
