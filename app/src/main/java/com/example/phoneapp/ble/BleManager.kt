package com.example.phoneapp.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.util.ArrayDeque
import java.util.UUID
import kotlin.math.min

@SuppressLint("MissingPermission")
class BleManager(context: Context) {

    private val appContext: Context = context.applicationContext ?: context

    companion object {
        private const val TAG = "BleManager"
        private const val SCAN_PERIOD_MS = 10_000L
        const val DEFAULT_DEVICE_NAME = "ESP32_Command_Node"

        // Firmware LED & Heartbeat Commands
        const val COMMAND_OFF: Byte = 0x00
        const val COMMAND_BLINK: Byte = 0x01
        const val COMMAND_SOLID_ON: Byte = 0x02
        const val COMMAND_HEARTBEAT: Byte = 0x03

        // Retry & Reconnection Backoff Constants
        const val MAX_WRITE_RETRIES = 3
        const val WRITE_RETRY_DELAY_MS = 500L
        const val INITIAL_RECONNECT_DELAY_MS = 2_000L
        const val MAX_RECONNECT_DELAY_MS = 30_000L
        const val MAX_RECONNECT_ATTEMPTS = 8
        const val HEARTBEAT_INTERVAL_MS = 30_000L
        private const val MAX_QUEUE_SIZE = 20

        fun encodeCommand(value: Byte): ByteArray = when (value) {
            COMMAND_BLINK -> byteArrayOf('1'.code.toByte())
            COMMAND_SOLID_ON -> byteArrayOf('2'.code.toByte())
            COMMAND_HEARTBEAT -> byteArrayOf('H'.code.toByte())
            else -> byteArrayOf('0'.code.toByte())
        }

        fun calculateBackoffDelayMs(attempt: Int): Long {
            val safeAttempt = attempt.coerceAtLeast(1)
            val multiplier = 1L shl min(safeAttempt - 1, 5)
            return min(INITIAL_RECONNECT_DELAY_MS * multiplier, MAX_RECONNECT_DELAY_MS)
        }
    }

    private data class PendingWrite(
        val command: Byte,
        var retriesRemaining: Int = MAX_WRITE_RETRIES,
    )

    private val bluetoothAdapter: BluetoothAdapter? =
        (appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

    private val bleScanner: BluetoothLeScanner? get() = bluetoothAdapter?.bluetoothLeScanner

    private var bluetoothGatt: BluetoothGatt? = null
    private var scanning = false
    private var connected = false
    private var autoReconnectEnabled = false
    private var reconnectAttempts = 0
    private var lastDevice: BluetoothDevice? = null
    private var targetMacAddress: String? = null

    private val handler = Handler(Looper.getMainLooper())
    private val pendingWrites = ArrayDeque<PendingWrite>()
    private var activeWrite: PendingWrite? = null
    private var heartbeatRunning = false

    // Selected service/characteristic to write to
    private var selectedServiceUUID: UUID? = null
    private var selectedCharacteristicUUID: UUID? = null

    // When true, automatically targets the first writable characteristic upon discovery
    var autoSelectFirstWritable: Boolean = false

    // Callbacks
    var onDeviceFound: ((BluetoothDevice) -> Unit)? = null
    var onConnected: (() -> Unit)? = null
    var onDisconnected: (() -> Unit)? = null
    var onReconnecting: ((attempt: Int, delayMs: Long) -> Unit)? = null

    // Dedicated service-level hooks cleared in BleForegroundService.onDestroy() to avoid leaking Service Context
    internal var onServiceConnected: (() -> Unit)? = null
    internal var onServiceDisconnected: (() -> Unit)? = null
    internal var onServiceReconnecting: ((attempt: Int, delayMs: Long) -> Unit)? = null
    var onBitWritten: ((Boolean) -> Unit)? = null

    // Returns list of Pair(serviceUUID, characteristicUUID) that are writable
    var onServicesDiscovered: ((List<Pair<String, String>>) -> Unit)? = null

    private val stopScanRunnable = Runnable { stopScan() }

    private val reconnectRunnable = Runnable {
        if (!autoReconnectEnabled || connected) return@Runnable
        val device = lastDevice
        if (device != null) {
            Log.d(TAG, "Auto-reconnecting to ${device.address} (attempt $reconnectAttempts)")
            connectInternal(device)
        } else {
            val mac = targetMacAddress
            if (!mac.isNullOrBlank()) {
                connectToSavedMac(mac)
            }
        }
    }

    private val heartbeatRunnable = object : Runnable {
        override fun run() {
            if (!heartbeatRunning || !connected) return
            queueWrite(COMMAND_HEARTBEAT)
            handler.postDelayed(this, HEARTBEAT_INTERVAL_MS)
        }
    }

    fun isConnected(): Boolean = connected
    fun pendingWriteCount(): Int = pendingWrites.size
    fun currentReconnectAttempt(): Int = reconnectAttempts

    // ── Scanning ──────────────────────────────────────────

    fun startScan(filterMacAddress: String? = null) {
        if (scanning) return
        targetMacAddress = filterMacAddress?.uppercase()
        val scanner = bleScanner
        if (scanner == null) {
            Log.e(TAG, "BluetoothLeScanner is null. Bluetooth might be disabled.")
            return
        }
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        scanning = true
        try {
            scanner.startScan(emptyList(), settings, scanCallback)
            Log.d(TAG, "Scan started")
            handler.removeCallbacks(stopScanRunnable)
            handler.postDelayed(stopScanRunnable, SCAN_PERIOD_MS)
        } catch (e: SecurityException) {
            scanning = false
            Log.e(TAG, "SecurityException on startScan: missing BLUETOOTH_SCAN permission", e)
        } catch (e: Exception) {
            scanning = false
            Log.e(TAG, "Failed to start scan", e)
        }
    }

    fun stopScan() {
        if (!scanning) return
        scanning = false
        handler.removeCallbacks(stopScanRunnable)
        try {
            bleScanner?.stopScan(scanCallback)
            Log.d(TAG, "Scan stopped")
        } catch (e: SecurityException) {
            Log.e(TAG, "SecurityException on stopScan", e)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to stop scan", e)
        }
    }

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device
            onDeviceFound?.invoke(device)

            val desiredMac = targetMacAddress
            if (!desiredMac.isNullOrBlank() && device.address.equals(desiredMac, ignoreCase = true)) {
                Log.d(TAG, "Matched saved ESP32 MAC $desiredMac during scan; connecting...")
                targetMacAddress = null
                connect(device, enableAutoReconnect = true)
            }
        }

