package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SystemSecurityUpdateGood
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AppReleaseInfo
import com.example.model.AppUpdateState
import com.example.model.FirmwareSpec
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalOemPalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
    val context = LocalContext.current
    var browserOpenError by remember { mutableStateOf<String?>(null) }

    fun openSafeUrl(url: String) {
        browserOpenError = null
        val opened = openOfficialGithubUrl(context, url)
        if (!opened) {
            browserOpenError = "Tidak dapat membuka halaman rilis."
        }
    }

    val isBusy = updateState is AppUpdateState.Checking || updateState is AppUpdateState.Downloading

    val statusPill = when (updateState) {
        is AppUpdateState.Idle -> Triple("SIAP PERIKSA", cs.surfaceContainerHigh, cs.onSurfaceVariant)
        is AppUpdateState.Checking -> Triple("MEMERIKSA…", cs.tertiaryContainer, cs.tertiary)
        is AppUpdateState.Downloading -> Triple("MENGUNDUH", cs.primaryContainer, cs.primary)
        is AppUpdateState.ReadyToInstall -> Triple("SIAP PASANG", cs.secondaryContainer, cs.secondary)
        is AppUpdateState.UpdateAvailable -> Triple("ADA VERSI BARU", cs.primaryContainer, cs.primary)
        is AppUpdateState.UpToDate -> Triple("VERSI TERBARU", cs.secondaryContainer, cs.secondary)
        is AppUpdateState.Error -> Triple("TERKENDALA", cs.errorContainer, cs.error)
    }

    val heroTint = when (updateState) {
        is AppUpdateState.UpdateAvailable, is AppUpdateState.Downloading -> cs.primary
        is AppUpdateState.UpToDate, is AppUpdateState.ReadyToInstall -> cs.secondary
        is AppUpdateState.Checking -> cs.tertiary
        is AppUpdateState.Error -> cs.error
        is AppUpdateState.Idle -> cs.secondary
    }

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 1. Compact Hero App Identity Card
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = cs.surface,
            border = BorderStroke(1.dp, heroTint.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                heroTint.copy(alpha = if (palette.isDark) 0.16f else 0.09f),
                                Color.Transparent
                            )
                        )
                    )
                    .padding(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.5.dp, heroTint.copy(alpha = 0.45f)),
                        modifier = Modifier.size(52.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_smart_lamp_1797613408834),
                            contentDescription = "Ikon aplikasi Smart Switch",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Smart Switch",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = cs.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            OemMonoBadge(
                                text = "#$currentVersionCode",
                                containerColor = cs.surfaceContainerHigh,
                                contentColor = cs.onSurfaceVariant,
                                borderColor = cs.outlineVariant
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "v$currentVersionName",
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = heroTint
                            )
                            Surface(
                                shape = CircleShape,
                                color = statusPill.second,
                                border = BorderStroke(1.dp, statusPill.third.copy(alpha = 0.35f))
                            ) {
                                Text(
                                    text = statusPill.first,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = statusPill.third,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Dynamic Update State Card (strictly 1 update = 1x; UpToDate has NO redownload button)
        when (updateState) {
            is AppUpdateState.Idle -> {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = cs.surfaceContainerLow,
                    border = BorderStroke(1.dp, cs.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = cs.surfaceContainerHigh,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SystemSecurityUpdateGood,
                                contentDescription = null,
                                tint = cs.onSurfaceVariant,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            Text(
                                text = "Belum Diperiksa",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = cs.onSurface
                            )
                            Text(
                                text = "Ketuk Periksa Pembaruan untuk mengecek versi APK terbaru.",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            is AppUpdateState.Checking -> {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = cs.tertiaryContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, cs.tertiary.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            strokeWidth = 2.5.dp,
                            color = cs.tertiary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Memeriksa versi APK terbaru…",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onTertiaryContainer
                        )
                    }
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
                    title = "Gagal Memperbarui Aplikasi",
                    subtitle = updateState.message,
                    icon = Icons.Rounded.ErrorOutline
                )
            }
        }

        if (browserOpenError != null) {
            Text(
                text = browserOpenError.orEmpty(),
                style = MaterialTheme.typography.labelSmall,
                color = cs.error,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }

        // 3. Action Buttons Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilledTonalButton(
                onClick = onCheckUpdate,
                enabled = !isBusy,
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = Modifier
                    .weight(1f)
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
                        modifier = Modifier.size(17.dp)
                    )
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text("Periksa", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }

            OutlinedButton(
                onClick = {
                    val pageUrl = when (updateState) {
                        is AppUpdateState.UpdateAvailable -> updateState.release.releasePageUrl
                        is AppUpdateState.Downloading -> updateState.release.releasePageUrl
                        is AppUpdateState.ReadyToInstall -> updateState.release.releasePageUrl
                        is AppUpdateState.UpToDate -> updateState.latestRelease.releasePageUrl
                        else -> FirmwareSpec.GITHUB_RELEASES_PAGE_URL
                    }
                    openSafeUrl(pageUrl)
                },
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("app_update_open_releases_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Halaman Rilis", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        // 4. Compact Direct Install Info Note
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = cs.surfaceContainerLow,
            border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.7f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.VerifiedUser,
                    contentDescription = null,
                    tint = cs.secondary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Setiap versi baru hanya dipasang 1 kali. APK resmi diunduh langsung lalu pemasang Android terbuka otomatis.",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun DownloadProgressCard(state: AppUpdateState.Downloading) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cs.primaryContainer.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Mengunduh v${state.release.versionName}…",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = cs.onPrimaryContainer
                    )
                    Text(
                        text = if (state.totalBytes > 0L) {
                            "${formatFileSizeMb(state.downloadedBytes)} / ${formatFileSizeMb(state.totalBytes)}"
                        } else {
                            formatFileSizeMb(state.downloadedBytes)
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = cs.onPrimaryContainer.copy(alpha = 0.8f)
                    )
                }
                OemMonoBadge(
                    text = if (state.totalBytes > 0L) "${state.progressPct}%" else "…",
                    containerColor = cs.surface,
                    contentColor = cs.primary,
                    borderColor = cs.primary.copy(alpha = 0.35f)
                )
            }

            if (state.totalBytes > 0L) {
                LinearProgressIndicator(
                    progress = { (state.progressPct / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(CircleShape),
                    color = cs.primary,
                    trackColor = cs.surfaceContainerHighest
                )
            } else {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(CircleShape),
                    color = cs.primary,
                    trackColor = cs.surfaceContainerHighest
                )
            }
        }
    }
}

