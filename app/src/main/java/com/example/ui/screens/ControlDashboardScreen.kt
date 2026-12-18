package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.example.model.BluetoothDeviceInfo
import com.example.model.ControlMode
import com.example.model.FirmwareSpec
import com.example.model.RelayChannel
import com.example.model.RelayIconType
import com.example.model.RelayRoom
import com.example.model.SmartScene
import com.example.ui.components.BluetoothScannerSheetContent
import com.example.ui.components.ChannelCustomizationDialog
import com.example.ui.components.ChannelTimerDialog
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.ControlHeaderBar
import com.example.ui.components.ControlMasterDock
import com.example.ui.components.RelaySwitchTile
import com.example.ui.components.SceneEditorDialog
import com.example.ui.components.ScenesBottomSheetContent
import com.example.viewmodel.SmartSwitchUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ControlDashboardScreen(
    state: SmartSwitchUiState,
    onModeChange: (ControlMode) -> Unit,
    onToggleRelay: (Int) -> Unit,
    onAllOn: () -> Unit,
    onAllOff: () -> Unit,
    onSync: () -> Unit,
    onRebootRequest: () -> Unit,
    onWifiSetupRequest: () -> Unit,
    onOpenConnect: () -> Unit,
    onUpdateChannel: (Int, String, RelayIconType, RelayRoom) -> Unit,
    onExecuteScene: (SmartScene) -> Unit,
    onSaveScene: (SmartScene) -> Unit,
    onDeleteScene: (String) -> Unit,
    onSetTimer: (Int, Int, Boolean) -> Unit,
    onCancelTimer: (Int) -> Unit,
    onRoomFilterChange: (RelayRoom?) -> Unit,
    onToggleActiveFilter: () -> Unit,
    onRequestBtPermissions: () -> Unit,
    onStartBtScan: () -> Unit,
    onStopBtScan: () -> Unit,
    onConnectBt: (BluetoothDeviceInfo) -> Unit,
    onDisconnectBt: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val cs = MaterialTheme.colorScheme
    val isBlynkMode = state.controlMode == ControlMode.CLOUD

    var editingChannel by remember { mutableStateOf<RelayChannel?>(null) }
    var timerChannel by remember { mutableStateOf<RelayChannel?>(null) }
    var showScenesSheet by remember { mutableStateOf(false) }
    var showBtScannerSheet by remember { mutableStateOf(false) }
    var editingScene by remember { mutableStateOf<SmartScene?>(null) }
    var creatingScene by remember { mutableStateOf(false) }
    var showRebootConfirm by remember { mutableStateOf(false) }
    var showWifiSetupConfirm by remember { mutableStateOf(false) }

    val topGlowTarget = if (isBlynkMode) cs.secondary.copy(alpha = 0.14f) else cs.primary.copy(alpha = 0.14f)
    val topGlow by animateColorAsState(targetValue = topGlowTarget, label = "mode_top_glow")
    val bgBrush = remember(cs.background, topGlow) {
        Brush.verticalGradient(colors = listOf(topGlow, cs.background, cs.background))
    }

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
                .widthIn(max = 920.dp)
                .then(
                    if (isCompactHeight) Modifier.verticalScroll(rememberScrollState())
                    else Modifier
                )
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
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

            ControlMasterDock(
                state = state,
                onAllOn = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onAllOn()
                },
                onAllOff = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onAllOff()
                },
                onRebootRequest = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    showRebootConfirm = true
                },
                onWifiSetupRequest = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    showWifiSetupConfirm = true
                },
                onSync = onSync,
                onOpenScenes = { showScenesSheet = true }
            )

            val rows = state.channels.chunked(columns)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (!isCompactHeight) Modifier.weight(1f) else Modifier),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rows.forEach { rowChannels ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (!isCompactHeight) Modifier.weight(1f)
                                else Modifier.height(102.dp)
                            ),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowChannels.forEach { channel ->
                            RelaySwitchTile(
                                channel = channel,
                                timer = state.activeTimers[channel.index],
                                controlMode = state.controlMode,
                                enabled = !state.isSequencing && !state.isSystemActionRunning,
                                onToggle = {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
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

    if (showScenesSheet) {
        ModalBottomSheet(
            onDismissRequest = { showScenesSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = cs.surface
        ) {
            ScenesBottomSheetContent(
                scenes = state.scenes,
                activeSceneLabel = state.activeSceneLabel,
                enabled = !state.isSequencing && !state.isSystemActionRunning,
                onExecute = { scene ->
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    showScenesSheet = false
                    onExecuteScene(scene)
                },
                onEdit = { scene ->
                    showScenesSheet = false
                    editingScene = scene
                },
                onCreate = {
                    showScenesSheet = false
                    creatingScene = true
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

    if (showRebootConfirm) {
        ConfirmActionDialog(
            title = "Restart Perangkat?",
            message = "Perangkat akan dimuat ulang selama beberapa detik. Lanjutkan?",
            icon = Icons.Rounded.RestartAlt,
            accentColor = cs.error,
            onConfirmText = "Ya, Restart",
            confirmColor = cs.error,
            confirmContentColor = Color.White,
            confirmTestTag = "confirm_reboot_yes",
            dismissTestTag = "confirm_reboot_no",
            onConfirm = {
                showRebootConfirm = false
                onRebootRequest()
            },
            onDismiss = { showRebootConfirm = false }
        )
    }

    if (showWifiSetupConfirm) {
        ConfirmActionDialog(
            title = "Atur Ulang WiFi Perangkat?",
            message = "Koneksi WiFi lama pada perangkat akan dihapus dan hotspot ${FirmwareSpec.AP_SSID} akan aktif untuk memilih jaringan WiFi baru. Lanjutkan?",
            icon = Icons.Rounded.Wifi,
            accentColor = cs.tertiary,
            onConfirmText = "Ya, Atur WiFi",
            confirmColor = cs.tertiary,
            confirmContentColor = cs.onTertiary,
            confirmTestTag = "confirm_ap_yes",
            dismissTestTag = "confirm_ap_no",
            onConfirm = {
                showWifiSetupConfirm = false
                onWifiSetupRequest()
            },
            onDismiss = { showWifiSetupConfirm = false }
        )
    }
}
