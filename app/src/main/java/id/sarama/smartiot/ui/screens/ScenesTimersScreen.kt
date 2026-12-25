package id.sarama.smartiot.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.sarama.smartiot.data.DeviceScheduleSyncClient
import id.sarama.smartiot.model.ControlMode
import id.sarama.smartiot.model.DailySchedule
import id.sarama.smartiot.model.FirmwareSpec
import id.sarama.smartiot.model.RelayChannel
import id.sarama.smartiot.model.SmartScene
import id.sarama.smartiot.ui.components.ChannelTimerDialog
import id.sarama.smartiot.ui.components.ConnectionAlertBanner
import id.sarama.smartiot.ui.components.DailyScheduleDialog
import id.sarama.smartiot.ui.components.OemMonoBadge
import id.sarama.smartiot.ui.components.OemSectionHeader
import id.sarama.smartiot.ui.components.OemStatusBanner
import id.sarama.smartiot.ui.components.OemVisualState
import id.sarama.smartiot.ui.components.SceneEditorDialog
import id.sarama.smartiot.ui.components.relayAccentFor
import id.sarama.smartiot.ui.components.relayIconFor
import id.sarama.smartiot.ui.components.sceneIconFor
import id.sarama.smartiot.ui.components.tactilePressScale
import id.sarama.smartiot.ui.theme.JetBrainsMonoFontFamily
import id.sarama.smartiot.ui.theme.LocalOemPalette
import id.sarama.smartiot.viewmodel.SmartSwitchUiState

