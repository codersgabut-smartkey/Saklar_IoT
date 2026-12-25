package id.sarama.smartiot.ui.components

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
import androidx.compose.material.icons.automirrored.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.BluetoothDisabled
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.sarama.smartiot.R
import id.sarama.smartiot.data.BluetoothRelayManager
import id.sarama.smartiot.model.BluetoothDeviceInfo
import id.sarama.smartiot.model.ConnectionState
import id.sarama.smartiot.model.FirmwareSpec
import id.sarama.smartiot.viewmodel.SmartSwitchUiState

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
    val connectingDetail = (state.btConnectionState as? ConnectionState.Connecting)?.detail

    var showAllBtDevices by rememberSaveable { mutableStateOf(false) }
    val profileNameByAddress = state.devices
        .filter { it.btAddress.isNotBlank() }
        .associate { it.btAddress.lowercase() to it.name }
    val knownProfileAddresses = profileNameByAddress.keys

    val nearbyOnly = state.discoveredDevices.filterNot { found ->
        state.pairedDevices.any { paired -> paired.address.equals(found.address, ignoreCase = true) }
    }
    val visibleNearby = nearbyOnly.filter {
        BluetoothRelayManager.shouldDisplayDevice(it, showAllBtDevices, knownProfileAddresses)
    }
    val visiblePaired = state.pairedDevices.filter {
        BluetoothRelayManager.shouldDisplayDevice(it, showAllBtDevices, knownProfileAddresses)
    }
    val hiddenCount = (nearbyOnly.size - visibleNearby.size) + (state.pairedDevices.size - visiblePaired.size)

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = cs.surface,
        border = BorderStroke(1.dp, cs.outlineVariant),
        modifier = modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "BT (Lokal)",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = cs.onSurface
                        )
                        OemMonoBadge(
                            text = "PIN ${FirmwareSpec.BT_DEFAULT_PIN}",
                            containerColor = cs.primaryContainer,
                            contentColor = cs.primary,
                            borderColor = cs.primary.copy(alpha = 0.35f)
                        )
                    }
                    Text(
                        text = "Jarak dekat tanpa internet • Perangkat: ${FirmwareSpec.DEVICE_HOSTNAME}",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(0.dp)) {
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
                            contentDescription = "Pengaturan Bluetooth ponsel",
                            tint = cs.onSurfaceVariant
                        )
                    }
                }
            }

            // Standardized 5-State Connection Banner
            val (bannerState, bannerTitle) = when (val conn = state.btConnectionState) {
                is ConnectionState.Connected -> OemVisualState.ACTIVE to "Terhubung langsung • ${conn.detail}"
                is ConnectionState.Connecting -> OemVisualState.PENDING to "Menghubungkan ke ${conn.detail}…"
                is ConnectionState.Error -> OemVisualState.ERROR to conn.message
                ConnectionState.Disconnected -> OemVisualState.OFFLINE to "Belum terhubung • Pindai atau pilih ${FirmwareSpec.DEVICE_HOSTNAME}"
            }
            OemStatusBanner(state = bannerState, title = bannerTitle)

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
                        imageVector = if (state.isBtScanning) {
                            Icons.Rounded.StopCircle
                        } else {
                            Icons.AutoMirrored.Rounded.BluetoothSearching
                        },
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (state.isBtScanning) "Hentikan Pemindaian" else "Pindai Perangkat Sekitar",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                AnimatedVisibility(visible = state.isBtScanning) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(4.dp)),
                        color = cs.primary,
                        trackColor = cs.surfaceContainerHighest
                    )
                }
            }

            if (state.lastBtAddress.isNotBlank() && state.hasBtPermission && state.isBluetoothEnabled) {
                val isConnected = state.btConnectionState is ConnectionState.Connected
                val isConnecting = state.btConnectionState is ConnectionState.Connecting
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = cs.primaryContainer.copy(alpha = 0.42f),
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
                                    "Perangkat utama • Terhubung"
                                } else {
                                    "Perangkat utama • Ketuk Sambung"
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
                                    Text("Sambung", maxLines = 1)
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

            when {
                !state.isBluetoothSupported -> {
                    EmptyBtBanner(
                        title = "Bluetooth Tidak Tersedia",
                        body = "Ponsel ini tidak mendukung Bluetooth. Gunakan jalur Blynk untuk kendali lewat internet."
                    )
                }

                !state.hasBtPermission -> {
                    EmptyBtBanner(
                        title = "Izin Bluetooth Diperlukan",
                        body = "Izinkan aplikasi mengakses Bluetooth untuk memindai dan mengontrol ${FirmwareSpec.DEVICE_HOSTNAME}.",
                        actionLabel = "Izinkan Bluetooth",
                        actionTag = "grant_bt_permission_button",
                        onAction = onRequestBtPermissions
                    )
                }

                !state.isBluetoothEnabled -> {
                    EmptyBtBanner(
                        title = "Bluetooth Ponsel Nonaktif",
                        body = "Aktifkan Bluetooth pada ponsel Anda untuk menyambung otomatis ke perangkat tersimpan.",
                        actionLabel = "Aktifkan Bluetooth",
                        actionTag = "enable_bt_button",
                        onAction = {
                            try {
                                context.startActivity(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                            } catch (_: SecurityException) {
                                onRequestBtPermissions()
                            } catch (_: Exception) {
                            }
                        }
                    )
                }

                nearbyOnly.isEmpty() && state.pairedDevices.isEmpty() -> {
                    EmptyBtBanner(
                        title = if (state.isBtScanning) "Sedang Memindai Perangkat…" else "Belum Ada Perangkat Ditemukan",
                        body = "Tekan Pindai di atas atau pasangkan ${FirmwareSpec.DEVICE_HOSTNAME} di Pengaturan Bluetooth ponsel (PIN: ${FirmwareSpec.BT_DEFAULT_PIN}).",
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (!showAllBtDevices) {
                                "Khusus Sarama" + if (hiddenCount > 0) " • $hiddenCount lain disembunyikan" else ""
                            } else {
                                "Menampilkan semua perangkat"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        FilterChip(
                            selected = showAllBtDevices,
                            onClick = { showAllBtDevices = !showAllBtDevices },
                            label = { Text("Tampilkan semua", maxLines = 1) },
                            modifier = Modifier.testTag("bt_filter_all_chip")
                        )
                    }

                    if (visibleNearby.isEmpty() && visiblePaired.isEmpty() && !showAllBtDevices && hiddenCount > 0) {
                        EmptyBtBanner(
                            title = "Belum Ada Modul Sarama",
                            body = "$hiddenCount perangkat lain disembunyikan. Pastikan ${FirmwareSpec.DEVICE_HOSTNAME} menyala, atau tampilkan semua perangkat.",
                            actionLabel = "Tampilkan Semua Perangkat",
                            actionTag = "bt_show_all_empty_button",
                            onAction = { showAllBtDevices = true }
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (visibleNearby.isNotEmpty()) {
                                item(key = "section_nearby") {
                                    Text(
                                        text = "DITEMUKAN DI SEKITAR (${visibleNearby.size})",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = cs.primary
                                    )
                                }
                                items(visibleNearby, key = { "discovered_${it.address}" }) { device ->
                                    val isActiveDevice = state.btConnectionState is ConnectionState.Connected && (
                                        (state.lastBtAddress.isNotBlank() && device.address.equals(state.lastBtAddress, ignoreCase = true)) ||
                                            (state.lastBtAddress.isBlank() && connectedDetail == device.name)
                                        )
                                    val isConnectingThisDevice = connectingDetail != null && (
                                        connectingDetail == device.name ||
                                            connectingDetail.equals(device.address, ignoreCase = true)
                                        )
                                    BluetoothDeviceCardRow(
                                        device = device,
                                        isConnectingThisDevice = isConnectingThisDevice,
                                        isConnectedHere = isActiveDevice,
                                        onConnect = { onConnectBt(device) },
                                        tagPrefix = "connect_discovered_bt",
                                        profileLabel = profileNameByAddress[device.address.lowercase()]
                                    )
                                }
                            }

                            if (visiblePaired.isNotEmpty()) {
                                item(key = "section_paired") {
                                    Text(
                                        text = "SUDAH DIPASANGKAN (${visiblePaired.size})",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = cs.onSurfaceVariant,
                                        modifier = Modifier.padding(top = if (visibleNearby.isNotEmpty()) 4.dp else 0.dp)
                                    )
                                }
                                items(visiblePaired, key = { it.address }) { device ->
                                    val liveMatch = state.discoveredDevices.firstOrNull {
                                        it.address.equals(device.address, ignoreCase = true)
                                    }
                                    val isActiveDevice = state.btConnectionState is ConnectionState.Connected && (
                                        (state.lastBtAddress.isNotBlank() && device.address.equals(state.lastBtAddress, ignoreCase = true)) ||
                                            (state.lastBtAddress.isBlank() && connectedDetail == device.name)
                                        )
                                    val isConnectingThisDevice = connectingDetail != null && (
                                        connectingDetail == device.name ||
                                            connectingDetail.equals(device.address, ignoreCase = true)
                                        )
                                    BluetoothDeviceCardRow(
                                        device = if (liveMatch != null) {
                                            device.copy(rssi = liveMatch.rssi, transportType = liveMatch.transportType)
                                        } else {
                                            device
                                        },
                                        isConnectingThisDevice = isConnectingThisDevice,
                                        isConnectedHere = isActiveDevice,
                                        onConnect = { onConnectBt(device) },
                                        tagPrefix = "connect_bt",
                                        profileLabel = profileNameByAddress[device.address.lowercase()]
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyBtBanner(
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
            border = BorderStroke(1.dp, cs.outlineVariant),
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
