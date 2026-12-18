package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.BluetoothDeviceInfo
import com.example.ui.components.BluetoothConnectLayer
import com.example.ui.components.BlynkConnectLayer
import com.example.ui.components.WifiApSetupLayer
import com.example.viewmodel.SmartSwitchUiState

private enum class ConnectSubTab(val label: String, val icon: ImageVector) {
    BLUETOOTH("Bluetooth", Icons.Rounded.Bluetooth),
    CLOUD("Blynk", Icons.Rounded.CloudQueue),
    AP("Atur WiFi", Icons.Rounded.Wifi)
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
    modifier: Modifier = Modifier
) {
    var selectedSubTab by rememberSaveable { mutableStateOf(ConnectSubTab.BLUETOOTH) }
    val cs = MaterialTheme.colorScheme
    val topGlowTarget = when (selectedSubTab) {
        ConnectSubTab.BLUETOOTH -> cs.primary.copy(alpha = 0.10f)
        ConnectSubTab.CLOUD -> cs.secondary.copy(alpha = 0.10f)
        ConnectSubTab.AP -> cs.tertiary.copy(alpha = 0.10f)
    }
    val topGlow by animateColorAsState(targetValue = topGlowTarget, label = "conn_top_glow")
    val bgBrush = remember(cs.background, topGlow) {
        Brush.verticalGradient(colors = listOf(topGlow, cs.background, cs.background))
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bgBrush),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 860.dp)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Koneksi & Pengaturan",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = cs.onBackground
            )

            // Compact Smart Auto-Switch Strip
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = cs.surface,
                border = BorderStroke(
                    1.dp,
                    if (state.smartAutoSwitch) cs.primary.copy(alpha = 0.45f) else cs.outlineVariant
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoMode,
                            contentDescription = null,
                            tint = if (state.smartAutoSwitch) cs.primary else cs.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(
                                text = "Auto-Switch Pintar",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = cs.onSurface
                            )
                            Text(
                                text = "Otomatis pindah Bluetooth ↔ Blynk sesuai jangkauan",
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant,
                                maxLines = 1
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

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = cs.surfaceContainer,
                border = BorderStroke(1.dp, cs.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ConnectSubTab.entries.forEach { tab ->
                        val active = tab == selectedSubTab
                        val tabAccent = when (tab) {
                            ConnectSubTab.BLUETOOTH -> cs.primary
                            ConnectSubTab.CLOUD -> cs.secondary
                            ConnectSubTab.AP -> cs.tertiary
                        }
                        val tabOnAccent = when (tab) {
                            ConnectSubTab.BLUETOOTH -> cs.onPrimary
                            ConnectSubTab.CLOUD -> cs.onSecondary
                            ConnectSubTab.AP -> cs.onTertiary
                        }
                        val bg by animateColorAsState(
                            targetValue = if (active) tabAccent else Color.Transparent,
                            label = "conn_tab_bg_${tab.name}"
                        )
                        val fg by animateColorAsState(
                            targetValue = if (active) tabOnAccent else cs.onSurfaceVariant,
                            label = "conn_tab_fg_${tab.name}"
                        )
                        Surface(
                            onClick = { selectedSubTab = tab },
                            shape = RoundedCornerShape(11.dp),
                            color = bg,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("connect_subtab_${tab.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxSize(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = tab.icon,
                                    contentDescription = null,
                                    tint = fg,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = fg,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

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
                        onResetApState = onResetApState
                    )
                }
            }
        }
    }
}
