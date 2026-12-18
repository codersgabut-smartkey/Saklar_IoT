package com.example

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
import androidx.compose.material.icons.outlined.DeveloperBoard
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.SettingsInputAntenna
import androidx.compose.material.icons.rounded.DeveloperBoard
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.SettingsInputAntenna
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.model.AppUpdateState
import com.example.ui.screens.ConnectSetupScreen
import com.example.ui.screens.ControlDashboardScreen
import com.example.ui.screens.DeviceDiagnosticsScreen
import com.example.ui.theme.SmartSwitchTheme
import com.example.viewmodel.SmartSwitchViewModel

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
    CONNECT(
        route = "connect_setup",
        labelRes = R.string.nav_connect,
        selectedIcon = Icons.Rounded.SettingsInputAntenna,
        unselectedIcon = Icons.Outlined.SettingsInputAntenna
    ),
    DEVICE(
        route = "device_diagnostics",
        labelRes = R.string.nav_device,
        selectedIcon = Icons.Rounded.DeveloperBoard,
        unselectedIcon = Icons.Outlined.DeveloperBoard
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
            snackbarHostState.showSnackbar(message)
        }
    }

    BackHandler(enabled = currentDestination != AppDestination.CONTROL) {
        currentDestination = AppDestination.CONTROL
    }

    SmartSwitchTheme(themeMode = state.themeMode) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavigationRail = maxWidth >= 600.dp

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                bottomBar = {
                    if (!useNavigationRail) {
                        Column {
                            HorizontalDivider(
                                thickness = 1.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                            )
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface,
                                tonalElevation = 0.dp
                            ) {
                                val hasAppUpdate = state.appUpdateState is AppUpdateState.UpdateAvailable
                                AppDestination.entries.forEach { dest ->
                                    val selected = dest == currentDestination
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { currentDestination = dest },
                                        icon = {
                                            if (dest == AppDestination.DEVICE && hasAppUpdate) {
                                                BadgedBox(badge = { Badge() }) {
                                                    Icon(
                                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                        contentDescription = stringResource(dest.labelRes)
                                                    )
                                                }
                                            } else {
                                                Icon(
                                                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                    contentDescription = stringResource(dest.labelRes)
                                                )
                                            }
                                        },
                                        label = { Text(stringResource(dest.labelRes)) },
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
                        val hasAppUpdate = state.appUpdateState is AppUpdateState.UpdateAvailable
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            AppDestination.entries.forEach { dest ->
                                val selected = dest == currentDestination
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { currentDestination = dest },
                                    icon = {
                                        if (dest == AppDestination.DEVICE && hasAppUpdate) {
                                            BadgedBox(badge = { Badge() }) {
                                                Icon(
                                                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                    contentDescription = stringResource(dest.labelRes)
                                                )
                                            }
                                        } else {
                                            Icon(
                                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = stringResource(dest.labelRes)
                                            )
                                        }
                                    },
                                    label = { Text(stringResource(dest.labelRes)) },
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
                                onToggleRelay = viewModel::toggleRelay,
                                onAllOn = { viewModel.setAllRelays(true) },
                                onAllOff = { viewModel.setAllRelays(false) },
                                onSync = viewModel::syncRelaysNow,
                                onRebootRequest = viewModel::requestEsp32Reboot,
                                onWifiSetupRequest = viewModel::requestEsp32WifiSetup,
                                onOpenConnect = { currentDestination = AppDestination.CONNECT },
                                onUpdateChannel = viewModel::updateChannelCustomization,
                                onExecuteScene = viewModel::executeScene,
                                onSaveScene = viewModel::saveScene,
                                onDeleteScene = viewModel::deleteScene,
                                onSetTimer = viewModel::setChannelTimer,
                                onCancelTimer = viewModel::cancelChannelTimer,
                                onRoomFilterChange = viewModel::setRoomFilter,
                                onToggleActiveFilter = viewModel::toggleActiveOnlyFilter,
                                onRequestBtPermissions = {
                                    btPermissionLauncher.launch(btPermissions)
                                },
                                onStartBtScan = viewModel::startBluetoothScan,
                                onStopBtScan = viewModel::stopBluetoothScan,
                                onConnectBt = viewModel::connectBluetoothDevice,
                                onDisconnectBt = viewModel::disconnectBluetooth
                            )

                            AppDestination.CONNECT -> ConnectSetupScreen(
                                state = state,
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
                                onRequestWifiSetup = viewModel::requestEsp32WifiSetup,
                                onToggleSmartAutoSwitch = viewModel::setSmartAutoSwitch
                            )

                            AppDestination.DEVICE -> DeviceDiagnosticsScreen(
                                state = state,
                                onThemeChange = viewModel::setThemeMode,
                                onQueryFirmware = viewModel::queryFirmwareVersion,
                                onSyncNow = viewModel::syncRelaysNow,
                                onClearLogs = viewModel::clearConsoleLogs,
                                onCheckAppUpdate = { viewModel.checkForAppUpdate(manual = true) },
                                onDiscoverOtaDevice = viewModel::discoverLocalOtaDevice,
                                onCheckOtaDevice = viewModel::checkLocalOtaDevice,
                                onUploadOtaFirmware = viewModel::uploadLocalOtaFirmware,
                                onResetOtaState = viewModel::resetLocalOtaState
                            )
                        }
                    }
                }
            }
        }
    }
}
