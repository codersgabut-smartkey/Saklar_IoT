package id.sarama.smartiot.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.sarama.smartiot.model.BluetoothDeviceInfo
import id.sarama.smartiot.ui.components.BluetoothConnectLayer
import id.sarama.smartiot.ui.components.BlynkConnectLayer
import id.sarama.smartiot.ui.components.OemSegmentItem
import id.sarama.smartiot.ui.components.OemSegmentedRail
import id.sarama.smartiot.ui.components.WifiApSetupLayer
import id.sarama.smartiot.viewmodel.SmartSwitchUiState

enum class ConnectSubTab {
    BLUETOOTH,
    CLOUD,
    AP
}

@Composable
fun ConnectSetupScreen(
    state: SmartSwitchUiState,
    onRequestBtPermissions: () -> Unit,
    onRefreshPairedDevices: () -> Unit,
    onStartBtScan: () -> Unit,
    onStopBtScan: () -> Unit,
    onConnectBt: (BluetoothDeviceInfo) -> Unit,
    onReconnectLastBt: () -> Unit,
    onForgetSavedBt: () -> Unit,
    onDisconnectBt: () -> Unit,
    onSaveBlynkConfig: (String, String) -> Unit,
    onScanApWifi: () -> Unit,
    onSubmitApConfig: (String, String, String) -> Unit,
    onResetApState: () -> Unit,
    onRequestWifiSetup: () -> Unit,
    onToggleSmartAutoSwitch: (Boolean) -> Unit,
    selectedSubTab: ConnectSubTab = ConnectSubTab.BLUETOOTH,
    onSelectSubTab: (ConnectSubTab) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Smart Auto-Switch Strip
        val isAutoPaused = state.smartAutoSwitch && state.manualModeOverride
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = cs.surface,
            border = BorderStroke(
                1.dp,
                when {
                    isAutoPaused -> cs.tertiary.copy(alpha = 0.6f)
                    state.smartAutoSwitch -> cs.primary.copy(alpha = 0.45f)
                    else -> cs.outlineVariant
                }
            ),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = when {
                            isAutoPaused -> cs.tertiaryContainer
                            state.smartAutoSwitch -> cs.primaryContainer
                            else -> cs.surfaceContainer
                        },
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoMode,
                            contentDescription = null,
                            tint = when {
                                isAutoPaused -> cs.tertiary
                                state.smartAutoSwitch -> cs.primary
                                else -> cs.onSurfaceVariant
                            },
                            modifier = Modifier.padding(7.dp)
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = "Pindah Jalur Otomatis",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = cs.onSurface
                        )
                        Text(
                            text = if (isAutoPaused) {
                                "Dijeda sementara • Jalur dipilih manual"
                            } else {
                                "BT saat dekat • Blynk saat jauh"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isAutoPaused) cs.tertiary else cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    if (isAutoPaused) {
                        TextButton(
                            onClick = { onToggleSmartAutoSwitch(true) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("resume_auto_switch_button")
                        ) {
                            Text(
                                text = "Lanjutkan",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = cs.tertiary
                            )
                        }
                    }
                    Switch(
                        checked = state.smartAutoSwitch,
                        onCheckedChange = onToggleSmartAutoSwitch,
                        modifier = Modifier.testTag("smart_auto_switch_toggle")
                    )
                }
            }
        }

        // 3-Channel Connectivity Rail: BT/BLE (Lokal) | Blynk (Internet) | Wi-Fi AP (Setup)
        OemSegmentedRail(
            items = listOf(
                OemSegmentItem(
                    value = ConnectSubTab.BLUETOOTH,
                    label = "BT",
                    icon = Icons.Rounded.Bluetooth,
                    accentColor = cs.primary,
                    onAccentColor = cs.onPrimary,
                    testTag = "connect_subtab_bluetooth"
                ),
                OemSegmentItem(
                    value = ConnectSubTab.CLOUD,
                    label = "Blynk",
                    icon = Icons.Rounded.CloudQueue,
                    accentColor = cs.secondary,
                    onAccentColor = cs.onSecondary,
                    testTag = "connect_subtab_cloud"
                ),
                OemSegmentItem(
                    value = ConnectSubTab.AP,
                    label = "Atur Wi-Fi",
                    icon = Icons.Rounded.Wifi,
                    accentColor = cs.tertiary,
                    onAccentColor = cs.onTertiary,
                    testTag = "connect_subtab_ap"
                )
            ),
            selected = selectedSubTab,
            onSelect = onSelectSubTab
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            when (selectedSubTab) {
                ConnectSubTab.BLUETOOTH -> BluetoothConnectLayer(
                    state = state,
                    onRequestBtPermissions = onRequestBtPermissions,
                    onRefreshPairedDevices = onRefreshPairedDevices,
                    onStartScan = onStartBtScan,
                    onStopScan = onStopBtScan,
                    onConnectBt = onConnectBt,
                    onReconnectLastBt = onReconnectLastBt,
                    onForgetSavedBt = onForgetSavedBt,
                    onDisconnectBt = onDisconnectBt
                )

                ConnectSubTab.CLOUD -> BlynkConnectLayer(
                    state = state,
                    onSaveBlynkConfig = onSaveBlynkConfig
                )

                ConnectSubTab.AP -> WifiApSetupLayer(
                    apState = state.apState,
                    savedBlynkToken = state.blynkToken,
                    controlMode = state.controlMode,
                    isSystemActionRunning = state.isSystemActionRunning,
                    onRequestWifiSetup = onRequestWifiSetup,
                    onScanApWifi = onScanApWifi,
                    onSubmitApConfig = onSubmitApConfig,
                    onResetApState = onResetApState,
                    activeDeviceId = state.activeDeviceId
                )
            }
        }
    }
}
