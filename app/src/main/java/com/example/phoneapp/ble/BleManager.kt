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
import java.util.UUID

@SuppressLint("MissingPermission")
class BleManager(private val context: Context) {

    private val TAG = "BleManager"

    private val bluetoothAdapter: BluetoothAdapter? =
        (context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter

    private val bleScanner: BluetoothLeScanner? get() = bluetoothAdapter?.bluetoothLeScanner

    private var bluetoothGatt: BluetoothGatt? = null
    private var scanning = false
    private val handler = Handler(Looper.getMainLooper())
    private val SCAN_PERIOD = 10_000L

    // Selected service/characteristic to write to
    private var selectedServiceUUID: UUID? = null
    private var selectedCharacteristicUUID: UUID? = null

    // Callbacks
    var onDeviceFound: ((BluetoothDevice) -> Unit)? = null
    var onConnected: (() -> Unit)? = null
    var onDisconnected: (() -> Unit)? = null
    var onBitWritten: ((Boolean) -> Unit)? = null

    // Returns list of Pair(serviceUUID, characteristicUUID) that are writable
    var onServicesDiscovered: ((List<Pair<String, String>>) -> Unit)? = null

    // ── Scanning ──────────────────────────────────────────

    fun startScan() {
        if (scanning) return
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
            handler.postDelayed({ stopScan() }, SCAN_PERIOD)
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
            onDeviceFound?.invoke(result.device)
        }
        override fun onScanFailed(errorCode: Int) {
            Log.e(TAG, "Scan failed: $errorCode")
        }
    }

    // ── Connecting ────────────────────────────────────────

    fun connect(device: BluetoothDevice) {
        stopScan()
        try {
            bluetoothGatt = device.connectGatt(context, false, gattCallback)
            Log.d(TAG, "Connecting to ${device.address}")
        } catch (e: SecurityException) {
            Log.e(TAG, "SecurityException on connectGatt: missing BLUETOOTH_CONNECT permission", e)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to connect", e)
        }
    }

    fun disconnect() {
        try {
            bluetoothGatt?.disconnect()
            bluetoothGatt?.close()
        } catch (e: SecurityException) {
            Log.e(TAG, "SecurityException on disconnect", e)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to disconnect", e)
        } finally {
            bluetoothGatt = null
            selectedServiceUUID = null
            selectedCharacteristicUUID = null
        }
    }

    // ── Select which characteristic to write to ───────────

    fun selectCharacteristic(serviceUUID: String, characteristicUUID: String) {
        selectedServiceUUID = UUID.fromString(serviceUUID)
        selectedCharacteristicUUID = UUID.fromString(characteristicUUID)
        Log.d(TAG, "Selected characteristic: $characteristicUUID on service: $serviceUUID")
    }

    // ── Writing a bit ─────────────────────────────────────

    fun writeBit(value: Byte) {
        val gatt = bluetoothGatt ?: run { Log.e(TAG, "Not connected"); return }
        val svcUUID  = selectedServiceUUID ?: run { Log.e(TAG, "No service selected"); return }
        val charUUID = selectedCharacteristicUUID ?: run { Log.e(TAG, "No characteristic selected"); return }

        val service = gatt.getService(svcUUID) ?: run { Log.e(TAG, "Service not found"); return }
        val characteristic = service.getCharacteristic(charUUID) ?: run { Log.e(TAG, "Characteristic not found"); return }

        // Send "1" or "0" as ASCII characters to match Arduino's getValue() check
        val payload = if (value == 0x01.toByte()) byteArrayOf('1'.code.toByte())
        else byteArrayOf('0'.code.toByte())

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                gatt.writeCharacteristic(
                    characteristic,
                    payload,
                    BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                )
            } else {
                @Suppress("DEPRECATION")
                characteristic.value = payload
                @Suppress("DEPRECATION")
                gatt.writeCharacteristic(characteristic)
            }
            Log.d(TAG, "Wrote: ${if (value == 0x01.toByte()) "1" else "0"}")
        } catch (e: SecurityException) {
            Log.e(TAG, "SecurityException writing characteristic: missing BLUETOOTH_CONNECT permission", e)
        } catch (e: Exception) {
            Log.e(TAG, "Error writing characteristic", e)
        }
    }

    // ── GATT Callbacks ────────────────────────────────────

    private val gattCallback = object : BluetoothGattCallback() {

        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    Log.d(TAG, "Connected — discovering services...")
                    handler.post { onConnected?.invoke() }
                    try {
                        gatt.discoverServices()
                    } catch (e: SecurityException) {
                        Log.e(TAG, "SecurityException on discoverServices", e)
                    }
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    Log.d(TAG, "Disconnected")
                    handler.post { onDisconnected?.invoke() }
                }
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) return

            val writableCharacteristics = mutableListOf<Pair<String, String>>()

            for (service in gatt.services) {
                for (characteristic in service.characteristics) {
                    val isWritable = (characteristic.properties and
                            BluetoothGattCharacteristic.PROPERTY_WRITE != 0) ||
                            (characteristic.properties and
                                    BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE != 0)

                    if (isWritable) {
                        writableCharacteristics.add(
                            Pair(service.uuid.toString(), characteristic.uuid.toString())
                        )
                        Log.d(TAG, "Writable: svc=${service.uuid} char=${characteristic.uuid}")
                    }
                }
            }

            handler.post { onServicesDiscovered?.invoke(writableCharacteristics) }
        }

        override fun onCharacteristicWrite(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int
        ) {
            val success = status == BluetoothGatt.GATT_SUCCESS
            Log.d(TAG, "Write result: $success")
            handler.post { onBitWritten?.invoke(success) }
        }
    }
}
