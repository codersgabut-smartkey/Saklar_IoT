package id.sarama.smartiot.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.sarama.smartiot.model.DailySchedule
import id.sarama.smartiot.model.RelayChannel
import id.sarama.smartiot.ui.theme.JetBrainsMonoFontFamily
import java.util.UUID

@Composable
fun DailyScheduleDialog(
    initialSchedule: DailySchedule?,
    channels: List<RelayChannel>,
    onDismiss: () -> Unit,
    onSave: (DailySchedule) -> Unit,
    onDelete: (() -> Unit)? = null
) {
    val cs = MaterialTheme.colorScheme
    var label by remember { mutableStateOf(initialSchedule?.label.orEmpty()) }
    var channelIndex by remember { mutableIntStateOf(initialSchedule?.channelIndex ?: 0) }
    var targetOn by remember { mutableStateOf(initialSchedule?.targetOn ?: true) }
    var hour by remember { mutableIntStateOf(initialSchedule?.hour ?: 18) }
    var minute by remember { mutableIntStateOf(initialSchedule?.minute ?: 0) }
    var selectedDays by remember {
        mutableStateOf(initialSchedule?.daysOfWeek ?: DailySchedule.ALL_DAYS.toSet())
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = cs.surface,
        icon = {
            Surface(
                shape = CircleShape,
                color = cs.primaryContainer,
                modifier = Modifier.size(44.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Schedule,
                    contentDescription = null,
                    tint = cs.primary,
                    modifier = Modifier.padding(10.dp)
                )
            }
        },
        title = {
            Text(
                text = if (initialSchedule == null) "Buat Jadwal Harian" else "Ubah Jadwal Harian",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = cs.onSurface
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Time stepper selector (Hour : Minute)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = cs.surfaceContainerLow,
                    border = BorderStroke(1.dp, cs.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TimeUnitStepper(
                            label = "Jam",
                            value = hour,
                            onDecrement = { hour = (hour + 23) % 24 },
                            onIncrement = { hour = (hour + 1) % 24 },
                            testTagPrefix = "sched_hour"
                        )
                        Text(
                            text = ":",
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = cs.primary,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)
                        )
                        TimeUnitStepper(
                            label = "Menit",
                            value = minute,
                            onDecrement = { minute = (minute + 59) % 60 },
                            onIncrement = { minute = (minute + 1) % 60 },
                            testTagPrefix = "sched_minute"
                        )
                    }
                }

                // Target channel selector
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Pilih Saklar",
                        style = MaterialTheme.typography.labelLarge,
                        color = cs.onSurface
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        channels.forEach { ch ->
                            val isSelected = channelIndex == ch.index
                            val interaction = remember { MutableInteractionSource() }
                            Box(
                                modifier = Modifier
                                    .height(48.dp)
                                    .clickable(
                                        interactionSource = interaction,
                                        indication = ripple(bounded = false, color = cs.primary),
                                        role = Role.RadioButton,
                                        onClick = { channelIndex = ch.index }
                                    )
                                    .testTag("sched_ch_${ch.index}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (isSelected) cs.primary else cs.surfaceContainer,
                                    border = BorderStroke(
                                        1.dp,
                                        if (isSelected) cs.primary else cs.outlineVariant
                                    )
                                ) {
                                    Text(
                                        text = ch.name,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = if (isSelected) cs.onPrimary else cs.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Action toggle: Nyalakan / Matikan
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val onInteraction = remember { MutableInteractionSource() }
                    val offInteraction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(CircleShape)
                            .background(if (targetOn) cs.secondary else cs.surfaceContainer)
                            .border(
                                1.dp,
                                if (targetOn) cs.secondary else cs.outlineVariant,
                                CircleShape
                            )
                            .clickable(
                                interactionSource = onInteraction,
                                indication = ripple(color = cs.onSecondary),
                                role = Role.RadioButton,
                                onClick = { targetOn = true }
                            )
                            .testTag("sched_action_on"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Nyalakan",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = if (targetOn) cs.onSecondary else cs.onSurfaceVariant
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(CircleShape)
                            .background(if (!targetOn) cs.error else cs.surfaceContainer)
                            .border(
                                1.dp,
                                if (!targetOn) cs.error else cs.outlineVariant,
                                CircleShape
                            )
                            .clickable(
                                interactionSource = offInteraction,
                                indication = ripple(color = cs.onError),
                                role = Role.RadioButton,
                                onClick = { targetOn = false }
                            )
                            .testTag("sched_action_off"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Matikan",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = if (!targetOn) cs.onError else cs.onSurfaceVariant
                        )
                    }
                }

                // Day of week chips (Sen - Min)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Ulangi Hari",
                        style = MaterialTheme.typography.labelLarge,
                        color = cs.onSurface
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        DailySchedule.ALL_DAYS.forEach { isoDay ->
                            val isSelected = isoDay in selectedDays
                            val interaction = remember { MutableInteractionSource() }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clickable(
                                        interactionSource = interaction,
                                        indication = ripple(bounded = false, color = cs.primary),
                                        role = Role.Checkbox,
                                        onClick = {
                                            selectedDays = if (isSelected && selectedDays.size > 1) {
                                                selectedDays - isoDay
                                            } else {
                                                selectedDays + isoDay
                                            }
                                        }
                                    )
                                    .testTag("sched_day_$isoDay"),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isSelected) cs.primaryContainer else cs.surfaceContainer,
                                    border = BorderStroke(
                                        1.dp,
                                        if (isSelected) cs.primary else cs.outlineVariant
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = DailySchedule.dayShortLabel(isoDay).take(2),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = if (isSelected) cs.primary else cs.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(vertical = 7.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it.take(28) },
                    label = { Text("Label (opsional)") },
                    placeholder = { Text("Contoh: Lampu Teras Malam") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sched_label_input")
                )

                Text(
                    text = "Jadwal dapat berjalan via Blynk atau disimpan langsung ke memori alat (Kirim ke Alat) agar tetap aktif tanpa internet.",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant
                )

                if (onDelete != null) {
                    TextButton(
                        onClick = onDelete,
                        colors = ButtonDefaults.textButtonColors(contentColor = cs.error),
                        modifier = Modifier
                            .align(Alignment.Start)
                            .height(48.dp)
                            .testTag("sched_delete_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Hapus Jadwal")
                    }
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.height(48.dp)
            ) {
                Text("Batal")
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val item = DailySchedule(
                        id = initialSchedule?.id ?: "sched_${UUID.randomUUID().toString().take(8)}",
                        label = label.trim(),
                        channelIndex = channelIndex,
                        targetOn = targetOn,
                        hour = hour,
                        minute = minute,
                        daysOfWeek = selectedDays,
                        enabled = initialSchedule?.enabled ?: true
                    )
                    onSave(item)
                },
                shape = CircleShape,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("sched_save_button")
            ) {
                Text("Simpan")
            }
        }
    )
}

@Composable
private fun TimeUnitStepper(
    label: String,
    value: Int,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    testTagPrefix: String
) {
    val cs = MaterialTheme.colorScheme
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        IconButton(
            onClick = onIncrement,
            modifier = Modifier.testTag("${testTagPrefix}_up")
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = "Tambah $label",
                tint = cs.primary
            )
        }
        Text(
            text = String.format("%02d", value),
            style = MaterialTheme.typography.headlineMedium.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold
            ),
            color = cs.onSurface
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = cs.onSurfaceVariant
        )
        IconButton(
            onClick = onDecrement,
            modifier = Modifier.testTag("${testTagPrefix}_down")
        ) {
            Icon(
                imageVector = Icons.Rounded.Remove,
                contentDescription = "Kurangi $label",
                tint = cs.primary
            )
        }
    }
}
