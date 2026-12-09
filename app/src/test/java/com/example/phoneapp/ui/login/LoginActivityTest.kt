package com.example.phoneapp.ui.login

import android.content.Context
import android.os.Looper
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.test.core.app.ApplicationProvider
import com.example.phoneapp.R
import com.example.phoneapp.api.ApiClient
import com.example.phoneapp.api.TokenManager
import com.example.phoneapp.ui.admin.AdminDashboardActivity
import com.example.phoneapp.ui.artist.ArtistDashboardActivity
import com.example.phoneapp.ui.fan.FanDashboardActivity
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlertDialog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LoginActivityTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        TokenManager.init(context)
        TokenManager.clear()

        server = MockWebServer()
        server.start()
        ApiClient.setBaseUrlForTesting(server.url("/").toString())
    }

    @After
    fun tearDown() {
        ApiClient.resetForTesting()
        TokenManager.clear()
        server.shutdown()
    }

    @Test
    fun onCreate_prefillsMockCredentials_andEmptyFieldsShowError() {
        val activity = Robolectric.buildActivity(LoginActivity::class.java).setup().get()
        val etEmail = activity.findViewById<EditText>(R.id.etEmail)
        val etPassword = activity.findViewById<EditText>(R.id.etPassword)
        val btnLogin = activity.findViewById<Button>(R.id.btnLogin)
        val tvError = activity.findViewById<TextView>(R.id.tvError)

        assertEquals("fan@mock.com", etEmail.text.toString())
        assertEquals("password", etPassword.text.toString())

        etEmail.setText("")
        btnLogin.performClick()

        assertEquals(View.VISIBLE, tvError.visibility)
        assertEquals("Please fill in all fields", tvError.text.toString())
    }

    @Test
    fun mockLogins_routeFanArtistAndAdminToDedicatedDashboards() {
        // FAN
        val fanAct = Robolectric.buildActivity(LoginActivity::class.java).setup().get()
        fanAct.findViewById<Button>(R.id.btnLogin).performClick()
        assertEquals(FanDashboardActivity::class.java.name, shadowOf(fanAct).nextStartedActivity.component?.className)
        TokenManager.clear()

        // ARTIST
        val artistAct = Robolectric.buildActivity(LoginActivity::class.java).setup().get()
        artistAct.findViewById<EditText>(R.id.etEmail).setText("artist@mock.com")
        artistAct.findViewById<Button>(R.id.btnLogin).performClick()
        assertEquals(ArtistDashboardActivity::class.java.name, shadowOf(artistAct).nextStartedActivity.component?.className)
        TokenManager.clear()

        // ADMIN
        val adminAct = Robolectric.buildActivity(LoginActivity::class.java).setup().get()
        adminAct.findViewById<EditText>(R.id.etEmail).setText("admin@mock.com")
        adminAct.findViewById<Button>(R.id.btnLogin).performClick()
        assertEquals(AdminDashboardActivity::class.java.name, shadowOf(adminAct).nextStartedActivity.component?.className)
    }

    @Test
    fun apiLogin_success_savesSessionAndNavigatesToRoleDashboard() {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"token":"real-jwt","userId":99,"role":"ARTIST"}"""),
        )

        val activity = Robolectric.buildActivity(LoginActivity::class.java).setup().get()
        activity.findViewById<EditText>(R.id.etEmail).setText("creator@example.com")
        activity.findViewById<EditText>(R.id.etPassword).setText("s3cr3t")
        activity.findViewById<Button>(R.id.btnLogin).performClick()

        awaitUntil { activity.isFinishing }

        assertEquals("real-jwt", TokenManager.getToken())
        assertEquals("ARTIST", TokenManager.getRole())
        val nextIntent = shadowOf(activity).nextStartedActivity
        assertNotNull(nextIntent)
        assertEquals(ArtistDashboardActivity::class.java.name, nextIntent.component?.className)
    }

    @Test
    fun apiLogin_unauthorized_displaysInvalidCredentialsError() {
        server.enqueue(MockResponse().setResponseCode(401))

        val activity = Robolectric.buildActivity(LoginActivity::class.java).setup().get()
        activity.findViewById<EditText>(R.id.etEmail).setText("bad@example.com")
        activity.findViewById<EditText>(R.id.etPassword).setText("wrong")
        activity.findViewById<Button>(R.id.btnLogin).performClick()

        val tvError = activity.findViewById<TextView>(R.id.tvError)
        awaitUntil { tvError.visibility == View.VISIBLE }

        assertEquals("Invalid email or password", tvError.text.toString())
    }

    @Test
    fun createAccountButton_launchesRegisterActivity_andForgotPasswordSendsRequest() {
        val activity = Robolectric.buildActivity(LoginActivity::class.java).setup().get()

        activity.findViewById<Button>(R.id.btnCreateAccount).performClick()
        assertEquals(RegisterActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)

        // Forgot password flow
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"message":"Reset code sent"}"""),
        )
        activity.findViewById<Button>(R.id.btnForgotPassword).performClick()
        shadowOf(Looper.getMainLooper()).idle()

        val dialog = ShadowAlertDialog.getLatestDialog() as AlertDialog
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()

        awaitUntil { server.requestCount == 1 }
        val req = server.takeRequest()
        assertEquals("POST", req.method)
        assertEquals("/auth/forgot-password", req.path)
    }

    @Test
    fun alreadyLoggedIn_skipsLoginAndRedirectsToRoleDashboard() {
        TokenManager.saveToken("existing-token")
        TokenManager.saveRole("ADMIN")

        val activity = Robolectric.buildActivity(LoginActivity::class.java).setup().get()

        val nextIntent = shadowOf(activity).nextStartedActivity
        assertNotNull(nextIntent)
        assertEquals(AdminDashboardActivity::class.java.name, nextIntent.component?.className)
        assertTrue(activity.isFinishing)
    }

    private fun awaitUntil(timeoutMs: Long = 5_000L, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return
            Thread.sleep(25)
        }
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue("Timed out waiting for condition", condition())
    }
}
