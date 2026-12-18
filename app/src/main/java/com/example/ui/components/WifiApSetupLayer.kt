package com.example.ui.components

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiFind
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ApProvisioningState
import com.example.model.ControlMode
import com.example.model.FirmwareSpec

@Composable
fun WifiApSetupLayer(
    apState: ApProvisioningState,
    savedBlynkToken: String,
    controlMode: ControlMode,
    isSystemActionRunning: Boolean,
    onRequestWifiSetup: () -> Unit,
    onScanApWifi: () -> Unit,
    onSubmitApConfig: (String, String, String) -> Unit,
    onResetApState: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val cs = MaterialTheme.colorScheme

    var ssidInput by remember { mutableStateOf("") }
    var passInput by remember { mutableStateOf("") }
    var apTokenInput by remember { mutableStateOf(savedBlynkToken) }
    var showPass by remember { mutableStateOf(false) }
    var showWifiSetupConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(savedBlynkToken) {
        if (apTokenInput.isBlank() && savedBlynkToken.isNotBlank()) {
            apTokenInput = savedBlynkToken
        }
    }

    LaunchedEffect(apState) {
        if (apState is ApProvisioningState.Scanned && apState.networks.isNotEmpty() && ssidInput.isBlank()) {
            ssidInput = apState.networks.first()
        }
    }

    val isBlynk = controlMode == ControlMode.CLOUD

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
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Penyiapan Wi-Fi Alat",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = cs.onSurface
                    )
                    OemMonoBadge(
                        text = FirmwareSpec.AP_SSID,
                        containerColor = cs.tertiaryContainer,
                        contentColor = cs.tertiary,
                        borderColor = cs.tertiary.copy(alpha = 0.4f)
                    )
                }
                Text(
                    text = "Atur Wi-Fi rumah & kunci akses Blynk di alat (192.168.4.1)",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant
                )
            }

            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.55f))

            // Step 1: Remote trigger to open SWITCH_SETUP hotspot (2-step 5s arming)
            val viaLabel = if (isBlynk) "Blynk V12" else "BT 'W'"
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = cs.surfaceContainer,
                border = BorderStroke(1.dp, cs.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "1. Aktifkan Jaringan ${FirmwareSpec.AP_SSID}",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = cs.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Kirim perintah lewat $viaLabel (konfirmasi 2x)",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    FilledTonalButton(
                        onClick = { showWifiSetupConfirm = true },
                        enabled = !isSystemActionRunning,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("remote_wifi_setup_button")
                    ) {
                        if (isSystemActionRunning) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Text("Aktifkan", maxLines = 1)
                        }
                    }
                }
            }

            // Step 2: Connect phone WiFi & scan available routers
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS))
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("open_wifi_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Wifi,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("2. Pilih Wi-Fi", maxLines = 1)
                }

                FilledTonalButton(
                    onClick = onScanApWifi,
                    enabled = apState !is ApProvisioningState.Scanning && apState !is ApProvisioningState.Saving,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("scan_ap_wifi_button")
                ) {
                    if (apState is ApProvisioningState.Scanning) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.WifiFind,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("3. Pindai Wi-Fi", maxLines = 1)
                    }
                }
            }

            if (apState is ApProvisioningState.Scanned && apState.networks.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    apState.networks.forEach { network ->
                        FilterChip(
                            selected = ssidInput == network,
                            onClick = { ssidInput = network },
                            label = { Text(network) },
                            modifier = Modifier.height(48.dp)
                        )
                    }
                }
            }

            if (apState is ApProvisioningState.Error) {
                OemStatusBanner(
                    state = OemVisualState.ERROR,
                    title = "Ponsel Belum Tersambung ke ${FirmwareSpec.AP_SSID}",
                    subtitle = apState.message,
                    icon = Icons.Rounded.ErrorOutline
                )
            }

            if (apState is ApProvisioningState.Saved) {
                OemStatusBanner(
                    state = OemVisualState.ACTIVE,
                    title = "Wi-Fi & Kunci Akses Berhasil Disimpan",
                    subtitle = "ESP32 sedang memulai ulang ke Wi-Fi rumah. Sambungkan kembali ponsel ke Wi-Fi utama.",
                    icon = Icons.Rounded.CheckCircle
                )
                OutlinedButton(
                    onClick = onResetApState,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text("Atur Ulang Lagi")
                }
            } else {
                OutlinedTextField(
                    value = ssidInput,
                    onValueChange = { ssidInput = it },
                    label = { Text("Nama Wi-Fi Rumah") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ap_ssid_input")
                )

                OutlinedTextField(
                    value = passInput,
                    onValueChange = { passInput = it },
                    label = { Text("Kata Sandi Wi-Fi") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    visualTransformation = if (showPass) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    trailingIcon = {
                        IconButton(onClick = { showPass = !showPass }) {
                            Icon(
                                imageVector = if (showPass) {
                                    Icons.Outlined.VisibilityOff
                                } else {
                                    Icons.Outlined.Visibility
                                },
                                contentDescription = stringResource(R.string.cd_toggle_password)
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ap_password_input")
                )

                OutlinedTextField(
                    value = apTokenInput,
                    onValueChange = { if (it.length <= 32) apTokenInput = it.trim() },
                    label = { Text("Kunci Akses Blynk (${apTokenInput.length}/32)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                val pasted = clipboard.getText()?.text?.trim().orEmpty()
                                if (pasted.isNotEmpty()) {
                                    apTokenInput = pasted.take(32)
                                }
                            },
                            modifier = Modifier.testTag("paste_ap_token_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentPaste,
                                contentDescription = "Tempel kunci akses",
                                tint = cs.primary
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ap_token_input")
                )

                Spacer(modifier = Modifier.height(2.dp))

                Button(
                    onClick = { onSubmitApConfig(ssidInput, passInput, apTokenInput) },
                    enabled = apState !is ApProvisioningState.Saving,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = cs.primary,
                        contentColor = cs.onPrimary
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("ap_save_restart_button")
                ) {
                    if (apState is ApProvisioningState.Saving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = cs.onPrimary
                        )
                    } else {
                        Text("Simpan & Mulai Ulang Alat")
                    }
                }
            }
        }
    }

    if (showWifiSetupConfirm) {
        TwoStepSystemActionDialog(
            title = "Aktifkan Penyiapan Wi-Fi",
            commandBadge = if (isBlynk) "BLYNK V12 • KONFIRMASI 2X" else "BT 'W' • KONFIRMASI 2X",
            message = "Pengaturan Wi-Fi lama di alat akan disetel ulang lalu jaringan ${FirmwareSpec.AP_SSID} (192.168.4.1) akan aktif. Tekan 2 kali dalam 5 detik untuk konfirmasi.",
            icon = Icons.Rounded.Wifi,
            accentColor = cs.tertiary,
            onAccentColor = cs.onTertiary,
            armButtonText = "1. Siapkan",
            confirmButtonText = "2. Aktifkan",
            confirmTestTag = "confirm_ap_layer_yes",
            dismissTestTag = "confirm_ap_layer_no",
            onConfirmed = {
                showWifiSetupConfirm = false
                onRequestWifiSetup()
            },
            onDismiss = { showWifiSetupConfirm = false }
        )
    }
}
