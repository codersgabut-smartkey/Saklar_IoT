package com.example.data

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.model.BluetoothDeviceInfo
import com.example.model.BtProtocolEvent
import com.example.model.ConnectionState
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

/**
 * Production-grade Bluetooth Classic SPP (RFCOMM) manager for the Sarama Smart Switch.
 *
 * Key optimizations for fast / instant auto-reconnect:
 * - Remembers whether insecure RFCOMM succeeded so reconnects skip failed secure handshakes.
 * - Uses 4.5s socket connect timeout and fast-burst reconnect delays (350ms -> 800ms -> 1.5s...).
 * - Listens to both STATE_OFF and STATE_ON system broadcasts to auto-reconnect immediately when
 *   Bluetooth is switched back on.
 * - Keeps reconnect loop safe from self-cancellation via internal connect entry point.
 */
class BluetoothRelayManager(context: Context) {

    companion object {
        private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
        private const val CONNECT_TIMEOUT_MS = 4_500L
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
    private var txChannel: Channel<QueuedCommand>? = null

    @Volatile
    private var manualDisconnect = false

    @Volatile
    private var preferInsecureRfcomm = false

    @Volatile
    private var lastTargetAddress: String? = null

    @Volatile
    private var lastTargetName: String? = null

    private var receiverRegistered = false

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _adapterEnabled = MutableStateFlow(false)
    val adapterEnabled: StateFlow<Boolean> = _adapterEnabled.asStateFlow()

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
                        scheduleAutoReconnect(addr, name, immediateFirstAttempt = true)
                    }
                }
            }
        }
    }

    init {
        _adapterEnabled.value = isBluetoothEnabled()
        registerAdapterReceiver()
    }

    private fun registerAdapterReceiver() {
        if (receiverRegistered) return
        val filter = IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                appContext.registerReceiver(
                    adapterStateReceiver,
                    filter,
                    Context.RECEIVER_NOT_EXPORTED
                )
            } else {
                @Suppress("DEPRECATION")
                appContext.registerReceiver(adapterStateReceiver, filter)
            }
            receiverRegistered = true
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
                        isSavedDevice = isSaved
                    )
                }
                .sortedWith(
                    compareByDescending<BluetoothDeviceInfo> { it.isSavedDevice }
                        .thenBy { it.name.lowercase() }
                )
        } catch (_: SecurityException) {
            emptyList()
        }
    }

    suspend fun connect(
        address: String,
        displayName: String,
        autoSyncOnConnect: Boolean = true,
        retryOnFailure: Boolean = false
    ): Result<Unit> {
        cancelReconnect()
        manualDisconnect = false
        val result = connectInternal(address, displayName, autoSyncOnConnect)
        if (result.isFailure && retryOnFailure && !manualDisconnect && isBluetoothEnabled() && hasRequiredPermissions()) {
            scheduleAutoReconnect(address, displayName, immediateFirstAttempt = false)
        }
        return result
    }

    @SuppressLint("MissingPermission")
    private suspend fun connectInternal(
        address: String,
        displayName: String,
        autoSyncOnConnect: Boolean
    ): Result<Unit> = withContext(Dispatchers.IO) {
        connectMutex.withLock {
            if (!hasRequiredPermissions()) {
                val err = "Izin Bluetooth belum diberikan"
                _connectionState.value = ConnectionState.Error(err)
                return@withLock Result.failure(SecurityException(err))
            }

            val adapter = bluetoothAdapter
            if (adapter == null) {
                val err = "HP ini tidak mendukung Bluetooth"
                _connectionState.value = ConnectionState.Error(err)
                return@withLock Result.failure(IllegalStateException(err))
            }

            if (!adapter.isEnabled) {
                val err = "Bluetooth HP sedang nonaktif"
                _connectionState.value = ConnectionState.Error(err)
                return@withLock Result.failure(IllegalStateException(err))
            }

            lastTargetAddress = address
            lastTargetName = displayName
            teardownSession()
            _connectionState.value = ConnectionState.Connecting(displayName)

            return@withLock try {
                val device = adapter.getRemoteDevice(address)
                safeCancelDiscovery(adapter)

                val socket = openRfcommSocketFast(device)

                socketMutex.withLock {
                    activeSocket = socket
                }

                _connectionState.value = ConnectionState.Connected(displayName)
                startSessionLoops(socket)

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
                val msg = "Tidak dapat terhubung ke $displayName. Pastikan perangkat menyala dan dekat."
                _connectionState.value = ConnectionState.Error(msg)
                Result.failure(IOException(msg, e))
            }
        }
    }

    /**
     * Opens an RFCOMM SPP socket using the fastest path that previously succeeded on this device,
     * falling back automatically to the alternate secure/insecure socket if needed.
     */
    @SuppressLint("MissingPermission")
    private suspend fun openRfcommSocketFast(device: BluetoothDevice): BluetoothSocket {
        if (preferInsecureRfcomm) {
            val insecureFirst = runCatching {
                val socket = device.createInsecureRfcommSocketToServiceRecord(SPP_UUID)
                connectSocketWithTimeout(socket)
                socket
            }
            if (insecureFirst.isSuccess) return insecureFirst.getOrThrow()

            val secureFallback = device.createRfcommSocketToServiceRecord(SPP_UUID)
            connectSocketWithTimeout(secureFallback)
            preferInsecureRfcomm = false
            return secureFallback
        } else {
            val secureFirst = runCatching {
                val socket = device.createRfcommSocketToServiceRecord(SPP_UUID)
                connectSocketWithTimeout(socket)
                socket
            }
            if (secureFirst.isSuccess) return secureFirst.getOrThrow()

            val insecureFallback = device.createInsecureRfcommSocketToServiceRecord(SPP_UUID)
            connectSocketWithTimeout(insecureFallback)
            preferInsecureRfcomm = true
            return insecureFallback
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun connectSocketWithTimeout(socket: BluetoothSocket) {
        try {
            withTimeout(CONNECT_TIMEOUT_MS) {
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
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                ContextCompat.checkSelfPermission(
                    appContext,
                    Manifest.permission.BLUETOOTH_SCAN
                ) == PackageManager.PERMISSION_GRANTED
            ) {
                if (adapter.isDiscovering) {
                    adapter.cancelDiscovery()
                }
            }
        } catch (_: SecurityException) {
            // Non-fatal if BLUETOOTH_SCAN wasn't granted
        }
    }

    // ==================== TYPED COMMAND API ====================

    suspend fun setRelay(index: Int, turnOn: Boolean): Result<Unit> =
        sendTypedCommand(BtCommand.SetRelay(index, turnOn))

    suspend fun setAllRelays(turnOn: Boolean): Result<Unit> =
        sendTypedCommand(if (turnOn) BtCommand.AllOn else BtCommand.AllOff)

    suspend fun requestReboot(): Result<Unit> =
        sendTypedCommand(BtCommand.Reboot)

    suspend fun requestStatusSync(): Result<Unit> =
        sendTypedCommand(BtCommand.RefreshStatus)

    suspend fun requestFirmwareVersion(): Result<Unit> =
        sendTypedCommand(BtCommand.QueryFirmware)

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

    private fun startSessionLoops(socket: BluetoothSocket) {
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

            teardownSession()
            _connectionState.value = ConnectionState.Disconnected

            val addr = lastTargetAddress
            val name = lastTargetName
            if (!manualDisconnect && !addr.isNullOrBlank() && !name.isNullOrBlank() && isBluetoothEnabled()) {
                scheduleAutoReconnect(addr, name, immediateFirstAttempt = true)
            }
        }
    }

    private fun scheduleAutoReconnect(
        address: String,
        displayName: String,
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

                val result = connectInternal(address, displayName, autoSyncOnConnect = true)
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
        cancelReconnect()
        if (receiverRegistered) {
            runCatching { appContext.unregisterReceiver(adapterStateReceiver) }
            receiverRegistered = false
        }
        scope.launch { teardownSession() }
        scope.cancel()
    }
}
