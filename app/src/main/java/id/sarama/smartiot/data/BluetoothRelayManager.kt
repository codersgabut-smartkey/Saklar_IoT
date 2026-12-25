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
import kotlinx.coroutines.withTimeout
import java.io.IOException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Dual-mode Bluetooth Classic SPP (RFCOMM) + Bluetooth LE Serial (GATT) manager
 * for the Sarama Smart Switch 8-Channel ESP32 controller.
 */
class BluetoothRelayManager(context: Context) {

    companion object {
        private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
        private const val CONNECT_TIMEOUT_MS = 4_500L
        private const val PAIR_CONNECT_TIMEOUT_MS = 20_000L
        private const val SCAN_DURATION_MS = 12_000L
        private const val TX_PACING_MS = 18L
        private const val READ_BUFFER_BYTES = 512
        private val RECONNECT_DELAYS_MS = longArrayOf(350L, 800L, 1_500L, 2_500L, 4_000L, 6_000L)
    }

    private data class QueuedCommand(
        val byteChar: Char,
        val onResult: (Result<Unit>) -> Unit
    )

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val socketMutex = Mutex()
    private val connectMutex = Mutex()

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
    private var preferInsecureRfcomm = false

    @Volatile
    private var lastTargetAddress: String? = null

    @Volatile
    private var lastTargetName: String? = null

    @Volatile
    private var lastTargetTransport: BluetoothTransportType? = null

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
            upsertDiscoveredDevice(
                device = device,
                explicitName = advName,
                rssi = result.rssi,
                seenViaBle = true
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

        // 1. Classic SPP discovery (finds ESP32 Sarama_IoT & HC-05/HC-06 Serial devices)
        runCatching {
            if (adapter.isDiscovering) adapter.cancelDiscovery()
            adapter.startDiscovery()
        }

        // 2. Bluetooth LE scan (finds ESP32 BLE / NUS / HM-10 UART devices)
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

        scanTimeoutJob?.cancel()
        scanTimeoutJob = scope.launch {
            delay(SCAN_DURATION_MS)
            stopScan()
        }
        return Result.success(Unit)
    }

    @SuppressLint("MissingPermission")
    fun stopScan() {
        scanTimeoutJob?.cancel()
        scanTimeoutJob = null
        val adapter = bluetoothAdapter
        if (adapter != null && hasScanPermissions()) {
            runCatching {
                if (adapter.isDiscovering) adapter.cancelDiscovery()
            }
            if (bleScanActive) {
                runCatching {
                    adapter.bluetoothLeScanner?.stopScan(bleScanCallback)
                }
            }
        }
        bleScanActive = false
        _isScanning.value = false
    }

