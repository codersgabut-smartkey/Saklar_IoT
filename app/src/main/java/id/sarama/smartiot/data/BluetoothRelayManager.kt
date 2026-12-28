package id.sarama.smartiot.data

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import id.sarama.smartiot.model.BluetoothDeviceInfo
import id.sarama.smartiot.model.BluetoothTransportType
import id.sarama.smartiot.model.BtProtocolEvent
import id.sarama.smartiot.model.ConnectionState
import id.sarama.smartiot.model.FirmwareSpec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.coroutineContext

/**
 * Dual-mode Bluetooth Classic SPP (RFCOMM) + Bluetooth LE Serial (GATT) manager
 * for the Sarama Smart Switch 8-Channel ESP32 controller.
 */
class BluetoothRelayManager(context: Context) {

    internal enum class RfcommStrategy {
        INSECURE_SDP,
        SECURE_SDP,
        REFLECTION_CH1
    }

    companion object {
        private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
        internal const val CONNECT_TIMEOUT_MS = 10_000L
        internal const val PAIR_CONNECT_TIMEOUT_MS = 25_000L
        internal const val PROBE_CONNECT_TIMEOUT_MS = 5_000L
        internal const val POST_SCAN_SETTLE_MS = 300L
        internal const val RETRY_SOCKET_GAP_MS = 450L
        private const val SCAN_DURATION_MS = 12_000L
        private const val TX_PACING_MS = 18L
        private const val READ_BUFFER_BYTES = 512
        private val RECONNECT_DELAYS_MS = longArrayOf(350L, 800L, 1_500L, 2_500L, 4_000L, 6_000L)

        internal fun isLikelySaramaDevice(name: String): Boolean =
            name.contains("sarama", ignoreCase = true) ||
                name.contains("smartswitch", ignoreCase = true) ||
                name.contains("saklar", ignoreCase = true) ||
                name.contains("esp32", ignoreCase = true)

        internal fun shouldDisplayDevice(
            device: BluetoothDeviceInfo,
            showAllDevices: Boolean,
            knownProfileAddresses: Set<String> = emptySet()
        ): Boolean {
            if (showAllDevices) return true
            if (device.isSavedDevice) return true
            if (knownProfileAddresses.any { it.equals(device.address, ignoreCase = true) }) return true
            return isLikelySaramaDevice(device.name)
        }

        internal fun buildRfcommAttemptOrder(
            isBonded: Boolean,
            preferred: RfcommStrategy,
            isBackgroundProbe: Boolean
        ): List<RfcommStrategy> {
            if (isBackgroundProbe) return listOf(preferred)
            return if (isBonded) {
                linkedSetOf(
                    preferred,
                    RfcommStrategy.INSECURE_SDP,
                    RfcommStrategy.SECURE_SDP,
                    RfcommStrategy.REFLECTION_CH1
                ).toList()
            } else {
                listOf(
                    RfcommStrategy.SECURE_SDP,
                    RfcommStrategy.INSECURE_SDP,
                    RfcommStrategy.REFLECTION_CH1
                )
            }
        }

        internal fun shouldUseBleOnly(
            preferredTransport: BluetoothTransportType?,
            deviceType: Int,
            displayName: String
        ): Boolean {
            if (preferredTransport == BluetoothTransportType.BLE_SERIAL) return true
            if (isLikelySaramaDevice(displayName)) return false
            return deviceType == BluetoothDevice.DEVICE_TYPE_LE
        }

        internal fun resolveDiscoveredTransport(
            seenViaBle: Boolean,
            hasNusService: Boolean,
            deviceType: Int,
            existingTransport: BluetoothTransportType?
        ): BluetoothTransportType = when {
            seenViaBle && hasNusService -> BluetoothTransportType.BLE_SERIAL
            seenViaBle && existingTransport == null -> BluetoothTransportType.BLE_SERIAL
            existingTransport == null -> when (deviceType) {
                BluetoothDevice.DEVICE_TYPE_LE -> BluetoothTransportType.BLE_SERIAL
                BluetoothDevice.DEVICE_TYPE_DUAL -> BluetoothTransportType.DUAL
                else -> BluetoothTransportType.CLASSIC_SPP
            }
            existingTransport == BluetoothTransportType.CLASSIC_SPP && seenViaBle -> BluetoothTransportType.DUAL
            existingTransport == BluetoothTransportType.BLE_SERIAL && !seenViaBle -> BluetoothTransportType.DUAL
            else -> existingTransport
        }
    }

    private data class QueuedCommand(
        val byteChar: Char,
        val onResult: (Result<Unit>) -> Unit
    )

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val socketMutex = Mutex()
    private val connectMutex = Mutex()
    private val inFlightSocket = AtomicReference<BluetoothSocket?>(null)

