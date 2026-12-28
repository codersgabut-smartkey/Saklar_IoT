package id.sarama.smartiot

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import id.sarama.smartiot.model.AppUpdateState
import id.sarama.smartiot.ui.components.AppUpdateAvailableDialog
import id.sarama.smartiot.ui.screens.ConnectSubTab
import id.sarama.smartiot.ui.screens.ControlDashboardScreen
import id.sarama.smartiot.ui.screens.DeviceDiagnosticsScreen
import id.sarama.smartiot.ui.screens.ScenesTimersScreen
import id.sarama.smartiot.ui.screens.SettingsHubScreen
import id.sarama.smartiot.ui.screens.SettingsSection
import id.sarama.smartiot.ui.theme.SmartSwitchTheme
import id.sarama.smartiot.viewmodel.SmartSwitchViewModel

private enum class AppDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    CONTROL(
        route = "control_dashboard",
        labelRes = R.string.nav_control,
        selectedIcon = Icons.Rounded.GridView,
        unselectedIcon = Icons.Outlined.GridView
    ),
    SCHEDULES(
        route = "schedules_scenes",
        labelRes = R.string.nav_schedules,
        selectedIcon = Icons.Rounded.AutoAwesome,
        unselectedIcon = Icons.Outlined.AutoAwesome
    ),
    DIAGNOSTICS(
        route = "device_diagnostics",
        labelRes = R.string.nav_diagnostics,
        selectedIcon = Icons.Rounded.MonitorHeart,
        unselectedIcon = Icons.Outlined.MonitorHeart
    ),
    SETTINGS(
        route = "settings_hub",
        labelRes = R.string.nav_settings,
        selectedIcon = Icons.Rounded.Tune,
        unselectedIcon = Icons.Outlined.Tune
    )
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: SmartSwitchViewModel = viewModel()
            SmartSwitchApp(viewModel = viewModel)
        }
    }
}

