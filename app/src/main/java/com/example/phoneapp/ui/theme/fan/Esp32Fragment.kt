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
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.phoneapp.R
import com.example.phoneapp.api.ApiClient
import com.example.phoneapp.api.Esp32UpdateRequest
import com.example.phoneapp.ble.BleManager
import kotlinx.coroutines.launch

@SuppressLint("MissingPermission", "SetTextI18n")
class Esp32Fragment : Fragment() {

    private lateinit var tvStatus: TextView
    private lateinit var tvMac: TextView
    private lateinit var btnScan: Button
    private lateinit var btnSave: Button
    private lateinit var listView: ListView
    private lateinit var progressBar: ProgressBar

    private val deviceListItems = mutableListOf<String>()
    private val deviceMap = mutableMapOf<String, BluetoothDevice>()
    private var selectedDevice: BluetoothDevice? = null
    private lateinit var deviceAdapter: ArrayAdapter<String>

    private lateinit var bleManager: BleManager

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { perms: Map<String, Boolean> ->
        if (perms.values.all { it }) {
            startScan()
        } else {
            Toast.makeText(context, "Bluetooth permissions are required to scan for devices", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val view = inflater.inflate(R.layout.fragment_esp32, container, false)

        tvStatus    = view.findViewById(R.id.tvStatus)
        tvMac       = view.findViewById(R.id.tvMac)
        btnScan     = view.findViewById(R.id.btnScan)
        btnSave     = view.findViewById(R.id.btnSave)
        listView    = view.findViewById(R.id.deviceListView)
        progressBar = view.findViewById(R.id.progressBar)

        bleManager = (activity as FanDashboardActivity).bleManager

        deviceAdapter = ArrayAdapter(
            requireContext(),
            android.R.layout.simple_list_item_single_choice,
            deviceListItems
        )
        listView.adapter = deviceAdapter
        listView.choiceMode = ListView.CHOICE_MODE_SINGLE

        setupBleCallbacks()
        setupButtons()
        loadSavedEsp32()

        return view
    }

    private fun setupBleCallbacks() {
        bleManager.onDeviceFound = { device ->
            activity?.runOnUiThread {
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
            activity?.runOnUiThread {
                val name = try {
                    selectedDevice?.name ?: "Device"
                } catch (e: SecurityException) {
                    "Device"
                }
                tvStatus.text = "Connected to $name"
                tvMac.text = "MAC: ${selectedDevice?.address}"
                btnSave.isEnabled = true
            }
        }
        bleManager.onDisconnected = {
            activity?.runOnUiThread {
                tvStatus.text = "Disconnected"
                btnSave.isEnabled = false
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
            } catch (e: SecurityException) {
                "Device"
            }
            tvStatus.text = "Connecting to $name..."
            bleManager.connect(dev)
        }

        btnSave.setOnClickListener {
            val device = selectedDevice ?: return@setOnClickListener
            val name = try {
                device.name ?: "Unknown"
            } catch (e: SecurityException) {
                "Unknown"
            }
            saveEsp32ToAccount(device.address, name)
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
            ContextCompat.checkSelfPermission(requireContext(), it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) {
            startScan()
        } else {
            permissionLauncher.launch(missing.toTypedArray())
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
        lifecycleScope.launch {
            try {
                val response = ApiClient.instance.getFanProfile()
                if (response.isSuccessful) {
                    val profile = response.body()
                    if (!profile?.esp32MacAddress.isNullOrEmpty()) {
                        tvMac.text = "Saved MAC: ${profile?.esp32MacAddress}"
                        tvStatus.text = "Saved device: ${profile?.bluetoothName}"
                    } else {
                        tvStatus.text = "No ESP32 saved yet — scan to find yours"
                    }
                }
            } catch (e: Exception) {
                tvStatus.text = "Could not load saved device"
            }
        }
    }

    private fun saveEsp32ToAccount(mac: String, name: String) {
        lifecycleScope.launch {
            try {
                progressBar.visibility = View.VISIBLE
                val response = ApiClient.instance.updateEsp32(
                    Esp32UpdateRequest(mac, name)
                )
                if (response.isSuccessful) {
                    Toast.makeText(context, "ESP32 saved to your account!", Toast.LENGTH_SHORT).show()
                    tvMac.text = "Saved MAC: $mac"
                } else {
                    Toast.makeText(context, "Failed to save", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Toast.makeText(context, "Connection error", Toast.LENGTH_SHORT).show()
            } finally {
                progressBar.visibility = View.GONE
            }
        }
    }
}
