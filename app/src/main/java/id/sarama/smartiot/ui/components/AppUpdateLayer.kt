package id.sarama.smartiot.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SettingsInputAntenna
import androidx.compose.material.icons.rounded.SystemSecurityUpdateGood
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.sarama.smartiot.R
import id.sarama.smartiot.model.AppReleaseInfo
import id.sarama.smartiot.model.AppUpdateState
import id.sarama.smartiot.model.FirmwareSpec
import id.sarama.smartiot.ui.theme.JetBrainsMonoFontFamily
import id.sarama.smartiot.ui.theme.LocalOemPalette

@Composable
fun AppUpdateLayer(
    currentVersionName: String,
    currentVersionCode: Int,
    updateState: AppUpdateState,
    onCheckUpdate: () -> Unit,
    onDownloadAndInstall: (AppReleaseInfo) -> Unit,
    onInstallReadyApk: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val palette = LocalOemPalette.current
    val isBusy = updateState is AppUpdateState.Checking || updateState is AppUpdateState.Downloading

    val statusPill = when (updateState) {
        is AppUpdateState.Idle -> Triple("Siap Diperiksa", cs.surfaceContainerHigh, cs.onSurfaceVariant)
        is AppUpdateState.Checking -> Triple("Memeriksa…", cs.tertiaryContainer, cs.tertiary)
        is AppUpdateState.Downloading -> Triple("Mengunduh", cs.primaryContainer, cs.primary)
        is AppUpdateState.ReadyToInstall -> Triple("Siap Dipasang", cs.secondaryContainer, cs.secondary)
        is AppUpdateState.UpdateAvailable -> Triple("Versi Baru", cs.primaryContainer, cs.primary)
        is AppUpdateState.UpToDate -> Triple("Terbaru", cs.secondaryContainer, cs.secondary)
        is AppUpdateState.Error -> Triple("Gagal", cs.errorContainer, cs.error)
    }

    val heroTint = when (updateState) {
        is AppUpdateState.UpdateAvailable, is AppUpdateState.Downloading -> cs.primary
        is AppUpdateState.UpToDate, is AppUpdateState.ReadyToInstall -> cs.secondary
        is AppUpdateState.Checking -> cs.tertiary
        is AppUpdateState.Error -> cs.error
        is AppUpdateState.Idle -> cs.secondary
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. Modern Centered About Hero Card
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = cs.surface,
            border = BorderStroke(1.dp, heroTint.copy(alpha = 0.28f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                heroTint.copy(alpha = if (palette.isDark) 0.18f else 0.10f),
                                Color.Transparent
                            )
                        )
                    )
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        shadowElevation = 6.dp,
                        border = BorderStroke(1.5.dp, heroTint.copy(alpha = 0.45f)),
                        modifier = Modifier.size(68.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_smart_lamp_1797613408834),
                            contentDescription = "Ikon aplikasi Smart Switch",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    Spacer(modifier = Modifier.height(2.dp))

                    Text(
                        text = "Smart Switch",
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = cs.onSurface
                    )

                    Text(
                        text = "Kendali ${FirmwareSpec.RELAY_COUNT} saklar pintar lewat BT & Blynk",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )

                    Surface(
                        shape = CircleShape,
                        color = cs.surfaceContainerHigh,
                        border = BorderStroke(1.dp, cs.outlineVariant)
                    ) {
                        Text(
                            text = "Versi $currentVersionName",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = cs.onSurface,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        // 2. Direct In-App Update Card (no external GitHub redirects)
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = cs.surface,
            border = BorderStroke(1.dp, cs.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SystemSecurityUpdateGood,
                            contentDescription = null,
                            tint = heroTint,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Pembaruan Aplikasi",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = cs.onSurface
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = statusPill.second,
                        border = BorderStroke(1.dp, statusPill.third.copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = statusPill.first,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = statusPill.third,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                        )
                    }
                }

                when (updateState) {
                    is AppUpdateState.Idle -> {
                        Text(
                            text = "Periksa apakah versi terbaru sudah tersedia untuk dipasang langsung dari aplikasi.",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant
                        )
                    }

                    is AppUpdateState.Checking -> {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(vertical = 4.dp)
                        ) {
                            CircularProgressIndicator(
                                strokeWidth = 2.5.dp,
                                color = cs.tertiary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Memeriksa pembaruan terbaru…",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant
                            )
                        }
                    }

                    is AppUpdateState.Downloading -> {
                        DownloadProgressCard(state = updateState)
                    }

                    is AppUpdateState.ReadyToInstall -> {
                        ReadyToInstallCard(
                            release = updateState.release,
                            onInstall = { onInstallReadyApk(updateState.apkPath) }
                        )
                    }

                    is AppUpdateState.UpdateAvailable -> {
                        ReleaseDetailCard(
                            currentVersionName = currentVersionName,
                            release = updateState.release,
                            isNewer = true,
                            onDownloadApk = { onDownloadAndInstall(updateState.release) }
                        )
                    }

                    is AppUpdateState.UpToDate -> {
                        ReleaseDetailCard(
                            currentVersionName = currentVersionName,
                            release = updateState.latestRelease,
                            isNewer = false,
                            onDownloadApk = null
                        )
                    }

                    is AppUpdateState.Error -> {
                        OemStatusBanner(
                            state = OemVisualState.ERROR,
                            title = "Gagal Memeriksa Pembaruan",
                            subtitle = updateState.message,
                            icon = Icons.Rounded.ErrorOutline
                        )
                    }
                }

                FilledTonalButton(
                    onClick = onCheckUpdate,
                    enabled = !isBusy,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("app_update_check_button")
                ) {
                    if (updateState is AppUpdateState.Checking) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Periksa Pembaruan",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VerifiedUser,
                        contentDescription = null,
                        tint = cs.secondary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Diunduh dan diverifikasi otomatis di dalam aplikasi.",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant
                    )
                }
            }
        }

        // 3. Clean App Identity Info List (no duplicates with Sistem tab)
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = cs.surface,
            border = BorderStroke(1.dp, cs.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                AboutInfoRow(
                    icon = Icons.Rounded.Person,
                    label = "Pengembang",
                    value = FirmwareSpec.AUTHOR,
                    accent = cs.primary
                )
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    color = cs.outlineVariant.copy(alpha = 0.55f)
                )
                AboutInfoRow(
                    icon = Icons.Rounded.Business,
                    label = "Penerbit",
                    value = FirmwareSpec.COMPANY,
                    accent = cs.secondary
                )
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    color = cs.outlineVariant.copy(alpha = 0.55f)
                )
                AboutInfoRow(
                    icon = Icons.Rounded.Memory,
                    label = "Kapasitas",
                    value = "${FirmwareSpec.RELAY_COUNT} Saklar",
                    accent = cs.tertiary
                )
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    color = cs.outlineVariant.copy(alpha = 0.55f)
                )
                AboutInfoRow(
                    icon = Icons.Rounded.SettingsInputAntenna,
                    label = "Jalur Kendali",
                    value = "BT & Blynk",
                    accent = cs.primary
                )
            }
        }

        Text(
            text = "© ${FirmwareSpec.YEAR} ${FirmwareSpec.COMPANY} • Hak cipta dilindungi",
            style = MaterialTheme.typography.labelSmall,
            color = cs.onSurfaceVariant.copy(alpha = 0.8f),
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 2.dp, bottom = 10.dp)
        )
    }
}

@Composable
private fun AboutInfoRow(
    icon: ImageVector,
    label: String,
    value: String,
    accent: Color
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = accent.copy(alpha = 0.12f),
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.padding(7.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant
            )
        }
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            color = cs.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
