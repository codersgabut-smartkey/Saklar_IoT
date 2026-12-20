package id.sarama.smartiot.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeveloperBoard
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Password
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SettingsInputAntenna
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.sarama.smartiot.model.AppReleaseInfo
import id.sarama.smartiot.model.AppUpdateState
import id.sarama.smartiot.model.BluetoothDeviceInfo
import id.sarama.smartiot.model.ConnectionState
import id.sarama.smartiot.model.ControlMode
import id.sarama.smartiot.model.FirmwareSpec
import id.sarama.smartiot.model.ThemeMode
import id.sarama.smartiot.ui.components.AppUpdateLayer
import id.sarama.smartiot.ui.components.OemMonoBadge
import id.sarama.smartiot.ui.components.OemSegmentItem
import id.sarama.smartiot.ui.components.OemSegmentedRail
import id.sarama.smartiot.ui.components.TwoStepSystemActionDialog
import id.sarama.smartiot.ui.components.tactilePressScale
import id.sarama.smartiot.ui.theme.ArchCanvasBg
import id.sarama.smartiot.ui.theme.ArchCanvasSurface
import id.sarama.smartiot.ui.theme.ArchCobaltLight
import id.sarama.smartiot.ui.theme.ArchOutlineVariantLight
import id.sarama.smartiot.ui.theme.CockpitCyanDark
import id.sarama.smartiot.ui.theme.CockpitObsidianBg
import id.sarama.smartiot.ui.theme.CockpitObsidianSurfaceContainer
import id.sarama.smartiot.ui.theme.CockpitOutlineDark
import id.sarama.smartiot.ui.theme.JetBrainsMonoFontFamily
import id.sarama.smartiot.ui.theme.LocalOemPalette
import id.sarama.smartiot.viewmodel.SmartSwitchUiState

enum class SettingsSection {
    CONNECTIVITY,
    SYSTEM,
    APP_UPDATE
}