        override fun onScanFailed(errorCode: Int) {
            scanning = false
            Log.e(TAG, "Scan failed: $errorCode")
        }
    }

    // ── Connecting & Auto-Reconnection ────────────────────

    fun connect(device: BluetoothDevice, enableAutoReconnect: Boolean = true) {
        stopScan()
        lastDevice = device
        targetMacAddress = device.address.uppercase()
        autoReconnectEnabled = enableAutoReconnect
        reconnectAttempts = 0
        handler.removeCallbacks(reconnectRunnable)
        connectInternal(device)
    }

    fun connectToSavedMac(macAddress: String): Boolean {
        val normalized = macAddress.trim().uppercase()
        if (normalized.isEmpty()) return false
        targetMacAddress = normalized
        autoReconnectEnabled = true

        val adapter = bluetoothAdapter
        if (adapter == null) {
            Log.e(TAG, "BluetoothAdapter unavailable for auto-reconnect to $normalized")
            return false
        }

        return try {
            val remote = adapter.getRemoteDevice(normalized)
            if (remote != null) {
                connect(remote, enableAutoReconnect = true)
                true
            } else {
                startScan(filterMacAddress = normalized)
                true
            }
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Invalid MAC format for getRemoteDevice($normalized); falling back to scan", e)
            startScan(filterMacAddress = normalized)
            false
        } catch (e: SecurityException) {
            Log.e(TAG, "Missing BLUETOOTH_CONNECT permission for auto-reconnect", e)
            false
        }
    }

    private fun connectInternal(device: BluetoothDevice) {
        try {
            bluetoothGatt?.close()
            @Suppress("DEPRECATION")
            bluetoothGatt = device.connectGatt(
                appContext,
                false,
                gattCallback,
                BluetoothDevice.TRANSPORT_LE,
            )
            Log.d(TAG, "Connecting to ${device.address}")
        } catch (e: SecurityException) {
            Log.e(TAG, "SecurityException on connectGatt: missing BLUETOOTH_CONNECT permission", e)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to connect", e)
        }
    }

    private fun scheduleReconnect() {
        if (!autoReconnectEnabled) return
        if (reconnectAttempts >= MAX_RECONNECT_ATTEMPTS) {
            Log.w(TAG, "Reached max reconnect attempts ($MAX_RECONNECT_ATTEMPTS); pausing auto-reconnect")
            return
        }
        reconnectAttempts++
        val delayMs = calculateBackoffDelayMs(reconnectAttempts)
        Log.d(TAG, "Scheduling BLE reconnect attempt $reconnectAttempts in ${delayMs}ms")
        handler.removeCallbacks(reconnectRunnable)
        handler.postDelayed(reconnectRunnable, delayMs)
        handler.post {
            onServiceReconnecting?.invoke(reconnectAttempts, delayMs)
            onReconnecting?.invoke(reconnectAttempts, delayMs)
        }
    }

    fun disconnect() {
        autoReconnectEnabled = false
        reconnectAttempts = 0
        stopScan()
        stopHeartbeat()
        handler.removeCallbacks(reconnectRunnable)
        synchronized(pendingWrites) {
            pendingWrites.clear()
            activeWrite = null
        }
        try {
            bluetoothGatt?.disconnect()
            bluetoothGatt?.close()
        } catch (e: SecurityException) {
            Log.e(TAG, "SecurityException on disconnect", e)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to disconnect", e)
        } finally {
            connected = false
            bluetoothGatt = null
            lastDevice = null
            targetMacAddress = null
            selectedServiceUUID = null
            selectedCharacteristicUUID = null
        }
    }

    // ── Characteristic Selection & Heartbeat ──────────────

    fun selectCharacteristic(serviceUUID: String, characteristicUUID: String) {
        selectedServiceUUID = UUID.fromString(serviceUUID)
        selectedCharacteristicUUID = UUID.fromString(characteristicUUID)
        Log.d(TAG, "Selected characteristic: $characteristicUUID on service: $serviceUUID")
        flushWriteQueue()
    }

    fun startHeartbeat() {
        if (heartbeatRunning) return
        heartbeatRunning = true
        handler.removeCallbacks(heartbeatRunnable)
        handler.postDelayed(heartbeatRunnable, HEARTBEAT_INTERVAL_MS)
    }

    fun stopHeartbeat() {
        heartbeatRunning = false
        handler.removeCallbacks(heartbeatRunnable)
    }

    // ── Writing Commands & Retry Queue ────────────────────

    fun setLedOff() = writeBit(COMMAND_OFF)
    fun setLedBlink() = writeBit(COMMAND_BLINK)
    fun setLedSolidOn() = writeBit(COMMAND_SOLID_ON)
    fun sendHeartbeat() = writeBit(COMMAND_HEARTBEAT)

    /**
     * Queues a command so it is reliably delivered even if the ESP32 is currently
     * disconnected or reconnecting, retrying automatically on transient write failures.
     */
    fun queueWrite(value: Byte) {
        synchronized(pendingWrites) {
            if (pendingWrites.size >= MAX_QUEUE_SIZE) {
                pendingWrites.removeFirst()
            }
            pendingWrites.addLast(PendingWrite(value))
        }
        flushWriteQueue()
    }

    fun writeBit(value: Byte) {
        val gatt = bluetoothGatt ?: run {
            Log.e(TAG, "Not connected")
            return
        }
        val svcUUID = selectedServiceUUID ?: run {
            Log.e(TAG, "No service selected")
            return
        }
        val charUUID = selectedCharacteristicUUID ?: run {
            Log.e(TAG, "No characteristic selected")
            return
        }

        val pending = PendingWrite(value)
        synchronized(pendingWrites) {
            if (activeWrite != null) {
                if (pendingWrites.size >= MAX_QUEUE_SIZE) {
                    pendingWrites.removeFirst()
                }
                pendingWrites.addLast(pending)
                return
            }
            activeWrite = pending
        }
        performWrite(gatt, svcUUID, charUUID, pending)
    }

    fun flushWriteQueue() {
        val gatt = bluetoothGatt ?: return
        val svcUUID = selectedServiceUUID ?: return
        val charUUID = selectedCharacteristicUUID ?: return

        val next = synchronized(pendingWrites) {
            if (activeWrite != null || pendingWrites.isEmpty()) return
            pendingWrites.removeFirst().also { activeWrite = it }
        }
        performWrite(gatt, svcUUID, charUUID, next)
    }

    private fun performWrite(
        gatt: BluetoothGatt,
        svcUUID: UUID,
        charUUID: UUID,
        pending: PendingWrite,
    ) {
        val service = gatt.getService(svcUUID) ?: run {
            Log.e(TAG, "Service not found")
            synchronized(pendingWrites) { activeWrite = null }
            return
        }
        val characteristic = service.getCharacteristic(charUUID) ?: run {
            Log.e(TAG, "Characteristic not found")
            synchronized(pendingWrites) { activeWrite = null }
            return
        }

        val payload = encodeCommand(pending.command)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                gatt.writeCharacteristic(
                    characteristic,
                    payload,
                    BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT,
                )
            } else {
                @Suppress("DEPRECATION")
                characteristic.value = payload
                @Suppress("DEPRECATION")
                gatt.writeCharacteristic(characteristic)
            }
            Log.d(TAG, "Wrote command: ${String(payload)}")
        } catch (e: SecurityException) {
            Log.e(TAG, "SecurityException writing characteristic: missing BLUETOOTH_CONNECT permission", e)
            synchronized(pendingWrites) { activeWrite = null }
        } catch (e: Exception) {
            Log.e(TAG, "Error writing characteristic", e)
            requeueOrFail(pending)
        }
    }

    private fun requeueOrFail(pending: PendingWrite) {
        synchronized(pendingWrites) {
            activeWrite = null
            if (pending.retriesRemaining > 0) {
                pending.retriesRemaining--
                pendingWrites.addFirst(pending)
                handler.postDelayed({ flushWriteQueue() }, WRITE_RETRY_DELAY_MS)
                return
            }
        }
        handler.post { onBitWritten?.invoke(false) }
        flushWriteQueue()
    }

    // ── GATT Callbacks ────────────────────────────────────

    private val gattCallback = object : BluetoothGattCallback() {

        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    connected = true
                    reconnectAttempts = 0
                    handler.removeCallbacks(reconnectRunnable)
                    Log.d(TAG, "Connected — discovering services...")
                    handler.post {
                        onServiceConnected?.invoke()
                        onConnected?.invoke()
                    }
                    try {
                        gatt.discoverServices()
                    } catch (e: SecurityException) {
                        Log.e(TAG, "SecurityException on discoverServices", e)
                    }
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    connected = false
                    synchronized(pendingWrites) {
                        activeWrite?.let { pendingWrites.addFirst(it) }
                        activeWrite = null
                    }
                    Log.d(TAG, "Disconnected (status=$status)")
                    handler.post {
                        onServiceDisconnected?.invoke()
                        onDisconnected?.invoke()
                    }
                    scheduleReconnect()
                }
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) return

            val writableCharacteristics = mutableListOf<Pair<String, String>>()

            for (service in gatt.services) {
                for (characteristic in service.characteristics) {
                    val isWritable = ((characteristic.properties and
                        BluetoothGattCharacteristic.PROPERTY_WRITE) != 0) ||
                        ((characteristic.properties and
                            BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0)

                    if (isWritable) {
                        writableCharacteristics.add(
                            Pair(service.uuid.toString(), characteristic.uuid.toString()),
                        )
                        Log.d(TAG, "Writable: svc=${service.uuid} char=${characteristic.uuid}")
                    }
                }
            }

            if (autoSelectFirstWritable && selectedCharacteristicUUID == null && writableCharacteristics.isNotEmpty()) {
                val first = writableCharacteristics.first()
                selectCharacteristic(first.first, first.second)
            } else if (selectedCharacteristicUUID != null) {
                flushWriteQueue()
            }

            handler.post { onServicesDiscovered?.invoke(writableCharacteristics) }
        }

        override fun onCharacteristicWrite(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int,
        ) {
            val success = status == BluetoothGatt.GATT_SUCCESS
            Log.d(TAG, "Write result: $success (status=$status)")
            val finished = synchronized(pendingWrites) {
                val current = activeWrite
                activeWrite = null
                current
            }
            if (!success && finished != null && finished.retriesRemaining > 0) {
                finished.retriesRemaining--
                synchronized(pendingWrites) {
                    pendingWrites.addFirst(finished)
                }
                Log.w(TAG, "Retrying BLE write (${finished.retriesRemaining} retries left)")
                handler.postDelayed({ flushWriteQueue() }, WRITE_RETRY_DELAY_MS)
                return
            }

            handler.post { onBitWritten?.invoke(success) }
            flushWriteQueue()
        }
    }
}
