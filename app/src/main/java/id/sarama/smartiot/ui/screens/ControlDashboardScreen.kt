package id.sarama.smartiot.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import id.sarama.smartiot.model.AppStylePreset
import id.sarama.smartiot.model.BluetoothDeviceInfo
import id.sarama.smartiot.model.ControlMode
import id.sarama.smartiot.model.RelayChannel
import id.sarama.smartiot.model.RelayIconType
import id.sarama.smartiot.model.RelayRoom
import id.sarama.smartiot.ui.components.BluetoothScannerSheetContent
import id.sarama.smartiot.ui.components.ChannelCustomizationDialog
import id.sarama.smartiot.ui.components.ChannelTimerDialog
import id.sarama.smartiot.ui.components.ConnectionAlertBanner
import id.sarama.smartiot.ui.components.ControlHeaderBar
import id.sarama.smartiot.ui.components.ControlMasterDock
import id.sarama.smartiot.ui.components.DeviceSwitcherDialog
import id.sarama.smartiot.ui.components.RelaySwitchTile
import id.sarama.smartiot.ui.components.RelayTileLayout
import id.sarama.smartiot.ui.components.tactilePressScale
import id.sarama.smartiot.ui.theme.JetBrainsMonoFontFamily
import id.sarama.smartiot.ui.theme.LocalOemPalette
import id.sarama.smartiot.viewmodel.SmartSwitchUiState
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
    onSelectDevice: (String) -> Unit = {},
    onAddDevice: (String) -> Unit = {},
    onRenameDevice: (String, String) -> Unit = { _, _ -> },
    onDeleteDevice: (String) -> Unit = {},
    onCycleTheme: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val cs = MaterialTheme.colorScheme
    var showDeviceSwitcher by remember { mutableStateOf(false) }
    val isDark = LocalOemPalette.current.isDark
    val scope = rememberCoroutineScope()
    val isBlynkMode = state.controlMode == ControlMode.CLOUD
    val accent = if (isBlynkMode) cs.secondary else cs.primary
    val onAccent = if (isBlynkMode) cs.onSecondary else cs.onPrimary

    var safetyLocked by rememberSaveable { mutableStateOf(true) }
    var lockHintHighlighted by remember { mutableStateOf(false) }
    var pendingChannels by remember { mutableStateOf<Set<Int>>(emptySet()) }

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
        val tileLayout = when (state.stylePreset) {
            AppStylePreset.CYBER_STRIP -> RelayTileLayout.COMMAND_STRIP
            AppStylePreset.CYBER_HUD -> RelayTileLayout.NEON_HUD
            AppStylePreset.CYBER_MATRIX -> RelayTileLayout.MATRIX_PAD
            else -> RelayTileLayout.STANDARD
        }
        val columns = when (tileLayout) {
            RelayTileLayout.COMMAND_STRIP -> if (isWide) 2 else 1
            RelayTileLayout.MATRIX_PAD -> 4
            RelayTileLayout.NEON_HUD,
            RelayTileLayout.STANDARD -> if (isWide) 4 else 2
        }
        val needsVerticalScroll = isCompactHeight ||
            tileLayout == RelayTileLayout.COMMAND_STRIP ||
            tileLayout == RelayTileLayout.MATRIX_PAD

        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 960.dp)
                .then(
                    if (needsVerticalScroll) Modifier.verticalScroll(rememberScrollState())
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
                },
                onOpenDeviceSwitcher = { showDeviceSwitcher = true },
                onCycleTheme = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onCycleTheme()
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

            if (showDeviceSwitcher) {
                DeviceSwitcherDialog(
                    devices = state.devices,
                    activeDeviceId = state.activeDeviceId,
                    onSelectDevice = onSelectDevice,
                    onAddDevice = onAddDevice,
                    onRenameDevice = onRenameDevice,
                    onDeleteDevice = onDeleteDevice,
                    onDismiss = { showDeviceSwitcher = false }
                )
            }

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

            // 8-Channel Relay Grid adapted to selected visual style preset
            val isOffline = !state.isActiveTransportConnected
            val hasActiveRelays = state.activeRelayCount > 0 && !isOffline
            val activeBreathePhase: Float
            val activeOrbitDeg: Float
            if (hasActiveRelays) {
                val kineticTransition = rememberInfiniteTransition(label = "cockpit_kinetic_loop")
                val breathe by kineticTransition.animateFloat(
                    initialValue = 0f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 2800, easing = FastOutSlowInEasing),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "kinetic_breathe"
                )
                val orbit by kineticTransition.animateFloat(
                    initialValue = 0f,
                    targetValue = 360f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 4600, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart
                    ),
                    label = "kinetic_orbit"
                )
                activeBreathePhase = breathe
                activeOrbitDeg = orbit
            } else {
                activeBreathePhase = 0f
                activeOrbitDeg = 0f
            }

            val rows = state.channels.chunked(columns)
            val fillRowsVertically = !needsVerticalScroll
            val gridGap = when (tileLayout) {
                RelayTileLayout.COMMAND_STRIP -> 6.dp
                RelayTileLayout.MATRIX_PAD -> 6.dp
                else -> 8.dp
            }
            val fixedRowHeight = when (tileLayout) {
                RelayTileLayout.COMMAND_STRIP -> 60.dp
                RelayTileLayout.MATRIX_PAD -> 136.dp
                else -> 114.dp
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (fillRowsVertically) Modifier.weight(1f) else Modifier),
                verticalArrangement = Arrangement.spacedBy(gridGap)
            ) {
                rows.forEach { rowChannels ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (fillRowsVertically) Modifier.weight(1f)
                                else Modifier.height(fixedRowHeight)
                            ),
                        horizontalArrangement = Arrangement.spacedBy(gridGap)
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
                                layout = tileLayout,
                                activeBreathePhase = activeBreathePhase,
                                activeOrbitDeg = activeOrbitDeg,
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

            if (tileLayout == RelayTileLayout.MATRIX_PAD) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = cs.surfaceContainerLow,
                    border = BorderStroke(1.dp, cs.secondary.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${state.activeRelayCount} dari ${state.channels.size} Saklar Aktif",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = cs.secondary
                        )
                        Text(
                            text = if (isBlynkMode) "BLYNK CLOUD" else "BLUETOOTH",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = cs.primary
                        )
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