@Composable
private fun ReadyToInstallCard(
    release: AppReleaseInfo,
    onInstall: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = cs.secondaryContainer.copy(alpha = 0.52f),
        border = BorderStroke(1.dp, cs.secondary.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = cs.secondary.copy(alpha = 0.16f),
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.InstallMobile,
                        contentDescription = null,
                        tint = cs.secondary,
                        modifier = Modifier.padding(8.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Siap Dipasang (v${release.versionName})",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = cs.onSecondaryContainer
                    )
                    Text(
                        text = "Unduhan selesai. Ketuk Pasang Sekarang jika pemasang belum terbuka.",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSecondaryContainer.copy(alpha = 0.85f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Button(
                onClick = onInstall,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = cs.secondary,
                    contentColor = cs.onSecondary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("app_update_install_now_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.InstallMobile,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Pasang Sekarang")
            }
        }
    }
}

@Composable
private fun ReleaseDetailCard(
    currentVersionName: String,
    release: AppReleaseInfo,
    isNewer: Boolean,
    onDownloadApk: (() -> Unit)?
) {
    val cs = MaterialTheme.colorScheme
    val containerColor = if (isNewer) {
        cs.primaryContainer.copy(alpha = 0.48f)
    } else {
        cs.secondaryContainer.copy(alpha = 0.42f)
    }
    val borderColor = if (isNewer) {
        cs.primary.copy(alpha = 0.45f)
    } else {
        cs.secondary.copy(alpha = 0.4f)
    }
    val accentColor = if (isNewer) cs.primary else cs.secondary
    val contentColor = if (isNewer) cs.onPrimaryContainer else cs.onSecondaryContainer

    val metaParts = buildList {
        add(release.apkFileName)
        if (release.apkSizeBytes > 0L) add(formatFileSizeMb(release.apkSizeBytes))
        formatLocalDate(release.updatedAtEpochMs)?.let { add(it) }
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = accentColor.copy(alpha = 0.16f),
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = if (isNewer) Icons.Rounded.NewReleases else Icons.Rounded.CloudDone,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.padding(8.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        text = if (isNewer) "Pembaruan APK Tersedia!" else "Aplikasi Sudah Versi Terbaru",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = contentColor
                    )
                    Text(
                        text = if (isNewer) {
                            "v$currentVersionName → v${release.versionName}"
                        } else {
                            "Tidak perlu memperbarui ulang."
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = if (isNewer) JetBrainsMonoFontFamily else MaterialTheme.typography.labelSmall.fontFamily,
                            fontWeight = if (isNewer) FontWeight.Bold else FontWeight.Normal
                        ),
                        color = if (isNewer) accentColor else contentColor.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Text(
                text = metaParts.joinToString(" • "),
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                color = contentColor.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (release.releaseNotes.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = cs.surface.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, borderColor.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = release.releaseNotes,
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurface,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                    )
                }
            }

            if (isNewer && onDownloadApk != null) {
                Button(
                    onClick = onDownloadApk,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accentColor,
                        contentColor = cs.onPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("app_update_download_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Unduh & Pasang")
                }
            }
        }
    }
}

