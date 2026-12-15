package com.example.phoneapp.ui.admin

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
import com.example.phoneapp.ui.UiAnimations
import com.example.phoneapp.ui.login.LoginActivity
import com.google.android.material.bottomnavigation.BottomNavigationView

class AdminDashboardActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_admin_dashboard)

        val mainLayout = findViewById<View>(R.id.mainAdminDashboardLayout)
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

        val btnLogout = findViewById<Button>(R.id.btnLogout)
        UiAnimations.attachButtonBounce(btnLogout)
        findViewById<View?>(R.id.headerLayout)?.let { UiAnimations.enhanceScreen(it, animateEntrance = false) }
        btnLogout.setOnClickListener {
            TokenManager.clear()
            val intent = Intent(this, LoginActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }
            startActivity(intent)
            finish()
        }

        val bottomNav = findViewById<BottomNavigationView>(R.id.bottomNavigation)
        if (savedInstanceState == null) {
            loadFragment(ArtistVerificationFragment())
        }

        bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_admin_verify -> loadFragment(ArtistVerificationFragment())
                R.id.nav_admin_moderation -> loadFragment(ModerationFragment())
                R.id.nav_admin_telemetry -> loadFragment(BleTelemetryFragment())
            }
            true
        }
    }

    private fun loadFragment(fragment: Fragment) {
        supportFragmentManager.beginTransaction()
            .setCustomAnimations(R.anim.blink_fade_slide_in, R.anim.blink_fade_slide_out)
            .replace(R.id.fragmentContainer, fragment)
            .commit()
    }
}
