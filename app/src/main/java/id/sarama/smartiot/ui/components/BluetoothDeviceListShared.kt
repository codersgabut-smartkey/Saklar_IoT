package id.sarama.smartiot.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BluetoothDisabled
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.sarama.smartiot.data.BluetoothRelayManager
import id.sarama.smartiot.model.BluetoothDeviceInfo
import id.sarama.smartiot.model.ConnectionState
import id.sarama.smartiot.viewmodel.SmartSwitchUiState

@Immutable
internal data class FilteredBtDevices(
    val profileNameByAddress: Map<String, String>,
    val nearbyOnly: List<BluetoothDeviceInfo>,
    val visibleNearby: List<BluetoothDeviceInfo>,
    val visiblePaired: List<BluetoothDeviceInfo>,
    val hiddenCount: Int
)

@Composable
internal fun rememberFilteredBluetoothDevices(
    state: SmartSwitchUiState,
    showAllBtDevices: Boolean
): FilteredBtDevices = remember(
    state.devices,
    state.discoveredDevices,
    state.pairedDevices,
    showAllBtDevices
) {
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

    FilteredBtDevices(
        profileNameByAddress = profileNameByAddress,
        nearbyOnly = nearbyOnly,
        visibleNearby = visibleNearby,
        visiblePaired = visiblePaired,
        hiddenCount = hiddenCount
    )
}

@Composable
internal fun BluetoothFilterBar(
    showAllBtDevices: Boolean,
    hiddenCount: Int,
    onToggleShowAll: () -> Unit,
    chipTestTag: String,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = modifier.fillMaxWidth(),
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
            onClick = onToggleShowAll,
            label = { Text("Tampilkan semua", maxLines = 1) },
            modifier = Modifier.testTag(chipTestTag)
        )
    }
}

@Composable
internal fun BluetoothNoticeCard(
    title: String,
    body: String,
    actionLabel: String? = null,
    actionTag: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = cs.surfaceContainer,
        border = BorderStroke(1.dp, cs.outlineVariant),
        modifier = modifier.fillMaxWidth()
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

internal fun LazyListScope.bluetoothDeviceSections(
    state: SmartSwitchUiState,
    filtered: FilteredBtDevices,
    nearbyTagPrefix: String,
    pairedTagPrefix: String,
    onConnectBt: (BluetoothDeviceInfo) -> Unit
) {
    val isConnected = state.btConnectionState is ConnectionState.Connected
    val connectedDetail = (state.btConnectionState as? ConnectionState.Connected)?.detail
    val connectingDetail = (state.btConnectionState as? ConnectionState.Connecting)?.detail

    fun isActiveDevice(device: BluetoothDeviceInfo): Boolean = isConnected && (
        (state.lastBtAddress.isNotBlank() && device.address.equals(state.lastBtAddress, ignoreCase = true)) ||
            (state.lastBtAddress.isBlank() && connectedDetail == device.name)
        )

    fun isConnectingDevice(device: BluetoothDeviceInfo): Boolean = connectingDetail != null && (
        connectingDetail == device.name ||
            connectingDetail.equals(device.address, ignoreCase = true)
        )

    if (filtered.visibleNearby.isNotEmpty()) {
        item(key = "section_nearby") {
            Text(
                text = "DITEMUKAN DI SEKITAR (${filtered.visibleNearby.size})",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary
            )
        }
        items(filtered.visibleNearby, key = { "discovered_${it.address}" }) { device ->
            BluetoothDeviceCardRow(
                device = device,
                isConnectingThisDevice = isConnectingDevice(device),
                isConnectedHere = isActiveDevice(device),
                onConnect = { onConnectBt(device) },
                tagPrefix = nearbyTagPrefix,
                profileLabel = filtered.profileNameByAddress[device.address.lowercase()]
            )
        }
    }

    if (filtered.visiblePaired.isNotEmpty()) {
        item(key = "section_paired") {
            Text(
                text = "SUDAH DIPASANGKAN (${filtered.visiblePaired.size})",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = if (filtered.visibleNearby.isNotEmpty()) 4.dp else 0.dp)
            )
        }
        items(filtered.visiblePaired, key = { "paired_${it.address}" }) { device ->
            val liveMatch = state.discoveredDevices.firstOrNull {
                it.address.equals(device.address, ignoreCase = true)
            }
            val displayDevice = if (liveMatch != null) {
                device.copy(rssi = liveMatch.rssi, transportType = liveMatch.transportType)
            } else {
                device
            }
            BluetoothDeviceCardRow(
                device = displayDevice,
                isConnectingThisDevice = isConnectingDevice(device),
                isConnectedHere = isActiveDevice(device),
                onConnect = { onConnectBt(device) },
                tagPrefix = pairedTagPrefix,
                profileLabel = filtered.profileNameByAddress[device.address.lowercase()]
            )
        }
    }
}