    private var activeSocket: BluetoothSocket? = null
    private var readerJob: Job? = null
    private var writerJob: Job? = null
    private var reconnectJob: Job? = null
    private var scanTimeoutJob: Job? = null
    private var txChannel: Channel<QueuedCommand>? = null

    private val bleClient = BleSerialClient(
        context = appContext,
        onLineReceived = { line ->
            scope.launch { dispatchIncomingLine(line) }
        },
        onUnexpectedDisconnect = {
            handleUnexpectedBleDisconnect()
        }
    )

    private val scannedMap = ConcurrentHashMap<String, BluetoothDeviceInfo>()
    private var scanSavedAddress: String = ""

    @Volatile
    private var manualDisconnect = false

    @Volatile
    private var preferredRfcommStrategy: RfcommStrategy = RfcommStrategy.INSECURE_SDP

    @Volatile
    private var lastTargetAddress: String? = null

    @Volatile
    private var lastTargetName: String? = null

    @Volatile
    private var lastTargetTransport: BluetoothTransportType? = null

    @Volatile
    private var activeTransportType: BluetoothTransportType? = null

    val currentTransportType: BluetoothTransportType?
        get() = activeTransportType

    private var adapterReceiverRegistered = false
    private var discoveryReceiverRegistered = false
    private var bleScanActive = false

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _adapterEnabled = MutableStateFlow(false)
    val adapterEnabled: StateFlow<Boolean> = _adapterEnabled.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _discoveredDevices = MutableStateFlow<List<BluetoothDeviceInfo>>(emptyList())
    val discoveredDevices: StateFlow<List<BluetoothDeviceInfo>> = _discoveredDevices.asStateFlow()

    private val _events = MutableSharedFlow<BtProtocolEvent>(extraBufferCapacity = 128)
    val events: SharedFlow<BtProtocolEvent> = _events.asSharedFlow()

    private val bluetoothAdapter: BluetoothAdapter?
        get() {
            val manager = appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            return manager?.adapter
        }

