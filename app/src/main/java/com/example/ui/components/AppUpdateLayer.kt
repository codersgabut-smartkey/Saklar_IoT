package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.AppReleaseInfo
import com.example.model.AppUpdateState
import com.example.model.FirmwareSpec
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AppUpdateLayer(
    currentVersionName: String,
    currentVersionCode: Int,
    updateState: AppUpdateState,
    onCheckUpdate: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val context = LocalContext.current
    var browserOpenError by remember { mutableStateOf<String?>(null) }

    fun openSafeUrl(url: String) {
        browserOpenError = null
        val opened = openOfficialGithubUrl(context, url)
        if (!opened) {
            browserOpenError = "Tidak dapat membuka browser untuk tautan pembaruan."
        }
    }

    val isChecking = updateState is AppUpdateState.Checking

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
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Android,
                        contentDescription = null,
                        tint = cs.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            text = "Update Aplikasi Android",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = cs.onSurface
                        )
                        Text(
                            text = "Periksa & unduh APK terbaru langsung dari GitHub Releases.",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = cs.surfaceContainer,
                    border = BorderStroke(1.dp, cs.outlineVariant)
                ) {
                    Text(
                        text = "v$currentVersionName (Build $currentVersionCode)",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = cs.onSurface,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            // Status Card
            when (updateState) {
                is AppUpdateState.Idle -> {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = cs.surfaceContainer,
                        border = BorderStroke(1.dp, cs.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Siap memeriksa pembaruan",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = cs.onSurface
                            )
                            Text(
                                text = "Tekan Cek Pembaruan untuk melihat apakah ada rilis APK baru di repositori ${FirmwareSpec.GITHUB_OWNER}/${FirmwareSpec.GITHUB_REPO}.",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant
                            )
                        }
                    }
                }

                is AppUpdateState.Checking -> {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = cs.primaryContainer.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Memeriksa rilis terbaru di GitHub Releases…",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onPrimaryContainer
                            )
                        }
                    }
                }

                is AppUpdateState.UpdateAvailable -> {
                    ReleaseDetailCard(
                        release = updateState.release,
                        isNewer = true,
                        onDownloadApk = { openSafeUrl(updateState.release.apkDownloadUrl) }
                    )
                }

                is AppUpdateState.UpToDate -> {
                    ReleaseDetailCard(
                        release = updateState.latestRelease,
                        isNewer = false,
                        onDownloadApk = { openSafeUrl(updateState.latestRelease.apkDownloadUrl) }
                    )
                }

                is AppUpdateState.Error -> {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = cs.errorContainer.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, cs.error.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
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
                                text = updateState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onErrorContainer
                            )
                        }
                    }
                }
            }

            if (browserOpenError != null) {
                Text(
                    text = browserOpenError.orEmpty(),
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.error
                )
            }

            // Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = onCheckUpdate,
                    enabled = !isChecking,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("app_update_check_button")
                ) {
                    if (isChecking) {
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
                    Text("Cek Pembaruan", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                OutlinedButton(
                    onClick = {
                        val pageUrl = when (updateState) {
                            is AppUpdateState.UpdateAvailable -> updateState.release.releasePageUrl
                            is AppUpdateState.UpToDate -> updateState.latestRelease.releasePageUrl
                            else -> FirmwareSpec.GITHUB_RELEASES_PAGE_URL
                        }
                        openSafeUrl(pageUrl)
                    },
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
                    Text("GitHub Releases", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            HorizontalDivider(color = cs.outlineVariant)

            Text(
                text = "Unduhan APK dibuka aman melalui browser & pemasang sistem Android. Setelah selesai diunduh, ketuk file APK untuk memasang pembaruan.",
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ReleaseDetailCard(
    release: AppReleaseInfo,
    isNewer: Boolean,
    onDownloadApk: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val containerColor = if (isNewer) {
        cs.primaryContainer.copy(alpha = 0.55f)
    } else {
        cs.secondaryContainer.copy(alpha = 0.50f)
    }
    val borderColor = if (isNewer) {
        cs.primary.copy(alpha = 0.5f)
    } else {
        cs.secondary.copy(alpha = 0.45f)
    }
    val accentColor = if (isNewer) cs.primary else cs.secondary
    val contentColor = if (isNewer) cs.onPrimaryContainer else cs.onSecondaryContainer

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (isNewer) Icons.Rounded.NewReleases else Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isNewer) "Update APK Tersedia!" else "Aplikasi Sudah Versi Terbaru",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = contentColor
                    )
                    val metaParts = buildList {
                        add(release.apkFileName)
                        if (release.apkSizeBytes > 0L) {
                            add(formatFileSizeMb(release.apkSizeBytes))
                        }
                        formatLocalDate(release.updatedAtEpochMs)?.let { add(it) }
                    }
                    Text(
                        text = metaParts.joinToString(" • "),
                        style = MaterialTheme.typography.labelSmall,
                        color = contentColor.copy(alpha = 0.85f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (release.releaseNotes.isNotBlank()) {
                Text(
                    text = release.releaseNotes,
                    style = MaterialTheme.typography.bodySmall,
                    color = contentColor.copy(alpha = 0.9f),
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Button(
                onClick = onDownloadApk,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isNewer) cs.primary else cs.secondary,
                    contentColor = if (isNewer) cs.onPrimary else cs.onSecondary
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
                Text(
                    text = if (isNewer) "Unduh Update APK" else "Unduh Ulang APK Terbaru"
                )
            }
        }
    }
}

private fun openOfficialGithubUrl(context: Context, url: String): Boolean {
    val trimmed = url.trim()
    val allowed = trimmed.startsWith("https://github.com/${FirmwareSpec.GITHUB_OWNER}/${FirmwareSpec.GITHUB_REPO}/releases", ignoreCase = true) ||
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

private fun formatFileSizeMb(bytes: Long): String {
    val mb = bytes / (1024.0 * 1024.0)
    return String.format(Locale.US, "%.1f MB", mb)
}

private fun formatLocalDate(epochMs: Long): String? {
    if (epochMs <= 0L) return null
    return runCatching {
        val fmt = SimpleDateFormat("dd MMM yyyy HH:mm", Locale.getDefault())
        fmt.format(Date(epochMs))
    }.getOrNull()
}