@Composable
fun SettingsHubScreen(
    state: SmartSwitchUiState,
    selectedSection: SettingsSection,
    onSelectSection: (SettingsSection) -> Unit,
    onThemeChange: (ThemeMode) -> Unit,
    onRebootRequest: () -> Unit,
    onWifiSetupRequest: () -> Unit,
    onCheckAppUpdate: () -> Unit,
    onDownloadAndInstallApp: (AppReleaseInfo) -> Unit,
    onInstallReadyApk: (String) -> Unit,
    onRequestBtPermissions: () -> Unit,
    onRefreshPairedDevices: () -> Unit,
    onStartBtScan: () -> Unit,
    onStopBtScan: () -> Unit,
    onConnectBt: (BluetoothDeviceInfo) -> Unit,
    onReconnectLastBt: () -> Unit,
    onForgetSavedBt: () -> Unit,
    onDisconnectBt: () -> Unit,
    onSaveBlynkConfig: (String, String) -> Unit,
    onScanApWifi: () -> Unit,
    onSubmitApConfig: (String, String, String) -> Unit,
    onResetApState: () -> Unit,
    onToggleSmartAutoSwitch: (Boolean) -> Unit,
    selectedConnectSubTab: ConnectSubTab = ConnectSubTab.BLUETOOTH,
    onSelectConnectSubTab: (ConnectSubTab) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val palette = LocalOemPalette.current
    val hasAppUpdate = state.appUpdateState is AppUpdateState.UpdateAvailable ||
        state.appUpdateState is AppUpdateState.ReadyToInstall
    val topGlowTarget = when (selectedSection) {
        SettingsSection.CONNECTIVITY -> cs.primary.copy(alpha = if (palette.isDark) 0.12f else 0.08f)
        SettingsSection.SYSTEM -> cs.tertiary.copy(alpha = if (palette.isDark) 0.10f else 0.07f)
        SettingsSection.APP_UPDATE -> cs.secondary.copy(alpha = if (palette.isDark) 0.12f else 0.08f)
    }
    val topGlow by animateColorAsState(targetValue = topGlowTarget, label = "settings_top_glow")
    val bgBrush = remember(cs.background, topGlow) {
        Brush.verticalGradient(
            colors = listOf(topGlow, cs.background, cs.background)
        )
    }

    val isConnected = state.isActiveTransportConnected
    val isConnecting = state.activeConnectionState is ConnectionState.Connecting
    val statusDotColor = when {
        isConnected -> palette.activeLed
        isConnecting -> palette.pendingLed
        state.activeConnectionState is ConnectionState.Error -> cs.error
        else -> palette.offlineLed
    }
    val modeLabel = when (state.controlMode) {
        ControlMode.BLUETOOTH -> "BT"
        ControlMode.CLOUD -> "Blynk"
    }
    val headerStatusText = when {
        isConnected -> modeLabel
        isConnecting -> "Menyambung…"
        else -> "Terputus"
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bgBrush),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 860.dp)
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Elevated Header Row with live transport pill
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(0.dp)
                ) {
                    Text(
                        text = "Pengaturan",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = cs.onBackground
                    )
                    Text(
                        text = when (selectedSection) {
                            SettingsSection.CONNECTIVITY -> "BT, Blynk & penyiapan Wi-Fi alat"
                            SettingsSection.SYSTEM -> "Tema tampilan & kontrol perangkat"
                            SettingsSection.APP_UPDATE -> "Informasi & pembaruan aplikasi"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    shape = CircleShape,
                    color = cs.surfaceContainerHigh,
                    border = BorderStroke(
                        1.dp,
                        if (isConnected) palette.activeLed.copy(alpha = 0.45f) else cs.outlineVariant
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(statusDotColor)
                        )
                        Text(
                            text = headerStatusText,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = cs.onSurface,
                            maxLines = 1
                        )
                    }
                }
            }

            OemSegmentedRail(
                items = listOf(
                    OemSegmentItem(
                        value = SettingsSection.CONNECTIVITY,
                        label = "Koneksi",
                        icon = Icons.Rounded.SettingsInputAntenna,
                        accentColor = cs.primary,
                        onAccentColor = cs.onPrimary,
                        testTag = "settings_tab_connectivity"
                    ),
                    OemSegmentItem(
                        value = SettingsSection.SYSTEM,
                        label = "Sistem",
                        icon = Icons.Rounded.Tune,
                        accentColor = cs.tertiary,
                        onAccentColor = cs.onTertiary,
                        testTag = "settings_tab_system"
                    ),
                    OemSegmentItem(
                        value = SettingsSection.APP_UPDATE,
                        label = "Tentang",
                        icon = Icons.Rounded.Info,
                        accentColor = cs.secondary,
                        onAccentColor = cs.onSecondary,
                        hasBadgeDot = hasAppUpdate,
                        testTag = "settings_tab_app_update"
                    )
                ),
                selected = selectedSection,
                onSelect = onSelectSection
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                AnimatedContent(
                    targetState = selectedSection,
                    transitionSpec = {
                        (fadeIn(tween(180)) + slideInVertically(tween(220)) { it / 28 })
                            .togetherWith(fadeOut(tween(120)))
                    },
                    label = "settings_section_transition"
                ) { section ->
                    when (section) {
                        SettingsSection.CONNECTIVITY -> ConnectSetupScreen(
                            state = state,
                            onRequestBtPermissions = onRequestBtPermissions,
                            onRefreshPairedDevices = onRefreshPairedDevices,
                            onStartBtScan = onStartBtScan,
                            onStopBtScan = onStopBtScan,
                            onConnectBt = onConnectBt,
                            onReconnectLastBt = onReconnectLastBt,
                            onForgetSavedBt = onForgetSavedBt,
                            onDisconnectBt = onDisconnectBt,
                            onSaveBlynkConfig = onSaveBlynkConfig,
                            onScanApWifi = onScanApWifi,
                            onSubmitApConfig = onSubmitApConfig,
                            onResetApState = onResetApState,
                            onRequestWifiSetup = onWifiSetupRequest,
                            onToggleSmartAutoSwitch = onToggleSmartAutoSwitch,
                            selectedSubTab = selectedConnectSubTab,
                            onSelectSubTab = onSelectConnectSubTab
                        )

                        SettingsSection.SYSTEM -> SystemAndThemeLayer(
                            state = state,
                            onThemeChange = onThemeChange,
                            onRebootRequest = onRebootRequest,
                            onWifiSetupRequest = onWifiSetupRequest
                        )

                        SettingsSection.APP_UPDATE -> AppUpdateLayer(
                            currentVersionName = state.appVersionName,
                            currentVersionCode = state.appVersionCode,
                            updateState = state.appUpdateState,
                            onCheckUpdate = onCheckAppUpdate,
                            onDownloadAndInstall = onDownloadAndInstallApp,
                            onInstallReadyApk = onInstallReadyApk
                        )
                    }
                }
            }
        }
    }
}
