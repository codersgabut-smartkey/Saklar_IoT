package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FilterListOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.BluetoothDeviceInfo
import com.example.model.ControlMode
import com.example.model.RelayChannel
import com.example.model.RelayIconType
import com.example.model.RelayRoom
import com.example.ui.components.BluetoothScannerSheetContent
import com.example.ui.components.ChannelCustomizationDialog
import com.example.ui.components.ChannelTimerDialog
import com.example.ui.components.ConnectionAlertBanner
import com.example.ui.components.ControlHeaderBar
import com.example.ui.components.ControlMasterDock
import com.example.ui.components.RelaySwitchTile
import com.example.ui.components.tactilePressScale
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalOemPalette
import com.example.viewmodel.SmartSwitchUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ControlDashboardScreen(
    state: SmartSwitchUiState,
    onModeChange: (ControlMode) -> Unit,
    onToggleRelay: (Int) -> Unit,
    onAllOn: () -> Unit,
    onAllOff: () -> Unit,
    onSync: () -> Unit,
    onOpenConnect: () -> Unit,
    onReconnectLastBt: () -> Unit,
    onUpdateChannel: (Int, String, RelayIconType, RelayRoom) -> Unit,
    onSetTimer: (Int, Int, Boolean) -> Unit,
    onCancelTimer: (Int) -> Unit,
    onRequestBtPermissions: () -> Unit,
    onStartBtScan: () -> Unit,
    onStopBtScan: () -> Unit,
    onConnectBt: (BluetoothDeviceInfo) -> Unit,
    onDisconnectBt: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val cs = MaterialTheme.colorScheme
    val isDark = LocalOemPalette.current.isDark
    val scope = rememberCoroutineScope()
    val isBlynkMode = state.controlMode == ControlMode.CLOUD
    val accent = if (isBlynkMode) cs.secondary else cs.primary
    val onAccent = if (isBlynkMode) cs.onSecondary else cs.onPrimary

    var safetyLocked by rememberSaveable { mutableStateOf(true) }
    var lockHintHighlighted by remember { mutableStateOf(false) }
    var pendingChannels by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var selectedRoomKey by rememberSaveable { mutableStateOf("ALL") }

    var editingChannel by remember { mutableStateOf<RelayChannel?>(null) }
    var timerChannel by remember { mutableStateOf<RelayChannel?>(null) }
    var showBtScannerSheet by remember { mutableStateOf(false) }

    LaunchedEffect(lockHintHighlighted) {
        if (lockHintHighlighted) {
            delay(1_100L)
            lockHintHighlighted = false
        }
    }

    val topGlowTarget = accent.copy(alpha = if (isDark) 0.12f else 0.08f)
    val topGlow by animateColorAsState(targetValue = topGlowTarget, label = "cockpit_top_glow")
    val bgBrush = remember(cs.background, topGlow) {
        Brush.verticalGradient(colors = listOf(topGlow, cs.background, cs.background))
    }

    val selectedRoom = remember(selectedRoomKey) {
        if (selectedRoomKey == "ALL") null else RelayRoom.fromKey(selectedRoomKey)
    }
    val displayedChannels = remember(state.channels, selectedRoom) {
        if (selectedRoom == null) state.channels
        else state.channels.filter { it.room == selectedRoom }
    }
    val canQuickReconnectBt = !isBlynkMode &&
        state.isBluetoothEnabled &&
        state.hasBtPermission &&
        state.lastBtAddress.isNotBlank()

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(bgBrush),
        contentAlignment = Alignment.TopCenter
    ) {
        val isWide = maxWidth >= 640.dp
        val isCompactHeight = maxHeight < 520.dp
        val columns = if (isWide) 4 else 2

        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 960.dp)
                .then(
                    if (isCompactHeight) Modifier.verticalScroll(rememberScrollState())
                    else Modifier
                )
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            ControlHeaderBar(
                state = state,
                onModeChange = onModeChange,
                onOpenConnect = onOpenConnect,
                onOpenBtScanner = {
                    showBtScannerSheet = true
                    if (state.isBluetoothEnabled && state.hasBtScanPermission && !state.isBtScanning) {
                        onStartBtScan()
                    }
                }
            )

            ConnectionAlertBanner(
                connectionState = state.activeConnectionState,
                controlMode = state.controlMode,
                actionLabel = if (canQuickReconnectBt) "Sambungkan" else "Koneksi",
                onAction = {
                    if (canQuickReconnectBt) onReconnectLastBt() else onOpenConnect()
                }
            )

            ControlMasterDock(
                state = state,
                safetyLocked = safetyLocked,
                lockHintHighlighted = lockHintHighlighted,
                onToggleSafetyLock = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    safetyLocked = !safetyLocked
                },
                onLockedMasterAttempt = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    lockHintHighlighted = true
                },
                onAllOn = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onAllOn()
                },
                onAllOff = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onAllOff()
                },
                onSync = onSync
            )

            // Group Filter Chip Rail (Semua | Grup 1–4)
            RoomFilterChipRow(
                channels = state.channels,
                selectedRoomKey = selectedRoomKey,
                accent = accent,
                onAccent = onAccent,
                onSelectRoomKey = { key ->
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    selectedRoomKey = key
                }
            )

            // Uniform 2x4 (phone) / 4x2 (tablet) 8-Channel Relay Grid
            val isOffline = !state.isActiveTransportConnected
            if (displayedChannels.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = cs.surfaceContainerLow,
                    border = BorderStroke(1.dp, cs.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FilterListOff,
                            contentDescription = null,
                            tint = cs.onSurfaceVariant,
                            modifier = Modifier.size(26.dp)
                        )
                        Text(
                            text = "Belum ada saklar di grup ini",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = cs.onSurface
                        )
                        FilledTonalButton(
                            onClick = { selectedRoomKey = "ALL" },
                            shape = CircleShape,
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text("Tampilkan Semua")
                        }
                    }
                }
            } else {
                val rows = displayedChannels.chunked(columns)
                val fillRowsVertically = !isCompactHeight && selectedRoom == null
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (fillRowsVertically) Modifier.weight(1f) else Modifier),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    rows.forEach { rowChannels ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    if (fillRowsVertically) Modifier.weight(1f)
                                    else Modifier.height(112.dp)
                                ),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            rowChannels.forEach { channel ->
                                val isPending = state.isSequencing || (channel.index in pendingChannels)
                                RelaySwitchTile(
                                    channel = channel,
                                    timer = state.activeTimers[channel.index],
                                    controlMode = state.controlMode,
                                    enabled = !state.isSequencing && !state.isSystemActionRunning,
                                    isPending = isPending,
                                    isOffline = isOffline,
                                    onToggle = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        if (state.isActiveTransportConnected) {
                                            pendingChannels = pendingChannels + channel.index
                                            scope.launch {
                                                delay(450L)
                                                pendingChannels = pendingChannels - channel.index
                                            }
                                        }
                                        onToggleRelay(channel.index)
                                    },
                                    onConfigure = { editingChannel = channel },
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                )
                            }
                            repeat(columns - rowChannels.size) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showBtScannerSheet) {
        ModalBottomSheet(
            onDismissRequest = {
                showBtScannerSheet = false
                if (state.isBtScanning) onStopBtScan()
            },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = cs.surface
        ) {
            BluetoothScannerSheetContent(
                state = state,
                onRequestBtPermissions = onRequestBtPermissions,
                onStartScan = onStartBtScan,
                onStopScan = onStopBtScan,
                onConnectBt = { device ->
                    onConnectBt(device)
                    showBtScannerSheet = false
                },
                onDisconnectBt = onDisconnectBt,
                onOpenFullConnectTab = {
                    showBtScannerSheet = false
                    if (state.isBtScanning) onStopBtScan()
                    onOpenConnect()
                }
            )
        }
    }

    editingChannel?.let { target ->
        ChannelCustomizationDialog(
            channel = target,
            activeTimer = state.activeTimers[target.index],
            onDismiss = { editingChannel = null },
            onOpenTimer = {
                editingChannel = null
                timerChannel = target
            },
            onSave = { newName, newIcon, newRoom ->
                onUpdateChannel(target.index, newName, newIcon, newRoom)
                editingChannel = null
            }
        )
    }

    timerChannel?.let { target ->
        ChannelTimerDialog(
            channel = target,
            activeTimer = state.activeTimers[target.index],
            onDismiss = { timerChannel = null },
            onSetTimer = { mins, turnOn -> onSetTimer(target.index, mins, turnOn) },
            onCancelTimer = { onCancelTimer(target.index) }
        )
    }
}

