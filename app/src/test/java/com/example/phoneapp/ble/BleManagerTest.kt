package com.example.phoneapp.ble

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.Context
import android.os.Looper
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import java.time.Duration
import java.util.UUID
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BleManagerTest {

    private lateinit var context: Context
    private lateinit var bluetoothManager: BluetoothManager
    private lateinit var bluetoothAdapter: BluetoothAdapter
    private lateinit var bleScanner: BluetoothLeScanner
    private lateinit var bleManager: BleManager

    @Before
    fun setUp() {
        context = mockk(relaxed = true)
        bluetoothManager = mockk(relaxed = true)
        bluetoothAdapter = mockk(relaxed = true)
        bleScanner = mockk(relaxed = true)

        every { context.applicationContext } returns context
        every { context.getSystemService(Context.BLUETOOTH_SERVICE) } returns bluetoothManager
        every { bluetoothManager.adapter } returns bluetoothAdapter
        every { bluetoothAdapter.bluetoothLeScanner } returns bleScanner

        bleManager = BleManager(context)
    }

    @Test
    fun encodeCommand_andBackoffDelay_matchFirmwareProtocol() {
        assertArrayEquals(byteArrayOf('0'.code.toByte()), BleManager.encodeCommand(BleManager.COMMAND_OFF))
        assertArrayEquals(byteArrayOf('1'.code.toByte()), BleManager.encodeCommand(BleManager.COMMAND_BLINK))
        assertArrayEquals(byteArrayOf('2'.code.toByte()), BleManager.encodeCommand(BleManager.COMMAND_SOLID_ON))
        assertArrayEquals(byteArrayOf('H'.code.toByte()), BleManager.encodeCommand(BleManager.COMMAND_HEARTBEAT))

        assertEquals(2_000L, BleManager.calculateBackoffDelayMs(1))
        assertEquals(4_000L, BleManager.calculateBackoffDelayMs(2))
        assertEquals(8_000L, BleManager.calculateBackoffDelayMs(3))
        assertEquals(16_000L, BleManager.calculateBackoffDelayMs(4))
        assertEquals(30_000L, BleManager.calculateBackoffDelayMs(5))
        assertEquals(30_000L, BleManager.calculateBackoffDelayMs(8))
    }

    @Test
    fun startScan_invokesScannerAndDeliversFoundDevices_andStopScanStopsIt() {
        val callbackSlot = slot<ScanCallback>()
        every { bleScanner.startScan(any(), any(), capture(callbackSlot)) } returns Unit

        val foundDevices = mutableListOf<BluetoothDevice>()
        bleManager.onDeviceFound = { foundDevices.add(it) }

        bleManager.startScan()
        verify(exactly = 1) { bleScanner.startScan(any(), any(), any<ScanCallback>()) }

        // Calling startScan again while scanning is a no-op
        bleManager.startScan()
        verify(exactly = 1) { bleScanner.startScan(any(), any(), any<ScanCallback>()) }

        val device = mockk<BluetoothDevice>(relaxed = true)
        val scanResult = mockk<ScanResult>(relaxed = true)
        every { scanResult.device } returns device

        callbackSlot.captured.onScanResult(0, scanResult)
        assertEquals(listOf(device), foundDevices)

        bleManager.stopScan()
        verify(exactly = 1) { bleScanner.stopScan(callbackSlot.captured) }
    }

    @Test
    fun startScan_whenScannerIsNull_doesNotCrash() {
        every { bluetoothAdapter.bluetoothLeScanner } returns null
        bleManager.startScan()
        bleManager.stopScan()
    }

    @Test
    fun connect_discoverServices_writeAllCommands_retriesOnFailure_andAutoReconnects() {
        val gattCallbackSlot = slot<BluetoothGattCallback>()
        val device = mockk<BluetoothDevice>(relaxed = true)
        val gatt = mockk<BluetoothGatt>(relaxed = true)
        every { device.address } returns "AA:BB:CC:DD:EE:FF"
        every { device.connectGatt(context, false, capture(gattCallbackSlot), BluetoothDevice.TRANSPORT_LE) } returns gatt

        var connectedCount = 0
        var disconnectedCount = 0
        var reconnectAttempt = 0
        var discoveredPairs: List<Pair<String, String>> = emptyList()
        val writeResults = mutableListOf<Boolean>()

        bleManager.onConnected = { connectedCount++ }
        bleManager.onDisconnected = { disconnectedCount++ }
        bleManager.onReconnecting = { attempt, _ -> reconnectAttempt = attempt }
        bleManager.onServicesDiscovered = { discoveredPairs = it }
        bleManager.onBitWritten = { writeResults.add(it) }

        // Queue a solid-on command BEFORE connecting to verify persistent write queue
        bleManager.queueWrite(BleManager.COMMAND_SOLID_ON)
        assertEquals(1, bleManager.pendingWriteCount())

        bleManager.connect(device, enableAutoReconnect = true)

        // Simulate STATE_CONNECTED
        gattCallbackSlot.captured.onConnectionStateChange(
            gatt,
            BluetoothGatt.GATT_SUCCESS,
            BluetoothProfile.STATE_CONNECTED,
        )
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(1, connectedCount)
        assertTrue(bleManager.isConnected())
        verify(exactly = 1) { gatt.discoverServices() }

        val svcUuid = UUID.fromString("0000ffe0-0000-1000-8000-00805f9b34fb")
        val writableCharUuid = UUID.fromString("0000ffe1-0000-1000-8000-00805f9b34fb")
        val readOnlyCharUuid = UUID.fromString("0000ffe2-0000-1000-8000-00805f9b34fb")

        val writableChar = mockk<BluetoothGattCharacteristic>(relaxed = true)
        every { writableChar.uuid } returns writableCharUuid
        every { writableChar.properties } returns BluetoothGattCharacteristic.PROPERTY_WRITE

        val readOnlyChar = mockk<BluetoothGattCharacteristic>(relaxed = true)
        every { readOnlyChar.uuid } returns readOnlyCharUuid
        every { readOnlyChar.properties } returns BluetoothGattCharacteristic.PROPERTY_READ

        val service = mockk<BluetoothGattService>(relaxed = true)
        every { service.uuid } returns svcUuid
        every { service.characteristics } returns listOf(writableChar, readOnlyChar)
        every { gatt.services } returns listOf(service)
        every { gatt.getService(svcUuid) } returns service
        every { service.getCharacteristic(writableCharUuid) } returns writableChar

        val payloads = mutableListOf<ByteArray>()
        every {
            gatt.writeCharacteristic(
                writableChar,
                capture(payloads),
                BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT,
            )
        } returns 0

        gattCallbackSlot.captured.onServicesDiscovered(gatt, BluetoothGatt.GATT_SUCCESS)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(listOf(Pair(svcUuid.toString(), writableCharUuid.toString())), discoveredPairs)

        // Selecting characteristic immediately flushes the queued SOLID_ON ('2') command
        bleManager.selectCharacteristic(svcUuid.toString(), writableCharUuid.toString())
        assertEquals(1, payloads.size)
        assertArrayEquals(byteArrayOf('2'.code.toByte()), payloads[0])

        // Simulate transient write failure -> should automatically retry after WRITE_RETRY_DELAY_MS
        gattCallbackSlot.captured.onCharacteristicWrite(gatt, writableChar, BluetoothGatt.GATT_FAILURE)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(BleManager.WRITE_RETRY_DELAY_MS + 100))
        assertEquals(2, payloads.size)
        assertArrayEquals(byteArrayOf('2'.code.toByte()), payloads[1])

        // Retry succeeds -> triggers onBitWritten(true)
        gattCallbackSlot.captured.onCharacteristicWrite(gatt, writableChar, BluetoothGatt.GATT_SUCCESS)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(listOf(true), writeResults)

        // Write HEARTBEAT ('H') and OFF ('0')
        bleManager.sendHeartbeat()
        gattCallbackSlot.captured.onCharacteristicWrite(gatt, writableChar, BluetoothGatt.GATT_SUCCESS)
        bleManager.setLedOff()
        gattCallbackSlot.captured.onCharacteristicWrite(gatt, writableChar, BluetoothGatt.GATT_SUCCESS)
        shadowOf(Looper.getMainLooper()).idle()
        assertArrayEquals(byteArrayOf('H'.code.toByte()), payloads[2])
        assertArrayEquals(byteArrayOf('0'.code.toByte()), payloads[3])

        // Unexpected disconnect schedules exponential backoff reconnect
        gattCallbackSlot.captured.onConnectionStateChange(
            gatt,
            BluetoothGatt.GATT_SUCCESS,
            BluetoothProfile.STATE_DISCONNECTED,
        )
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(1, disconnectedCount)
        assertEquals(1, reconnectAttempt)
        assertFalse(bleManager.isConnected())

        // Advance time by backoff delay -> triggers reconnect connectGatt
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(BleManager.INITIAL_RECONNECT_DELAY_MS + 100))
        verify(exactly = 2) { device.connectGatt(context, false, any(), BluetoothDevice.TRANSPORT_LE) }

        // Explicit disconnect cancels auto-reconnect and closes GATT
        bleManager.disconnect()
        verify(atLeast = 1) { gatt.disconnect() }
        verify(atLeast = 1) { gatt.close() }
    }

    @Test
    fun connectToSavedMac_connectsViaRemoteDevice() {
        val device = mockk<BluetoothDevice>(relaxed = true)
        every { device.address } returns "11:22:33:44:55:66"
        every { bluetoothAdapter.getRemoteDevice("11:22:33:44:55:66") } returns device

        val started = bleManager.connectToSavedMac("11:22:33:44:55:66")

        assertTrue(started)
        verify(exactly = 1) { device.connectGatt(context, false, any(), BluetoothDevice.TRANSPORT_LE) }
    }
}
