package com.example.phoneapp.ui.artist

import android.content.Context
import android.content.Intent
import android.os.Looper
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ListView
import android.widget.RadioButton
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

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
        var lastBroadcastBody = ""
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when {
                request.path == "/artist/notifications/broadcast" && request.method == "POST" -> {
                    lastBroadcastBody = request.body.readUtf8()
                    MockResponse()
                        .setResponseCode(200)
                        .setBody("""{"broadcastId":42,"recipientCount":128,"status":"SENT","targetGroupName":"All Subscribers"}""")
                }
                request.path == "/artist/invite-codes" && request.method == "GET" -> MockResponse()
                    .setResponseCode(200)
                    .setBody(
                        """[{
                            "code":"VIP-2026",
                            "uses":4,
                            "maxUses":50,
                            "expiresAt":"2026-12-31",
                            "active":true,
                            "groupName":"VIP Backstage",
                            "description":"Backstage fans",
                            "activeEsp32Count":3,
                            "broadcastsSent":2
                        }]""",
                    )
                request.path == "/artist/invite-codes" && request.method == "POST" -> MockResponse()
                    .setResponseCode(201)
                    .setBody(
                        """{
                            "code":"NEW-999",
                            "uses":0,
                            "maxUses":25,
                            "expiresAt":"2026-12-20",
                            "active":true,
                            "groupName":"Tour Crew",
                            "description":"Tour group",
                            "activeEsp32Count":0,
                            "broadcastsSent":0
                        }""",
                    )
                request.path == "/artist/analytics" && request.method == "GET" -> MockResponse()
                    .setResponseCode(200)
                    .setBody(
                        """{
                            "totalSubscribers": 250,
                            "activeEsp32Devices": 180,
                            "broadcastsSent": 14,
                            "averageOpenRatePercent": 87,
                            "fans": [
                                {"fanId": 1, "displayName": "Alex", "hasEsp32Connected": true, "joinedAt": "2026-10-01", "groupName": "VIP Backstage", "inviteCode": "VIP-2026"}
                            ],
                            "monthlyActivity": [
                                {"month": "Jul", "broadcasts": 2, "opens": 40, "newFans": 10},
                                {"month": "Aug", "broadcasts": 3, "opens": 62, "newFans": 14},
                                {"month": "Sep", "broadcasts": 4, "opens": 78, "newFans": 18},
                                {"month": "Oct", "broadcasts": 5, "opens": 95, "newFans": 20},
                                {"month": "Nov", "broadcasts": 6, "opens": 110, "newFans": 24},
                                {"month": "Dec", "broadcasts": 8, "opens": 142, "newFans": 31}
                            ],
                            "groupActivity": [
                                {"code": "VIP-2026", "groupName": "VIP Backstage", "memberCount": 42, "activeEsp32Count": 31, "broadcastsSent": 6, "openRatePercent": 93},
                                {"code": "MAIN-01", "groupName": "Main Fan Club", "memberCount": 208, "activeEsp32Count": 149, "broadcastsSent": 8, "openRatePercent": 84}
                            ]
                        }""",
                    )
                else -> MockResponse().setResponseCode(404)
            }
        }

        val activity = Robolectric.buildActivity(ArtistDashboardActivity::class.java).setup().get()
        awaitUntil { activity.supportFragmentManager.findFragmentById(R.id.fragmentContainer) is BroadcastFragment }

        // 1. Broadcast composer -> POST artist/notifications/broadcast
        activity.findViewById<EditText>(R.id.etBroadcastTitle).setText("Surprise Show")
        activity.findViewById<EditText>(R.id.etBroadcastMessage).setText("Doors open at 8pm!")
        activity.findViewById<RadioButton>(R.id.rbLedSolid).isChecked = true
        activity.findViewById<Button>(R.id.btnSendBroadcast).performClick()

        val tvBroadcastStatus = activity.findViewById<TextView>(R.id.tvBroadcastStatus)
        awaitUntil { tvBroadcastStatus.text.toString().contains("Broadcast #42") }
        assertTrue(tvBroadcastStatus.text.toString().contains("128 fans"))
        assertTrue(tvBroadcastStatus.text.toString().contains("SOLID_ON"))
        assertTrue(lastBroadcastBody.contains("SOLID_ON"))

        // 2. Invite Codes tab -> GET & POST artist/invite-codes + tap launches InviteGroupDetailActivity
        val bottomNav = activity.findViewById<BottomNavigationView>(R.id.bottomNavigation)
        bottomNav.selectedItemId = R.id.nav_artist_invites

        awaitUntil {
            val list = activity.findViewById<ListView?>(R.id.inviteCodesListView)
            list != null && list.adapter.count == 1
        }

        activity.findViewById<EditText>(R.id.etGroupName).setText("Tour Crew")
        activity.findViewById<EditText>(R.id.etMaxUses).setText("25")
        activity.findViewById<Button>(R.id.btnGenerateInvite).performClick()

        awaitUntil { activity.findViewById<ListView>(R.id.inviteCodesListView).adapter.count == 2 }
        val inviteList = activity.findViewById<ListView>(R.id.inviteCodesListView)
        assertTrue(inviteList.adapter.getItem(0).toString().contains("NEW-999"))

        // Tapping a group opens InviteGroupDetailActivity with its invite code
        inviteList.performItemClick(View(activity), 1, 1L)
        val detailIntent = shadowOf(activity).nextStartedActivity
        assertNotNull(detailIntent)
        assertEquals(InviteGroupDetailActivity::class.java.name, detailIntent.component?.className)
        assertEquals("VIP-2026", detailIntent.getStringExtra(InviteGroupDetailActivity.EXTRA_INVITE_CODE))

        // 3. Analytics tab -> GET artist/analytics + charts populated
        bottomNav.selectedItemId = R.id.nav_artist_analytics
        awaitUntil {
            val summary = activity.findViewById<TextView?>(R.id.tvAnalyticsSummary)
            summary != null && summary.text.toString().contains("Subscribers: 250")
        }
        assertEquals(1, activity.findViewById<ListView>(R.id.fanRosterListView).adapter.count)
        assertEquals(6, activity.findViewById<BlinkMonthlyBarChartView>(R.id.artistMonthlyChart).getData().size)
        assertEquals(2, activity.findViewById<BlinkGroupBreakdownChartView>(R.id.artistGroupChart).getEntries().size)

        // 4. Logout clears token and returns to LoginActivity
        activity.findViewById<Button>(R.id.btnLogout).performClick()
        assertFalse(TokenManager.isLoggedIn())
        assertEquals(LoginActivity::class.java.name, shadowOf(activity).nextStartedActivity.component?.className)
    }

    @Test
    fun broadcastFragment_targetedGroupBroadcast_sendsTargetInviteCode() {
        var capturedBody = ""
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when {
                request.path == "/artist/invite-codes" && request.method == "GET" -> MockResponse()
                    .setResponseCode(200)
                    .setBody(
                        """[{
                            "code":"VIP-BACKSTAGE",
                            "uses":12,
                            "maxUses":25,
                            "expiresAt":"2026-12-31",
                            "active":true,
                            "groupName":"VIP Backstage",
                            "activeEsp32Count":10,
                            "broadcastsSent":4
                        }]""",
                    )
                request.path == "/artist/notifications/broadcast" && request.method == "POST" -> {
                    capturedBody = request.body.readUtf8()
                    MockResponse()
                        .setResponseCode(200)
                        .setBody("""{"broadcastId":77,"recipientCount":12,"status":"SENT","targetInviteCode":"VIP-BACKSTAGE","targetGroupName":"VIP Backstage"}""")
                }
                else -> MockResponse().setResponseCode(404)
            }
        }

        val activity = Robolectric.buildActivity(ArtistDashboardActivity::class.java).setup().get()
        val spinner = activity.findViewById<Spinner>(R.id.spinnerTargetGroup)
        awaitUntil { spinner.adapter.count == 2 }

        spinner.setSelection(1)
        shadowOf(Looper.getMainLooper()).idle()

        activity.findViewById<EditText>(R.id.etBroadcastTitle).setText("VIP Soundcheck")
        activity.findViewById<EditText>(R.id.etBroadcastMessage).setText("Meet by Stage Door B")
        activity.findViewById<Button>(R.id.btnSendBroadcast).performClick()

        val tvStatus = activity.findViewById<TextView>(R.id.tvBroadcastStatus)
        awaitUntil { tvStatus.text.toString().contains("Broadcast #77") }
        assertTrue(capturedBody.contains("\"targetInviteCode\":\"VIP-BACKSTAGE\""))
        assertTrue(tvStatus.text.toString().contains("VIP Backstage"))
        assertTrue(tvStatus.text.toString().contains("12 fans"))
    }

    @Test
    fun inviteGroupDetailActivity_rendersMembersAndCharts_togglesStatus_andStartsBroadcast() {
        var patchPayload = ""
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when {
                request.path == "/artist/invite-codes/VIP-BACKSTAGE" && request.method == "GET" -> MockResponse()
                    .setResponseCode(200)
                    .setBody(
                        """{
                            "code": "VIP-BACKSTAGE",
                            "groupName": "VIP Backstage",
                            "description": "Private soundcheck & early merch access",
                            "uses": 12,
                            "maxUses": 25,
                            "expiresAt": "2026-12-31",
                            "active": true,
                            "activeEsp32Count": 10,
                            "broadcastsSent": 6,
                            "averageOpenRatePercent": 94,
                            "members": [
                                {
                                    "fanId": 1,
                                    "displayName": "Alex Fan",
                                    "email": "fan@mock.com",
                                    "hasEsp32Connected": true,
                                    "esp32Name": "Mock_ESP32_Blink",
                                    "esp32MacAddress": "AA:BB:CC:11:22:33",
                                    "joinedAt": "2026-09-18",
                                    "alertsOpened": 11,
                                    "alertsReceived": 12,
                                    "lastActiveAt": "2 mins ago"
                                }
                            ],
                            "monthlyActivity": [
                                {"month": "Nov", "broadcasts": 2, "opens": 21, "newFans": 4},
                                {"month": "Dec", "broadcasts": 4, "opens": 44, "newFans": 5}
                            ]
                        }""",
                    )
                request.path == "/artist/invite-codes/VIP-BACKSTAGE" && request.method == "PATCH" -> {
                    patchPayload = request.body.readUtf8()
                    MockResponse()
                        .setResponseCode(200)
                        .setBody("""{"code":"VIP-BACKSTAGE","uses":14,"maxUses":30,"expiresAt":"2027-01-15","active":false,"groupName":"VIP Backstage Gold","description":"Updated perk tier","activeEsp32Count":11,"broadcastsSent":7}""")
                }
                else -> MockResponse().setResponseCode(404)
            }
        }

        val intent = Intent(ApplicationProvider.getApplicationContext(), InviteGroupDetailActivity::class.java).apply {
            putExtra(InviteGroupDetailActivity.EXTRA_INVITE_CODE, "VIP-BACKSTAGE")
        }
        val activity = Robolectric.buildActivity(InviteGroupDetailActivity::class.java, intent).setup().get()

        val membersList = activity.findViewById<ListView>(R.id.groupMembersListView)
        awaitUntil { membersList.adapter.count == 1 }

        assertEquals("VIP Backstage", activity.findViewById<TextView>(R.id.tvGroupName).text.toString())
        assertTrue(activity.findViewById<TextView>(R.id.tvGroupKpiSummary).text.toString().contains("12 / 25"))
        assertEquals(2, activity.findViewById<BlinkMonthlyBarChartView>(R.id.groupMonthlyChart).getData().size)

        val memberRow = membersList.adapter.getView(0, null, membersList)
        assertEquals("Alex Fan", memberRow.findViewById<TextView>(R.id.tvMemberName).text.toString())
        assertEquals("fan@mock.com", memberRow.findViewById<TextView>(R.id.tvMemberEmail).text.toString())
        assertTrue(memberRow.findViewById<TextView>(R.id.tvMemberDevice).text.toString().contains("AA:BB:CC:11:22:33"))

        // Toggle Pause Code -> PATCH active=false & merges all returned metadata fields
        activity.findViewById<Button>(R.id.btnToggleGroupActive).performClick()
        awaitUntil { activity.findViewById<TextView>(R.id.tvGroupStatus).text.toString() == "Paused" }
        assertTrue(patchPayload.contains("\"active\":false"))
        assertEquals("VIP Backstage Gold", activity.findViewById<TextView>(R.id.tvGroupName).text.toString())
        assertTrue(activity.findViewById<TextView>(R.id.tvGroupKpiSummary).text.toString().contains("14 / 30"))
        assertTrue(activity.findViewById<TextView>(R.id.tvGroupKpiSummary).text.toString().contains("Active ESP32s: 11"))
        assertTrue(activity.findViewById<TextView>(R.id.tvGroupKpiSummary).text.toString().contains("Broadcasts Sent: 7"))

        // Broadcast to group -> finishes with RESULT_BROADCAST_GROUP + code
        activity.findViewById<Button>(R.id.btnBroadcastToGroup).performClick()
        val shadow = shadowOf(activity)
        assertTrue(activity.isFinishing)
        assertEquals(InviteGroupDetailActivity.RESULT_BROADCAST_GROUP, shadow.resultCode)
        assertEquals(
            "VIP-BACKSTAGE",
            shadow.resultIntent.getStringExtra(InviteGroupDetailActivity.EXTRA_TARGET_INVITE_CODE),
        )
    }

    @Test
    fun broadcastFragment_prefilledCodeFailureOrMissing_blocksSilentGlobalFallback_andSendsOnceResolved() {
        val broadcastCalls = AtomicInteger(0)
        var capturedBody = ""
        var inviteCodesMode = "FAIL"

        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when {
                request.path == "/artist/invite-codes" && request.method == "GET" -> when (inviteCodesMode) {
                    "FAIL" -> MockResponse().setResponseCode(500)
                    "MISSING" -> MockResponse().setResponseCode(200).setBody(
                        """[{"code":"OTHER-01","uses":2,"maxUses":10,"expiresAt":"2026-12-31","active":true,"groupName":"Other Group"}]""",
                    )
                    else -> MockResponse().setResponseCode(200).setBody(
                        """[{"code":"VIP-BACKSTAGE","uses":5,"maxUses":10,"expiresAt":"2026-12-31","active":true,"groupName":"VIP Backstage"}]""",
                    )
                }
                request.path == "/artist/notifications/broadcast" && request.method == "POST" -> {
                    broadcastCalls.incrementAndGet()
                    capturedBody = request.body.readUtf8()
                    MockResponse().setResponseCode(200).setBody(
                        """{"broadcastId":88,"recipientCount":5,"status":"SENT","targetInviteCode":"VIP-BACKSTAGE","targetGroupName":"VIP Backstage"}""",
                    )
                }
                else -> MockResponse().setResponseCode(404)
            }
        }

        // Case 1: getInviteCodes fails -> prefilled BroadcastFragment must NOT silently send globally
        val activity = Robolectric.buildActivity(ArtistDashboardActivity::class.java).setup().get()
        activity.openBroadcastForGroup("VIP-BACKSTAGE")
        shadowOf(Looper.getMainLooper()).idle()

        awaitUntil {
            val status = activity.findViewById<TextView?>(R.id.tvBroadcastStatus)
            status != null && status.text.toString().contains("Could not load invite group VIP-BACKSTAGE")
        }
        activity.findViewById<EditText>(R.id.etBroadcastTitle).setText("Private Drop")
        activity.findViewById<EditText>(R.id.etBroadcastMessage).setText("VIP only")
        activity.findViewById<Button>(R.id.btnSendBroadcast).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(0, broadcastCalls.get())

        // Case 2: getInviteCodes succeeds without VIP-BACKSTAGE -> must NOT silently send globally
        inviteCodesMode = "MISSING"
        activity.openBroadcastForGroup("VIP-BACKSTAGE")
        shadowOf(Looper.getMainLooper()).idle()

        awaitUntil {
            val status = activity.findViewById<TextView?>(R.id.tvBroadcastStatus)
            status != null && status.text.toString().contains("not found")
        }
        activity.findViewById<EditText>(R.id.etBroadcastTitle).setText("Private Drop")
        activity.findViewById<EditText>(R.id.etBroadcastMessage).setText("VIP only")
        activity.findViewById<Button>(R.id.btnSendBroadcast).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(0, broadcastCalls.get())

        // Case 3: getInviteCodes returns VIP-BACKSTAGE -> resolves and sends targeted invite code
        inviteCodesMode = "FOUND"
        activity.openBroadcastForGroup("VIP-BACKSTAGE")
        shadowOf(Looper.getMainLooper()).idle()

        awaitUntil {
            val spinner = activity.findViewById<Spinner?>(R.id.spinnerTargetGroup)
            spinner != null && spinner.selectedItemPosition == 1
        }
        activity.findViewById<EditText>(R.id.etBroadcastTitle).setText("Private Drop")
        activity.findViewById<EditText>(R.id.etBroadcastMessage).setText("VIP only")
        activity.findViewById<Button>(R.id.btnSendBroadcast).performClick()

        awaitUntil { broadcastCalls.get() == 1 }
        assertTrue(capturedBody.contains("\"targetInviteCode\":\"VIP-BACKSTAGE\""))
    }

    @Test
    fun artistAnalyticsAndGroupDetail_handleOmittedJsonArraysAndCleanRosterTags() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when {
                request.path == "/artist/invite-codes" -> MockResponse().setResponseCode(200).setBody("[]")
                request.path == "/artist/analytics" -> MockResponse()
                    .setResponseCode(200)
                    .setBody(
                        """{
                            "totalSubscribers": 3,
                            "activeEsp32Devices": 2,
                            "broadcastsSent": 4,
                            "averageOpenRatePercent": 80,
                            "fans": [
                                {"fanId": 1, "displayName": "GroupOnly", "hasEsp32Connected": true, "joinedAt": "2026-10-01", "groupName": "VIP Backstage", "inviteCode": null},
                                {"fanId": 2, "displayName": "CodeOnly", "hasEsp32Connected": false, "joinedAt": "2026-10-02", "groupName": null, "inviteCode": "NOVA-2026"},
                                {"fanId": 3, "displayName": "Neither", "hasEsp32Connected": false, "joinedAt": "2026-10-03"}
                            ]
                        }""",
                    )
                request.path == "/artist/invite-codes/OMIT-TEST" -> MockResponse()
                    .setResponseCode(200)
                    .setBody(
                        """{
                            "code": "OMIT-TEST",
                            "groupName": "Minimal Group",
                            "description": "No arrays returned",
                            "uses": 1,
                            "maxUses": 10,
                            "expiresAt": "2026-12-31",
                            "active": true,
                            "activeEsp32Count": 0,
                            "broadcastsSent": 0,
                            "averageOpenRatePercent": 0
                        }""",
                    )
                else -> MockResponse().setResponseCode(404)
            }
        }

        val dashboard = Robolectric.buildActivity(ArtistDashboardActivity::class.java).setup().get()
        dashboard.findViewById<BottomNavigationView>(R.id.bottomNavigation).selectedItemId = R.id.nav_artist_analytics
        awaitUntil {
            val list = dashboard.findViewById<ListView?>(R.id.fanRosterListView)
            list != null && list.adapter.count == 3
        }

        val roster = dashboard.findViewById<ListView>(R.id.fanRosterListView)
        val row0 = roster.adapter.getItem(0).toString()
        val row1 = roster.adapter.getItem(1).toString()
        val row2 = roster.adapter.getItem(2).toString()
        assertTrue(row0.contains("• VIP Backstage"))
        assertFalse(row0.contains("(Code)"))
        assertTrue(row1.contains("• NOVA-2026"))
        assertFalse(row2.contains("•"))
        assertEquals(0, dashboard.findViewById<BlinkMonthlyBarChartView>(R.id.artistMonthlyChart).getData().size)
        assertEquals(0, dashboard.findViewById<BlinkGroupBreakdownChartView>(R.id.artistGroupChart).getEntries().size)

        // InviteGroupDetailActivity with omitted members and monthlyActivity JSON fields
        val intent = Intent(ApplicationProvider.getApplicationContext(), InviteGroupDetailActivity::class.java).apply {
            putExtra(InviteGroupDetailActivity.EXTRA_INVITE_CODE, "OMIT-TEST")
        }
        val detailActivity = Robolectric.buildActivity(InviteGroupDetailActivity::class.java, intent).setup().get()
        awaitUntil { detailActivity.findViewById<TextView>(R.id.tvGroupName).text.toString() == "Minimal Group" }
        assertEquals(View.VISIBLE, detailActivity.findViewById<TextView>(R.id.tvMembersEmpty).visibility)
        assertEquals(0, detailActivity.findViewById<BlinkMonthlyBarChartView>(R.id.groupMonthlyChart).getData().size)
    }

    @Test
    fun inviteGroupDetailActivity_nullLastActiveAt_omitsNullLiteral_andClampsOpenRate() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/artist/invite-codes/NULL-ACTIVE" -> MockResponse()
                    .setResponseCode(200)
                    .setBody(
                        """{
                            "code": "NULL-ACTIVE",
                            "groupName": "Backstage",
                            "description": "Test",
                            "uses": 1,
                            "maxUses": 10,
                            "expiresAt": "2026-12-31",
                            "active": true,
                            "activeEsp32Count": 0,
                            "broadcastsSent": 2,
                            "averageOpenRatePercent": 100,
                            "members": [
                                {
                                    "fanId": 99,
                                    "displayName": "Silent Fan",
                                    "email": "silent@example.com",
                                    "hasEsp32Connected": false,
                                    "joinedAt": "2026-12-01",
                                    "alertsOpened": 15,
                                    "alertsReceived": 10,
                                    "lastActiveAt": null
                                }
                            ]
                        }""",
                    )
                else -> MockResponse().setResponseCode(404)
            }
        }

        val intent = Intent(ApplicationProvider.getApplicationContext(), InviteGroupDetailActivity::class.java).apply {
            putExtra(InviteGroupDetailActivity.EXTRA_INVITE_CODE, "NULL-ACTIVE")
        }
        val activity = Robolectric.buildActivity(InviteGroupDetailActivity::class.java, intent).setup().get()
        val list = activity.findViewById<ListView>(R.id.groupMembersListView)
        awaitUntil { list.adapter.count == 1 }

        val row = list.adapter.getView(0, null, list)
        val statsText = row.findViewById<TextView>(R.id.tvMemberStats).text.toString()
        assertFalse("Stats text should not contain literal null: $statsText", statsText.contains("null"))
        assertTrue("Open percentage should be clamped to 100%: $statsText", statsText.contains("(100%)"))
    }

    @Test
    fun inviteGroupDetailActivity_loadFailure_keepsToggleDisabledHidesBadgeAndReplacesTitle() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = MockResponse().setResponseCode(404)
        }

        val intent = Intent(ApplicationProvider.getApplicationContext(), InviteGroupDetailActivity::class.java).apply {
            putExtra(InviteGroupDetailActivity.EXTRA_INVITE_CODE, "MISSING-404")
        }
        val activity = Robolectric.buildActivity(InviteGroupDetailActivity::class.java, intent).setup().get()

        awaitUntil {
            activity.findViewById<TextView>(R.id.tvGroupKpiSummary).text.toString().contains("Could not load details")
        }
        assertFalse(activity.findViewById<Button>(R.id.btnToggleGroupActive).isEnabled)
        assertFalse(activity.findViewById<Button>(R.id.btnBroadcastToGroup).isEnabled)
        assertEquals(View.GONE, activity.findViewById<TextView>(R.id.tvGroupStatus).visibility)
        assertFalse(activity.findViewById<TextView>(R.id.tvGroupName).text.toString().contains("Loading group"))
    }

    @Test
    fun broadcastFragment_nonPrefillLoadFailureShowsWarning_andRecreatePreservesAudience() {
        var shouldFailGroups = true
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/artist/invite-codes" -> if (shouldFailGroups) {
                    MockResponse().setResponseCode(500)
                } else {
                    MockResponse().setResponseCode(200).setBody(
                        """[{"code":"VIP-BACKSTAGE","uses":8,"maxUses":25,"expiresAt":"2026-12-31","active":true,"groupName":"VIP Backstage","activeEsp32Count":6}]""",
                    )
                }
                else -> MockResponse().setResponseCode(404)
            }
        }

        val controller = Robolectric.buildActivity(ArtistDashboardActivity::class.java).setup()
        val activity = controller.get()
        awaitUntil {
            val hint = activity.findViewById<TextView?>(R.id.tvTargetAudienceHint)
            hint != null && hint.text.toString().contains("Could not load invite groups")
        }

        // Now succeed and select VIP-BACKSTAGE, then recreate activity (config change)
        shouldFailGroups = false
        controller.recreate()
        val recreated1 = controller.get()
        val spinner1 = recreated1.findViewById<Spinner>(R.id.spinnerTargetGroup)
        awaitUntil { spinner1.adapter.count == 2 }
        spinner1.setSelection(1)
        shadowOf(Looper.getMainLooper()).idle()

        controller.recreate()
        val recreated2 = controller.get()
        val spinner2 = recreated2.findViewById<Spinner>(R.id.spinnerTargetGroup)
        awaitUntil { spinner2.adapter.count == 2 && spinner2.selectedItemPosition == 1 }
        assertEquals(1, spinner2.selectedItemPosition)
    }

    @Test
    fun switchingAwayDuringPendingFragmentRequest_cancelsCleanlyWithoutFailureToast() {
        val releaseResponse = CountDownLatch(1)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/artist/invite-codes" -> MockResponse().setResponseCode(200).setBody("[]")
                "/artist/analytics" -> {
                    releaseResponse.await(2, TimeUnit.SECONDS)
                    MockResponse().setResponseCode(500)
                }
                else -> MockResponse().setResponseCode(404)
            }
        }

        ShadowToast.reset()
        val activity = Robolectric.buildActivity(ArtistDashboardActivity::class.java).setup().get()
        val bottomNav = activity.findViewById<BottomNavigationView>(R.id.bottomNavigation)

        // Open Analytics (starts pending GET /artist/analytics), then immediately switch away
        bottomNav.selectedItemId = R.id.nav_artist_analytics
        shadowOf(Looper.getMainLooper()).idle()
        bottomNav.selectedItemId = R.id.nav_artist_invites
        shadowOf(Looper.getMainLooper()).idle()

        // Unblock the server response after the analytics fragment view was destroyed
        releaseResponse.countDown()
        Thread.sleep(150)
        shadowOf(Looper.getMainLooper()).idle()

        assertFalse(
            "Cancelled request should not show failure toast",
            ShadowToast.getTextOfLatestToast().orEmpty().contains("Failed to load analytics"),
        )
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
