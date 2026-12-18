package com.example.ui.components

import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BluetoothDisabled
import androidx.compose.material.icons.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SettingsBluetooth
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.BluetoothDeviceInfo
import com.example.model.ConnectionState
import com.example.model.FirmwareSpec
import com.example.viewmodel.SmartSwitchUiState

@Composable
fun BluetoothConnectLayer(
    state: SmartSwitchUiState,
    onRequestBtPermissions: () -> Unit,
    onRefreshPairedDevices: () -> Unit,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onConnectBt: (BluetoothDeviceInfo) -> Unit,
    onReconnectLastBt: () -> Unit,
    onForgetSavedBt: () -> Unit,
    onDisconnectBt: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val connectedDetail = (state.btConnectionState as? ConnectionState.Connected)?.detail

    val nearbyOnly = state.discoveredDevices.filterNot { found ->
        state.pairedDevices.any { paired -> paired.address.equals(found.address, ignoreCase = true) }
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = cs.surface,
        border = BorderStroke(1.dp, cs.outlineVariant),
        modifier = modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header + Quick Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Koneksi Bluetooth Serial & BLE",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = cs.onSurface
                    )
                    Text(
                        text = when (val conn = state.btConnectionState) {
                            is ConnectionState.Connected -> "Terhubung ke ${conn.detail}"
                            is ConnectionState.Connecting -> "Menghubungkan ke ${conn.detail}…"
                            is ConnectionState.Error -> conn.message
                            ConnectionState.Disconnected -> "Pindai atau pilih perangkat di bawah"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = when (state.btConnectionState) {
                            is ConnectionState.Connected -> cs.primary
                            is ConnectionState.Error -> cs.error
                            else -> cs.onSurfaceVariant
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    IconButton(
                        onClick = onRefreshPairedDevices,
                        modifier = Modifier.testTag("refresh_bt_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = stringResource(R.string.cd_refresh_devices),
                            tint = cs.primary
                        )
                    }
                    IconButton(
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                            }
                        },
                        modifier = Modifier.testTag("open_bt_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SettingsBluetooth,
                            contentDescription = "Pengaturan Bluetooth HP",
                            tint = cs.onSurfaceVariant
                        )
                    }
                }
            }

            // Active Scan Button & Progress
            if (state.isBluetoothSupported && state.hasBtPermission && state.isBluetoothEnabled) {
                Button(
                    onClick = {
                        if (!state.hasBtScanPermission) {
                            onRequestBtPermissions()
                        } else if (state.isBtScanning) {
                            onStopScan()
                        } else {
                            onStartScan()
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (state.isBtScanning) cs.tertiary else cs.primary,
                        contentColor = if (state.isBtScanning) cs.onTertiary else cs.onPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("bt_scan_toggle_button")
                ) {
                    Icon(
                        imageVector = if (state.isBtScanning) Icons.Rounded.StopCircle else Icons.Rounded.BluetoothSearching,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (state.isBtScanning) "Hentikan Pemindaian" else "Pindai Perangkat Sekitar (Serial / BLE)",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                AnimatedVisibility(visible = state.isBtScanning) {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = cs.primary,
                        trackColor = cs.surfaceContainerHighest
                    )
                }
            }

            // Saved Device Auto-Reconnect Card
            if (state.lastBtAddress.isNotBlank() && state.hasBtPermission && state.isBluetoothEnabled) {
                val isConnected = state.btConnectionState is ConnectionState.Connected
                val isConnecting = state.btConnectionState is ConnectionState.Connecting
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = cs.primaryContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.History,
                            contentDescription = null,
                            tint = cs.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = state.lastBtName.ifBlank { state.lastBtAddress },
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = cs.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isConnected) {
                                    "Aktif • Otomatis terhubung saat dibuka"
                                } else {
                                    "Tersimpan • Auto-connect instan aktif"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (!isConnected) {
                            FilledTonalButton(
                                onClick = onReconnectLastBt,
                                enabled = !isConnecting,
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("reconnect_last_bt_button")
                            ) {
                                if (isConnecting) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Text("Hubungkan", maxLines = 1)
                                }
                            }
                        }
                        IconButton(
                            onClick = onForgetSavedBt,
                            modifier = Modifier.testTag("forget_saved_bt_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Hapus perangkat tersimpan",
                                tint = cs.error
                            )
                        }
                    }
                }
            }

            if (state.btConnectionState is ConnectionState.Connected) {
                OutlinedButton(
                    onClick = onDisconnectBt,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("disconnect_bt_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LinkOff,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Putuskan Koneksi")
                }
            }

            // State-specific content
            when {
                !state.isBluetoothSupported -> {
                    EmptyStateBanner(
                        title = "Bluetooth Tidak Tersedia",
                        body = "HP ini tidak mendukung Bluetooth. Gunakan tab Blynk untuk kontrol via internet."
                    )
                }

                !state.hasBtPermission -> {
                    EmptyStateBanner(
                        title = "Izin Bluetooth Diperlukan",
                        body = "Izinkan aplikasi mengakses Bluetooth agar bisa memindai dan menghubungkan saklar pintar.",
                        actionLabel = "Izinkan Bluetooth",
                        actionTag = "grant_bt_permission_button",
                        onAction = onRequestBtPermissions
                    )
                }

                !state.isBluetoothEnabled -> {
                    EmptyStateBanner(
                        title = "Bluetooth HP Nonaktif",
                        body = "Aktifkan Bluetooth pada HP Anda. Aplikasi akan langsung terhubung otomatis ke perangkat tersimpan.",
                        actionLabel = "Aktifkan Bluetooth",
                        actionTag = "enable_bt_button",
                        onAction = {
                            runCatching {
                                context.startActivity(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                            }
                        }
                    )
                }

                nearbyOnly.isEmpty() && state.pairedDevices.isEmpty() -> {
                    EmptyStateBanner(
                        title = if (state.isBtScanning) "Sedang Memindai Perangkat…" else "Belum Ada Perangkat Ditemukan",
                        body = "Tekan tombol Pindai di atas atau pasangkan ${FirmwareSpec.DEVICE_HOSTNAME} di Pengaturan Bluetooth HP (PIN: ${FirmwareSpec.BT_DEFAULT_PIN}).",
                        actionLabel = "Buka Pengaturan Bluetooth",
                        actionTag = "pair_bt_settings_button",
                        onAction = {
                            runCatching {
                                context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                            }
                        }
                    )
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (nearbyOnly.isNotEmpty()) {
                            item(key = "section_nearby") {
                                Text(
                                    text = "PERANGKAT TERDETEKSI (${nearbyOnly.size})",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = cs.primary
                                )
                            }
                            items(nearbyOnly, key = { "discovered_${it.address}" }) { device ->
                                BluetoothDeviceCardRow(
                                    device = device,
                                    isConnecting = state.btConnectionState is ConnectionState.Connecting,
                                    isConnectedHere = connectedDetail == device.name,
                                    onConnect = { onConnectBt(device) },
                                    tagPrefix = "connect_discovered_bt"
                                )
                            }
                        }

                        if (state.pairedDevices.isNotEmpty()) {
                            item(key = "section_paired") {
                                Text(
                                    text = "PERANGKAT TERPASANG (${state.pairedDevices.size})",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = cs.onSurfaceVariant,
                                    modifier = Modifier.padding(top = if (nearbyOnly.isNotEmpty()) 4.dp else 0.dp)
                                )
                            }
                            items(state.pairedDevices, key = { it.address }) { device ->
                                val liveMatch = state.discoveredDevices.firstOrNull {
                                    it.address.equals(device.address, ignoreCase = true)
                                }
                                BluetoothDeviceCardRow(
                                    device = if (liveMatch != null) {
                                        device.copy(rssi = liveMatch.rssi, transportType = liveMatch.transportType)
                                    } else {
                                        device
                                    },
                                    isConnecting = state.btConnectionState is ConnectionState.Connecting,
                                    isConnectedHere = connectedDetail == device.name,
                                    onConnect = { onConnectBt(device) },
                                    tagPrefix = "connect_bt"
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyStateBanner(
    title: String,
    body: String,
    actionLabel: String? = null,
    actionTag: String? = null,
    onAction: (() -> Unit)? = null
) {
    val cs = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = cs.surfaceContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Rounded.BluetoothDisabled,
                    contentDescription = null,
                    tint = cs.onSurfaceVariant,
                    modifier = Modifier.size(30.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = cs.onSurface
                )
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant
                )
                if (actionLabel != null && onAction != null) {
                    Button(
                        onClick = onAction,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .let { m -> if (actionTag != null) m.testTag(actionTag) else m }
                    ) {
                        Text(actionLabel)
                    }
                }
            }
        }
    }
}
