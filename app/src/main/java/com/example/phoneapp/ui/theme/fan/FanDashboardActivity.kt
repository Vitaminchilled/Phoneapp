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
import com.example.phoneapp.R
import com.example.phoneapp.api.TokenManager
import com.example.phoneapp.ble.BleManager
import com.example.phoneapp.ui.theme.login.LoginActivity
import com.google.android.material.bottomnavigation.BottomNavigationView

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
                    initialBottom + systemBars.bottom
                )
                insets
            }
        }

        TokenManager.init(this)
        bleManager = BleManager(this)

        val bottomNav = findViewById<BottomNavigationView>(R.id.bottomNavigation)
        val btnLogout = findViewById<Button>(R.id.btnLogout)

        btnLogout.setOnClickListener {
            TokenManager.clear()
            val intent = Intent(this, LoginActivity::class.java)
            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            startActivity(intent)
            finish()
        }

        // Load notifications by default
        loadFragment(NotificationsFragment())

        bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_notifications -> loadFragment(NotificationsFragment())
                R.id.nav_esp32        -> loadFragment(Esp32Fragment())
                R.id.nav_subscriptions -> loadFragment(SubscriptionsFragment())
            }
            true
        }
    }

    private fun loadFragment(fragment: Fragment) {
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragmentContainer, fragment)
            .commit()
    }

    override fun onDestroy() {
        super.onDestroy()
        bleManager.disconnect()
    }
}
