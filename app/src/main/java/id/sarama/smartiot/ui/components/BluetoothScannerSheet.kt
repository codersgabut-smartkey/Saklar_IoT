package id.sarama.smartiot.ui.components

import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.BluetoothDisabled
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.SettingsBluetooth
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.sarama.smartiot.data.BluetoothRelayManager
import id.sarama.smartiot.model.BluetoothDeviceInfo
import id.sarama.smartiot.model.BluetoothTransportType
import id.sarama.smartiot.model.ConnectionState
import id.sarama.smartiot.model.FirmwareSpec
import id.sarama.smartiot.ui.theme.JetBrainsMonoFontFamily
import id.sarama.smartiot.viewmodel.SmartSwitchUiState

@Composable
fun BluetoothScannerSheetContent(
    state: SmartSwitchUiState,
    onRequestBtPermissions: () -> Unit,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onConnectBt: (BluetoothDeviceInfo) -> Unit,
    onDisconnectBt: () -> Unit,
    onOpenFullConnectTab: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val isConnected = state.btConnectionState is ConnectionState.Connected
    val connectingDetail = (state.btConnectionState as? ConnectionState.Connecting)?.detail
    val connectedDetail = (state.btConnectionState as? ConnectionState.Connected)?.detail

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

    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp)
            .padding(bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = cs.primaryContainer,
                    border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.35f)),
                    modifier = Modifier.size(38.dp)
                ) {
                    Icon(
                        imageVector = if (state.isBtScanning) {
                            Icons.AutoMirrored.Rounded.BluetoothSearching
                        } else {
                            Icons.Rounded.Radar
                        },
                        contentDescription = null,
                        tint = cs.primary,
                        modifier = Modifier.padding(8.dp)
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "BT (Lokal)",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = cs.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        OemMonoBadge(
                            text = "PIN ${FirmwareSpec.BT_DEFAULT_PIN}",
                            containerColor = cs.primaryContainer,
                            contentColor = cs.primary,
                            borderColor = cs.primary.copy(alpha = 0.35f)
                        )
                    }
                    Text(
                        text = when (val conn = state.btConnectionState) {
                            is ConnectionState.Connected -> "Terhubung langsung • ${conn.detail}"
                            is ConnectionState.Connecting -> "Menghubungkan ke ${conn.detail}…"
                            is ConnectionState.Error -> conn.message
                            ConnectionState.Disconnected -> "Jarak dekat tanpa internet • Perangkat: ${FirmwareSpec.DEVICE_HOSTNAME}"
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
            }

            IconButton(
                onClick = {
                    runCatching {
                        context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                    }
                },
                modifier = Modifier.testTag("sheet_bt_settings_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.SettingsBluetooth,
                    contentDescription = "Pengaturan Bluetooth ponsel",
                    tint = cs.onSurfaceVariant
                )
            }
        }

        if (state.isBluetoothSupported && state.hasBtPermission && state.isBluetoothEnabled) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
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
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (state.isBtScanning) cs.tertiary else cs.primary,
                        contentColor = if (state.isBtScanning) cs.onTertiary else cs.onPrimary
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("sheet_bt_scan_toggle_button")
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
                        text = if (state.isBtScanning) "Hentikan Pindai" else "Pindai Perangkat",
                        maxLines = 1
                    )
                }

                if (isConnected) {
                    OutlinedButton(
                        onClick = onDisconnectBt,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("sheet_bt_disconnect_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LinkOff,
                            contentDescription = "Putuskan Bluetooth",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Putus", maxLines = 1)
                    }
                }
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

        when {
            !state.isBluetoothSupported -> {
                ScannerNoticeCard(
                    title = "Bluetooth Tidak Didukung",
                    body = "Perangkat ini tidak memiliki modul Bluetooth. Gunakan jalur Blynk (Internet) dari bilah atas."
                )
            }

            !state.hasBtPermission || !state.hasBtScanPermission -> {
                ScannerNoticeCard(
                    title = "Izin Bluetooth Diperlukan",
                    body = "Berikan izin Bluetooth untuk memindai dan menghubungkan perangkat ${FirmwareSpec.DEVICE_HOSTNAME}.",
                    actionLabel = "Izinkan Sekarang",
                    actionTag = "sheet_grant_bt_permission",
                    onAction = onRequestBtPermissions
                )
            }

            !state.isBluetoothEnabled -> {
                ScannerNoticeCard(
                    title = "Bluetooth Ponsel Nonaktif",
                    body = "Aktifkan Bluetooth pada ponsel Anda untuk memindai ${FirmwareSpec.DEVICE_HOSTNAME} (PIN ${FirmwareSpec.BT_DEFAULT_PIN}).",
                    actionLabel = "Aktifkan Bluetooth",
                    actionTag = "sheet_enable_bt_button",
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
                        modifier = Modifier.testTag("sheet_bt_filter_all_chip")
                    )
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (visibleNearby.isNotEmpty()) {
                        item(key = "hdr_nearby") {
                            Text(
                                text = "DITEMUKAN DI SEKITAR (${visibleNearby.size})",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = cs.primary,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                        items(visibleNearby, key = { "nearby_${it.address}" }) { device ->
                            val isActiveDevice = isConnected && (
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
                                tagPrefix = "sheet_nearby",
                                profileLabel = profileNameByAddress[device.address.lowercase()]
                            )
                        }
                    }

                    if (visiblePaired.isNotEmpty()) {
                        item(key = "hdr_paired") {
                            Text(
                                text = "SUDAH DIPASANGKAN (${visiblePaired.size})",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = cs.onSurfaceVariant,
                                modifier = Modifier.padding(top = if (visibleNearby.isNotEmpty()) 4.dp else 2.dp)
                            )
                        }
                        items(visiblePaired, key = { "paired_${it.address}" }) { device ->
                            val liveMatch = state.discoveredDevices.firstOrNull {
                                it.address.equals(device.address, ignoreCase = true)
                            }
                            val isActiveDevice = isConnected && (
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
                                tagPrefix = "sheet_paired",
                                profileLabel = profileNameByAddress[device.address.lowercase()]
                            )
                        }
                    }

                    if (visibleNearby.isEmpty() && visiblePaired.isEmpty()) {
                        item(key = "empty_devices") {
                            if (!showAllBtDevices && hiddenCount > 0) {
                                ScannerNoticeCard(
                                    title = "Belum Ada Modul Sarama",
                                    body = "$hiddenCount perangkat Bluetooth lain disembunyikan. Pastikan modul ${FirmwareSpec.DEVICE_HOSTNAME} menyala, atau tampilkan semua perangkat.",
                                    actionLabel = "Tampilkan Semua Perangkat",
                                    actionTag = "sheet_bt_show_all_empty_button",
                                    onAction = { showAllBtDevices = true }
                                )
                            } else {
                                ScannerNoticeCard(
                                    title = if (state.isBtScanning) "Memindai Perangkat Sekitar…" else "Belum Ada Perangkat Ditemukan",
                                    body = "Tekan \"Pindai Perangkat\" dan pastikan perangkat (${FirmwareSpec.DEVICE_HOSTNAME}, PIN ${FirmwareSpec.BT_DEFAULT_PIN}) menyala."
                                )
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.6f))

        FilledTonalButton(
            onClick = onOpenFullConnectTab,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("sheet_open_full_connect_button")
        ) {
            Text("Atur Blynk Internet & Wi-Fi Alat")
        }
    }
}

@Composable
internal fun BluetoothDeviceCardRow(
    device: BluetoothDeviceInfo,
    isConnectingThisDevice: Boolean,
    isConnectedHere: Boolean,
    onConnect: () -> Unit,
    tagPrefix: String,
    profileLabel: String? = null
) {
    val cs = MaterialTheme.colorScheme
    val isBleOnly = device.transportType == BluetoothTransportType.BLE_SERIAL
    val badgeBg = if (isBleOnly) cs.tertiaryContainer else cs.secondaryContainer
    val badgeFg = if (isBleOnly) cs.onTertiaryContainer else cs.onSecondaryContainer

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isConnectedHere) {
            cs.primaryContainer.copy(alpha = 0.42f)
        } else {
            cs.surfaceContainer
        },
        border = BorderStroke(
            1.dp,
            when {
                isConnectedHere -> cs.primary
                device.isSavedDevice -> cs.primary.copy(alpha = 0.45f)
                else -> cs.outlineVariant
            }
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = if (isConnectedHere) Icons.Rounded.BluetoothConnected else Icons.Rounded.Bluetooth,
                    contentDescription = null,
                    tint = if (isConnectedHere || device.isSavedDevice) cs.primary else cs.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = device.name,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = cs.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        OemMonoBadge(
                            text = device.transportType.badge,
                            containerColor = badgeBg,
                            contentColor = badgeFg,
                            borderColor = badgeFg.copy(alpha = 0.25f)
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = device.address,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        device.rssi?.let { rssi ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SignalCellularAlt,
                                    contentDescription = "Kekuatan sinyal $rssi dBm",
                                    tint = if (rssi >= -68) cs.secondary else cs.onSurfaceVariant,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = "$rssi dBm",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = cs.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    when {
                        device.isSavedDevice && !profileLabel.isNullOrBlank() -> {
                            Text(
                                text = "$profileLabel • Perangkat utama",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                color = cs.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        device.isSavedDevice -> {
                            Text(
                                text = "Perangkat utama",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                color = cs.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        !profileLabel.isNullOrBlank() -> {
                            Text(
                                text = "Modul: $profileLabel",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                color = cs.secondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(6.dp))

            Button(
                onClick = onConnect,
                enabled = !isConnectingThisDevice && !isConnectedHere,
                contentPadding = PaddingValues(horizontal = 11.dp, vertical = 0.dp),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = cs.primary,
                    contentColor = cs.onPrimary
                ),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("${tagPrefix}_${device.address}")
            ) {
                if (isConnectingThisDevice) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = cs.onPrimary
                    )
                } else {
                    Text(
                        text = if (isConnectedHere) "Terhubung" else "Hubungkan",
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun ScannerNoticeCard(
    title: String,
    body: String,
    actionLabel: String? = null,
    actionTag: String? = null,
    onAction: (() -> Unit)? = null
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = cs.surfaceContainer,
        border = BorderStroke(1.dp, cs.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Rounded.BluetoothDisabled,
                contentDescription = null,
                tint = cs.onSurfaceVariant,
                modifier = Modifier.size(28.dp)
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