@Composable
fun AppUpdateAvailableDialog(
    currentVersionName: String,
    currentVersionCode: Int,
    updateState: AppUpdateState,
    onStartDownload: (AppReleaseInfo) -> Unit,
    onInstallReadyApk: (String) -> Unit,
    onDismiss: () -> Unit,
    onOpenReleasesTab: () -> Unit
) {
    val release = when (updateState) {
        is AppUpdateState.UpdateAvailable -> updateState.release
        is AppUpdateState.Downloading -> updateState.release
        is AppUpdateState.ReadyToInstall -> updateState.release
        else -> return
    }
    val cs = MaterialTheme.colorScheme
    val isDownloading = updateState is AppUpdateState.Downloading
    val isReady = updateState is AppUpdateState.ReadyToInstall

    val metaParts = buildList {
        add(release.apkFileName)
        if (release.apkSizeBytes > 0L) {
            add(formatFileSizeMb(release.apkSizeBytes))
        }
        formatLocalDate(release.updatedAtEpochMs)?.let { add(it) }
    }

    AlertDialog(
        onDismissRequest = { if (!isDownloading) onDismiss() },
        shape = RoundedCornerShape(24.dp),
        containerColor = cs.surface,
        icon = {
            Surface(
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(
                    1.5.dp,
                    (if (isReady) cs.secondary else cs.primary).copy(alpha = 0.45f)
                ),
                modifier = Modifier.size(48.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_smart_lamp_1797613408834),
                    contentDescription = "Ikon pembaruan Smart Switch",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        },
        title = {
            Text(
                text = when {
                    isDownloading -> "Mengunduh Pembaruan…"
                    isReady -> "Pembaruan Siap Dipasang"
                    else -> "Pembaruan Aplikasi Tersedia"
                },
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = cs.onSurface
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OemMonoBadge(
                    text = "v$currentVersionName (#$currentVersionCode) → v${release.versionName}${release.versionCode?.let { " (#$it)" }.orEmpty()}",
                    containerColor = cs.primaryContainer.copy(alpha = 0.6f),
                    contentColor = cs.onPrimaryContainer,
                    borderColor = cs.primary.copy(alpha = 0.3f)
                )

                when (updateState) {
                    is AppUpdateState.Downloading -> {
                        DownloadProgressCard(state = updateState)
                        Text(
                            text = "Tetap di aplikasi hingga selesai. Pemasang Android akan terbuka otomatis.",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant
                        )
                    }

                    is AppUpdateState.ReadyToInstall -> {
                        Text(
                            text = "Berkas APK selesai diunduh. Ketuk Pasang Sekarang untuk melanjutkan.",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurface
                        )
                    }

                    else -> {
                        Text(
                            text = metaParts.joinToString(" • "),
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = cs.onSurfaceVariant
                        )

                        if (release.releaseNotes.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = cs.surfaceContainerLow,
                                border = BorderStroke(1.dp, cs.outlineVariant.copy(alpha = 0.7f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = release.releaseNotes,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurface,
                                    maxLines = 4,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(9.dp)
                                )
                            }
                        }

                        TextButton(
                            onClick = {
                                onDismiss()
                                onOpenReleasesTab()
                            },
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("auto_update_details_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Lihat Detail Pembaruan")
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("auto_update_dismiss_button")
            ) {
                Text(if (isDownloading) "Sembunyikan" else "Nanti")
            }
        },
        confirmButton = {
            when (updateState) {
                is AppUpdateState.Downloading -> Unit
                is AppUpdateState.ReadyToInstall -> {
                    Button(
                        onClick = { onInstallReadyApk(updateState.apkPath) },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = cs.secondary,
                            contentColor = cs.onSecondary
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("auto_update_install_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.InstallMobile,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Pasang Sekarang")
                    }
                }
                else -> {
                    Button(
                        onClick = { onStartDownload(release) },
                        shape = CircleShape,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("auto_update_download_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Unduh & Pasang")
                    }
                }
            }
        }
    )
}

internal fun openOfficialGithubUrl(context: Context, url: String): Boolean {
    val trimmed = url.trim()
    val allowed = trimmed.startsWith(
        "https://github.com/${FirmwareSpec.GITHUB_OWNER}/${FirmwareSpec.GITHUB_REPO}/releases",
        ignoreCase = true
    ) ||
        trimmed.startsWith("https://objects.githubusercontent.com/", ignoreCase = true) ||
        trimmed.startsWith("https://release-assets.githubusercontent.com/", ignoreCase = true)
    if (!allowed) return false

    return runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(trimmed)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    }.getOrDefault(false)
}

internal fun formatFileSizeMb(bytes: Long): String {
    val mb = bytes / (1024.0 * 1024.0)
    return String.format(Locale.US, "%.1f MB", mb)
}

internal fun formatLocalDate(epochMs: Long): String? {
    if (epochMs <= 0L) return null
    return runCatching {
        val fmt = SimpleDateFormat("dd MMM yyyy HH:mm", Locale.getDefault())
        fmt.format(Date(epochMs))
    }.getOrNull()
}
