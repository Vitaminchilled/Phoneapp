package com.example.phoneapp.ui.fan

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.ListView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.phoneapp.R
import com.example.phoneapp.api.ApiClient
import com.example.phoneapp.api.Esp32UpdateRequest
import com.example.phoneapp.api.TokenManager
import com.example.phoneapp.ble.BleForegroundService
import com.example.phoneapp.ble.BleManager
import com.example.phoneapp.ui.UiAnimations
import kotlinx.coroutines.launch

@SuppressLint("MissingPermission", "SetTextI18n")
class Esp32Fragment : Fragment() {

    private lateinit var tvStatus: TextView
    private lateinit var tvMac: TextView
    private lateinit var btnScan: Button
    private lateinit var btnSave: Button
    private lateinit var btnForget: Button
    private lateinit var btnLedBlink: Button
    private lateinit var btnLedSolidOn: Button
    private lateinit var btnLedOff: Button
    private lateinit var btnHeartbeat: Button
    private lateinit var listView: ListView
    private lateinit var progressBar: ProgressBar

    private val deviceListItems = mutableListOf<String>()
    private val deviceMap = mutableMapOf<String, BluetoothDevice>()
    private var selectedDevice: BluetoothDevice? = null
    private lateinit var deviceAdapter: ArrayAdapter<String>

