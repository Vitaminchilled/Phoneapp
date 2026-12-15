package com.example.phoneapp.ui.admin

import android.content.Context
import android.os.Looper
import android.view.View
import android.widget.Button
import android.widget.ListView
import android.widget.Spinner
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.example.phoneapp.R
import com.example.phoneapp.api.ApiClient
import com.example.phoneapp.api.TokenManager
import com.example.phoneapp.ui.charts.BlinkGroupBreakdownChartView
import com.example.phoneapp.ui.charts.BlinkMonthlyBarChartView
import com.example.phoneapp.ui.login.LoginActivity
import com.google.android.material.bottomnavigation.BottomNavigationView
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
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
        // Fallback GET admin/analytics when platformAnalytics is omitted from BLE telemetry
        server.enqueue(MockResponse().setResponseCode(404))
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

    @Test
    fun bleTelemetryFragment_switchesBetweenGlobalAndSpecificApprovedArtistAnalytics() {
        server.enqueue(MockResponse().setResponseCode(200).setBody("[]"))
        val activity = Robolectric.buildActivity(AdminDashboardActivity::class.java).setup().get()
        awaitUntil { server.requestCount >= 1 }
        server.takeRequest()

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(
                    """{
                        "activeNodes": 180,
                        "disconnectsLast24h": 4,
                        "writeRetriesLast24h": 2,
                        "solidOnNodes": 24,
                        "blinkingNodes": 66,
                        "recentEvents": [
                            {"macAddress": "AA:BB:CC:11:22:33", "eventType": "CONNECTED", "timestamp": "Just now"}
                        ],
                        "platformAnalytics": {
                            "totalApprovedArtists": 2,
                            "totalFans": 362,
                            "totalBroadcasts": 45,
                            "totalActiveEsp32s": 225,
                            "globalOpenRatePercent": 88,
                            "globalMonthlyActivity": [
                                {"month": "Nov", "broadcasts": 20, "opens": 410, "newFans": 50},
                                {"month": "Dec", "broadcasts": 25, "opens": 520, "newFans": 62}
                            ],
                            "approvedArtists": [
                                {
                                    "artistId": 2,
                                    "stageName": "DJ Nova",
                                    "email": "artist@mock.com",
                                    "totalSubscribers": 148,
                                    "activeEsp32Devices": 93,
                                    "broadcastsSent": 19,
                                    "averageOpenRatePercent": 86,
                                    "inviteGroupCount": 2,
                                    "monthlyActivity": [
                                        {"month": "Nov", "broadcasts": 8, "opens": 140, "newFans": 20},
                                        {"month": "Dec", "broadcasts": 11, "opens": 190, "newFans": 25}
                                    ],
                                    "groupActivity": [
                                        {"code": "VIP-BACKSTAGE", "groupName": "VIP Backstage", "memberCount": 25, "activeEsp32Count": 20, "broadcastsSent": 6, "openRatePercent": 94},
                                        {"code": "NOVA-2026", "groupName": "Main Fan Club", "memberCount": 123, "activeEsp32Count": 73, "broadcastsSent": 13, "openRatePercent": 84}
                                    ]
                                },
                                {
                                    "artistId": 4,
                                    "stageName": "Echo Pulse",
                                    "email": "echo@creators.example.com",
                                    "totalSubscribers": 214,
                                    "activeEsp32Devices": 132,
                                    "broadcastsSent": 26,
                                    "averageOpenRatePercent": 91,
                                    "inviteGroupCount": 1,
                                    "monthlyActivity": [
                                        {"month": "Nov", "broadcasts": 12, "opens": 270, "newFans": 30},
                                        {"month": "Dec", "broadcasts": 14, "opens": 330, "newFans": 37}
                                    ],
                                    "groupActivity": [
                                        {"code": "ECHO-VINYL", "groupName": "Vinyl Collectors", "memberCount": 214, "activeEsp32Count": 132, "broadcastsSent": 26, "openRatePercent": 91}
                                    ]
                                }
                            ]
                        }
                    }""",
                ),
        )

        activity.findViewById<BottomNavigationView>(R.id.bottomNavigation).selectedItemId = R.id.nav_admin_telemetry
        awaitUntil {
            val summary = activity.findViewById<TextView?>(R.id.tvAdminAnalyticsSummary)
            summary != null && summary.text.toString().contains("Approved Artists: 2")
        }

        val monthlyChart = activity.findViewById<BlinkMonthlyBarChartView>(R.id.adminMonthlyChart)
        val breakdownChart = activity.findViewById<BlinkGroupBreakdownChartView>(R.id.adminBreakdownChart)
        assertEquals(2, monthlyChart.getData().size)
        assertEquals(2, breakdownChart.getEntries().size)

        // Filter to specific approved artist: DJ Nova (index 1)
        val spinner = activity.findViewById<Spinner>(R.id.spinnerAdminArtistFilter)
        spinner.setSelection(1)
        shadowOf(Looper.getMainLooper()).idle()

        val artistSummary = activity.findViewById<TextView>(R.id.tvAdminAnalyticsSummary).text.toString()
        assertTrue(artistSummary.contains("DJ Nova"))
        assertTrue(artistSummary.contains("Subscribers: 148"))
        assertEquals(2, breakdownChart.getEntries().size)
        assertTrue(breakdownChart.getEntries().first().title.contains("VIP Backstage"))
    }

    @Test
    fun bleTelemetryFragment_refreshPreservesSelectedArtistByArtistId() {
        var telemetryCalls = 0
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/admin/artists/pending" -> MockResponse().setResponseCode(200).setBody("[]")
                "/admin/telemetry/ble" -> {
                    telemetryCalls += 1
                    val artistsJson = if (telemetryCalls == 1) {
                        """[
                            {"artistId":2,"stageName":"DJ Nova","email":"nova@example.com","totalSubscribers":100,"activeEsp32Devices":50,"broadcastsSent":10,"averageOpenRatePercent":80,"inviteGroupCount":1},
                            {"artistId":4,"stageName":"Echo Pulse","email":"echo@example.com","totalSubscribers":214,"activeEsp32Devices":132,"broadcastsSent":26,"averageOpenRatePercent":91,"inviteGroupCount":1}
                        ]"""
                    } else {
                        // DJ Nova removed before refresh; Echo Pulse shifts from index 2 to index 1
                        """[
                            {"artistId":4,"stageName":"Echo Pulse","email":"echo@example.com","totalSubscribers":220,"activeEsp32Devices":135,"broadcastsSent":27,"averageOpenRatePercent":92,"inviteGroupCount":1}
                        ]"""
                    }
                    MockResponse().setResponseCode(200).setBody(
                        """{
                            "activeNodes": 120,
                            "disconnectsLast24h": 1,
                            "writeRetriesLast24h": 0,
                            "solidOnNodes": 10,
                            "blinkingNodes": 20,
                            "recentEvents": [],
                            "platformAnalytics": {
                                "totalApprovedArtists": ${if (telemetryCalls == 1) 2 else 1},
                                "totalFans": 220,
                                "totalBroadcasts": 27,
                                "totalActiveEsp32s": 135,
                                "globalOpenRatePercent": 92,
                                "approvedArtists": $artistsJson
                            }
                        }""",
                    )
                }
                else -> MockResponse().setResponseCode(404)
            }
        }

        val activity = Robolectric.buildActivity(AdminDashboardActivity::class.java).setup().get()
        activity.findViewById<BottomNavigationView>(R.id.bottomNavigation).selectedItemId = R.id.nav_admin_telemetry

        awaitUntil {
            val spinner = activity.findViewById<Spinner?>(R.id.spinnerAdminArtistFilter)
            spinner != null && spinner.adapter.count == 3
        }

        // Select Echo Pulse (artistId = 4, currently at index 2)
        val spinner = activity.findViewById<Spinner>(R.id.spinnerAdminArtistFilter)
        spinner.setSelection(2)
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(activity.findViewById<TextView>(R.id.tvAdminAnalyticsSummary).text.toString().contains("Echo Pulse"))

        // Refresh telemetry -> DJ Nova removed, Echo Pulse shifts to index 1 and stays selected
        activity.findViewById<Button>(R.id.btnRefreshTelemetry).performClick()
        awaitUntil {
            telemetryCalls >= 2 &&
                activity.findViewById<TextView>(R.id.tvAdminAnalyticsSummary).text.toString().contains("Subscribers: 220")
        }
        assertEquals(1, spinner.selectedItemPosition)
        assertTrue(activity.findViewById<TextView>(R.id.tvAdminAnalyticsSummary).text.toString().contains("Echo Pulse"))
    }

    @Test
    fun bleTelemetryFragment_fallsBackToAdminAnalyticsEndpoint_andHandlesOmittedJsonArrays() {
        var adminAnalyticsRequested = false
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/admin/artists/pending" -> MockResponse().setResponseCode(200).setBody("[]")
                "/admin/telemetry/ble" -> MockResponse().setResponseCode(200).setBody(
                    """{
                        "activeNodes": 55,
                        "disconnectsLast24h": 2,
                        "writeRetriesLast24h": 1,
                        "solidOnNodes": 5,
                        "blinkingNodes": 10,
                        "recentEvents": []
                    }""",
                )
                "/admin/analytics" -> {
                    adminAnalyticsRequested = true
                    MockResponse().setResponseCode(200).setBody(
                        """{
                            "totalApprovedArtists": 1,
                            "totalFans": 90,
                            "totalBroadcasts": 12,
                            "totalActiveEsp32s": 40,
                            "globalOpenRatePercent": 85,
                            "approvedArtists": [
                                {
                                    "artistId": 4,
                                    "stageName": "Echo Pulse",
                                    "email": "echo@example.com",
                                    "totalSubscribers": 90,
                                    "activeEsp32Devices": 40,
                                    "broadcastsSent": 12,
                                    "averageOpenRatePercent": 85,
                                    "inviteGroupCount": 1
                                }
                            ]
                        }""",
                    )
                }
                else -> MockResponse().setResponseCode(404)
            }
        }

        val activity = Robolectric.buildActivity(AdminDashboardActivity::class.java).setup().get()
        activity.findViewById<BottomNavigationView>(R.id.bottomNavigation).selectedItemId = R.id.nav_admin_telemetry

        awaitUntil {
            val summary = activity.findViewById<TextView?>(R.id.tvAdminAnalyticsSummary)
            summary != null && summary.text.toString().contains("Approved Artists: 1")
        }
        assertTrue(adminAnalyticsRequested)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.adminAnalyticsContainer).visibility)

        // Selecting artist with omitted monthlyActivity/groupActivity renders cleanly without NPE
        val spinner = activity.findViewById<Spinner>(R.id.spinnerAdminArtistFilter)
        spinner.setSelection(1)
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(activity.findViewById<TextView>(R.id.tvAdminAnalyticsSummary).text.toString().contains("Echo Pulse"))
        assertEquals(0, activity.findViewById<BlinkMonthlyBarChartView>(R.id.adminMonthlyChart).getData().size)
        assertEquals(0, activity.findViewById<BlinkGroupBreakdownChartView>(R.id.adminBreakdownChart).getEntries().size)
    }

    @Test
    fun bleTelemetryFragment_handlesOmittedRecentEvents_andPreservesArtistAcrossRecreate() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/admin/artists/pending" -> MockResponse().setResponseCode(200).setBody("[]")
                "/admin/telemetry/ble" -> MockResponse().setResponseCode(200).setBody(
                    """{
                        "activeNodes": 42,
                        "disconnectsLast24h": 0,
                        "writeRetriesLast24h": 0,
                        "solidOnNodes": 5,
                        "blinkingNodes": 7,
                        "platformAnalytics": {
                            "totalApprovedArtists": 1,
                            "totalFans": 90,
                            "totalBroadcasts": 12,
                            "totalActiveEsp32s": 40,
                            "globalOpenRatePercent": 85,
                            "approvedArtists": [
                                {
                                    "artistId": 4,
                                    "stageName": "Echo Pulse",
                                    "email": "echo@example.com",
                                    "totalSubscribers": 90,
                                    "activeEsp32Devices": 40,
                                    "broadcastsSent": 12,
                                    "averageOpenRatePercent": 85,
                                    "inviteGroupCount": 1
                                }
                            ]
                        }
                    }""",
                )
                else -> MockResponse().setResponseCode(404)
            }
        }

        val controller = Robolectric.buildActivity(AdminDashboardActivity::class.java).setup()
        val activity = controller.get()
        activity.findViewById<BottomNavigationView>(R.id.bottomNavigation).selectedItemId = R.id.nav_admin_telemetry

        awaitUntil {
            val spinner = activity.findViewById<Spinner?>(R.id.spinnerAdminArtistFilter)
            spinner != null && spinner.adapter.count == 2
        }
        assertEquals(0, activity.findViewById<ListView>(R.id.telemetryEventsListView).adapter.count)

        val spinner = activity.findViewById<Spinner>(R.id.spinnerAdminArtistFilter)
        spinner.setSelection(1)
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(activity.findViewById<TextView>(R.id.tvAdminAnalyticsSummary).text.toString().contains("Echo Pulse"))

        // Recreate activity -> selectedArtistId (4) is preserved via savedInstanceState
        controller.recreate()
        val recreated = controller.get()
        awaitUntil {
            val s = recreated.findViewById<Spinner?>(R.id.spinnerAdminArtistFilter)
            s != null && s.adapter.count == 2 && s.selectedItemPosition == 1
        }
        assertTrue(recreated.findViewById<TextView>(R.id.tvAdminAnalyticsSummary).text.toString().contains("Echo Pulse"))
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