@Composable
fun ScenesTimersScreen(
    state: SmartSwitchUiState,
    onOpenConnect: () -> Unit,
    onExecuteScene: (SmartScene) -> Unit,
    onSaveScene: (SmartScene) -> Unit,
    onDeleteScene: (String) -> Unit,
    onSaveDailySchedule: (DailySchedule) -> Unit,
    onToggleDailySchedule: (String, Boolean) -> Unit,
    onDeleteDailySchedule: (String) -> Unit,
    onSetTimer: (Int, Int, Boolean) -> Unit,
    onCancelTimer: (Int) -> Unit,
    onSyncSchedulesToDevice: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val isDark = LocalOemPalette.current.isDark
    val haptic = LocalHapticFeedback.current
    val isBlynk = state.controlMode == ControlMode.CLOUD
    val accent = if (isBlynk) cs.secondary else cs.primary
    val onAccent = if (isBlynk) cs.onSecondary else cs.onPrimary
    val canExecute = !state.isSequencing && !state.isSystemActionRunning

    var timerTarget by remember { mutableStateOf<RelayChannel?>(null) }
    var editingScene by remember { mutableStateOf<SmartScene?>(null) }
    var creatingScene by remember { mutableStateOf(false) }
    var editingSchedule by remember { mutableStateOf<DailySchedule?>(null) }
    var creatingSchedule by remember { mutableStateOf(false) }

    val topGlow = accent.copy(alpha = if (isDark) 0.12f else 0.08f)
    val bgBrush = remember(cs.background, topGlow) {
        Brush.verticalGradient(colors = listOf(topGlow, cs.background, cs.background))
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bgBrush),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 860.dp),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            // Elevated Header matching Pengaturan style
            item(key = "schedules_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(0.dp)
                    ) {
                        Text(
                            text = "Jadwal & Skenario",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = cs.onBackground
                        )
                        Text(
                            text = "Jadwal harian, hitung mundur & kendali cepat",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    val addSceneInteraction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .height(48.dp)
                            .tactilePressScale(addSceneInteraction, pressedScale = 0.94f)
                            .clip(CircleShape)
                            .drawBehind {
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        colors = listOf(accent, accent.copy(alpha = 0.82f))
                                    )
                                )
                                drawLine(
                                    color = Color.White.copy(alpha = if (isDark) 0.30f else 0.48f),
                                    start = Offset(14.dp.toPx(), 1.dp.toPx()),
                                    end = Offset(size.width - 14.dp.toPx(), 1.dp.toPx()),
                                    strokeWidth = 1.dp.toPx()
                                )
                            }
                            .border(1.dp, accent, CircleShape)
                            .clickable(
                                interactionSource = addSceneInteraction,
                                indication = ripple(color = onAccent),
                                role = Role.Button,
                                onClick = { creatingScene = true }
                            )
                            .padding(horizontal = 14.dp)
                            .testTag("add_scene_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                tint = onAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Skenario",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = onAccent
                            )
                        }
                    }
                }
            }

            // Shared prominent disconnect warning banner
            item(key = "schedules_offline_notice") {
                ConnectionAlertBanner(
                    connectionState = state.activeConnectionState,
                    controlMode = state.controlMode,
                    actionLabel = "Koneksi",
                    onAction = onOpenConnect,
                    cloudHardwareOnline = state.cloudHardwareOnline
                )
            }

            // Section 1: Recurring Daily Schedules
            item(key = "daily_schedules_section") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OemSectionHeader(
                            icon = Icons.Rounded.Schedule,
                            title = "Jadwal Harian (${state.dailySchedules.count { it.enabled }})",
                            accent = cs.primary
                        )
                        TextButton(
                            onClick = { creatingSchedule = true },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("add_daily_schedule_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Tambah Jadwal",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = cs.surface,
                        border = BorderStroke(1.dp, cs.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (state.dailySchedules.isEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Belum ada jadwal harian.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = cs.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        } else {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                state.dailySchedules.forEachIndexed { index, schedule ->
                                    val channel = state.channels.getOrNull(schedule.channelIndex)
                                    val chName = channel?.name ?: "Saklar ${schedule.channelIndex + 1}"
                                    val rowInteraction = remember { MutableInteractionSource() }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable(
                                                interactionSource = rowInteraction,
                                                indication = ripple(color = cs.primary),
                                                role = Role.Button,
                                                onClick = { editingSchedule = schedule }
                                            )
                                            .padding(horizontal = 14.dp, vertical = 10.dp)
                                            .testTag("daily_schedule_row_${schedule.id}"),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (schedule.enabled) cs.primaryContainer else cs.surfaceContainerHigh,
                                            modifier = Modifier.padding(vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = schedule.formattedTime,
                                                style = MaterialTheme.typography.titleMedium.copy(
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    fontWeight = FontWeight.Bold
                                                ),
                                                color = if (schedule.enabled) cs.primary else cs.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                            )
                                        }

                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = schedule.label.ifBlank { chName },
                                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                                    color = if (schedule.enabled) cs.onSurface else cs.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                OemMonoBadge(
                                                    text = if (schedule.targetOn) "NYALA" else "MATI",
                                                    containerColor = if (schedule.targetOn) {
                                                        cs.secondaryContainer
                                                    } else {
                                                        cs.errorContainer
                                                    },
                                                    contentColor = if (schedule.targetOn) {
                                                        cs.secondary
                                                    } else {
                                                        cs.error
                                                    },
                                                    borderColor = Color.Transparent
                                                )
                                            }
                                            Text(
                                                text = "$chName • ${schedule.daysSummary}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = cs.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }

                                        Switch(
                                            checked = schedule.enabled,
                                            onCheckedChange = { checked ->
                                                onToggleDailySchedule(schedule.id, checked)
                                            },
                                            modifier = Modifier.testTag("daily_schedule_toggle_${schedule.id}")
                                        )
                                    }

                                    if (index < state.dailySchedules.lastIndex) {
                                        HorizontalDivider(
                                            modifier = Modifier.padding(horizontal = 16.dp),
                                            color = cs.outlineVariant.copy(alpha = 0.6f)
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val tzLabel = DeviceScheduleSyncClient.formatTimezoneLabel(
                                        DeviceScheduleSyncClient.currentTimezoneOffsetMinutes()
                                    )
                                    Text(
                                        text = "Tersimpan di alat • tetap jalan saat HP mati ($tzLabel)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = cs.onSurfaceVariant.copy(alpha = 0.85f),
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    FilledTonalButton(
                                        onClick = onSyncSchedulesToDevice,
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                        modifier = Modifier
                                            .height(40.dp)
                                            .testTag("sync_schedules_device_button")
                                    ) {
                                        Text(
                                            text = "Kirim ke Alat",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Section 2: Countdown Timers
            item(key = "timers_section_card") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OemSectionHeader(
                            icon = Icons.Rounded.Timer,
                            title = "Pewaktu Hitung Mundur",
                            accent = cs.tertiary
                        )
                        OemMonoBadge(
                            text = "${state.activeTimers.size} AKTIF",
                            containerColor = if (state.activeTimers.isNotEmpty()) {
                                cs.tertiaryContainer
                            } else {
                                cs.surfaceContainerHigh
                            },
                            contentColor = if (state.activeTimers.isNotEmpty()) {
                                cs.tertiary
                            } else {
                                cs.onSurfaceVariant
                            },
                            borderColor = if (state.activeTimers.isNotEmpty()) {
                                cs.tertiary.copy(alpha = 0.45f)
                            } else {
                                cs.outlineVariant
                            }
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = cs.surface,
                        border = BorderStroke(1.dp, cs.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (state.activeTimers.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    state.activeTimers.entries.sortedBy { it.key }.forEach { (idx, timer) ->
                                        val channel = state.channels.getOrNull(idx)
                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            color = cs.tertiaryContainer.copy(alpha = 0.45f),
                                            border = BorderStroke(1.dp, cs.tertiary.copy(alpha = 0.45f)),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(
                                                    modifier = Modifier.weight(1f),
                                                    verticalArrangement = Arrangement.spacedBy(1.dp)
                                                ) {
                                                    Text(
                                                        text = channel?.name ?: "Saklar ${idx + 1}",
                                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                                        color = cs.onSurface,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = "Otomatis ${if (timer.targetOn) "Nyala" else "Mati"} • ${timer.formattedRemaining}",
                                                        style = MaterialTheme.typography.labelMedium.copy(
                                                            fontFamily = JetBrainsMonoFontFamily,
                                                            fontWeight = FontWeight.Bold
                                                        ),
                                                        color = cs.tertiary
                                                    )
                                                }
                                                IconButton(
                                                    onClick = { onCancelTimer(idx) },
                                                    modifier = Modifier.testTag("cancel_active_timer_$idx")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Close,
                                                        contentDescription = "Batalkan pewaktu ${channel?.name ?: "Saklar ${idx + 1}"}",
                                                        tint = cs.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                Text(
                                    text = "Ketuk saklar di bawah untuk mengatur hitung mundur nyala atau mati otomatis.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurfaceVariant
                                )
                            }

                            val channelRows = state.channels.chunked(4)
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                channelRows.forEach { group ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        group.forEach { ch ->
                                            val activeTimer = state.activeTimers[ch.index]
                                            val chSig = remember(ch.iconType, ch.index, isDark) {
                                                relayAccentFor(ch.iconType, ch.index, isDark)
                                            }
                                            val chAccent = if (activeTimer != null) cs.tertiary else chSig.accent
                                            val timerInteraction = remember { MutableInteractionSource() }
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(48.dp)
                                                    .tactilePressScale(timerInteraction, pressedScale = 0.95f)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(
                                                        if (activeTimer != null) {
                                                            cs.tertiaryContainer.copy(alpha = 0.42f)
                                                        } else {
                                                            cs.surfaceContainerLow
                                                        }
                                                    )
                                                    .border(
                                                        1.dp,
                                                        if (activeTimer != null) cs.tertiary.copy(alpha = 0.65f)
                                                        else cs.outlineVariant,
                                                        RoundedCornerShape(12.dp)
                                                    )
                                                    .clickable(
                                                        interactionSource = timerInteraction,
                                                        indication = ripple(color = chAccent),
                                                        role = Role.Button,
                                                        onClick = { timerTarget = ch }
                                                    )
                                                    .padding(horizontal = 4.dp)
                                                    .testTag("schedule_timer_ch_${ch.index}"),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Column(
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.spacedBy(1.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = if (activeTimer != null) {
                                                            Icons.Rounded.Timer
                                                        } else {
                                                            relayIconFor(ch.iconType, active = ch.isOn)
                                                        },
                                                        contentDescription = null,
                                                        tint = chAccent,
                                                        modifier = Modifier.size(15.dp)
                                                    )
                                                    Text(
                                                        text = activeTimer?.formattedRemaining ?: ch.name,
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            fontFamily = if (activeTimer != null) JetBrainsMonoFontFamily else MaterialTheme.typography.labelSmall.fontFamily,
                                                            fontWeight = FontWeight.Bold
                                                        ),
                                                        color = if (activeTimer != null) cs.tertiary else cs.onSurface,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                        repeat(4 - group.size) {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Section 3: Smart Scenes Header
            item(key = "scenes_section_title") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OemSectionHeader(
                        icon = Icons.Rounded.AutoAwesome,
                        title = "Skenario Cepat (${state.scenes.size})",
                        accent = accent
                    )
                    OemMonoBadge(
                        text = "OTOMATIS",
                        containerColor = cs.surfaceContainerHigh,
                        contentColor = cs.onSurfaceVariant
                    )
                }
            }

            if (state.scenes.isEmpty()) {
                item(key = "scenes_empty") {
                    OemStatusBanner(
                        state = OemVisualState.IDLE,
                        title = "Belum Ada Skenario",
                        subtitle = "Ketuk tombol + Skenario untuk membuat rangkaian saklar."
                    )
                }
            } else {
                items(state.scenes, key = { it.id }) { scene ->
                    val isRunning = state.activeSceneLabel == scene.name
                    val sceneInteraction = remember { MutableInteractionSource() }
                    val sceneShape = RoundedCornerShape(20.dp)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(if (canExecute) 1f else 0.56f)
                            .tactilePressScale(sceneInteraction, pressedScale = 0.97f)
                            .clip(sceneShape)
                            .background(
                                if (isRunning) {
                                    Brush.linearGradient(
                                        colors = listOf(accent.copy(alpha = 0.22f), cs.surface)
                                    )
                                } else {
                                    Brush.verticalGradient(
                                        colors = listOf(cs.surface, cs.surfaceContainerLow)
                                    )
                                }
                            )
                            .border(
                                if (isRunning) 1.5.dp else 1.dp,
                                if (isRunning) accent else cs.outlineVariant,
                                sceneShape
                            )
                            .clickable(
                                interactionSource = sceneInteraction,
                                indication = ripple(color = accent),
                                enabled = canExecute,
                                role = Role.Button,
                                onClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onExecuteScene(scene)
                                }
                            )
                            .testTag("scene_card_${scene.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 10.dp, end = 4.dp, top = 7.dp, bottom = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (isRunning) {
                                                Brush.verticalGradient(listOf(accent, accent.copy(alpha = 0.78f)))
                                            } else {
                                                Brush.verticalGradient(listOf(cs.surfaceContainerHighest, cs.surfaceContainer))
                                            }
                                        )
                                        .border(
                                            1.2.dp,
                                            if (isRunning) Color.White.copy(alpha = 0.4f) else accent.copy(alpha = 0.35f),
                                            CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isRunning) Icons.Rounded.PlayArrow else sceneIconFor(scene.iconKey),
                                        contentDescription = null,
                                        tint = if (isRunning) onAccent else accent,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = scene.name,
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            color = cs.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        OemMonoBadge(
                                            text = if (isRunning) "BERJALAN" else "${scene.activeCount}/8 Nyala",
                                            containerColor = if (isRunning) accent else cs.surfaceContainerHigh,
                                            contentColor = if (isRunning) onAccent else cs.onSurfaceVariant,
                                            borderColor = if (isRunning) accent else cs.outlineVariant
                                        )
                                    }

                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        for (chIdx in 0 until FirmwareSpec.RELAY_COUNT) {
                                            val targetOn = scene.channelStates[chIdx] == true
                                            val ch = state.channels.getOrNull(chIdx)
                                            val chColor = if (ch != null) {
                                                relayAccentFor(ch.iconType, ch.index, isDark).accent
                                            } else {
                                                accent
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .size(width = 16.dp, height = 5.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (targetOn) chColor else cs.outlineVariant.copy(alpha = 0.65f)
                                                    )
                                            )
                                        }
                                    }
                                }
                            }

                            IconButton(
                                onClick = { editingScene = scene },
                                modifier = Modifier.testTag("edit_scene_${scene.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Tune,
                                    contentDescription = "Ubah skenario ${scene.name}",
                                    tint = cs.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    timerTarget?.let { target ->
        ChannelTimerDialog(
            channel = target,
            activeTimer = state.activeTimers[target.index],
            onDismiss = { timerTarget = null },
            onSetTimer = { mins, turnOn -> onSetTimer(target.index, mins, turnOn) },
            onCancelTimer = { onCancelTimer(target.index) }
        )
    }

    if (creatingSchedule || editingSchedule != null) {
        DailyScheduleDialog(
            initialSchedule = editingSchedule,
            channels = state.channels,
            onDismiss = {
                creatingSchedule = false
                editingSchedule = null
            },
            onSave = { schedule ->
                onSaveDailySchedule(schedule)
                creatingSchedule = false
                editingSchedule = null
            },
            onDelete = editingSchedule?.let { sc ->
                {
                    onDeleteDailySchedule(sc.id)
                    editingSchedule = null
                }
            }
        )
    }

    if (creatingScene || editingScene != null) {
        SceneEditorDialog(
            initialScene = editingScene,
            channels = state.channels,
            onDismiss = {
                creatingScene = false
                editingScene = null
            },
            onSave = { scene ->
                onSaveScene(scene)
                creatingScene = false
                editingScene = null
            },
            onDelete = editingScene?.let { sc ->
                {
                    onDeleteScene(sc.id)
                    editingScene = null
                }
            }
        )
    }
}
