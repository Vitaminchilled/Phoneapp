package com.example.phoneapp.ui.login

import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import com.example.phoneapp.R
import com.example.phoneapp.api.ApiClient
import com.example.phoneapp.api.ForgotPasswordRequest
import com.example.phoneapp.api.LoginRequest
import com.example.phoneapp.api.ResetPasswordRequest
import com.example.phoneapp.api.TokenManager
import com.example.phoneapp.ui.UiAnimations
import com.example.phoneapp.ui.admin.AdminDashboardActivity
import com.example.phoneapp.ui.artist.ArtistDashboardActivity
import com.example.phoneapp.ui.fan.FanDashboardActivity
import kotlinx.coroutines.launch

class LoginActivity : AppCompatActivity() {

    private lateinit var etEmail: EditText
    private lateinit var etPassword: EditText
    private lateinit var btnLogin: Button
    private lateinit var btnCreateAccount: Button
    private lateinit var btnForgotPassword: Button
    private lateinit var progressBar: ProgressBar
    private lateinit var tvError: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_login)

        WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightStatusBars = false

        val mainLayout = findViewById<View>(R.id.mainLoginLayout)
        val contentContainer = findViewById<View>(R.id.loginContentContainer)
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
        // If already logged in, skip login screen
        if (TokenManager.isLoggedIn()) {
            navigateToDashboard(TokenManager.getRole() ?: "FAN")
            return
        }

        bindViews()
        setupButtons()
        mainLayout?.let { UiAnimations.enhanceScreen(it) }
    }

    private fun bindViews() {
        etEmail = findViewById(R.id.etEmail)
        etPassword = findViewById(R.id.etPassword)
        btnLogin = findViewById(R.id.btnLogin)
        btnCreateAccount = findViewById(R.id.btnCreateAccount)
        btnForgotPassword = findViewById(R.id.btnForgotPassword)
        progressBar = findViewById(R.id.progressBar)
        tvError = findViewById(R.id.tvError)

        // Pre-fill mock credentials to make testing easier
        etEmail.setText("fan@mock.com")
        etPassword.setText("password")
    }

    private fun setupButtons() {
        btnLogin.setOnClickListener {
            val email = etEmail.text.toString().trim()
            val password = etPassword.text.toString().trim()

            if (email.isEmpty() || password.isEmpty()) {
                showError("Please fill in all fields")
                return@setOnClickListener
            }

            login(email, password)
        }

        btnCreateAccount.setOnClickListener {
            startActivity(Intent(this, RegisterActivity::class.java))
        }

        btnForgotPassword.setOnClickListener {
            showForgotPasswordDialog()
        }

        findViewById<Button?>(R.id.btnDemoFan)?.setOnClickListener { btn ->
            UiAnimations.animatePulseTap(btn)
            fillDemoCredentials("fan@mock.com")
        }
        findViewById<Button?>(R.id.btnDemoArtist)?.setOnClickListener { btn ->
            UiAnimations.animatePulseTap(btn)
            fillDemoCredentials("artist@mock.com")
        }
        findViewById<Button?>(R.id.btnDemoAdmin)?.setOnClickListener { btn ->
            UiAnimations.animatePulseTap(btn)
            fillDemoCredentials("admin@mock.com")
        }
    }

    private fun fillDemoCredentials(email: String) {
        etEmail.setText(email)
        etPassword.setText("password")
        tvError.visibility = View.GONE
        UiAnimations.animatePulseTap(etEmail)
    }

    private fun login(email: String, password: String) {
        // --- MOCK LOGINS FOR TESTING ALL 3 ROLES ---
        if (password == "password") {
            when (email) {
                "fan@mock.com" -> {
                    TokenManager.saveToken("mock_token_123")
                    TokenManager.saveUserId(1)
                    TokenManager.saveRole("FAN")
                    navigateToDashboard("FAN")
                    return
                }
                "artist@mock.com" -> {
                    TokenManager.saveToken("mock_artist_token_123")
                    TokenManager.saveUserId(2)
                    TokenManager.saveRole("ARTIST")
                    navigateToDashboard("ARTIST")
                    return
                }
                "admin@mock.com" -> {
                    TokenManager.saveToken("mock_admin_token_123")
                    TokenManager.saveUserId(3)
                    TokenManager.saveRole("ADMIN")
                    navigateToDashboard("ADMIN")
                    return
                }
            }
        }
        // -------------------------------------------

        lifecycleScope.launch {
            try {
                showLoading(true)
                tvError.visibility = View.GONE
                val response = ApiClient.instance.login(LoginRequest(email, password))

                if (response.isSuccessful && response.body() != null) {
                    val body = response.body()!!
                    TokenManager.saveToken(body.token)
                    TokenManager.saveUserId(body.userId)
                    TokenManager.saveRole(body.role)
                    navigateToDashboard(body.role)
                } else {
                    showError("Invalid email or password")
                }
            } catch (_: Exception) {
                showError("Connection error — please try again")
            } finally {
                showLoading(false)
            }
        }
    }

    private fun showForgotPasswordDialog() {
        val emailInput = EditText(this).apply {
            hint = "Account email"
            inputType = InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
            setText(etEmail.text.toString().trim())
        }
        AlertDialog.Builder(this)
            .setTitle("Reset Password")
            .setMessage("Enter your email to request a password reset code.")
            .setView(emailInput)
            .setPositiveButton("Send Code") { _, _ ->
                val email = emailInput.text.toString().trim()
                if (email.isNotEmpty()) {
                    requestPasswordReset(email)
                }
            }
            .setNeutralButton("Have a Code?") { _, _ ->
                showConfirmResetDialog(emailInput.text.toString().trim())
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun requestPasswordReset(email: String) {
        lifecycleScope.launch {
            try {
                showLoading(true)
                val response = ApiClient.instance.requestPasswordReset(ForgotPasswordRequest(email))
                if (response.isSuccessful) {
                    Toast.makeText(
                        this@LoginActivity,
                        response.body()?.message ?: "Reset code sent to $email",
                        Toast.LENGTH_LONG,
                    ).show()
                    showConfirmResetDialog(email)
                } else {
                    showError("Could not send reset code")
                }
            } catch (_: Exception) {
                showError("Connection error — please try again")
            } finally {
                showLoading(false)
            }
        }
    }

    private fun showConfirmResetDialog(prefillEmail: String) {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 8)
        }
        val etResetEmail = EditText(this).apply {
            hint = "Email"
            inputType = InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
            setText(prefillEmail)
        }
        val etResetCode = EditText(this).apply {
            hint = "Reset code"
        }
        val etNewPassword = EditText(this).apply {
            hint = "New password (min 6 chars)"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        container.addView(etResetEmail)
        container.addView(etResetCode)
        container.addView(etNewPassword)

        AlertDialog.Builder(this)
            .setTitle("Set New Password")
            .setView(container)
            .setPositiveButton("Update Password") { _, _ ->
                val email = etResetEmail.text.toString().trim()
                val code = etResetCode.text.toString().trim()
                val newPass = etNewPassword.text.toString()
                if (email.isNotEmpty() && code.isNotEmpty() && newPass.length >= 6) {
                    confirmPasswordReset(email, code, newPass)
                } else {
                    showError("Enter email, reset code, and a password of at least 6 characters")
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun confirmPasswordReset(email: String, code: String, newPassword: String) {
        lifecycleScope.launch {
            try {
                showLoading(true)
                val response = ApiClient.instance.resetPassword(
                    ResetPasswordRequest(email, code, newPassword),
                )
                if (response.isSuccessful) {
                    Toast.makeText(
                        this@LoginActivity,
                        response.body()?.message ?: "Password updated — please log in",
                        Toast.LENGTH_LONG,
                    ).show()
                } else {
                    showError("Invalid or expired reset code")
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
        btnLogin.isEnabled = !show
    }

    private fun showError(message: String) {
        tvError.text = message
        tvError.visibility = View.VISIBLE
        UiAnimations.animateErrorShake(tvError)
    }
}