    @SuppressLint("MissingPermission")
    private fun upsertDiscoveredDevice(
        device: BluetoothDevice,
        explicitName: String?,
        rssi: Int?,
        seenViaBle: Boolean
    ) {
        val address = device.address ?: return
        val resolvedName = explicitName?.takeIf { it.isNotBlank() }
            ?: runCatching { device.name }.getOrNull()?.takeIf { it.isNotBlank() }

        // Skip unnamed generic BLE beacons unless already known/paired or Sarama target
        val isPaired = runCatching { device.bondState == BluetoothDevice.BOND_BONDED }.getOrDefault(false)
        val existing = scannedMap[address]
        val finalName = resolvedName ?: existing?.name
        if (finalName.isNullOrBlank() && !isPaired) return

        val detectedTransport = when {
            existing == null -> if (seenViaBle && device.type == BluetoothDevice.DEVICE_TYPE_LE) {
                BluetoothTransportType.BLE_SERIAL
            } else {
                mapDeviceTransport(device.type)
            }
            existing.transportType == BluetoothTransportType.CLASSIC_SPP && seenViaBle -> BluetoothTransportType.DUAL
            existing.transportType == BluetoothTransportType.BLE_SERIAL && !seenViaBle -> BluetoothTransportType.DUAL
            else -> existing.transportType
        }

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
        preferredTransport: BluetoothTransportType? = null
    ): Result<Unit> {
        stopScan()
        cancelReconnect()
        manualDisconnect = false
        val result = connectInternal(address, displayName, autoSyncOnConnect, preferredTransport)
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
        preferredTransport: BluetoothTransportType?
    ): Result<Unit> = withContext(Dispatchers.IO) {
        connectMutex.withLock {
            if (!hasRequiredPermissions()) {
                val err = "Izin Bluetooth belum diberikan"
                _connectionState.value = ConnectionState.Error(err)
                return@withLock Result.failure(SecurityException(err))
            }

            val adapter = bluetoothAdapter
            if (adapter == null) {
                val err = "Ponsel ini tidak mendukung Bluetooth"
                _connectionState.value = ConnectionState.Error(err)
                return@withLock Result.failure(IllegalStateException(err))
            }

            if (!adapter.isEnabled) {
                val err = "Bluetooth ponsel sedang nonaktif"
                _connectionState.value = ConnectionState.Error(err)
                return@withLock Result.failure(IllegalStateException(err))
            }

            lastTargetAddress = address
            lastTargetName = displayName
            lastTargetTransport = preferredTransport
            teardownSession()
            _connectionState.value = ConnectionState.Connecting(displayName)

            return@withLock try {
                val device = adapter.getRemoteDevice(address)
                safeCancelDiscovery(adapter)

                val useBleOnly = preferredTransport == BluetoothTransportType.BLE_SERIAL ||
                    device.type == BluetoothDevice.DEVICE_TYPE_LE

                if (useBleOnly) {
                    val bleRes = bleClient.connect(device)
                    if (bleRes.isFailure) throw bleRes.exceptionOrNull() ?: IOException("Gagal terhubung lewat BLE")
                    startBleWriterLoop()
                } else {
                    val rfcommAttempt = runCatching { openRfcommSocketFast(device) }
                    if (rfcommAttempt.isSuccess) {
                        val socket = rfcommAttempt.getOrThrow()
                        socketMutex.withLock { activeSocket = socket }
                        startRfcommSessionLoops(socket)
                    } else if (preferredTransport == BluetoothTransportType.DUAL ||
                        device.type == BluetoothDevice.DEVICE_TYPE_DUAL
                    ) {
                        val bleFallback = bleClient.connect(device)
                        if (bleFallback.isFailure) {
                            throw rfcommAttempt.exceptionOrNull()
                                ?: bleFallback.exceptionOrNull()
                                ?: IOException("Koneksi Serial & BLE gagal")
                        }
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
                }

                Result.success(Unit)
            } catch (e: CancellationException) {
                teardownSession()
                throw e
            } catch (e: SecurityException) {
                teardownSession()
                val msg = "Izin Bluetooth ditolak"
                _connectionState.value = ConnectionState.Error(msg)
                Result.failure(e)
            } catch (e: IllegalArgumentException) {
                teardownSession()
                val msg = "Alamat Bluetooth tidak valid"
                _connectionState.value = ConnectionState.Error(msg)
                Result.failure(e)
            } catch (e: Exception) {
                teardownSession()
                val msg = e.message?.takeIf { it.isNotBlank() && it.contains("BLE", ignoreCase = true) }
                    ?: "Tidak dapat terhubung ke $displayName. Pastikan perangkat menyala, dekat, dan terpasang (PIN: ${FirmwareSpec.BT_DEFAULT_PIN})."
                _connectionState.value = ConnectionState.Error(msg)
                Result.failure(IOException(msg, e))
            }
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun openRfcommSocketFast(device: BluetoothDevice): BluetoothSocket {
        val isBonded = runCatching { device.bondState == BluetoothDevice.BOND_BONDED }.getOrDefault(false)
        val timeoutMs = if (isBonded) CONNECT_TIMEOUT_MS else PAIR_CONNECT_TIMEOUT_MS

        if (isBonded && preferInsecureRfcomm) {
            val insecureFirst = runCatching {
                val socket = device.createInsecureRfcommSocketToServiceRecord(SPP_UUID)
                connectSocketWithTimeout(socket, timeoutMs)
                socket
            }
            if (insecureFirst.isSuccess) return insecureFirst.getOrThrow()

            val secureFallback = device.createRfcommSocketToServiceRecord(SPP_UUID)
            connectSocketWithTimeout(secureFallback, timeoutMs)
            preferInsecureRfcomm = false
            return secureFallback
        } else {
            val secureFirst = runCatching {
                val socket = device.createRfcommSocketToServiceRecord(SPP_UUID)
                connectSocketWithTimeout(socket, timeoutMs)
                socket
            }
            if (secureFirst.isSuccess) return secureFirst.getOrThrow()

            val insecureFallback = device.createInsecureRfcommSocketToServiceRecord(SPP_UUID)
            connectSocketWithTimeout(insecureFallback, timeoutMs)
            preferInsecureRfcomm = true
            return insecureFallback
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun connectSocketWithTimeout(
        socket: BluetoothSocket,
        timeoutMs: Long = CONNECT_TIMEOUT_MS
    ) {
        try {
            withTimeout(timeoutMs) {
                socket.connect()
            }
        } catch (e: Exception) {
            runCatching { socket.close() }
            throw e
        }
    }

    @SuppressLint("MissingPermission")
    private fun safeCancelDiscovery(adapter: BluetoothAdapter) {
        try {
            if (hasScanPermissions() && adapter.isDiscovering) {
                adapter.cancelDiscovery()
            }
        } catch (_: SecurityException) {
            // Non-fatal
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
     * over Bluetooth Classic SPP as an offline clock fallback when internet/NTP is unavailable.
     */
    suspend fun sendTimeSync(
        epochSec: Long = System.currentTimeMillis() / 1000L,
        tzOffsetMin: Int = DeviceScheduleSyncClient.currentTimezoneOffsetMinutes()
    ): Result<Unit> =
        withContext(Dispatchers.IO) {
            val socket = activeSocket
                ?: return@withContext Result.failure(IOException("Bluetooth Classic belum terhubung"))
            val payload = "T:$epochSec:$tzOffsetMin\n".toByteArray(Charsets.US_ASCII)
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

    private fun cancelReconnect() {
        reconnectJob?.cancel()
        reconnectJob = null
    }

    suspend fun disconnect() {
        manualDisconnect = true
        stopScan()
        cancelReconnect()
        teardownSession()
        _connectionState.value = ConnectionState.Disconnected
    }

    private suspend fun teardownSession() {
        val oldChannel = txChannel
        txChannel = null
        oldChannel?.close()

        readerJob?.cancel()
        readerJob = null
        writerJob?.cancel()
        writerJob = null

        bleClient.close()

        socketMutex.withLock {
            try {
                activeSocket?.close()
            } catch (_: IOException) {
                // Ignore close error
            }
            activeSocket = null
        }
    }

    fun release() {
        manualDisconnect = true
        stopScan()
        cancelReconnect()
        if (adapterReceiverRegistered) {
            runCatching { appContext.unregisterReceiver(adapterStateReceiver) }
            adapterReceiverRegistered = false
        }
        if (discoveryReceiverRegistered) {
            runCatching { appContext.unregisterReceiver(discoveryReceiver) }
            discoveryReceiverRegistered = false
        }
        scope.launch { teardownSession() }
        scope.cancel()
    }

    private fun mapDeviceTransport(deviceType: Int): BluetoothTransportType = when (deviceType) {
        BluetoothDevice.DEVICE_TYPE_LE -> BluetoothTransportType.BLE_SERIAL
        BluetoothDevice.DEVICE_TYPE_DUAL -> BluetoothTransportType.DUAL
        else -> BluetoothTransportType.CLASSIC_SPP
    }

    private fun isLikelySaramaDevice(name: String): Boolean =
        name.contains("sarama", ignoreCase = true) ||
            name.contains("smartswitch", ignoreCase = true) ||
            name.contains("saklar", ignoreCase = true) ||
            name.contains("esp32", ignoreCase = true)

    private fun extractBluetoothDevice(intent: Intent): BluetoothDevice? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }
    }
}
