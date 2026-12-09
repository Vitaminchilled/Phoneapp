package com.example.phoneapp.ui.admin

import android.content.Context
import android.os.Looper
import android.widget.Button
import android.widget.ListView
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
class AdminDashboardTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        TokenManager.init(context)
        TokenManager.saveToken("admin-jwt")
        TokenManager.saveUserId(3)
        TokenManager.saveRole("ADMIN")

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
    fun adminDashboard_verifiesArtist_moderatesContent_viewsBleTelemetry_andLogsOut() {
        // 1. Default tab: ArtistVerificationFragment -> GET admin/artists/pending
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""[{"artistId":12,"stageName":"DJ Pulse","email":"pulse@example.com","status":"PENDING","submittedAt":"2026-12-08"}]"""),
        )
        val activity = Robolectric.buildActivity(AdminDashboardActivity::class.java).setup().get()
        awaitUntil {
            val list = activity.findViewById<ListView?>(R.id.verificationListView)
            list != null && list.adapter.count == 1
        }
        server.takeRequest() // consume GET

        // Approve artist -> PATCH admin/artists/12/verify
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"artistId":12,"stageName":"DJ Pulse","email":"pulse@example.com","status":"VERIFIED","submittedAt":"2026-12-08"}"""),
        )
        val verifyList = activity.findViewById<ListView>(R.id.verificationListView)
        val verifyItemView = verifyList.adapter.getView(0, null, verifyList)
        verifyItemView.findViewById<Button>(R.id.btnApprove).performClick()

        awaitUntil { server.requestCount == 2 }
        val patchReq = server.takeRequest()
        assertEquals("PATCH", patchReq.method)
        assertEquals("/admin/artists/12/verify", patchReq.path)
        assertTrue(patchReq.body.readUtf8().contains("\"approved\":true"))

        // 2. Moderation tab -> GET admin/moderation & POST admin/moderation/5/action
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""[{"itemId":5,"artistName":"DJ Pulse","title":"Spam Alert","reason":"Excessive alerts","reportedAt":"2026-12-08"}]"""),
        )
        val bottomNav = activity.findViewById<BottomNavigationView>(R.id.bottomNavigation)
        bottomNav.selectedItemId = R.id.nav_admin_moderation

        awaitUntil {
            val list = activity.findViewById<ListView?>(R.id.moderationListView)
            list != null && list.adapter.count == 1
        }
        server.takeRequest() // consume GET

        server.enqueue(MockResponse().setResponseCode(200))
        val modList = activity.findViewById<ListView>(R.id.moderationListView)
        modList.adapter.getView(0, null, modList).findViewById<Button>(R.id.btnRemove).performClick()

        awaitUntil { modList.adapter.count == 0 }
        val modReq = server.takeRequest()
        assertEquals("POST", modReq.method)
        assertEquals("/admin/moderation/5/action", modReq.path)
        assertTrue(modReq.body.readUtf8().contains("REMOVE"))

        // 3. BLE Telemetry tab -> GET admin/telemetry/ble
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """{
                        "activeNodes": 94,
                        "disconnectsLast24h": 7,
                        "writeRetriesLast24h": 3,
                        "solidOnNodes": 12,
                        "blinkingNodes": 41,
                        "recentEvents": [
                            {"macAddress": "AA:BB:CC:DD:EE:FF", "eventType": "RECONNECTED", "timestamp": "2026-12-08T21:00:00Z"}
                        ]
                    }""",
                ),
        )
        bottomNav.selectedItemId = R.id.nav_admin_telemetry
        awaitUntil {
            val tv = activity.findViewById<TextView?>(R.id.tvTelemetrySummary)
            tv != null && tv.text.toString().contains("Active Nodes: 94")
        }
        assertEquals(1, activity.findViewById<ListView>(R.id.telemetryEventsListView).adapter.count)

        // 4. Logout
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