@Composable
private fun RoomFilterChipRow(
    channels: List<RelayChannel>,
    selectedRoomKey: String,
    accent: androidx.compose.ui.graphics.Color,
    onAccent: androidx.compose.ui.graphics.Color,
    onSelectRoomKey: (String) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val counts = remember(channels) {
        channels.groupingBy { it.room }.eachCount()
    }
    val onCounts = remember(channels) {
        channels.filter { it.isOn }.groupingBy { it.room }.eachCount()
    }
    val totalOn = remember(channels) { channels.count { it.isOn } }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FilterPillChip(
            label = "Semua",
            badgeText = "$totalOn/${channels.size}",
            selected = selectedRoomKey == "ALL",
            accent = accent,
            onAccent = onAccent,
            testTag = "room_filter_all",
            onClick = { onSelectRoomKey("ALL") }
        )
        RelayRoom.entries.forEach { room ->
            val count = counts[room] ?: 0
            val activeCount = onCounts[room] ?: 0
            FilterPillChip(
                label = room.label,
                badgeText = if (count > 0) "$activeCount/$count" else "0",
                selected = selectedRoomKey == room.key,
                accent = accent,
                onAccent = onAccent,
                testTag = "room_filter_${room.key}",
                onClick = { onSelectRoomKey(room.key) }
            )
        }
    }
}

@Composable
private fun FilterPillChip(
    label: String,
    badgeText: String,
    selected: Boolean,
    accent: androidx.compose.ui.graphics.Color,
    onAccent: androidx.compose.ui.graphics.Color,
    testTag: String,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val bg by animateColorAsState(
        targetValue = if (selected) accent else cs.surface,
        label = "room_chip_bg_$testTag"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) onAccent else cs.onSurface,
        label = "room_chip_fg_$testTag"
    )
    val border by animateColorAsState(
        targetValue = if (selected) accent else cs.outlineVariant,
        label = "room_chip_border_$testTag"
    )

    Box(
        modifier = Modifier
            .height(48.dp)
            .tactilePressScale(interaction, pressedScale = 0.95f)
            .clickable(
                interactionSource = interaction,
                indication = ripple(bounded = false, color = accent),
                role = Role.Tab,
                onClick = onClick
            )
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = CircleShape,
            color = bg,
            border = BorderStroke(1.dp, border)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                    ),
                    color = fg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            if (selected) onAccent.copy(alpha = 0.22f)
                            else cs.surfaceContainerHigh
                        )
                        .padding(horizontal = 6.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = if (selected) onAccent else cs.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
