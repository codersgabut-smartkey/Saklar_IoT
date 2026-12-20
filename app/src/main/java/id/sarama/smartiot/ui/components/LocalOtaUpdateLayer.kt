package id.sarama.smartiot.ui.components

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
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.sarama.smartiot.model.FirmwareCloudUpdateState
import id.sarama.smartiot.model.FirmwareReleaseInfo
import id.sarama.smartiot.model.FirmwareSpec
import id.sarama.smartiot.model.OtaUpdateState
import id.sarama.smartiot.ui.theme.JetBrainsMonoFontFamily

@Composable
fun LocalOtaUpdateLayer(
    otaHost: String,
    otaState: OtaUpdateState,
    onDiscoverDevice: () -> Unit,
    onCheckDevice: (String) -> Unit,
    onUploadFirmware: (host: String, fileName: String, bytes: ByteArray, otaToken: String) -> Unit,
    onResetState: () -> Unit,
    firmwareCloudState: FirmwareCloudUpdateState = FirmwareCloudUpdateState.Idle,
    onCheckCloudFirmware: () -> Unit = {},
    onDownloadAndFlashCloudFirmware: (host: String, release: FirmwareReleaseInfo, otaToken: String) -> Unit = { _, _, _ -> },
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme

    var hostInput by rememberSaveable { mutableStateOf(otaHost) }
    var otaTokenInput by rememberSaveable { mutableStateOf("") }
    var showOtaToken by rememberSaveable { mutableStateOf(false) }
    var pendingRelease by remember { mutableStateOf<FirmwareReleaseInfo?>(null) }

    val authRequired = (otaState as? OtaUpdateState.Ready)?.info?.authRequired == true

    LaunchedEffect(otaHost) {
        if (otaHost.isNotBlank() && hostInput != otaHost) {
            hostInput = otaHost
        }
    }

    val isUploading = otaState is OtaUpdateState.Uploading
    val cloudBusy = firmwareCloudState is FirmwareCloudUpdateState.Checking ||
        firmwareCloudState is FirmwareCloudUpdateState.Downloading
    val isBusy = isUploading || cloudBusy || otaState is OtaUpdateState.Discovering || otaState is OtaUpdateState.Checking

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
                .padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            // Header
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = cs.primaryContainer,
                    border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.35f)),
                    modifier = Modifier.size(38.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SystemUpdate,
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
                            text = "Pembaruan Sistem Alat",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = cs.onSurface
                        )
                        OemMonoBadge(
                            text = "OTOMATIS",
                            containerColor = cs.surfaceContainerHigh,
                            contentColor = cs.primary
                        )
                    }
                    Text(
                        text = "Cek & unduh firmware resmi langsung dari GitHub Releases",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant
                    )
                }
            }

            // Step 1: Locate device on Home WiFi
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(
                    text = "1. Temukan Perangkat",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = cs.onSurface
                )

                OutlinedTextField(
                    value = hostInput,
                    onValueChange = { hostInput = it },
                    enabled = !isUploading,
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    label = { Text("Alamat IP Lokal atau Nama Perangkat") },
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
                        shape = RoundedCornerShape(12.dp),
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
                        Text("Cari Otomatis", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }

                    OutlinedButton(
                        onClick = { onCheckDevice(hostInput) },
                        enabled = !isBusy && hostInput.isNotBlank(),
                        shape = RoundedCornerShape(12.dp),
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
                        Text("Cek Alat", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            // Live /ota/info telemetry, upload progress, or status banner
            when (otaState) {
                is OtaUpdateState.Ready -> {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = cs.secondaryContainer.copy(alpha = 0.48f),
                        border = BorderStroke(1.dp, cs.secondary.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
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
                                    text = "Siap Diperbarui • ${otaState.info.hostname}",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = cs.onSecondaryContainer
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                OtaTelemetryChip(
                                    label = "VERSI ALAT",
                                    value = "v${otaState.info.firmwareVersion}",
                                    modifier = Modifier.weight(1f)
                                )
                                OtaTelemetryChip(
                                    label = "ALAMAT IP",
                                    value = otaState.info.ipAddress,
                                    modifier = Modifier.weight(1.25f)
                                )
                                OtaTelemetryChip(
                                    label = "MEMORI",
                                    value = if (otaState.info.freeHeap > 0L) {
                                        "${otaState.info.freeHeap / 1024} KB"
                                    } else {
                                        "—"
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                is OtaUpdateState.Uploading -> {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = cs.tertiaryContainer.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, cs.tertiary.copy(alpha = 0.5f)),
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
                                    text = "Memasang ${otaState.fileName}…",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = cs.onTertiaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${otaState.progressPct}%",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = cs.tertiary
                                )
                            }
                            LinearProgressIndicator(
                                progress = { otaState.progressPct / 100f },
                                color = cs.tertiary,
                                trackColor = cs.surfaceContainerHighest,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(4.dp))
                            )
                            Text(
                                text = "Jangan matikan daya hingga perangkat selesai memulai ulang otomatis.",
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant
                            )
                        }
                    }
                }

                is OtaUpdateState.Success -> {
                    OemStatusBanner(
                        state = OemVisualState.ACTIVE,
                        title = "Pembaruan Sistem Alat Berhasil",
                        subtitle = otaState.message,
                        icon = Icons.Rounded.CheckCircle
                    )
                }

                is OtaUpdateState.Error -> {
                    OemStatusBanner(
                        state = OemVisualState.ERROR,
                        title = "Pembaruan Sistem Alat Gagal",
                        subtitle = otaState.message,
                        icon = Icons.Rounded.ErrorOutline
                    )
                }

                else -> Unit
            }

            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.6f))

            // Step 2: Automatic Firmware Update from GitHub Releases ONLY
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(
                    text = "2. Update Otomatis (GitHub Releases)",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = cs.onSurface
                )

                OutlinedTextField(
                    value = otaTokenInput,
                    onValueChange = { otaTokenInput = it },
                    enabled = !isUploading,
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    isError = authRequired && otaTokenInput.isBlank(),
                    visualTransformation = if (showOtaToken) VisualTransformation.None else PasswordVisualTransformation(),
                    label = {
                        Text(if (authRequired) "Token OTA (Wajib)" else "Token OTA (Opsional)")
                    },
                    placeholder = { Text("Kosongkan jika firmware tanpa token") },
                    trailingIcon = {
                        IconButton(onClick = { showOtaToken = !showOtaToken }) {
                            Icon(
                                imageVector = if (showOtaToken) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (showOtaToken) "Sembunyikan token" else "Tampilkan token"
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ota_token_input")
                )

                Button(
                    onClick = {
                        onResetState()
                        onCheckCloudFirmware()
                    },
                    enabled = !isUploading && !cloudBusy,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = cs.primary,
                        contentColor = cs.onPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("ota_check_cloud_fw_button")
                ) {
                    if (firmwareCloudState is FirmwareCloudUpdateState.Checking) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = cs.onPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Memeriksa Firmware…")
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.SystemUpdate,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Cek Firmware Terbaru")
                    }
                }

                when (firmwareCloudState) {
                    is FirmwareCloudUpdateState.Available -> {
                        val rel = firmwareCloudState.release
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = cs.primaryContainer.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Tersedia v${rel.version} (${rel.sizeBytes / 1024} KB)",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = cs.onPrimaryContainer
                                )
                                Text(
                                    text = rel.fileName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = cs.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Button(
                                    onClick = { pendingRelease = rel },
                                    enabled = !isBusy && hostInput.isNotBlank() && (!authRequired || otaTokenInput.isNotBlank()),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(46.dp)
                                        .testTag("ota_download_flash_cloud_fw_button")
                                ) {
                                    Text("Unduh & Pasang ke Alat")
                                }
                            }
                        }
                    }

                    is FirmwareCloudUpdateState.Downloading -> {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Mengunduh ${firmwareCloudState.fileName} (${firmwareCloudState.progressPct}%)…",
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant
                            )
                            LinearProgressIndicator(
                                progress = { firmwareCloudState.progressPct / 100f },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(4.dp))
                            )
                        }
                    }

                    is FirmwareCloudUpdateState.UpToDate -> {
                        Text(
                            text = "Firmware alat sudah versi terbaru (v${firmwareCloudState.latestVersion}).",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.secondary
                        )
                    }

                    is FirmwareCloudUpdateState.Error -> {
                        Text(
                            text = firmwareCloudState.message,
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.error
                        )
                    }

                    else -> Unit
                }
            }

            Text(
                text = "Ponsel & perangkat harus berada di Wi-Fi yang sama saat proses pemasangan.",
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant
            )
        }
    }

    pendingRelease?.let { release ->
        ConfirmActionDialog(
            title = "Mulai Pembaruan Perangkat?",
            message = "Firmware v${release.version} (${release.fileName}) akan diunduh dari GitHub Releases lalu dipasang ke $hostInput. Semua saklar terkunci sementara hingga selesai memulai ulang.",
            icon = Icons.Rounded.SystemUpdate,
            accentColor = cs.primary,
            onConfirmText = "Ya, Unduh & Pasang",
            confirmColor = cs.primary,
            confirmContentColor = cs.onPrimary,
            confirmTestTag = "confirm_ota_yes",
            dismissTestTag = "confirm_ota_no",
            onConfirm = {
                pendingRelease = null
                onDownloadAndFlashCloudFirmware(hostInput, release, otaTokenInput)
            },
            onDismiss = { pendingRelease = null }
        )
    }
}

@Composable
private fun OtaTelemetryChip(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = cs.surface.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, cs.outlineVariant),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant,
                maxLines = 1
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