    private val adapterStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action != BluetoothAdapter.ACTION_STATE_CHANGED) return
            when (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)) {
                BluetoothAdapter.STATE_TURNING_OFF, BluetoothAdapter.STATE_OFF -> {
                    _adapterEnabled.value = false
                    stopScan()
                    scope.launch {
                        cancelReconnect()
                        teardownSession()
                        _connectionState.value = ConnectionState.Disconnected
                    }
                }
                BluetoothAdapter.STATE_ON -> {
                    _adapterEnabled.value = true
                    val addr = lastTargetAddress
                    val name = lastTargetName
                    if (!manualDisconnect && !addr.isNullOrBlank() && !name.isNullOrBlank()) {
                        scheduleAutoReconnect(addr, name, lastTargetTransport, immediateFirstAttempt = true)
                    }
                }
            }
        }
    }

    private val discoveryReceiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(ctx: Context?, intent: Intent?) {
            when (intent?.action) {
                BluetoothDevice.ACTION_FOUND -> {
                    val device = extractBluetoothDevice(intent) ?: return
                    val rssiRaw = intent.getShortExtra(BluetoothDevice.EXTRA_RSSI, Short.MIN_VALUE)
                    val rssi = if (rssiRaw == Short.MIN_VALUE) null else rssiRaw.toInt()
                    upsertDiscoveredDevice(
                        device = device,
                        explicitName = null,
                        rssi = rssi,
                        seenViaBle = false
                    )
                }
                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                    if (!bleScanActive) {
                        _isScanning.value = false
                    }
                }
            }
        }
    }

    private val bleScanCallback = object : ScanCallback() {
        @SuppressLint("MissingPermission")
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device ?: return
            val advName = result.scanRecord?.deviceName
            val hasNusUuid = result.scanRecord?.serviceUuids?.any {
                it.uuid == BleSerialClient.NUS_SERVICE_UUID
            } == true
            upsertDiscoveredDevice(
                device = device,
                explicitName = advName,
                rssi = result.rssi,
                seenViaBle = true,
                hasNusService = hasNusUuid
            )
        }

        override fun onBatchScanResults(results: MutableList<ScanResult>) {
            for (res in results) {
                onScanResult(ScanSettings.CALLBACK_TYPE_ALL_MATCHES, res)
            }
        }

        override fun onScanFailed(errorCode: Int) {
            bleScanActive = false
        }
    }

    init {
        _adapterEnabled.value = isBluetoothEnabled()
        registerAdapterReceiver()
        registerDiscoveryReceiver()
    }

    private fun registerAdapterReceiver() {
        if (adapterReceiverRegistered) return
        val filter = IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                appContext.registerReceiver(adapterStateReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                appContext.registerReceiver(adapterStateReceiver, filter)
            }
            adapterReceiverRegistered = true
        }
    }

    private fun registerDiscoveryReceiver() {
        if (discoveryReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_FOUND)
            addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                appContext.registerReceiver(discoveryReceiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                appContext.registerReceiver(discoveryReceiver, filter)
            }
            discoveryReceiverRegistered = true
        }
    }

    fun isBluetoothSupported(): Boolean = bluetoothAdapter != null

    fun isBluetoothEnabled(): Boolean = try {
        bluetoothAdapter?.isEnabled == true
    } catch (_: SecurityException) {
        false
    }

    fun hasRequiredPermissions(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.BLUETOOTH
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun hasScanPermissions(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.BLUETOOTH_SCAN
            ) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(
                    appContext,
                    Manifest.permission.BLUETOOTH_CONNECT
                ) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.BLUETOOTH
            ) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(
                    appContext,
                    Manifest.permission.ACCESS_FINE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED
        }
    }

    @SuppressLint("MissingPermission")
    fun getPairedDevices(savedAddress: String = ""): List<BluetoothDeviceInfo> {
        if (!hasRequiredPermissions()) return emptyList()
        val adapter = bluetoothAdapter ?: return emptyList()
        return try {
            adapter.bondedDevices.orEmpty()
                .map { device ->
                    val name = device.name?.takeIf { it.isNotBlank() } ?: "Perangkat Bluetooth"
                    val isSaved = savedAddress.isNotBlank() &&
                        device.address.equals(savedAddress, ignoreCase = true)
                    BluetoothDeviceInfo(
                        name = name,
                        address = device.address,
                        isSavedDevice = isSaved,
                        isPaired = true,
                        rssi = null,
                        transportType = mapDeviceTransport(device.type)
                    )
                }
                .sortedWith(
                    compareByDescending<BluetoothDeviceInfo> { it.isSavedDevice }
                        .thenByDescending { isLikelySaramaDevice(it.name) }
                        .thenBy { it.name.lowercase() }
                )
        } catch (_: SecurityException) {
            emptyList()
        }
    }

    @SuppressLint("MissingPermission")
    fun startScan(savedAddress: String = ""): Result<Unit> {
        if (!hasScanPermissions()) {
            return Result.failure(SecurityException("Izin pemindaian Bluetooth diperlukan"))
        }
        val adapter = bluetoothAdapter
            ?: return Result.failure(IllegalStateException("Ponsel ini tidak mendukung Bluetooth"))
        if (!adapter.isEnabled) {
            return Result.failure(IllegalStateException("Aktifkan Bluetooth ponsel terlebih dahulu"))
        }

        stopScan()
        scanSavedAddress = savedAddress
        scannedMap.clear()
        _discoveredDevices.value = emptyList()
        _isScanning.value = true

        // 1. Start Bluetooth LE scan FIRST with LOW_LATENCY so Classic BT inquiry does not starve BLE scan responses
        runCatching {
            val scanner = adapter.bluetoothLeScanner
            if (scanner != null) {
                val settings = ScanSettings.Builder()
                    .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                    .build()
                scanner.startScan(null, settings, bleScanCallback)
                bleScanActive = true
            }
        }

        // 2. Give BLE 2.5s clean radio airtime, then also run Classic SPP discovery for legacy Classic/HC-05 modules
        scanTimeoutJob?.cancel()
        scanTimeoutJob = scope.launch {
            delay(2_500L)
            if (_isScanning.value && hasScanPermissions()) {
                runCatching {
                    if (adapter.isDiscovering) adapter.cancelDiscovery()
                    adapter.startDiscovery()
                }
            }
            delay((SCAN_DURATION_MS - 2_500L).coerceAtLeast(3_000L))
            stopScan()
        }
        return Result.success(Unit)
    }

    @SuppressLint("MissingPermission")
    fun stopScan(): Boolean {
        scanTimeoutJob?.cancel()
        scanTimeoutJob = null
        var stoppedActive = false
        val adapter = bluetoothAdapter
        if (adapter != null && hasScanPermissions()) {
            runCatching {
                if (adapter.isDiscovering) {
                    adapter.cancelDiscovery()
                    stoppedActive = true
                }
            }
            if (bleScanActive) {
                runCatching {
                    adapter.bluetoothLeScanner?.stopScan(bleScanCallback)
                    stoppedActive = true
                }
            }
        }
        bleScanActive = false
        _isScanning.value = false
        return stoppedActive
    }

    @SuppressLint("MissingPermission")
    private fun upsertDiscoveredDevice(
        device: BluetoothDevice,
        explicitName: String?,
        rssi: Int?,
        seenViaBle: Boolean,
        hasNusService: Boolean = false
    ) {
        val address = device.address ?: return
        val resolvedName = explicitName?.takeIf { it.isNotBlank() }
            ?: runCatching { device.name }.getOrNull()?.takeIf { it.isNotBlank() }

        // Skip unnamed generic BLE beacons unless already known/paired or advertising Sarama NUS UART service
        val isPaired = runCatching { device.bondState == BluetoothDevice.BOND_BONDED }.getOrDefault(false)
        val existing = scannedMap[address]
        val existingIsFallback = existing?.name == "Sarama Smart Switch (BLE)"
        val finalName = when {
            !resolvedName.isNullOrBlank() -> resolvedName
            existing != null && !existingIsFallback -> existing.name
            hasNusService -> "Sarama Smart Switch (BLE)"
            else -> existing?.name
        }
        if (finalName.isNullOrBlank() && !isPaired) return

        val detectedTransport = resolveDiscoveredTransport(
            seenViaBle = seenViaBle,
            hasNusService = hasNusService,
            deviceType = device.type,
            existingTransport = existing?.transportType
        )

        val info = BluetoothDeviceInfo(
            name = finalName ?: "Perangkat Bluetooth",
            address = address,
            isSavedDevice = scanSavedAddress.isNotBlank() && address.equals(scanSavedAddress, ignoreCase = true),
            isPaired = isPaired,
            rssi = rssi ?: existing?.rssi,
            transportType = detectedTransport
        )
        scannedMap[address] = info
        _discoveredDevices.value = scannedMap.values.sortedWith(
            compareByDescending<BluetoothDeviceInfo> { it.isSavedDevice }
                .thenByDescending { isLikelySaramaDevice(it.name) }
                .thenByDescending { it.isPaired }
                .thenByDescending { it.rssi ?: -120 }
        )
    }

    suspend fun connect(
        address: String,
        displayName: String,
        autoSyncOnConnect: Boolean = true,
        retryOnFailure: Boolean = false,
        preferredTransport: BluetoothTransportType? = null,
        isBackgroundProbe: Boolean = false
    ): Result<Unit> {
        if (isBackgroundProbe) {
            if (_connectionState.value is ConnectionState.Connected) {
                return Result.success(Unit)
            }
            if (_isScanning.value || manualDisconnect) {
                return Result.failure(IOException("Probe Bluetooth ditunda"))
            }
        }
        val stoppedScan = if (isBackgroundProbe) false else stopScan()
        if (!isBackgroundProbe) {
            cancelReconnect()
            manualDisconnect = false
        }
        val result = connectInternal(
            address = address,
            displayName = displayName,
            autoSyncOnConnect = autoSyncOnConnect,
            preferredTransport = preferredTransport,
            hadActiveScan = stoppedScan,
            isBackgroundProbe = isBackgroundProbe
        )
        if (result.isFailure && retryOnFailure && !manualDisconnect && isBluetoothEnabled() && hasRequiredPermissions()) {
            scheduleAutoReconnect(address, displayName, preferredTransport, immediateFirstAttempt = false)
        }
        return result
    }

    @SuppressLint("MissingPermission")
    private suspend fun connectInternal(
        address: String,
        displayName: String,
        autoSyncOnConnect: Boolean,
        preferredTransport: BluetoothTransportType?,
        hadActiveScan: Boolean = false,
        isBackgroundProbe: Boolean = false
    ): Result<Unit> = withContext(Dispatchers.IO) {
        connectMutex.withLock {
            if (isBackgroundProbe) {
                if (_connectionState.value is ConnectionState.Connected) {
                    return@withLock Result.success(Unit)
                }
                if (_isScanning.value || manualDisconnect) {
                    return@withLock Result.failure(IOException("Probe Bluetooth ditunda"))
                }
            }
            if (!hasRequiredPermissions()) {
                val err = "Izin Bluetooth belum diberikan"
                if (!isBackgroundProbe) {
                    _connectionState.value = ConnectionState.Error(err)
                }
                return@withLock Result.failure(SecurityException(err))
            }

            val adapter = bluetoothAdapter
            if (adapter == null) {
                val err = "Ponsel ini tidak mendukung Bluetooth"
                if (!isBackgroundProbe) {
                    _connectionState.value = ConnectionState.Error(err)
                }
                return@withLock Result.failure(IllegalStateException(err))
            }

            if (!adapter.isEnabled) {
                val err = "Bluetooth ponsel sedang nonaktif"
                if (!isBackgroundProbe) {
                    _connectionState.value = ConnectionState.Error(err)
                }
                return@withLock Result.failure(IllegalStateException(err))
            }

            if (!address.equals(lastTargetAddress, ignoreCase = true)) {
                preferredRfcommStrategy = RfcommStrategy.INSECURE_SDP
            }
            lastTargetAddress = address
            lastTargetName = displayName
            lastTargetTransport = preferredTransport
            teardownSession()
            if (!isBackgroundProbe) {
                _connectionState.value = ConnectionState.Connecting(displayName)
            }

            return@withLock try {
                val device = adapter.getRemoteDevice(address)
                val canceledDiscovery = safeCancelDiscovery(adapter)
                if (hadActiveScan || canceledDiscovery) {
                    delay(POST_SCAN_SETTLE_MS)
                }

                val useBleOnly = shouldUseBleOnly(preferredTransport, device.type, displayName)

                if (useBleOnly) {
                    val bleRes = bleClient.connect(device)
                    if (bleRes.isFailure) throw bleRes.exceptionOrNull() ?: IOException("Gagal terhubung lewat BLE")
                    activeTransportType = BluetoothTransportType.BLE_SERIAL
                    lastTargetTransport = BluetoothTransportType.BLE_SERIAL
                    startBleWriterLoop()
                } else {
                    val rfcommAttempt = runCatching {
                        openRfcommSocketFast(device, isBackgroundProbe = isBackgroundProbe)
                    }
                    if (rfcommAttempt.isSuccess) {
                        val socket = rfcommAttempt.getOrThrow()
                        socketMutex.withLock { activeSocket = socket }
                        activeTransportType = BluetoothTransportType.CLASSIC_SPP
                        lastTargetTransport = BluetoothTransportType.CLASSIC_SPP
                        startRfcommSessionLoops(socket)
                    } else if (rfcommAttempt.exceptionOrNull() is CancellationException) {
                        throw rfcommAttempt.exceptionOrNull() as CancellationException
                    } else if (preferredTransport == BluetoothTransportType.DUAL ||
                        device.type == BluetoothDevice.DEVICE_TYPE_LE ||
                        device.type == BluetoothDevice.DEVICE_TYPE_DUAL ||
                        isLikelySaramaDevice(displayName)
                    ) {
                        val bleFallback = bleClient.connect(device)
                        if (bleFallback.isFailure) {
                            throw rfcommAttempt.exceptionOrNull()
                                ?: bleFallback.exceptionOrNull()
                                ?: IOException("Koneksi Serial & BLE gagal")
                        }
                        activeTransportType = BluetoothTransportType.BLE_SERIAL
                        lastTargetTransport = BluetoothTransportType.BLE_SERIAL
                        startBleWriterLoop()
                    } else {
                        throw rfcommAttempt.exceptionOrNull() ?: IOException("Koneksi Bluetooth Serial gagal")
                    }
                }

                _connectionState.value = ConnectionState.Connected(displayName)

                if (autoSyncOnConnect) {
                    delay(60)
                    enqueueCommand(BtProtocolCodec.encode(BtCommand.RefreshStatus))
                    delay(40)
                    enqueueCommand(BtProtocolCodec.encode(BtCommand.QueryFirmware))
                    delay(40)
                    enqueueCommand(BtProtocolCodec.encode(BtCommand.QueryLocalIp))
                }

                Result.success(Unit)
            } catch (e: CancellationException) {
                withContext(NonCancellable) {
                    teardownSession()
                    if (_connectionState.value is ConnectionState.Connecting) {
                        _connectionState.value = ConnectionState.Disconnected
                    }
                }
                throw e
            } catch (e: SecurityException) {
                teardownSession()
                val msg = "Izin Bluetooth ditolak"
                _connectionState.value = if (isBackgroundProbe) {
                    ConnectionState.Disconnected
                } else {
                    ConnectionState.Error(msg)
                }
                Result.failure(e)
            } catch (e: IllegalArgumentException) {
                teardownSession()
                val msg = "Alamat Bluetooth tidak valid"
                _connectionState.value = if (isBackgroundProbe) {
                    ConnectionState.Disconnected
                } else {
                    ConnectionState.Error(msg)
                }
                Result.failure(e)
            } catch (e: Exception) {
                teardownSession()
                val msg = e.message?.takeIf { it.isNotBlank() && it.contains("BLE", ignoreCase = true) }
                    ?: "Tidak dapat terhubung ke $displayName. Pastikan alat menyala & tidak terhubung ke HP lain. Jika gagal terus, Lupakan (Unpair) di Pengaturan Bluetooth lalu hubungkan ulang (PIN: ${FirmwareSpec.BT_DEFAULT_PIN})."
                _connectionState.value = if (isBackgroundProbe) {
                    ConnectionState.Disconnected
                } else {
                    ConnectionState.Error(msg)
                }
                Result.failure(IOException(msg, e))
            }
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun openRfcommSocketFast(
        device: BluetoothDevice,
        isBackgroundProbe: Boolean
    ): BluetoothSocket {
        val isBonded = runCatching { device.bondState == BluetoothDevice.BOND_BONDED }.getOrDefault(false)
        val timeoutMs = when {
            isBackgroundProbe -> PROBE_CONNECT_TIMEOUT_MS
            isBonded -> CONNECT_TIMEOUT_MS
            else -> PAIR_CONNECT_TIMEOUT_MS
        }

        val strategies = buildRfcommAttemptOrder(
            isBonded = isBonded,
            preferred = preferredRfcommStrategy,
            isBackgroundProbe = isBackgroundProbe
        )
        var lastError: Exception? = null

        for ((index, strategy) in strategies.withIndex()) {
            if (index > 0) {
                if (manualDisconnect) {
                    throw CancellationException("Koneksi Bluetooth dibatalkan")
                }
                delay(RETRY_SOCKET_GAP_MS)
            }

            try {
                val socket = createRfcommSocketForStrategy(device, strategy)
                connectSocketWithTimeout(socket, timeoutMs)
                preferredRfcommStrategy = strategy
                return socket
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
            }
        }

        throw lastError ?: IOException("Koneksi Bluetooth Serial gagal")
    }

    @SuppressLint("MissingPermission")
    private fun createRfcommSocketForStrategy(
        device: BluetoothDevice,
        strategy: RfcommStrategy
    ): BluetoothSocket {
        return when (strategy) {
            RfcommStrategy.INSECURE_SDP -> device.createInsecureRfcommSocketToServiceRecord(SPP_UUID)
            RfcommStrategy.SECURE_SDP -> device.createRfcommSocketToServiceRecord(SPP_UUID)
            RfcommStrategy.REFLECTION_CH1 -> createReflectionRfcommSocket(device, channel = 1)
        }
    }

    @SuppressLint("MissingPermission", "DiscouragedPrivateApi")
    private fun createReflectionRfcommSocket(
        device: BluetoothDevice,
        channel: Int
    ): BluetoothSocket {
        val insecureResult = runCatching {
            val method = device.javaClass.getMethod("createInsecureRfcommSocket", Int::class.javaPrimitiveType)
            method.invoke(device, channel) as BluetoothSocket
        }
        if (insecureResult.isSuccess) return insecureResult.getOrThrow()

        val secureMethod = device.javaClass.getMethod("createRfcommSocket", Int::class.javaPrimitiveType)
        return secureMethod.invoke(device, channel) as BluetoothSocket
    }

    @SuppressLint("MissingPermission")
    private suspend fun connectSocketWithTimeout(
        socket: BluetoothSocket,
        timeoutMs: Long = CONNECT_TIMEOUT_MS
    ) {
        val finished = AtomicBoolean(false)
        val timedOut = AtomicBoolean(false)
        val callerJob = coroutineContext[Job]

        val cancelHandle = callerJob?.invokeOnCompletion { cause ->
            if (cause != null && finished.compareAndSet(false, true)) {
                runCatching { socket.close() }
            }
        }

        val watchdog = scope.launch {
            delay(timeoutMs)
            if (finished.compareAndSet(false, true)) {
                timedOut.set(true)
                runCatching { socket.close() }
            }
        }

        inFlightSocket.set(socket)
        try {
            socket.connect()
            if (!finished.compareAndSet(false, true)) {
                runCatching { socket.close() }
                if (timedOut.get()) {
                    throw IOException("Waktu koneksi Bluetooth habis (${timeoutMs / 1000L} detik)")
                }
                throw CancellationException("Koneksi Bluetooth dibatalkan")
            }
        } catch (e: CancellationException) {
            finished.set(true)
            runCatching { socket.close() }
            throw e
        } catch (e: Exception) {
            val wasTimeout = timedOut.get()
            finished.set(true)
            runCatching { socket.close() }
            if (wasTimeout) {
                throw IOException("Waktu koneksi Bluetooth habis (${timeoutMs / 1000L} detik)", e)
            }
            if (callerJob?.isActive == false) {
                throw CancellationException("Koneksi Bluetooth dibatalkan").also { it.initCause(e) }
            }
            throw e
        } finally {
            inFlightSocket.compareAndSet(socket, null)
            watchdog.cancel()
            cancelHandle?.dispose()
        }
    }

    @SuppressLint("MissingPermission")
    private fun safeCancelDiscovery(adapter: BluetoothAdapter): Boolean {
        return try {
            if (hasScanPermissions() && adapter.isDiscovering) {
                adapter.cancelDiscovery()
                true
            } else {
                false
            }
        } catch (_: SecurityException) {
            false
        }
    }

    // ==================== TYPED COMMAND API ====================

    suspend fun sendTypedCommand(command: BtCommand): Result<Unit> =
        sendCommand(BtProtocolCodec.encode(command))

    suspend fun sendCommand(cmd: Char): Result<Unit> = withContext(Dispatchers.IO) {
        if (!BtProtocolCodec.isValidOutboundCommand(cmd)) {
            return@withContext Result.failure(
                IllegalArgumentException("Perintah Bluetooth tidak dikenali: '$cmd'")
            )
        }
        enqueueCommand(cmd)
    }

    /**
     * Sends Unix epoch seconds and timezone offset minutes to ESP32 (`T:<epoch>:<tzOffsetMin>\n`)
     * over Bluetooth Classic SPP or BLE GATT as an offline clock fallback when internet/NTP is unavailable.
     */
    suspend fun sendTimeSync(
        epochSec: Long = System.currentTimeMillis() / 1000L,
        tzOffsetMin: Int = DeviceScheduleSyncClient.currentTimezoneOffsetMinutes()
    ): Result<Unit> =
        withContext(Dispatchers.IO) {
            val payload = "T:$epochSec:$tzOffsetMin\n".toByteArray(Charsets.US_ASCII)
            if (bleClient.isConnected) {
                return@withContext bleClient.writeBytes(payload)
            }
            val socket = activeSocket
                ?: return@withContext Result.failure(IOException("Bluetooth belum terhubung"))
            socketMutex.withLock {
                if (activeSocket !== socket || !socket.isConnected) {
                    return@withLock Result.failure(IOException("Koneksi Bluetooth terputus"))
                }
                runCatching {
                    val out = socket.outputStream
                    out.write(payload)
                    out.flush()
                }
            }
        }

    private suspend fun enqueueCommand(cmd: Char): Result<Unit> {
        val channel = txChannel
            ?: return Result.failure(IOException("Bluetooth belum terhubung"))

        val resultChannel = Channel<Result<Unit>>(capacity = 1)
        val queued = QueuedCommand(byteChar = cmd) { res ->
            resultChannel.trySend(res)
        }
        val sent = channel.trySend(queued)
        if (sent.isFailure) {
            return Result.failure(IOException("Koneksi Bluetooth sedang sibuk atau terputus"))
        }
        return resultChannel.receive()
    }

    private fun startBleWriterLoop() {
        val commandChannel = Channel<QueuedCommand>(capacity = 64)
        txChannel = commandChannel

        writerJob?.cancel()
        writerJob = scope.launch {
            for (item in commandChannel) {
                val res = bleClient.writeSingleByte(item.byteChar)
                item.onResult(res)
                if (res.isFailure) {
                    handleUnexpectedBleDisconnect()
                    break
                }
                delay(TX_PACING_MS)
            }
        }
    }

    private fun startRfcommSessionLoops(socket: BluetoothSocket) {
        val commandChannel = Channel<QueuedCommand>(capacity = 64)
        txChannel = commandChannel

        writerJob?.cancel()
        writerJob = scope.launch {
            for (item in commandChannel) {
                val res = writeSingleByte(socket, item.byteChar)
                item.onResult(res)
                if (res.isFailure) {
                    handleUnexpectedDisconnect(socket)
                    break
                }
                delay(TX_PACING_MS)
            }
        }

        readerJob?.cancel()
        readerJob = scope.launch {
            val framer = BtStreamFramer()
            val readBuf = ByteArray(READ_BUFFER_BYTES)
            try {
                val input = socket.inputStream
                while (isActive && socket.isConnected) {
                    val bytesRead = input.read(readBuf)
                    if (bytesRead == -1) break
                    if (bytesRead > 0) {
                        val lines = framer.appendChunk(readBuf, bytesRead)
                        for (line in lines) {
                            dispatchIncomingLine(line)
                        }
                    }
                }
            } catch (_: IOException) {
                // Socket closed, out of range, or device restarted
            } finally {
                framer.reset()
                handleUnexpectedDisconnect(socket)
            }
        }
    }

    private suspend fun writeSingleByte(socket: BluetoothSocket, cmd: Char): Result<Unit> {
        return socketMutex.withLock {
            if (activeSocket !== socket || !socket.isConnected) {
                return@withLock Result.failure(IOException("Koneksi Bluetooth terputus"))
            }
            try {
                val out = socket.outputStream
                out.write(cmd.code)
                out.flush()
                Result.success(Unit)
            } catch (e: IOException) {
                Result.failure(IOException("Gagal mengirim perintah", e))
            }
        }
    }

    private suspend fun dispatchIncomingLine(line: String) {
        _events.emit(BtProtocolEvent.RawMessage(line))
        val parsed = BtProtocolCodec.parseLine(line)
        if (parsed != null) {
            _events.emit(parsed)
        }
    }

    private fun handleUnexpectedDisconnect(closedSocket: BluetoothSocket) {
        scope.launch {
            val wasActive = socketMutex.withLock { activeSocket === closedSocket }
            if (!wasActive) return@launch
            onConnectionDropped()
        }
    }

    private fun handleUnexpectedBleDisconnect() {
        scope.launch {
            if (_connectionState.value !is ConnectionState.Connected) return@launch
            onConnectionDropped()
        }
    }

    private suspend fun onConnectionDropped() {
        teardownSession()
        _connectionState.value = ConnectionState.Disconnected

        val addr = lastTargetAddress
        val name = lastTargetName
        if (!manualDisconnect && !addr.isNullOrBlank() && !name.isNullOrBlank() && isBluetoothEnabled()) {
            scheduleAutoReconnect(addr, name, lastTargetTransport, immediateFirstAttempt = true)
        }
    }

    private fun scheduleAutoReconnect(
        address: String,
        displayName: String,
        preferredTransport: BluetoothTransportType?,
        immediateFirstAttempt: Boolean
    ) {
        if (reconnectJob?.isActive == true) return
        reconnectJob = scope.launch {
            for ((attemptIdx, waitMs) in RECONNECT_DELAYS_MS.withIndex()) {
                if (manualDisconnect || !isBluetoothEnabled() || !hasRequiredPermissions()) break
                _connectionState.value = ConnectionState.Connecting(displayName)
                val actualDelay = if (immediateFirstAttempt && attemptIdx == 0) 200L else waitMs
                delay(actualDelay)
                if (manualDisconnect || !isBluetoothEnabled()) break

                val result = connectInternal(
                    address = address,
                    displayName = displayName,
                    autoSyncOnConnect = true,
                    preferredTransport = preferredTransport
                )
                if (result.isSuccess) return@launch
            }
            if (!manualDisconnect && _connectionState.value !is ConnectionState.Connected) {
                _connectionState.value = ConnectionState.Disconnected
            }
        }
    }

    fun stopAutoReconnect() {
        cancelReconnect()
    }

    private fun cancelReconnect() {
        reconnectJob?.cancel()
        reconnectJob = null
    }

    suspend fun disconnect() {
        manualDisconnect = true
        stopScan()
        cancelReconnect()
        inFlightSocket.getAndSet(null)?.let { socket ->
            runCatching { socket.close() }
        }
        teardownSession()
        _connectionState.value = ConnectionState.Disconnected
    }

    private suspend fun teardownSession() {
        closeChannelsAndBleSync()
        socketMutex.withLock {
            closeActiveSocketLocked()
        }
    }

    private fun closeChannelsAndBleSync() {
        activeTransportType = null
        val oldChannel = txChannel
        txChannel = null
        oldChannel?.close()

        readerJob?.cancel()
        readerJob = null
        writerJob?.cancel()
        writerJob = null

        bleClient.close()
    }

    private fun closeActiveSocketLocked() {
        val sock = activeSocket
        activeSocket = null
        if (sock != null) {
            runCatching { sock.close() }
        }
    }

    fun release() {
        manualDisconnect = true
        stopScan()
        cancelReconnect()
        inFlightSocket.getAndSet(null)?.let { socket ->
            runCatching { socket.close() }
        }
        if (adapterReceiverRegistered) {
            runCatching { appContext.unregisterReceiver(adapterStateReceiver) }
            adapterReceiverRegistered = false
        }
        if (discoveryReceiverRegistered) {
            runCatching { appContext.unregisterReceiver(discoveryReceiver) }
            discoveryReceiverRegistered = false
        }
        // Close transports synchronously BEFORE cancelling scope so sockets never leak
        closeChannelsAndBleSync()
        closeActiveSocketLocked()
        scope.cancel()
    }

    private fun mapDeviceTransport(deviceType: Int): BluetoothTransportType = when (deviceType) {
        BluetoothDevice.DEVICE_TYPE_LE -> BluetoothTransportType.BLE_SERIAL
        BluetoothDevice.DEVICE_TYPE_DUAL -> BluetoothTransportType.DUAL
        else -> BluetoothTransportType.CLASSIC_SPP
    }

    private fun extractBluetoothDevice(intent: Intent): BluetoothDevice? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }
    }
}