    private lateinit var bleManager: BleManager

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { perms: Map<String, Boolean> ->
        if (perms.values.all { it }) {
            startScan()
        } else {
            Toast.makeText(context, "Bluetooth permissions are required to scan for devices", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val view = inflater.inflate(R.layout.fragment_esp32, container, false)

        tvStatus = view.findViewById(R.id.tvStatus)
        tvMac = view.findViewById(R.id.tvMac)
        btnScan = view.findViewById(R.id.btnScan)
        btnSave = view.findViewById(R.id.btnSave)
        btnForget = view.findViewById(R.id.btnForget)
        btnLedBlink = view.findViewById(R.id.btnLedBlink)
        btnLedSolidOn = view.findViewById(R.id.btnLedSolidOn)
        btnLedOff = view.findViewById(R.id.btnLedOff)
        btnHeartbeat = view.findViewById(R.id.btnHeartbeat)
        listView = view.findViewById(R.id.deviceListView)
        progressBar = view.findViewById(R.id.progressBar)

        bleManager = (activity as FanDashboardActivity).bleManager

        deviceAdapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_list_item_single_choice,
            deviceListItems,
        )
        listView.adapter = deviceAdapter
        listView.choiceMode = ListView.CHOICE_MODE_SINGLE

        setupBleCallbacks()
        setupButtons()
        loadSavedEsp32()
        UiAnimations.enhanceScreen(view)

        return view
    }

    private fun setupBleCallbacks() {
        bleManager.onDeviceFound = { device ->
            activity?.runOnUiThread {
                val name = try {
                    device.name ?: "Unknown"
                } catch (_: SecurityException) {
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
            activity?.runOnUiThread {
                val name = try {
                    selectedDevice?.name ?: TokenManager.getSavedEsp32Name() ?: "Device"
                } catch (_: SecurityException) {
                    "Device"
                }
                tvStatus.text = "Connected to $name — discovering characteristics..."
                val address = selectedDevice?.address ?: TokenManager.getSavedEsp32Mac()
                if (!address.isNullOrEmpty()) {
                    tvMac.text = "MAC: $address"
                }
                btnSave.isEnabled = selectedDevice != null
                setHardwareControlsEnabled(true)
            }
        }
        bleManager.onServicesDiscovered = { pairs ->
            val first = pairs.firstOrNull()
            if (first != null) {
                bleManager.selectCharacteristic(first.first, first.second)
            }
            activity?.runOnUiThread {
                tvStatus.text = if (first != null) {
                    val name = try {
                        selectedDevice?.name ?: TokenManager.getSavedEsp32Name() ?: "Device"
                    } catch (_: SecurityException) {
                        "Device"
                    }
                    "Connected to $name"
                } else {
                    "Connected, but no writable characteristic found"
                }
            }
        }
        bleManager.onReconnecting = { attempt, delayMs ->
            activity?.runOnUiThread {
                tvStatus.text = "Reconnecting (attempt $attempt, retry in ${delayMs / 1000}s)..."
            }
        }
        bleManager.onDisconnected = {
            activity?.runOnUiThread {
                tvStatus.text = "Disconnected"
                btnSave.isEnabled = false
                setHardwareControlsEnabled(false)
            }
        }
    }

    private fun setupButtons() {
        btnScan.setOnClickListener {
            checkPermissionsAndScan()
        }

        listView.setOnItemClickListener { _, _, pos, _ ->
            val mac = deviceListItems[pos].substringAfterLast(" | ")
            selectedDevice = deviceMap[mac]
            val dev = selectedDevice ?: return@setOnItemClickListener
            val name = try {
                dev.name ?: "Device"
            } catch (_: SecurityException) {
                "Device"
            }
            tvStatus.text = "Connecting to $name..."
            bleManager.connect(dev)
        }

        btnSave.setOnClickListener {
            val device = selectedDevice ?: return@setOnClickListener
            val name = try {
                device.name ?: BleManager.DEFAULT_DEVICE_NAME
            } catch (_: SecurityException) {
                BleManager.DEFAULT_DEVICE_NAME
            }
            saveEsp32ToAccount(device.address, name)
        }

        btnForget.setOnClickListener {
            AlertDialog.Builder(requireContext())
                .setTitle("Forget ESP32")
                .setMessage("Unpair and remove this ESP32 device from your account?")
                .setPositiveButton("Forget") { _, _ ->
                    forgetSavedEsp32()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }

        btnLedBlink.setOnClickListener {
            bleManager.setLedBlink()
            Toast.makeText(context, "Sent BLINK (1)", Toast.LENGTH_SHORT).show()
        }
        btnLedSolidOn.setOnClickListener {
            bleManager.setLedSolidOn()
            Toast.makeText(context, "Sent SOLID ON (2)", Toast.LENGTH_SHORT).show()
        }
        btnLedOff.setOnClickListener {
            bleManager.setLedOff()
            Toast.makeText(context, "Sent OFF (0)", Toast.LENGTH_SHORT).show()
        }
        btnHeartbeat.setOnClickListener {
            bleManager.sendHeartbeat()
            Toast.makeText(context, "Sent HEARTBEAT (H)", Toast.LENGTH_SHORT).show()
        }
    }

    private fun setHardwareControlsEnabled(enabled: Boolean) {
        btnLedBlink.isEnabled = enabled
        btnLedSolidOn.isEnabled = enabled
        btnLedOff.isEnabled = enabled
        btnHeartbeat.isEnabled = enabled
    }

    private fun checkPermissionsAndScan() {
        val needed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION,
            )
        } else {
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION,
            )
        }
        val missing = needed.filter {
            ContextCompat.checkSelfPermission(requireContext(), it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) {
            startScan()
        } else {
            AlertDialog.Builder(requireContext())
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

    private fun loadSavedEsp32() {
        val cachedMac = TokenManager.getSavedEsp32Mac()
        if (!cachedMac.isNullOrEmpty()) {
            tvMac.text = "Saved MAC: $cachedMac"
            btnForget.isEnabled = true
        }

        lifecycleScope.launch {
            try {
                val response = ApiClient.instance.getFanProfile()
                if (response.isSuccessful) {
                    val profile = response.body()
                    val savedMac = profile?.esp32MacAddress
                    if (!savedMac.isNullOrEmpty()) {
                        TokenManager.saveEsp32(savedMac, profile.bluetoothName)
                        tvMac.text = "Saved MAC: $savedMac"
                        tvStatus.text = "Saved device: ${profile.bluetoothName} — auto-reconnecting..."
                        btnForget.isEnabled = true
                        if (!bleManager.isConnected()) {
                            bleManager.connectToSavedMac(savedMac)
                        }
                    } else {
                        tvStatus.text = "No ESP32 saved yet — scan to find yours"
                        btnForget.isEnabled = false
                    }
                }
            } catch (_: Exception) {
                tvStatus.text = "Could not load saved device"
            }
        }
    }

    private fun saveEsp32ToAccount(mac: String, name: String) {
        lifecycleScope.launch {
            try {
                progressBar.visibility = View.VISIBLE
                val response = ApiClient.instance.updateEsp32(
                    Esp32UpdateRequest(mac, name),
                )
                if (response.isSuccessful) {
                    TokenManager.saveEsp32(mac, name)
                    BleForegroundService.startAndConnect(requireContext(), mac)
                    Toast.makeText(context, "ESP32 saved to your account!", Toast.LENGTH_SHORT).show()
                    tvMac.text = "Saved MAC: $mac"
                    btnForget.isEnabled = true
                } else {
                    Toast.makeText(context, "Failed to save", Toast.LENGTH_SHORT).show()
                }
            } catch (_: Exception) {
                Toast.makeText(context, "Connection error", Toast.LENGTH_SHORT).show()
            } finally {
                progressBar.visibility = View.GONE
            }
        }
    }

    private fun forgetSavedEsp32() {
        lifecycleScope.launch {
            try {
                progressBar.visibility = View.VISIBLE
                val response = ApiClient.instance.forgetEsp32()
                if (response.isSuccessful) {
                    bleManager.disconnect()
                    TokenManager.clearSavedEsp32()
                    context?.let { BleForegroundService.stopAndDisconnect(it) }
                    selectedDevice = null
                    tvMac.text = ""
                    tvStatus.text = "ESP32 forgotten — scan to pair a new device"
                    btnSave.isEnabled = false
                    btnForget.isEnabled = false
                    setHardwareControlsEnabled(false)
                    Toast.makeText(context, "ESP32 removed from your account", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "Failed to forget ESP32", Toast.LENGTH_SHORT).show()
                }
            } catch (_: Exception) {
                Toast.makeText(context, "Connection error", Toast.LENGTH_SHORT).show()
            } finally {
                progressBar.visibility = View.GONE
            }
        }
    }
}
