package id.sarama.smartiot.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.sarama.smartiot.R
import id.sarama.smartiot.model.AppReleaseInfo
import id.sarama.smartiot.model.AppUpdateState
import id.sarama.smartiot.ui.theme.JetBrainsMonoFontFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun DownloadProgressCard(state: AppUpdateState.Downloading) {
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
internal fun ReadyToInstallCard(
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
internal fun ReleaseDetailCard(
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

    val metaSummary = buildReleaseMetaSummary(release)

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
                        text = if (isNewer) "Pembaruan Tersedia" else "Sudah Versi Terbaru",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = contentColor
                    )
                    Text(
                        text = if (isNewer) {
                            "v$currentVersionName → v${release.versionName}"
                        } else {
                            "Versi terpasang sudah paling baru."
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
                text = metaSummary,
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
    onDismiss: () -> Unit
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

    val metaSummary = buildReleaseMetaSummary(release)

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
                    text = "v$currentVersionName → v${release.versionName}",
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
                            text = metaSummary,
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

internal fun buildReleaseMetaSummary(release: AppReleaseInfo): String = buildList {
    add(release.apkFileName)
    if (release.apkSizeBytes > 0L) add(formatFileSizeMb(release.apkSizeBytes))
    formatLocalDate(release.updatedAtEpochMs)?.let { add(it) }
    if (!release.sha256Digest.isNullOrBlank()) {
        add("SHA-256 ✓")
    } else {
        add("Tanpa SHA-256 (fallback)")
    }
}.joinToString(" • ")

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
