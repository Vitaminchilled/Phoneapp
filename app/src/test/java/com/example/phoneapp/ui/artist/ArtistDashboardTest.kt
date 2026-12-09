package com.example.phoneapp.ui.artist

import android.content.Context
import android.os.Looper
import android.widget.Button
import android.widget.EditText
import android.widget.ListView
import android.widget.RadioButton
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.example.phoneapp.R
import com.example.phoneapp.api.ApiClient
import com.example.phoneapp.api.TokenManager
import com.example.phoneapp.ui.login.LoginActivity
import com.google.android.material.bottomnavigation.BottomNavigationView
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class ArtistDashboardTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        TokenManager.init(context)
        TokenManager.saveToken("artist-jwt")
        TokenManager.saveUserId(2)
        TokenManager.saveRole("ARTIST")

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
    fun artistDashboard_broadcastsAlert_generatesInvite_loadsAnalytics_andLogsOut() {
        val activity = Robolectric.buildActivity(ArtistDashboardActivity::class.java).setup().get()
        awaitUntil { activity.supportFragmentManager.findFragmentById(R.id.fragmentContainer) is BroadcastFragment }

        // 1. Broadcast composer -> POST artist/notifications/broadcast
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"broadcastId":42,"recipientCount":128,"status":"SENT"}"""),
        )
        activity.findViewById<EditText>(R.id.etBroadcastTitle).setText("Surprise Show")
        activity.findViewById<EditText>(R.id.etBroadcastMessage).setText("Doors open at 8pm!")
        activity.findViewById<RadioButton>(R.id.rbLedSolid).isChecked = true
        activity.findViewById<Button>(R.id.btnSendBroadcast).performClick()

        val tvBroadcastStatus = activity.findViewById<TextView>(R.id.tvBroadcastStatus)
        awaitUntil { tvBroadcastStatus.text.toString().contains("Broadcast #42") }
        assertTrue(tvBroadcastStatus.text.toString().contains("128 fans"))
        assertTrue(tvBroadcastStatus.text.toString().contains("SOLID_ON"))

        val broadcastReq = server.takeRequest()
        assertEquals("POST", broadcastReq.method)
        assertEquals("/artist/notifications/broadcast", broadcastReq.path)
        assertTrue(broadcastReq.body.readUtf8().contains("SOLID_ON"))

        // 2. Invite Codes tab -> GET & POST artist/invite-codes
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""[{"code":"VIP-2026","uses":4,"maxUses":50,"expiresAt":"2026-12-31","active":true}]"""),
        )
        val bottomNav = activity.findViewById<BottomNavigationView>(R.id.bottomNavigation)
        bottomNav.selectedItemId = R.id.nav_artist_invites

        awaitUntil {
            val list = activity.findViewById<ListView?>(R.id.inviteCodesListView)
            list != null && list.adapter.count == 1
        }

        server.enqueue(
            MockResponse()
                .setResponseCode(201)
                .setBody("""{"code":"NEW-999","uses":0,"maxUses":25,"expiresAt":"2026-12-20","active":true}"""),
        )
        activity.findViewById<EditText>(R.id.etMaxUses).setText("25")
        activity.findViewById<Button>(R.id.btnGenerateInvite).performClick()

        awaitUntil { activity.findViewById<ListView>(R.id.inviteCodesListView).adapter.count == 2 }
        assertTrue(activity.findViewById<ListView>(R.id.inviteCodesListView).adapter.getItem(0).toString().contains("NEW-999"))

        // 3. Analytics tab -> GET artist/analytics
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """{
                        "totalSubscribers": 250,
                        "activeEsp32Devices": 180,
                        "broadcastsSent": 14,
                        "averageOpenRatePercent": 87,
                        "fans": [
                            {"fanId": 1, "displayName": "Alex", "hasEsp32Connected": true, "joinedAt": "2026-10-01"}
                        ]
                    }""",
                ),
        )
        bottomNav.selectedItemId = R.id.nav_artist_analytics
        awaitUntil {
            val summary = activity.findViewById<TextView?>(R.id.tvAnalyticsSummary)
            summary != null && summary.text.toString().contains("Subscribers: 250")
        }
        assertEquals(1, activity.findViewById<ListView>(R.id.fanRosterListView).adapter.count)

        // 4. Logout clears token and returns to LoginActivity
        activity.findViewById<Button>(R.id.btnLogout).performClick()
        assertFalse(TokenManager.isLoggedIn())
        assertEquals(LoginActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)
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
