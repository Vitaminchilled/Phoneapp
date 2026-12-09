package com.example.phoneapp.ui.login

import android.content.Context
import android.os.Looper
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.RadioButton
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.example.phoneapp.R
import com.example.phoneapp.api.ApiClient
import com.example.phoneapp.api.TokenManager
import com.example.phoneapp.ui.artist.ArtistDashboardActivity
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RegisterActivityTest {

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
    fun register_validatesMismatchAndShortPassword() {
        val activity = Robolectric.buildActivity(RegisterActivity::class.java).setup().get()
        activity.findViewById<EditText>(R.id.etUsername).setText("DJ Nova")
        activity.findViewById<EditText>(R.id.etEmail).setText("nova@example.com")
        activity.findViewById<EditText>(R.id.etPassword).setText("123")
        activity.findViewById<EditText>(R.id.etConfirmPassword).setText("123")
        activity.findViewById<Button>(R.id.btnRegister).performClick()

        val tvError = activity.findViewById<TextView>(R.id.tvError)
        assertEquals(View.VISIBLE, tvError.visibility)
        assertTrue(tvError.text.toString().contains("at least 6"))

        activity.findViewById<EditText>(R.id.etPassword).setText("password123")
        activity.findViewById<EditText>(R.id.etConfirmPassword).setText("different")
        activity.findViewById<Button>(R.id.btnRegister).performClick()
        assertEquals("Passwords do not match", tvError.text.toString())
    }

    @Test
    fun register_artistSuccess_savesTokenAndOpensArtistDashboard() {
        server.enqueue(
            MockResponse()
                .setResponseCode(201)
                .setBody("""{"token":"new-artist-jwt","userId":55,"role":"ARTIST"}"""),
        )

        val activity = Robolectric.buildActivity(RegisterActivity::class.java).setup().get()
        activity.findViewById<EditText>(R.id.etUsername).setText("DJ Nova")
        activity.findViewById<EditText>(R.id.etEmail).setText("nova@example.com")
        activity.findViewById<EditText>(R.id.etPassword).setText("secret123")
        activity.findViewById<EditText>(R.id.etConfirmPassword).setText("secret123")
        activity.findViewById<RadioButton>(R.id.rbArtist).isChecked = true
        activity.findViewById<Button>(R.id.btnRegister).performClick()

        val deadline = System.currentTimeMillis() + 5_000L
        while (System.currentTimeMillis() < deadline && !activity.isFinishing) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(25)
        }
        assertTrue(activity.isFinishing)
        assertEquals("new-artist-jwt", TokenManager.getToken())
        assertEquals("ARTIST", TokenManager.getRole())
        assertEquals(
            ArtistDashboardActivity::class.java.name,
            shadowOf(activity).nextStartedActivity.component?.className,
        )

        val req = server.takeRequest()
        assertEquals("POST", req.method)
        assertEquals("/auth/register", req.path)
        assertTrue(req.body.readUtf8().contains("ARTIST"))
    }
}
