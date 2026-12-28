package id.sarama.smartiot.data

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.content.Context
import android.os.Build
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.util.UUID

/**
 * Lightweight Bluetooth LE GATT Serial (UART) transport supporting:
 * - Nordic UART Service (NUS): 6E400001 / TX 6E400002 / RX 6E400003
 * - HM-10 / JDY / ESP32 BLE Serial: FFE0 / FFE1
 *
 * Uses the exact same newline-delimited protocol framing (BtStreamFramer) and single-byte
 * relay commands ('A'..'H', 'a'..'h', 'Z', 'z', 'R', 'M', 'I', 'X', 'W') as Classic SPP.
 */
class BleSerialClient(
    private val context: Context,
    private val onLineReceived: (String) -> Unit,
    private val onUnexpectedDisconnect: () -> Unit
) {
    companion object {
        private const val CONNECT_TIMEOUT_MS = 8_000L
        private const val CCCD_TIMEOUT_MS = 2_000L
        private const val MTU_TIMEOUT_MS = 1_500L
        internal const val REQUESTED_MTU = 128
        internal const val DEFAULT_MTU_PAYLOAD_BYTES = 20
        internal const val MAX_MTU_PAYLOAD_BYTES = 180
        private val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

        // Nordic UART Service (NUS)
        internal val NUS_SERVICE_UUID: UUID = UUID.fromString("6e400001-b5a3-f393-e0a9-e50e24dcca9e")
        private val NUS_TX_CHAR_UUID: UUID = UUID.fromString("6e400002-b5a3-f393-e0a9-e50e24dcca9e")
        private val NUS_RX_CHAR_UUID: UUID = UUID.fromString("6e400003-b5a3-f393-e0a9-e50e24dcca9e")

        // Common BLE Serial (HM-10 / FFE0)
        private val FFE0_SERVICE_UUID: UUID = UUID.fromString("0000ffe0-0000-1000-8000-00805f9b34fb")
        private val FFE1_CHAR_UUID: UUID = UUID.fromString("0000ffe1-0000-1000-8000-00805f9b34fb")

        internal fun computePayloadChunkSize(attMtu: Int): Int {
            if (attMtu <= 23) return DEFAULT_MTU_PAYLOAD_BYTES
            return (attMtu - 3).coerceIn(DEFAULT_MTU_PAYLOAD_BYTES, MAX_MTU_PAYLOAD_BYTES)
        }

        internal fun splitPayloadForMtu(payload: ByteArray, maxChunkBytes: Int): List<ByteArray> {
            val safeChunk = maxChunkBytes.coerceAtLeast(DEFAULT_MTU_PAYLOAD_BYTES)
            if (payload.size <= safeChunk) return listOf(payload)
            val chunks = ArrayList<ByteArray>((payload.size + safeChunk - 1) / safeChunk)
            var offset = 0
            while (offset < payload.size) {
                val end = minOf(offset + safeChunk, payload.size)
                chunks.add(payload.copyOfRange(offset, end))
                offset = end
            }
            return chunks
        }
    }

    private val framer = BtStreamFramer()
    private val writeLock = Any()

    @Volatile
    private var activeGatt: BluetoothGatt? = null

    @Volatile
    private var txCharacteristic: BluetoothGattCharacteristic? = null

    @Volatile
    private var connected = false

    @Volatile
    private var negotiatedPayloadBytes = DEFAULT_MTU_PAYLOAD_BYTES

    val isConnected: Boolean
        get() = connected && activeGatt != null && txCharacteristic != null

    @SuppressLint("MissingPermission")
    suspend fun connect(device: BluetoothDevice): Result<Unit> {
        close()
        val servicesReady = CompletableDeferred<Result<Pair<BluetoothGatt, BluetoothGattCharacteristic?>>>()
        val cccdReady = CompletableDeferred<Boolean>()
        val mtuReady = CompletableDeferred<Int>()

        val callback = object : BluetoothGattCallback() {
            override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    val wasConnected = connected
                    connected = false
                    if (!servicesReady.isCompleted) {
                        servicesReady.complete(Result.failure(IOException("Koneksi BLE gagal (status $status)")))
                    }
                    if (!cccdReady.isCompleted) cccdReady.complete(false)
                    if (!mtuReady.isCompleted) mtuReady.complete(DEFAULT_MTU_PAYLOAD_BYTES)
                    closeGattInternal(gatt)
                    if (wasConnected) onUnexpectedDisconnect()
                    return
                }

                when (newState) {
                    BluetoothProfile.STATE_CONNECTED -> {
                        if (!gatt.discoverServices()) {
                            if (!servicesReady.isCompleted) {
                                servicesReady.complete(Result.failure(IOException("Gagal menemukan layanan BLE Serial")))
                            }
                            closeGattInternal(gatt)
                        }
                    }
                    BluetoothProfile.STATE_DISCONNECTED -> {
                        val wasConnected = connected
                        connected = false
                        if (!servicesReady.isCompleted) {
                            servicesReady.complete(Result.failure(IOException("Perangkat BLE terputus saat penyambungan awal")))
                        }
                        if (!cccdReady.isCompleted) cccdReady.complete(false)
                        if (!mtuReady.isCompleted) mtuReady.complete(DEFAULT_MTU_PAYLOAD_BYTES)
                        closeGattInternal(gatt)
                        if (wasConnected) onUnexpectedDisconnect()
                    }
                }
            }

            override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    if (!servicesReady.isCompleted) {
                        servicesReady.complete(Result.failure(IOException("Gagal membaca layanan GATT ($status)")))
                    }
                    closeGattInternal(gatt)
                    return
                }

                val pair = resolveSerialCharacteristics(gatt)
                if (pair == null) {
                    if (!servicesReady.isCompleted) {
                        servicesReady.complete(
                            Result.failure(
                                IOException("Perangkat BLE tidak memiliki layanan Serial/UART (NUS atau FFE0).")
                            )
                        )
                    }
                    closeGattInternal(gatt)
                    return
                }

                txCharacteristic = pair.first
                if (!servicesReady.isCompleted) {
                    servicesReady.complete(Result.success(gatt to pair.second))
                }
            }

            override fun onDescriptorWrite(
                gatt: BluetoothGatt,
                descriptor: BluetoothGattDescriptor,
                status: Int
            ) {
                if (!cccdReady.isCompleted) {
                    cccdReady.complete(status == BluetoothGatt.GATT_SUCCESS)
                }
            }

            override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
                if (status == BluetoothGatt.GATT_SUCCESS) {
                    negotiatedPayloadBytes = computePayloadChunkSize(mtu)
                }
                if (!mtuReady.isCompleted) {
                    mtuReady.complete(negotiatedPayloadBytes)
                }
            }

            override fun onCharacteristicChanged(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                value: ByteArray
            ) {
                handleIncomingBytes(value)
            }

            @Suppress("DEPRECATION")
            @Deprecated("Deprecated in API 33")
            override fun onCharacteristicChanged(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic
            ) {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                    val bytes = characteristic.value ?: return
                    handleIncomingBytes(bytes)
                }
            }
        }

        activeGatt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
        } else {
            @Suppress("DEPRECATION")
            device.connectGatt(context, false, callback)
        }

        if (activeGatt == null) {
            return Result.failure(IOException("Gagal membuka koneksi BLE GATT"))
        }

        return try {
            withTimeout(CONNECT_TIMEOUT_MS) {
                val (gatt, rxChar) = servicesReady.await().getOrElse { err ->
                    return@withTimeout Result.failure(err)
                }

                // 1. Tunggu CCCD descriptor write selesai agar tidak bentrok dengan write berikutnya
                if (enableNotifications(gatt, rxChar)) {
                    withTimeoutOrNull(CCCD_TIMEOUT_MS) { cccdReady.await() }
                }

                // 2. Negosiasi ATT MTU 128 agar frame panjang (DIAG:/TIME_OK:) tidak terpotong di 20 byte
                if (activeGatt === gatt && Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                    val mtuRequested = runCatching { gatt.requestMtu(REQUESTED_MTU) }.getOrDefault(false)
                    if (mtuRequested) {
                        withTimeoutOrNull(MTU_TIMEOUT_MS) { mtuReady.await() }
                    }
                }

                if (activeGatt !== gatt || txCharacteristic == null) {
                    return@withTimeout Result.failure(IOException("Perangkat BLE terputus saat inisialisasi GATT"))
                }

                connected = true
                Result.success(Unit)
            }
        } catch (e: Exception) {
            close()
            Result.failure(IOException("Waktu koneksi BLE habis. Pastikan perangkat menyala dan dekat.", e))
        }
    }

    @SuppressLint("MissingPermission")
    fun writeSingleByte(cmd: Char): Result<Unit> = writeBytes(byteArrayOf(cmd.code.toByte()))

    @SuppressLint("MissingPermission")
    fun writeBytes(payload: ByteArray): Result<Unit> {
        val gatt = activeGatt
        val tx = txCharacteristic
        if (!connected || gatt == null || tx == null) {
            return Result.failure(IOException("Koneksi BLE terputus"))
        }

        val writeType = if ((tx.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0) {
            BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
        } else {
            BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
        }

        val chunks = splitPayloadForMtu(payload, negotiatedPayloadBytes)
        synchronized(writeLock) {
            for ((index, chunk) in chunks.withIndex()) {
                val ok = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    gatt.writeCharacteristic(tx, chunk, writeType) == BluetoothStatusCodes.SUCCESS
                } else {
                    @Suppress("DEPRECATION")
                    tx.writeType = writeType
                    @Suppress("DEPRECATION")
                    tx.value = chunk
                    @Suppress("DEPRECATION")
                    gatt.writeCharacteristic(tx)
                }
                if (!ok) {
                    return Result.failure(IOException("Gagal mengirim perintah melalui BLE"))
                }
                if (chunks.size > 1 && index < chunks.lastIndex) {
                    runCatching { Thread.sleep(12L) }
                }
            }
        }
        return Result.success(Unit)
    }

    @SuppressLint("MissingPermission")
    fun close() {
        connected = false
        txCharacteristic = null
        negotiatedPayloadBytes = DEFAULT_MTU_PAYLOAD_BYTES
        framer.reset()
        val gatt = activeGatt
        activeGatt = null
        if (gatt != null) {
            runCatching { gatt.disconnect() }
            runCatching { gatt.close() }
        }
    }

    @SuppressLint("MissingPermission")
    private fun closeGattInternal(gatt: BluetoothGatt) {
        if (activeGatt === gatt) {
            activeGatt = null
            txCharacteristic = null
            negotiatedPayloadBytes = DEFAULT_MTU_PAYLOAD_BYTES
        }
        framer.reset()
        runCatching { gatt.close() }
    }

    private fun handleIncomingBytes(bytes: ByteArray) {
        if (bytes.isEmpty()) return
        val lines = framer.appendChunk(bytes, bytes.size)
        for (line in lines) {
            onLineReceived(line)
        }
    }

    private fun resolveSerialCharacteristics(
        gatt: BluetoothGatt
    ): Pair<BluetoothGattCharacteristic, BluetoothGattCharacteristic?>? {
        // 1. Prefer Nordic UART Service (NUS)
        val nus = gatt.getService(NUS_SERVICE_UUID)
        if (nus != null) {
            val tx = nus.getCharacteristic(NUS_TX_CHAR_UUID)
            val rx = nus.getCharacteristic(NUS_RX_CHAR_UUID)
            if (tx != null) return tx to rx
        }

        // 2. Fallback to HM-10 / ESP32 FFE0/FFE1 BLE Serial
        val ffe0 = gatt.getService(FFE0_SERVICE_UUID)
        if (ffe0 != null) {
            val rw = ffe0.getCharacteristic(FFE1_CHAR_UUID)
            if (rw != null) return rw to rw
        }

        // 3. Generic custom UART service (writable + notifiable characteristic)
        for (service in gatt.services.orEmpty()) {
            val writable = service.characteristics.orEmpty().firstOrNull { char ->
                (char.properties and (
                    BluetoothGattCharacteristic.PROPERTY_WRITE or
                        BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE
                    )) != 0
            }
            val notifiable = service.characteristics.orEmpty().firstOrNull { char ->
                (char.properties and (
                    BluetoothGattCharacteristic.PROPERTY_NOTIFY or
                        BluetoothGattCharacteristic.PROPERTY_INDICATE
                    )) != 0
            }
            if (writable != null && notifiable != null) {
                return writable to notifiable
            }
        }
        return null
    }

    @SuppressLint("MissingPermission")
    private fun enableNotifications(gatt: BluetoothGatt, rxChar: BluetoothGattCharacteristic?): Boolean {
        if (rxChar == null) return false
        return runCatching {
            gatt.setCharacteristicNotification(rxChar, true)
            val cccd = rxChar.getDescriptor(CCCD_UUID) ?: return false
            val value = if ((rxChar.properties and BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0 &&
                (rxChar.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY) == 0
            ) {
                BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
            } else {
                BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                gatt.writeDescriptor(cccd, value) == BluetoothStatusCodes.SUCCESS
            } else {
                @Suppress("DEPRECATION")
                cccd.value = value
                @Suppress("DEPRECATION")
                gatt.writeDescriptor(cccd)
            }
        }.getOrDefault(false)
    }
}
