package com.example.phoneapp.ui.artist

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

class ArtistDashboardActivity : AppCompatActivity() {

    private lateinit var bottomNav: BottomNavigationView
    private var pendingBroadcastInviteCode: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_artist_dashboard)

        val mainLayout = findViewById<View>(R.id.mainArtistDashboardLayout)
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

        bottomNav = findViewById(R.id.bottomNavigation)
        if (savedInstanceState == null) {
            loadFragment(BroadcastFragment.newInstance())
        }

        bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_artist_broadcast -> {
                    val code = pendingBroadcastInviteCode
                    pendingBroadcastInviteCode = null
                    loadFragment(BroadcastFragment.newInstance(code))
                }
                R.id.nav_artist_invites -> loadFragment(InviteCodesFragment())
                R.id.nav_artist_analytics -> loadFragment(ArtistAnalyticsFragment())
            }
            true
        }
    }

    fun openBroadcastForGroup(inviteCode: String) {
        if (bottomNav.selectedItemId == R.id.nav_artist_broadcast) {
            loadFragment(BroadcastFragment.newInstance(inviteCode))
        } else {
            pendingBroadcastInviteCode = inviteCode
            bottomNav.selectedItemId = R.id.nav_artist_broadcast
        }
    }

    private fun loadFragment(fragment: Fragment) {
        supportFragmentManager.beginTransaction()
            .setCustomAnimations(R.anim.blink_fade_slide_in, R.anim.blink_fade_slide_out)
            .replace(R.id.fragmentContainer, fragment)
            .commit()
    }
}
