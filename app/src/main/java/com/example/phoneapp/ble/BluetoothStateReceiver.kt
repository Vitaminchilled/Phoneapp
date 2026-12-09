package com.example.phoneapp.ble

import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.phoneapp.api.TokenManager

class BluetoothStateReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "BluetoothStateReceiver"
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != BluetoothAdapter.ACTION_STATE_CHANGED) return
        val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
        if (state == BluetoothAdapter.STATE_ON) {
            if (!TokenManager.isInitialized()) {
                TokenManager.init(context)
            }
            val savedMac = TokenManager.getSavedEsp32Mac()
            if (TokenManager.isLoggedIn() && !savedMac.isNullOrBlank()) {
                Log.d(TAG, "Bluetooth turned ON; auto-reconnecting to saved ESP32 $savedMac")
                BleForegroundService.startAndConnect(context, savedMac)
            }
        }
    }
}
