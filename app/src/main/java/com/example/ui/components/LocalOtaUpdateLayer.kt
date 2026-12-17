package com.example.ui.components

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.FirmwareSpec
import com.example.model.OtaUpdateState

@Composable
fun LocalOtaUpdateLayer(
    otaHost: String,
    otaState: OtaUpdateState,
    onDiscoverDevice: () -> Unit,
    onCheckDevice: (String) -> Unit,
    onUploadFirmware: (host: String, fileName: String, bytes: ByteArray) -> Unit,
    onResetState: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val context = LocalContext.current

    var hostInput by rememberSaveable { mutableStateOf(otaHost) }
    var selectedFileName by rememberSaveable { mutableStateOf("") }
    var selectedFileBytes by remember { mutableStateOf<ByteArray?>(null) }
    var fileReadError by remember { mutableStateOf<String?>(null) }
    var showConfirmFlash by remember { mutableStateOf(false) }

    LaunchedEffect(otaHost) {
        if (otaHost.isNotBlank() && hostInput != otaHost) {
            hostInput = otaHost
        }
    }

    val binPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        fileReadError = null
        runCatching {
            val resolvedName = resolveDisplayName(context, uri)
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("Tidak bisa membaca file yang dipilih")
            selectedFileName = resolvedName
            selectedFileBytes = bytes
            onResetState()
        }.onFailure { err ->
            fileReadError = err.message ?: "Gagal membaca file firmware"
            selectedFileBytes = null
            selectedFileName = ""
        }
    }

    val isUploading = otaState is OtaUpdateState.Uploading
    val isBusy = isUploading || otaState is OtaUpdateState.Discovering || otaState is OtaUpdateState.Checking

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = cs.surface,
        border = BorderStroke(1.dp, cs.outlineVariant),
        modifier = modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.SystemUpdate,
                    contentDescription = null,
                    tint = cs.primary,
                    modifier = Modifier.size(22.dp)
                )
                Column {
                    Text(
                        text = "Update Firmware WiFi Lokal",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = cs.onSurface
                    )
                    Text(
                        text = "Kirim file .bin ke ESP32 dalam 1 jaringan WiFi rumah yang sama.",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant
                    )
                }
            }

            // Step 1: Locate ESP32 on Home WiFi
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "1. Alamat ESP32 di WiFi Rumah",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = cs.onSurface
                )

                OutlinedTextField(
                    value = hostInput,
                    onValueChange = { hostInput = it },
                    enabled = !isUploading,
                    singleLine = true,
                    label = { Text("IP Lokal atau Hostname") },
                    placeholder = { Text(FirmwareSpec.DEFAULT_OTA_HOST) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ota_host_input")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = onDiscoverDevice,
                        enabled = !isBusy,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("ota_discover_button")
                    ) {
                        if (otaState is OtaUpdateState.Discovering) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Radar,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Cari Otomatis", maxLines = 1)
                    }

                    OutlinedButton(
                        onClick = { onCheckDevice(hostInput) },
                        enabled = !isBusy && hostInput.isNotBlank(),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("ota_check_button")
                    ) {
                        if (otaState is OtaUpdateState.Checking) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(16.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Router,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Cek Perangkat", maxLines = 1)
                    }
                }
            }

            // Live device / progress / result banner
            when (otaState) {
                is OtaUpdateState.Ready -> {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = cs.secondaryContainer.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, cs.secondary.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = cs.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Siap update • ${otaState.info.hostname} (${otaState.info.ipAddress}) • FW v${otaState.info.firmwareVersion}",
                                style = MaterialTheme.typography.labelMedium,
                                color = cs.onSecondaryContainer
                            )
                        }
                    }
                }

                is OtaUpdateState.Uploading -> {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = cs.primaryContainer.copy(alpha = 0.5f),
                        border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Mengirim ${otaState.fileName}…",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = cs.onPrimaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${otaState.progressPct}%",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = cs.primary
                                )
                            }
                            LinearProgressIndicator(
                                progress = { otaState.progressPct / 100f },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                text = "Jangan matikan listrik ESP32 atau tutup aplikasi hingga selesai.",
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant
                            )
                        }
                    }
                }

                is OtaUpdateState.Success -> {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = cs.secondaryContainer.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, cs.secondary.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = cs.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = otaState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSecondaryContainer
                            )
                        }
                    }
                }

                is OtaUpdateState.Error -> {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = cs.errorContainer.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, cs.error.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = cs.error,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = otaState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onErrorContainer
                            )
                        }
                    }
                }

                else -> Unit
            }

            HorizontalDivider(color = cs.outlineVariant)

            // Step 2: Select .bin Firmware File
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "2. Pilih File Firmware (.bin)",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = cs.onSurface
                )

                OutlinedButton(
                    onClick = { binPickerLauncher.launch(arrayOf("*/*")) },
                    enabled = !isUploading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("ota_pick_file_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FolderOpen,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (selectedFileName.isBlank()) "Pilih File Firmware (.bin)"
                        else "$selectedFileName (${(selectedFileBytes?.size ?: 0) / 1024} KB)",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (fileReadError != null) {
                    Text(
                        text = fileReadError.orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.error
                    )
                }
            }

            // Step 3: Flash Button
            Button(
                onClick = { showConfirmFlash = true },
                enabled = !isBusy && selectedFileBytes != null && hostInput.isNotBlank(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = cs.primary,
                    contentColor = cs.onPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("ota_start_upload_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.SystemUpdate,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Mulai Update Firmware")
            }

            Text(
                text = "Cara buat file .bin: di Arduino IDE pilih Sketch → Export Compiled Binary, lalu kirim file .bin ke HP Anda.",
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant
            )
        }
    }

    if (showConfirmFlash) {
        val bytes = selectedFileBytes
        ConfirmActionDialog(
            title = "Mulai Update Firmware?",
            message = "File \"$selectedFileName\" akan dipasang ke ESP32 ($hostInput). Semua saklar sementara terkunci dan perangkat akan restart otomatis. Lanjutkan?",
            icon = Icons.Rounded.SystemUpdate,
            accentColor = cs.primary,
            onConfirmText = "Ya, Update",
            confirmColor = cs.primary,
            confirmContentColor = cs.onPrimary,
            confirmTestTag = "confirm_ota_yes",
            dismissTestTag = "confirm_ota_no",
            onConfirm = {
                showConfirmFlash = false
                if (bytes != null) {
                    onUploadFirmware(hostInput, selectedFileName, bytes)
                }
            },
            onDismiss = { showConfirmFlash = false }
        )
    }
}

private fun resolveDisplayName(context: android.content.Context, uri: Uri): String {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0) {
                val name = cursor.getString(idx)
                if (!name.isNullOrBlank()) return name
            }
        }
    }
    return uri.lastPathSegment?.substringAfterLast('/') ?: "firmware.bin"
}
