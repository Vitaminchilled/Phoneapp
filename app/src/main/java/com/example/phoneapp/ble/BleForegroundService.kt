package com.example.phoneapp.ble

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.phoneapp.R
import com.example.phoneapp.api.TokenManager
import com.example.phoneapp.ui.fan.FanDashboardActivity

/**
 * Keeps a persistent GATT connection to ESP32_Command_Node alive while the app
 * is minimized or the screen is off, and provides a shared BleManager instance.
 */
class BleForegroundService : Service() {

    companion object {
        const val CHANNEL_ID = "esp32_ble_channel"
        const val NOTIFICATION_ID = 1001
        const val ACTION_CONNECT_SAVED = "com.example.phoneapp.action.CONNECT_SAVED"
        const val ACTION_WRITE_COMMAND = "com.example.phoneapp.action.WRITE_COMMAND"
        const val ACTION_DISCONNECT = "com.example.phoneapp.action.DISCONNECT"
        const val EXTRA_MAC_ADDRESS = "extra_mac_address"
        const val EXTRA_COMMAND_BYTE = "extra_command_byte"

        @SuppressLint("StaticFieldLeak")
        @Volatile
        private var sharedBleManager: BleManager? = null

        fun getOrCreateBleManager(context: Context): BleManager =
            sharedBleManager ?: synchronized(this) {
                sharedBleManager ?: BleManager(context.applicationContext).apply {
                    autoSelectFirstWritable = true
                }.also { sharedBleManager = it }
            }

        internal fun setBleManagerForTesting(manager: BleManager?) {
            synchronized(this) {
                sharedBleManager = manager
            }
        }

        fun hasConnectedDevicePermission(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
            val hasConnect = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_CONNECT,
            ) == PackageManager.PERMISSION_GRANTED
            val hasScan = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_SCAN,
            ) == PackageManager.PERMISSION_GRANTED
            return hasConnect || hasScan
        }

        fun startAndConnect(context: Context, macAddress: String? = null) {
            if (!hasConnectedDevicePermission(context)) {
                Log.w("BleForegroundService", "Skipping connectedDevice FGS start until Bluetooth runtime permissions are granted")
                return
            }
            val intent = Intent(context, BleForegroundService::class.java).apply {
                action = ACTION_CONNECT_SAVED
                if (!macAddress.isNullOrBlank()) {
                    putExtra(EXTRA_MAC_ADDRESS, macAddress)
                }
            }
            try {
                ContextCompat.startForegroundService(context, intent)
            } catch (_: Exception) {
                // On restricted background launches, fall back to direct connect on shared manager
                val mac = macAddress ?: TokenManager.getSavedEsp32Mac()
                if (!mac.isNullOrBlank()) {
                    getOrCreateBleManager(context).connectToSavedMac(mac)
                }
            }
        }

        fun writeLedCommand(context: Context, command: Byte) {
            val manager = getOrCreateBleManager(context)
            manager.queueWrite(command)
        }

        fun stopAndDisconnect(context: Context) {
            sharedBleManager?.disconnect()
            context.stopService(Intent(context, BleForegroundService::class.java))
        }
    }

    inner class LocalBinder : Binder() {
        fun getService(): BleForegroundService = this@BleForegroundService
    }

    private val binder = LocalBinder()
    private val bluetoothReceiver = BluetoothStateReceiver()
    private var receiverRegistered = false
    lateinit var bleManager: BleManager
        private set

    override fun onCreate() {
        super.onCreate()
        if (!TokenManager.isInitialized()) {
            TokenManager.init(this)
        }
        createNotificationChannel()
        bleManager = getOrCreateBleManager(this)
        wireStatusCallbacks()

        val filter = IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED)
        ContextCompat.registerReceiver(
            this,
            bluetoothReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        receiverRegistered = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!hasConnectedDevicePermission(this)) {
            Log.w("BleForegroundService", "Missing connectedDevice runtime permission; stopping service cleanly")
            stopSelf()
            return START_NOT_STICKY
        }
        try {
            startForegroundWithNotification("ESP32 service active")
        } catch (e: SecurityException) {
            Log.e("BleForegroundService", "Cannot start connectedDevice foreground service", e)
            stopSelf()
            return START_NOT_STICKY
        }

        when (intent?.action) {
            ACTION_DISCONNECT -> {
                bleManager.disconnect()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_WRITE_COMMAND -> {
                val cmd = intent.getByteExtra(EXTRA_COMMAND_BYTE, BleManager.COMMAND_OFF)
                bleManager.queueWrite(cmd)
            }
            else -> {
                val mac = intent?.getStringExtra(EXTRA_MAC_ADDRESS)
                    ?: TokenManager.getSavedEsp32Mac()
                if (!mac.isNullOrBlank() && !bleManager.isConnected()) {
                    updateNotification("Connecting to $mac...")
                    bleManager.connectToSavedMac(mac)
                }
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onDestroy() {
        super.onDestroy()
        if (receiverRegistered) {
            unregisterReceiver(bluetoothReceiver)
            receiverRegistered = false
        }
        bleManager.onServiceConnected = null
        bleManager.onServiceReconnecting = null
        bleManager.onServiceDisconnected = null
        bleManager.stopHeartbeat()
    }

    private fun wireStatusCallbacks() {
        bleManager.onServiceConnected = {
            bleManager.startHeartbeat()
            updateNotification("Connected to ${TokenManager.getSavedEsp32Name() ?: BleManager.DEFAULT_DEVICE_NAME}")
        }
        bleManager.onServiceReconnecting = { attempt, _ ->
            updateNotification("Reconnecting to ESP32 (attempt $attempt)...")
        }
        bleManager.onServiceDisconnected = {
            bleManager.stopHeartbeat()
            updateNotification("ESP32 disconnected — waiting to reconnect")
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "ESP32 BLE Connection",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Keeps the BLE connection to ESP32_Command_Node active in the background"
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(statusText: String): Notification {
        val launchIntent = Intent(this, FanDashboardActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(BleManager.DEFAULT_DEVICE_NAME)
            .setContentText(statusText)
            .setOngoing(true)
            .setContentIntent(pendingIntent)
            .build()
    }

    private fun startForegroundWithNotification(statusText: String) {
        val notification = buildNotification(statusText)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotification(statusText: String) {
        val nm = getSystemService(NotificationManager::class.java)
        nm?.notify(NOTIFICATION_ID, buildNotification(statusText))
    }
}
