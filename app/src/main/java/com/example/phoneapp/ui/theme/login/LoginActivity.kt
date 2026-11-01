package com.example.phoneapp.ui.theme.login

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.phoneapp.R
import com.example.phoneapp.api.ApiClient
import com.example.phoneapp.api.LoginRequest
import com.example.phoneapp.api.TokenManager
import com.example.phoneapp.ui.fan.FanDashboardActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import kotlinx.coroutines.launch

class LoginActivity : AppCompatActivity() {

    private lateinit var etEmail: EditText
    private lateinit var etPassword: EditText
    private lateinit var btnLogin: Button
    private lateinit var progressBar: ProgressBar
    private lateinit var tvError: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_login)

        val mainLayout = findViewById<View>(R.id.mainLoginLayout)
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
        // If already logged in, skip login screen
        if (TokenManager.isLoggedIn()) {
            navigateToDashboard(TokenManager.getRole() ?: "FAN")
            return
        }

        bindViews()
        setupButtons()
    }

    private fun bindViews() {
        etEmail      = findViewById(R.id.etEmail)
        etPassword   = findViewById(R.id.etPassword)
        btnLogin     = findViewById(R.id.btnLogin)
        progressBar  = findViewById(R.id.progressBar)
        tvError      = findViewById(R.id.tvError)

        // Pre-fill mock credentials to make testing easier
        etEmail.setText("fan@mock.com")
        etPassword.setText("password")
    }

    private fun setupButtons() {
        btnLogin.setOnClickListener {
            val email    = etEmail.text.toString().trim()
            val password = etPassword.text.toString().trim()

            if (email.isEmpty() || password.isEmpty()) {
                tvError.text = "Please fill in all fields"
                tvError.visibility = View.VISIBLE
                return@setOnClickListener
            }

            login(email, password)
        }
    }

    private fun login(email: String, password: String) {
        // --- MOCK LOGIN FOR TESTING ---
        if (email == "fan@mock.com" && password == "password") {
            TokenManager.saveToken("mock_token_123")
            TokenManager.saveUserId(1) // Mock user ID (Int)
            TokenManager.saveRole("FAN")
            navigateToDashboard("FAN")
            return
        }
        // ------------------------------

        lifecycleScope.launch {
            try {
                showLoading(true)
                val response = ApiClient.instance.login(LoginRequest(email, password))

                if (response.isSuccessful) {
                    val body = response.body()!!
                    TokenManager.saveToken(body.token)
                    TokenManager.saveUserId(body.userId)
                    TokenManager.saveRole(body.role)
                    navigateToDashboard(body.role)
                } else {
                    showError("Invalid email or password")
                }
            } catch (e: Exception) {
                showError("Connection error — please try again")
            } finally {
                showLoading(false)
            }
        }
    }

    private fun navigateToDashboard(role: String) {
        val intent = when (role) {
            "FAN"    -> Intent(this, FanDashboardActivity::class.java)
            "ARTIST" -> Intent(this, FanDashboardActivity::class.java) // replace with ArtistDashboardActivity later
            "ADMIN"  -> Intent(this, FanDashboardActivity::class.java) // replace with AdminDashboardActivity later
            else     -> Intent(this, FanDashboardActivity::class.java)
        }
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        startActivity(intent)
        finish()
    }

    private fun showLoading(show: Boolean) {
        progressBar.visibility = if (show) View.VISIBLE else View.GONE
        btnLogin.isEnabled = !show
    }

    private fun showError(message: String) {
        tvError.text = message
        tvError.visibility = View.VISIBLE
    }
}