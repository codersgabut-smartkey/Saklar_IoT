package id.sarama.smartiot.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeveloperBoard
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.sarama.smartiot.model.DeviceProfile

@Composable
fun DeviceSwitcherDialog(
    devices: List<DeviceProfile>,
    activeDeviceId: String,
    onSelectDevice: (String) -> Unit,
    onAddDevice: (String) -> Unit,
    onRenameDevice: (String, String) -> Unit,
    onDeleteDevice: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    var adding by remember { mutableStateOf(false) }
    var newDeviceName by remember { mutableStateOf("") }
    var renamingDevice by remember { mutableStateOf<DeviceProfile?>(null) }
    var renameText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.DeveloperBoard, contentDescription = null, tint = cs.primary) },
        title = {
            Text(
                text = if (adding) "Tambah Modul Baru"
                else if (renamingDevice != null) "Ubah Nama Modul"
                else "Pilih Modul ESP32",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            when {
                adding -> {
                    OutlinedTextField(
                        value = newDeviceName,
                        onValueChange = { newDeviceName = it },
                        singleLine = true,
                        label = { Text("Nama Modul") },
                        placeholder = { Text("Misal: Lantai 2 / Garasi") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                renamingDevice != null -> {
                    OutlinedTextField(
                        value = renameText,
                        onValueChange = { renameText = it },
                        singleLine = true,
                        label = { Text("Nama Baru") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                else -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        devices.forEach { dev ->
                            val isSelected = dev.id == activeDeviceId
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) cs.primaryContainer.copy(alpha = 0.5f) else cs.surfaceContainer,
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) cs.primary.copy(alpha = 0.55f) else cs.outlineVariant
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onSelectDevice(dev.id)
                                        onDismiss()
                                    }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (isSelected) {
                                        Icon(
                                            Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            tint = cs.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = dev.name,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = cs.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val meta = when {
                                            dev.btName.isNotBlank() -> dev.btName
                                            dev.blynkToken.isNotBlank() -> "Blynk terkonfigurasi"
                                            else -> "Belum diatur"
                                        }
                                        Text(
                                            text = meta,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = cs.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(onClick = {
                                        renamingDevice = dev
                                        renameText = dev.name
                                    }) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Ubah nama", modifier = Modifier.size(18.dp))
                                    }
                                    if (devices.size > 1) {
                                        IconButton(onClick = { onDeleteDevice(dev.id) }) {
                                            Icon(
                                                Icons.Rounded.DeleteOutline,
                                                contentDescription = "Hapus modul",
                                                tint = cs.error,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        TextButton(
                            onClick = {
                                newDeviceName = "Modul ${devices.size + 1}"
                                adding = true
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text("  Tambah Modul")
                        }
                    }
                }
            }
        },
        confirmButton = {
            when {
                adding -> Button(onClick = {
                    onAddDevice(newDeviceName)
                    adding = false
                    onDismiss()
                }) { Text("Tambah") }
                renamingDevice != null -> Button(onClick = {
                    renamingDevice?.let { onRenameDevice(it.id, renameText) }
                    renamingDevice = null
                }) { Text("Simpan") }
                else -> TextButton(onClick = onDismiss) { Text("Tutup") }
            }
        },
        dismissButton = {
            when {
                adding -> TextButton(onClick = { adding = false }) { Text("Batal") }
                renamingDevice != null -> TextButton(onClick = { renamingDevice = null }) { Text("Batal") }
            }
        }
    )
}
