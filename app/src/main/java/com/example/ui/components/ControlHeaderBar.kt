package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.ConnectionState
import com.example.model.ControlMode
import com.example.model.FirmwareSpec
import com.example.viewmodel.SmartSwitchUiState

@Composable
fun ControlHeaderBar(
    state: SmartSwitchUiState,
    onModeChange: (ControlMode) -> Unit,
    onOpenConnect: () -> Unit,
    onOpenBtScanner: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val isBlynk = state.controlMode == ControlMode.CLOUD
    val modeAccent = if (isBlynk) cs.secondary else cs.primary
    val modeAccentContainer = if (isBlynk) cs.secondaryContainer else cs.primaryContainer
    val modeOnContainer = if (isBlynk) cs.onSecondaryContainer else cs.onPrimaryContainer

    val (dotColor, statusText) = when (val conn = state.activeConnectionState) {
        is ConnectionState.Connected -> {
            if (isBlynk && state.cloudHardwareOnline == false) {
                cs.tertiary to "Perangkat sedang offline"
            } else if (isBlynk) {
                modeAccent to "Online • Blynk Cloud"
            } else {
                modeAccent to "Terhubung • ${conn.detail}"
            }
        }
        is ConnectionState.Connecting -> modeAccent to "Menghubungkan otomatis…"
        is ConnectionState.Error -> cs.error to "Gagal terhubung • Ketuk untuk pindai"
        ConnectionState.Disconnected -> cs.onSurfaceVariant to if (!isBlynk) {
            if (state.lastBtName.isNotBlank()) "Terputus • Ketuk untuk pindai" else "Ketuk untuk pindai Bluetooth"
        } else {
            "Ketuk untuk atur Token Blynk"
        }
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = if (isBlynk) onOpenConnect else onOpenBtScanner)
                .padding(vertical = 2.dp, horizontal = 2.dp)
                .testTag("connection_status_strip"),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = FirmwareSpec.PROJECT_NAME,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = cs.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = modeAccentContainer.copy(alpha = 0.78f),
                    border = BorderStroke(1.dp, modeAccent.copy(alpha = 0.45f))
                ) {
                    Text(
                        text = if (isBlynk) "BLYNK" else "BT / BLE",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = modeOnContainer,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        maxLines = 1
                    )
                }
                if (state.isAutoSwitchActive) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = cs.surfaceContainerHigh,
                        border = BorderStroke(1.dp, cs.outlineVariant)
                    ) {
                        Text(
                            text = "AUTO",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = cs.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                            maxLines = 1
                        )
                    }
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelMedium,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.width(6.dp))

        if (!isBlynk) {
            Surface(
                onClick = onOpenBtScanner,
                shape = RoundedCornerShape(14.dp),
                color = if (state.isBtScanning) cs.primaryContainer else cs.surface,
                border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.45f)),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("dashboard_bt_scanner_button")
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BluetoothSearching,
                        contentDescription = "Pindai perangkat Bluetooth",
                        tint = cs.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(6.dp))
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = cs.surface,
            border = BorderStroke(1.dp, modeAccent.copy(alpha = 0.4f))
        ) {
            Row(
                modifier = Modifier.padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                ModeSegmentButton(
                    selected = !isBlynk,
                    label = "BT",
                    icon = Icons.Rounded.Bluetooth,
                    activeBg = cs.primary,
                    activeFg = cs.onPrimary,
                    onClick = { onModeChange(ControlMode.BLUETOOTH) },
                    modifier = Modifier.testTag("mode_bluetooth_button")
                )
                ModeSegmentButton(
                    selected = isBlynk,
                    label = "Blynk",
                    icon = Icons.Rounded.Cloud,
                    activeBg = cs.secondary,
                    activeFg = cs.onSecondary,
                    onClick = { onModeChange(ControlMode.CLOUD) },
                    modifier = Modifier.testTag("mode_cloud_button")
                )
            }
        }
    }
}

@Composable
private fun ModeSegmentButton(
    selected: Boolean,
    label: String,
    icon: ImageVector,
    activeBg: Color,
    activeFg: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val bg by animateColorAsState(
        targetValue = if (selected) activeBg else Color.Transparent,
        label = "hdr_mode_bg_$label"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) activeFg else cs.onSurfaceVariant,
        label = "hdr_mode_fg_$label"
    )

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(11.dp),
        color = bg,
        modifier = modifier.height(48.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = fg
            )
        }
    }
}
