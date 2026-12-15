package com.example.phoneapp.ui.fan

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.phoneapp.R
import com.example.phoneapp.api.ApiClient
import com.example.phoneapp.api.TokenManager
import com.example.phoneapp.ble.BleForegroundService
import com.example.phoneapp.ble.BleManager
import com.example.phoneapp.sync.NotificationSyncScheduler
import com.example.phoneapp.ui.UiAnimations
import com.example.phoneapp.ui.login.LoginActivity
import com.google.android.material.bottomnavigation.BottomNavigationView
import kotlinx.coroutines.launch

@SuppressLint("MissingPermission")
class FanDashboardActivity : AppCompatActivity() {

    lateinit var bleManager: BleManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_fan_dashboard)

        val mainLayout = findViewById<View>(R.id.mainDashboardLayout)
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
                    initialBottom + systemBars.bottom,
                )
                insets
            }
        }

        TokenManager.init(this)
        bleManager = BleForegroundService.getOrCreateBleManager(this)

        NotificationSyncScheduler.schedule(this)
        autoReconnectSavedEsp32()

        val bottomNav = findViewById<BottomNavigationView>(R.id.bottomNavigation)
        val btnLogout = findViewById<Button>(R.id.btnLogout)
        UiAnimations.attachButtonBounce(btnLogout)
        findViewById<View?>(R.id.headerLayout)?.let { UiAnimations.enhanceScreen(it, animateEntrance = false) }

        btnLogout.setOnClickListener {
            NotificationSyncScheduler.cancel(this)
            BleForegroundService.stopAndDisconnect(this)
            TokenManager.clear()
            val intent = Intent(this, LoginActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }
            startActivity(intent)
            finish()
        }

        // Load notifications by default
        if (savedInstanceState == null) {
            loadFragment(NotificationsFragment())
        }

        bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_notifications -> loadFragment(NotificationsFragment())
                R.id.nav_esp32 -> loadFragment(Esp32Fragment())
                R.id.nav_subscriptions -> loadFragment(SubscriptionsFragment())
            }
            true
        }
    }

    private fun autoReconnectSavedEsp32() {
        val cachedMac = TokenManager.getSavedEsp32Mac()
        if (!cachedMac.isNullOrBlank()) {
            BleForegroundService.startAndConnect(this, cachedMac)
            return
        }

        lifecycleScope.launch {
            try {
                val response = ApiClient.instance.getFanProfile()
                val savedMac = response.body()?.esp32MacAddress
                if (response.isSuccessful && !savedMac.isNullOrBlank()) {
                    TokenManager.saveEsp32(savedMac, response.body()?.bluetoothName)
                    BleForegroundService.startAndConnect(this@FanDashboardActivity, savedMac)
                }
            } catch (_: Exception) {
                // Silent fallback: Esp32Fragment allows manual scanning/pairing
            }
        }
    }

    private fun loadFragment(fragment: Fragment) {
        supportFragmentManager.beginTransaction()
            .setCustomAnimations(R.anim.blink_fade_slide_in, R.anim.blink_fade_slide_out)
            .replace(R.id.fragmentContainer, fragment)
            .commit()
    }
}
