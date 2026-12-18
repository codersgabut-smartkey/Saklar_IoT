package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import com.example.model.ConnectionState
import com.example.model.FirmwareSpec
import com.example.viewmodel.SmartSwitchUiState

@Composable
fun BlynkConnectLayer(
    state: SmartSwitchUiState,
    onSaveBlynkConfig: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val cs = MaterialTheme.colorScheme
    var selectedHost by remember { mutableStateOf(state.blynkHost) }
    var tokenInput by remember { mutableStateOf(state.blynkToken) }
    var showToken by remember { mutableStateOf(false) }

    LaunchedEffect(state.blynkHost, state.blynkToken) {
        selectedHost = state.blynkHost
        if (tokenInput.isEmpty() && state.blynkToken.isNotEmpty()) {
            tokenInput = state.blynkToken
        }
    }

    val isOnline = state.cloudConnectionState is ConnectionState.Connected && state.cloudHardwareOnline == true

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
                            text = "Blynk (Internet)",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = cs.onSurface
                        )
                        OemMonoBadge(
                            text = "V1–V12",
                            containerColor = cs.secondaryContainer,
                            contentColor = cs.secondary,
                            borderColor = cs.secondary.copy(alpha = 0.35f)
                        )
                    }
                    Text(
                        text = "Kendali jarak jauh lewat internet • ${FirmwareSpec.BLYNK_TEMPLATE_ID}",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isOnline) cs.secondaryContainer else cs.surfaceContainer,
                    border = BorderStroke(
                        1.dp,
                        if (isOnline) cs.secondary.copy(alpha = 0.45f) else cs.outlineVariant
                    ),
                    modifier = Modifier.size(38.dp)
                ) {
                    Icon(
                        imageVector = if (state.cloudConnectionState is ConnectionState.Connected) {
                            Icons.Rounded.CloudDone
                        } else {
                            Icons.Rounded.CloudQueue
                        },
                        contentDescription = null,
                        tint = if (state.cloudConnectionState is ConnectionState.Connected) {
                            cs.secondary
                        } else {
                            cs.onSurfaceVariant
                        },
                        modifier = Modifier.padding(8.dp)
                    )
                }
            }

            // 5-State Cloud Status Banner
            val (cloudBannerState, cloudTitle) = when (val c = state.cloudConnectionState) {
                is ConnectionState.Connected -> {
                    if (state.cloudHardwareOnline == true) {
                        OemVisualState.ACTIVE to "Terhubung • ESP32 aktif di $selectedHost"
                    } else {
                        OemVisualState.PENDING to "Layanan Blynk aktif • ESP32 belum terhubung ke Wi-Fi"
                    }
                }
                is ConnectionState.Error -> OemVisualState.ERROR to c.message
                is ConnectionState.Connecting -> OemVisualState.PENDING to "Menghubungkan ke layanan Blynk…"
                ConnectionState.Disconnected -> OemVisualState.OFFLINE to "Belum aktif • Isi 32 karakter Kunci Akses Blynk lalu simpan"
            }
            OemStatusBanner(state = cloudBannerState, title = cloudTitle)

            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.55f))

            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    text = "Wilayah Layanan Blynk",
                    style = MaterialTheme.typography.labelLarge,
                    color = cs.onSurface
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FirmwareSpec.BLYNK_SERVERS.forEach { server ->
                        FilterChip(
                            selected = selectedHost == server.host,
                            onClick = { selectedHost = server.host },
                            label = { Text(server.label) },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("blynk_server_${server.host}")
                        )
                    }
                }
            }

            OutlinedTextField(
                value = tokenInput,
                onValueChange = { if (it.length <= 32) tokenInput = it.trim() },
                label = { Text("Kunci Akses Blynk (${tokenInput.length}/32)") },
                placeholder = { Text("Tempel 32 karakter kunci akses Blynk") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                visualTransformation = if (showToken) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                trailingIcon = {
                    Row {
                        IconButton(
                            onClick = {
                                val pasted = clipboard.getText()?.text?.trim().orEmpty()
                                if (pasted.isNotEmpty()) {
                                    tokenInput = pasted.take(32)
                                }
                            },
                            modifier = Modifier.testTag("paste_blynk_token_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentPaste,
                                contentDescription = "Tempel kunci akses",
                                tint = cs.secondary
                            )
                        }
                        IconButton(onClick = { showToken = !showToken }) {
                            Icon(
                                imageVector = if (showToken) {
                                    Icons.Outlined.VisibilityOff
                                } else {
                                    Icons.Outlined.Visibility
                                },
                                contentDescription = stringResource(R.string.cd_toggle_password)
                            )
                        }
                    }
                },
                supportingText = {
                    Text("Salin 32 karakter kunci akses dari menu Info Perangkat di aplikasi Blynk")
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("blynk_token_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { openBlynkIoTApp(context) },
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(0.95f)
                        .height(48.dp)
                        .testTag("open_blynk_app_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Buka Blynk", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                Button(
                    onClick = { onSaveBlynkConfig(selectedHost, tokenInput) },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = cs.secondary,
                        contentColor = cs.onSecondary
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1.25f)
                        .height(48.dp)
                        .testTag("save_blynk_config_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Save,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Simpan & Hubungkan", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

private fun openBlynkIoTApp(context: Context) {
    val pkg = "cloud.blynk"
    val launchIntent = context.packageManager.getLaunchIntentForPackage(pkg)
    if (launchIntent != null) {
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(launchIntent) }
        return
    }
    val marketIntent = Intent(
        Intent.ACTION_VIEW,
        Uri.parse("market://details?id=$pkg")
    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    val openedMarket = runCatching { context.startActivity(marketIntent) }.isSuccess
    if (!openedMarket) {
        val webIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://play.google.com/store/apps/details?id=$pkg")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(webIntent) }
    }
}
