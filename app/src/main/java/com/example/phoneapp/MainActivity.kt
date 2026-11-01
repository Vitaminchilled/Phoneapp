package com.example.phoneapp
import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.example.phoneapp.ble.BleManager

import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

@SuppressLint("MissingPermission", "SetTextI18n")
class MainActivity : AppCompatActivity() {

    private lateinit var bleManager: BleManager

    // Device scan list
    private val deviceListItems = mutableListOf<String>()
    private val deviceMap = mutableMapOf<String, BluetoothDevice>()
    private var selectedDevice: BluetoothDevice? = null

    // Characteristic list (after connecting)
    // Each entry is Pair(serviceUUID, characteristicUUID)
    private val characteristicItems = mutableListOf<String>()
    private val characteristicMap = mutableMapOf<String, Pair<String, String>>()
    private var selectedCharacteristicKey: String? = null

    private lateinit var btnScan: Button
    private lateinit var btnConnect: Button
    private lateinit var btnSendHigh: Button
    private lateinit var btnSendLow: Button
    private lateinit var tvStatus: TextView
    private lateinit var tvCharLabel: TextView
    private lateinit var deviceListView: ListView
    private lateinit var characteristicListView: ListView
    private lateinit var deviceAdapter: ArrayAdapter<String>
    private lateinit var characteristicAdapter: ArrayAdapter<String>

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { perms: Map<String, Boolean> ->
        if (perms.values.all { it }) {
            startScan()
        } else {
            Toast.makeText(this, "Permissions required", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val mainLayout = findViewById<View>(R.id.mainScrollView)
        if (mainLayout != null) {
            val initialLeft = mainLayout.paddingLeft
            val initialTop = mainLayout.paddingTop
            val initialRight = mainLayout.paddingRight
            val initialBottom = mainLayout.paddingBottom

            ViewCompat.setOnApplyWindowInsetsListener(mainLayout) { v, insets ->
                val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
                v.setPadding(
                    initialLeft + systemBars.left,
                    initialTop + systemBars.top,
                    initialRight + systemBars.right,
                    initialBottom + systemBars.bottom
                )
                insets
            }
        }

        bleManager = BleManager(this)
        bindViews()
        setupBleCallbacks()
        setupButtons()
    }

    private fun bindViews() {
        btnScan              = findViewById(R.id.btnScan)
        btnConnect           = findViewById(R.id.btnConnect)
        btnSendHigh          = findViewById(R.id.btnSendHigh)
        btnSendLow           = findViewById(R.id.btnSendLow)
        tvStatus             = findViewById(R.id.tvStatus)
        tvCharLabel          = findViewById(R.id.tvCharLabel)
        deviceListView       = findViewById(R.id.deviceListView)
        characteristicListView = findViewById(R.id.characteristicListView)

        // Device list adapter
        deviceAdapter = ArrayAdapter(
            this,
            android.R.layout.simple_list_item_single_choice,
            deviceListItems
        )
        deviceListView.adapter = deviceAdapter
        deviceListView.choiceMode = ListView.CHOICE_MODE_SINGLE

        deviceListView.setOnItemClickListener { _, _, pos, _ ->
            val mac = deviceListItems[pos].substringAfterLast(" | ")
            selectedDevice = deviceMap[mac]
            tvStatus.text = "Selected: ${deviceListItems[pos]}"
        }

        // Characteristic list adapter
        characteristicAdapter = ArrayAdapter(
            this,
            android.R.layout.simple_list_item_single_choice,
            characteristicItems
        )
        characteristicListView.adapter = characteristicAdapter
        characteristicListView.choiceMode = ListView.CHOICE_MODE_SINGLE

        characteristicListView.setOnItemClickListener { _, _, pos, _ ->
            val key = characteristicItems[pos]
            selectedCharacteristicKey = key
            val pair = characteristicMap[key]
            if (pair != null) {
                bleManager.selectCharacteristic(pair.first, pair.second)
                tvStatus.text = "Characteristic selected"
            }
        }
    }

    private fun setupBleCallbacks() {
        bleManager.onDeviceFound = { device ->
            runOnUiThread {
                val name = try {
                    device.name ?: "Unknown"
                } catch (e: SecurityException) {
                    "Unknown"
                }
                val label = "$name | ${device.address}"
                if (!deviceListItems.contains(label)) {
                    deviceListItems.add(label)
                    deviceMap[device.address] = device
                    deviceAdapter.notifyDataSetChanged()
                }
            }
        }

        bleManager.onConnected = {
            runOnUiThread {
                tvStatus.text = "Connected — discovering characteristics..."
            }
        }

        bleManager.onDisconnected = {
            runOnUiThread {
                tvStatus.text = "Disconnected"
                characteristicItems.clear()
                characteristicMap.clear()
                characteristicAdapter.notifyDataSetChanged()
                tvCharLabel.text = "Writable Characteristics"
            }
        }

        // Fires after connection with all writable characteristics
        bleManager.onServicesDiscovered = { pairs ->
            runOnUiThread {
                characteristicItems.clear()
                characteristicMap.clear()

                for ((serviceUUID, charUUID) in pairs) {
                    // Shorten UUIDs for display
                    val shortChar = charUUID.uppercase().take(8)
                    val shortSvc  = serviceUUID.uppercase().take(8)
                    val label = "Char: $shortChar... | Svc: $shortSvc..."
                    characteristicItems.add(label)
                    characteristicMap[label] = Pair(serviceUUID, charUUID)
                }

                characteristicAdapter.notifyDataSetChanged()
                tvCharLabel.text = "Tap a characteristic to target it (${pairs.size} found)"
                tvStatus.text = "Ready — select a characteristic below"
            }
        }

        bleManager.onBitWritten = { ok ->
            runOnUiThread {
                tvStatus.text = if (ok) "Bit written OK" else "Write failed"
            }
        }
    }

    private fun setupButtons() {
        btnScan.setOnClickListener { checkPermissionsAndScan() }

        btnConnect.setOnClickListener {
            val device = selectedDevice
            if (device != null) {
                tvStatus.text = "Connecting..."
                bleManager.connect(device)
            } else {
                Toast.makeText(this, "Select a device first", Toast.LENGTH_SHORT).show()
            }
        }

        btnSendHigh.setOnClickListener {
            if (selectedCharacteristicKey == null) {
                Toast.makeText(this, "Select a characteristic first", Toast.LENGTH_SHORT).show()
            } else {
                bleManager.writeBit(0x01)
            }
        }

        btnSendLow.setOnClickListener {
            if (selectedCharacteristicKey == null) {
                Toast.makeText(this, "Select a characteristic first", Toast.LENGTH_SHORT).show()
            } else {
                bleManager.writeBit(0x00)
            }
        }
    }

    private fun checkPermissionsAndScan() {
        val needed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        } else {
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        }
        val missing = needed.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) {
            startScan()
        } else {
            // Show explanation before asking again
            android.app.AlertDialog.Builder(this)
                .setTitle("Bluetooth Permission Needed")
                .setMessage("This app needs Nearby Devices and Location permission to scan for BLE devices.")
                .setPositiveButton("Grant") { _, _ ->
                    permissionLauncher.launch(missing.toTypedArray())
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
    }

    private fun startScan() {
        deviceListItems.clear()
        deviceMap.clear()
        deviceAdapter.notifyDataSetChanged()
        tvStatus.text = "Scanning..."
        bleManager.startScan()
    }

    override fun onDestroy() {
        super.onDestroy()
        bleManager.disconnect()
    }
}