@Composable
private fun SmartSwitchApp(viewModel: SmartSwitchViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var currentDestination by rememberSaveable { mutableStateOf(AppDestination.CONTROL) }
    var settingsSection by rememberSaveable { mutableStateOf(SettingsSection.CONNECTIVITY) }
    var connectSubTab by rememberSaveable { mutableStateOf(ConnectSubTab.BLUETOOTH) }
    var dismissedUpdateKey by rememberSaveable { mutableStateOf("") }

    val btPermissions = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.BLUETOOTH_SCAN
            )
        } else {
            arrayOf(
                Manifest.permission.BLUETOOTH,
                Manifest.permission.BLUETOOTH_ADMIN,
                Manifest.permission.ACCESS_FINE_LOCATION
            )
        }
    }

    val btPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshBluetoothEnvironment()
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> viewModel.onAppForegroundChanged(true)
                Lifecycle.Event.ON_PAUSE -> viewModel.onAppForegroundChanged(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        viewModel.snackbarMessages.collect { message ->
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message, duration = SnackbarDuration.Short)
        }
    }

    BackHandler(enabled = currentDestination != AppDestination.CONTROL) {
        currentDestination = AppDestination.CONTROL
    }

    SmartSwitchTheme(
        themeMode = state.themeMode,
        stylePreset = state.stylePreset
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavigationRail = maxWidth >= 600.dp
            val hasAppUpdate = state.appUpdateState is AppUpdateState.UpdateAvailable ||
                state.appUpdateState is AppUpdateState.ReadyToInstall
            val hasFwUpdate = state.firmwareCloudState is id.sarama.smartiot.model.FirmwareCloudUpdateState.Available
            val hasAnyUpdate = hasAppUpdate || hasFwUpdate

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                bottomBar = {
                    if (!useNavigationRail) {
                        val cs = MaterialTheme.colorScheme
                        val navItemColors = NavigationBarItemDefaults.colors(
                            selectedIconColor = cs.primary,
                            selectedTextColor = cs.primary,
                            indicatorColor = cs.primary.copy(alpha = 0.16f),
                            unselectedIconColor = cs.onSurfaceVariant,
                            unselectedTextColor = cs.onSurfaceVariant
                        )
                        Column {
                            HorizontalDivider(
                                thickness = 1.dp,
                                color = cs.outlineVariant.copy(alpha = 0.55f)
                            )
                            NavigationBar(
                                containerColor = cs.surfaceContainerLow,
                                tonalElevation = 0.dp
                            ) {
                                AppDestination.entries.forEach { dest ->
                                    val selected = dest == currentDestination
                                    val showUpdateDot = dest == AppDestination.DIAGNOSTICS && hasAnyUpdate
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { currentDestination = dest },
                                        colors = navItemColors,
                                        icon = {
                                            DestinationNavIcon(
                                                dest = dest,
                                                selected = selected,
                                                showBadge = showUpdateDot
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = stringResource(dest.labelRes),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        modifier = Modifier.testTag("nav_${dest.route}")
                                    )
                                }
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useNavigationRail) {
                        val cs = MaterialTheme.colorScheme
                        val railItemColors = NavigationRailItemDefaults.colors(
                            selectedIconColor = cs.primary,
                            selectedTextColor = cs.primary,
                            indicatorColor = cs.primary.copy(alpha = 0.16f),
                            unselectedIconColor = cs.onSurfaceVariant,
                            unselectedTextColor = cs.onSurfaceVariant
                        )
                        NavigationRail(
                            containerColor = cs.surfaceContainerLow
                        ) {
                            AppDestination.entries.forEach { dest ->
                                val selected = dest == currentDestination
                                val showUpdateDot = dest == AppDestination.DIAGNOSTICS && hasAnyUpdate
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { currentDestination = dest },
                                    colors = railItemColors,
                                    icon = {
                                        DestinationNavIcon(
                                            dest = dest,
                                            selected = selected,
                                            showBadge = showUpdateDot
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = stringResource(dest.labelRes),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    modifier = Modifier.testTag("rail_${dest.route}")
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        when (currentDestination) {
                            AppDestination.CONTROL -> ControlDashboardScreen(
                                state = state,
                                onModeChange = viewModel::setControlMode,
                                onCycleStylePreset = { viewModel.setStylePreset(state.stylePreset.next(), showFeedback = true) },
                                onResumeAutoSwitch = viewModel::resumeSmartAutoSwitch,
                                onToggleRelay = viewModel::toggleRelay,
                                onAllOn = { viewModel.setAllRelays(true) },
                                onAllOff = { viewModel.setAllRelays(false) },
                                onSync = viewModel::syncRelaysNow,
                                onOpenConnect = {
                                    settingsSection = SettingsSection.CONNECTIVITY
                                    currentDestination = AppDestination.SETTINGS
                                },
                                onReconnectLastBt = viewModel::reconnectLastBluetooth,
                                onUpdateChannel = viewModel::updateChannelCustomization,
                                onSetTimer = viewModel::setChannelTimer,
                                onCancelTimer = viewModel::cancelChannelTimer,
                                onRequestBtPermissions = {
                                    btPermissionLauncher.launch(btPermissions)
                                },
                                onStartBtScan = viewModel::startBluetoothScan,
                                onStopBtScan = viewModel::stopBluetoothScan,
                                onConnectBt = viewModel::connectBluetoothDevice,
                                onDisconnectBt = viewModel::disconnectBluetooth,
                                onSelectDevice = viewModel::selectDevice,
                                onAddDevice = viewModel::addDevice,
                                onRenameDevice = viewModel::renameDevice,
                                onDeleteDevice = viewModel::deleteDevice
                            )

                            AppDestination.SCHEDULES -> ScenesTimersScreen(
                                state = state,
                                onOpenConnect = {
                                    settingsSection = SettingsSection.CONNECTIVITY
                                    currentDestination = AppDestination.SETTINGS
                                },
                                onExecuteScene = viewModel::executeScene,
                                onSaveScene = viewModel::saveScene,
                                onDeleteScene = viewModel::deleteScene,
                                onSaveDailySchedule = viewModel::saveDailySchedule,
                                onToggleDailySchedule = viewModel::toggleDailySchedule,
                                onDeleteDailySchedule = viewModel::deleteDailySchedule,
                                onSetTimer = viewModel::setChannelTimer,
                                onCancelTimer = viewModel::cancelChannelTimer,
                                onSyncSchedulesToDevice = { viewModel.syncSchedulesToDevice() }
                            )

                            AppDestination.DIAGNOSTICS -> DeviceDiagnosticsScreen(
                                state = state,
                                onQueryFirmware = viewModel::queryFirmwareVersion,
                                onQueryLocalIp = viewModel::queryLocalIp,
                                onQueryDiagnostics = viewModel::queryDeviceDiagnostics,
                                onSyncNow = viewModel::syncRelaysNow,
                                onClearLogs = viewModel::clearConsoleLogs,
                                onDiscoverOtaDevice = viewModel::discoverLocalOtaDevice,
                                onCheckOtaDevice = viewModel::checkLocalOtaDevice,
                                onResetOtaState = viewModel::resetLocalOtaState,
                                onCheckCloudFirmware = viewModel::checkCloudFirmwareUpdate,
                                onDownloadAndFlashCloudFirmware = viewModel::downloadAndFlashCloudFirmware,
                                onCheckAppUpdate = { viewModel.checkForAppUpdate(manual = true) },
                                onDownloadAndInstallApp = viewModel::downloadAndInstallAppUpdate,
                                onInstallReadyApk = viewModel::installDownloadedApk,
                                onRebootDevice = viewModel::rebootDeviceFromDiagnostics,
                                onOpenConnect = {
                                    settingsSection = SettingsSection.CONNECTIVITY
                                    currentDestination = AppDestination.SETTINGS
                                }
                            )

                            AppDestination.SETTINGS -> SettingsHubScreen(
                                state = state,
                                selectedSection = settingsSection,
                                onSelectSection = { settingsSection = it },
                                onThemeChange = viewModel::setThemeMode,
                                onStylePresetChange = viewModel::setStylePreset,
                                onRebootRequest = viewModel::requestEsp32Reboot,
                                onWifiSetupRequest = {
                                    viewModel.requestEsp32WifiSetup()
                                    settingsSection = SettingsSection.CONNECTIVITY
                                    connectSubTab = ConnectSubTab.AP
                                },
                                onRequestBtPermissions = {
                                    btPermissionLauncher.launch(btPermissions)
                                },
                                onRefreshPairedDevices = viewModel::refreshBluetoothEnvironment,
                                onStartBtScan = viewModel::startBluetoothScan,
                                onStopBtScan = viewModel::stopBluetoothScan,
                                onConnectBt = viewModel::connectBluetoothDevice,
                                onReconnectLastBt = viewModel::reconnectLastBluetooth,
                                onForgetSavedBt = viewModel::forgetSavedBluetoothDevice,
                                onDisconnectBt = viewModel::disconnectBluetooth,
                                onSaveBlynkConfig = viewModel::saveBlynkConfiguration,
                                onScanApWifi = viewModel::scanApWifiNetworks,
                                onSubmitApConfig = viewModel::submitApProvisioning,
                                onResetApState = viewModel::resetApProvisioningState,
                                onToggleSmartAutoSwitch = viewModel::setSmartAutoSwitch,
                                onPowerModeChange = { mode -> viewModel.setPowerOnMode(mode) },
                                selectedConnectSubTab = connectSubTab,
                                onSelectConnectSubTab = { connectSubTab = it }
                            )
                        }
                    }
                }
            }

            val activeUpdateRelease = when (val upd = state.appUpdateState) {
                is AppUpdateState.UpdateAvailable -> upd.release
                is AppUpdateState.Downloading -> upd.release
                is AppUpdateState.ReadyToInstall -> upd.release
                else -> null
            }
            val dialogPhaseKey = when (val upd = state.appUpdateState) {
                is AppUpdateState.UpdateAvailable -> "avail"
                is AppUpdateState.Downloading -> "dl"
                is AppUpdateState.ReadyToInstall -> "ready"
                else -> ""
            }
            val releaseKey = activeUpdateRelease?.let {
                "${state.appUpdatePromptNonce}_${dialogPhaseKey}_${it.tagName}_${it.versionName}_${it.versionCode}_${it.updatedAtEpochMs}"
            }
            if (activeUpdateRelease != null && releaseKey != null && dismissedUpdateKey != releaseKey) {
                AppUpdateAvailableDialog(
                    currentVersionName = state.appVersionName,
                    currentVersionCode = state.appVersionCode,
                    updateState = state.appUpdateState,
                    onStartDownload = viewModel::downloadAndInstallAppUpdate,
                    onInstallReadyApk = viewModel::installDownloadedApk,
                    onDismiss = { dismissedUpdateKey = releaseKey }
                )
            }
        }
    }
}

@Composable
private fun DestinationNavIcon(
    dest: AppDestination,
    selected: Boolean,
    showBadge: Boolean
) {
    val iconVector = if (selected) dest.selectedIcon else dest.unselectedIcon
    val desc = stringResource(dest.labelRes)
    if (showBadge) {
        BadgedBox(badge = { Badge() }) {
            Icon(imageVector = iconVector, contentDescription = desc)
        }
    } else {
        Icon(imageVector = iconVector, contentDescription = desc)
    }
}
