package com.example.phoneapp.ui.login

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.RadioGroup
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.example.phoneapp.R
import com.example.phoneapp.api.ApiClient
import com.example.phoneapp.api.RegisterRequest
import com.example.phoneapp.api.TokenManager
import com.example.phoneapp.ui.UiAnimations
import com.example.phoneapp.ui.admin.AdminDashboardActivity
import com.example.phoneapp.ui.artist.ArtistDashboardActivity
import com.example.phoneapp.ui.fan.FanDashboardActivity
import kotlinx.coroutines.launch

class RegisterActivity : AppCompatActivity() {

    private lateinit var etUsername: EditText
    private lateinit var etEmail: EditText
    private lateinit var etPassword: EditText
    private lateinit var etConfirmPassword: EditText
    private lateinit var rgRole: RadioGroup
    private lateinit var btnRegister: Button
    private lateinit var btnBackToLogin: Button
    private lateinit var progressBar: ProgressBar
    private lateinit var tvError: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_register)

        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = false

        val mainLayout = findViewById<View>(R.id.mainRegisterLayout)
        val contentContainer = findViewById<View>(R.id.registerContentContainer)
        if (mainLayout != null) {
            val initialLeft = mainLayout.paddingLeft
            val initialRight = mainLayout.paddingRight
            val initialBottom = mainLayout.paddingBottom
            val initialContentTop = contentContainer?.paddingTop ?: mainLayout.paddingTop

            ViewCompat.setOnApplyWindowInsetsListener(mainLayout) { v, insets ->
                val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
                v.setPadding(
                    initialLeft + systemBars.left,
                    v.paddingTop,
                    initialRight + systemBars.right,
                    initialBottom + systemBars.bottom,
                )
                contentContainer?.setPadding(
                    contentContainer.paddingLeft,
                    initialContentTop + systemBars.top,
                    contentContainer.paddingRight,
                    contentContainer.paddingBottom,
                )
                insets
            }
        }

        TokenManager.init(this)
        bindViews()
        setupButtons()
        mainLayout?.let { UiAnimations.enhanceScreen(it) }
    }

    private fun bindViews() {
        etUsername = findViewById(R.id.etUsername)
        etEmail = findViewById(R.id.etEmail)
        etPassword = findViewById(R.id.etPassword)
        etConfirmPassword = findViewById(R.id.etConfirmPassword)
        rgRole = findViewById(R.id.rgRole)
        btnRegister = findViewById(R.id.btnRegister)
        btnBackToLogin = findViewById(R.id.btnBackToLogin)
        progressBar = findViewById(R.id.progressBar)
        tvError = findViewById(R.id.tvError)
    }

    private fun setupButtons() {
        btnBackToLogin.setOnClickListener { finish() }

        btnRegister.setOnClickListener {
            val username = etUsername.text.toString().trim()
            val email = etEmail.text.toString().trim()
            val password = etPassword.text.toString()
            val confirm = etConfirmPassword.text.toString()
            val role = if (rgRole.checkedRadioButtonId == R.id.rbArtist) "ARTIST" else "FAN"

            when {
                username.isEmpty() || email.isEmpty() || password.isEmpty() -> {
                    showError("Please fill in all fields")
                    return@setOnClickListener
                }
                password.length < 6 -> {
                    showError("Password must be at least 6 characters")
                    return@setOnClickListener
                }
                password != confirm -> {
                    showError("Passwords do not match")
                    return@setOnClickListener
                }
            }

            register(username, email, password, role)
        }
    }

    private fun register(username: String, email: String, password: String, role: String) {
        lifecycleScope.launch {
            try {
                showLoading(true)
                tvError.visibility = View.GONE
                val response = ApiClient.instance.register(
                    RegisterRequest(
                        username = username,
                        email = email,
                        password = password,
                        role = role,
                    ),
                )
                if (response.isSuccessful && response.body() != null) {
                    val body = response.body()!!
                    TokenManager.saveToken(body.token)
                    TokenManager.saveUserId(body.userId)
                    TokenManager.saveRole(body.role)
                    navigateToDashboard(body.role)
                } else {
                    showError("Registration failed — email may already be in use")
                }
            } catch (_: Exception) {
                showError("Connection error — please try again")
            } finally {
                showLoading(false)
            }
        }
    }

    private fun navigateToDashboard(role: String) {
        val target = when (role.uppercase()) {
            "ARTIST" -> ArtistDashboardActivity::class.java
            "ADMIN" -> AdminDashboardActivity::class.java
            else -> FanDashboardActivity::class.java
        }
        val intent = Intent(this, target).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        startActivity(intent)
        finish()
    }

    private fun showLoading(show: Boolean) {
        progressBar.visibility = if (show) View.VISIBLE else View.GONE
        btnRegister.isEnabled = !show
    }

    private fun showError(message: String) {
        tvError.text = message
        tvError.visibility = View.VISIBLE
        UiAnimations.animateErrorShake(tvError)
    }
}
