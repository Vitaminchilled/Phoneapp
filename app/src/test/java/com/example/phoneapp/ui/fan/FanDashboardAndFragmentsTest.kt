package com.example.phoneapp.ui.fan

import android.bluetooth.BluetoothDevice
import android.content.Context
import android.content.Intent
import android.os.Looper
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ListView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.test.core.app.ApplicationProvider
import com.example.phoneapp.R
import com.example.phoneapp.api.ApiClient
import com.example.phoneapp.api.TokenManager
import com.example.phoneapp.ble.BleForegroundService
import com.example.phoneapp.ble.BleManager
import com.example.phoneapp.ui.login.LoginActivity
import com.google.android.material.bottomnavigation.BottomNavigationView
import io.mockk.every
import io.mockk.mockk
import io.mockk.spyk
import io.mockk.verify
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
class FanDashboardAndFragmentsTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        TokenManager.init(context)
        TokenManager.clear()
        TokenManager.saveToken("test-token")
        TokenManager.saveUserId(1)
        TokenManager.saveRole("FAN")
        BleForegroundService.setBleManagerForTesting(null)

        server = MockWebServer()
        server.start()
        ApiClient.setBaseUrlForTesting(server.url("/").toString())
    }

    @After
    fun tearDown() {
        BleForegroundService.setBleManagerForTesting(null)
        ApiClient.resetForTesting()
        TokenManager.clear()
        server.shutdown()
    }

    @Test
    fun dashboard_switchesTabsAndLogoutClearsSession() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/fan/notifications" -> MockResponse().setResponseCode(200).setBody("[]")
                "/fan/profile" -> MockResponse()
                    .setResponseCode(200)
                    .setBody("""{"fanId":1,"displayName":"Fan","esp32MacAddress":null,"bluetoothName":null}""")
                "/fan/subscriptions" -> MockResponse().setResponseCode(200).setBody("[]")
                else -> MockResponse().setResponseCode(404)
            }
        }

        val activity = Robolectric.buildActivity(FanDashboardActivity::class.java).setup().get()
        awaitUntil { activity.supportFragmentManager.findFragmentById(R.id.fragmentContainer) is NotificationsFragment }

        val bottomNav = activity.findViewById<BottomNavigationView>(R.id.bottomNavigation)

        bottomNav.selectedItemId = R.id.nav_esp32
        awaitUntil { activity.supportFragmentManager.findFragmentById(R.id.fragmentContainer) is Esp32Fragment }

        bottomNav.selectedItemId = R.id.nav_subscriptions
        awaitUntil { activity.supportFragmentManager.findFragmentById(R.id.fragmentContainer) is SubscriptionsFragment }

        // Click Logout
        activity.findViewById<Button>(R.id.btnLogout).performClick()
        assertFalse(TokenManager.isLoggedIn())
        val nextIntent = shadowOf(activity).nextStartedActivity
        assertNotNull(nextIntent)
        assertEquals(LoginActivity::class.java.name, nextIntent.component?.className)
        assertTrue(activity.isFinishing)
    }

    @Test
    fun notificationsFragment_rendersUnread_opensLink_andMarksAsReadWithBleBits() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when {
                request.path == "/fan/notifications" -> MockResponse()
                    .setResponseCode(200)
                    .setBody(
                        """[
                            {
                              "notificationId": 101,
                              "artistId": 5,
                              "title": "Live Stream!",
                              "message": "Tune in right now",
                              "linkUrl": "https://example.com/live",
                              "linkLabel": "Watch",
                              "createdAt": "2026-12-08T12:00:00Z",
                              "readStatus": false,
                              "delivered": true
                            }
                        ]""",
                    )
                request.path == "/fan/notifications/101/read" -> MockResponse().setResponseCode(200)
                request.path == "/fan/profile" -> MockResponse()
                    .setResponseCode(200)
                    .setBody("""{"fanId":1,"displayName":"Fan","esp32MacAddress":null,"bluetoothName":null}""")
                else -> MockResponse().setResponseCode(404)
            }
        }

        val activity = Robolectric.buildActivity(FanDashboardActivity::class.java).setup().get()
        val bleSpy = spyk(activity.bleManager)
        activity.bleManager = bleSpy

        val listView = activity.findViewById<ListView>(R.id.notificationListView)
        awaitUntil { listView.adapter.count == 1 }

        val itemView = listView.adapter.getView(0, null, listView)
        assertEquals("Live Stream!", itemView.findViewById<TextView>(R.id.tvTitle).text.toString())
        assertEquals("Tune in right now", itemView.findViewById<TextView>(R.id.tvMessage).text.toString())
        assertEquals(View.VISIBLE, itemView.findViewById<View>(R.id.ivUnread).visibility)

        val btnLink = itemView.findViewById<Button>(R.id.btnLink)
        assertEquals(View.VISIBLE, btnLink.visibility)
        assertEquals("Watch", btnLink.text.toString())

        // Tapping link button launches ACTION_VIEW intent
        btnLink.performClick()
        val linkIntent = shadowOf(activity).nextStartedActivity
        assertNotNull(linkIntent)
        assertEquals(Intent.ACTION_VIEW, linkIntent.action)
        assertEquals("https://example.com/live", linkIntent.dataString)

        // Tapping item marks notification as read and writes 0x00 to stop ESP32 blinking
        itemView.performClick()

        awaitUntil {
            val updatedView = listView.adapter.getView(0, null, listView)
            updatedView.findViewById<View>(R.id.ivUnread).visibility == View.GONE
        }
        verify { bleSpy.queueWrite(BleManager.COMMAND_OFF) }
    }

    @Test
    fun subscriptionsFragment_loadsJoinAndUnsubscribeFlows() {
        var subscriptionsJson =
            """[{"artistId":7,"stageName":"Nova","bio":"Synth","profilePicture":null,"subscribedAt":"2026-05-01"}]"""

        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when {
                request.path == "/fan/notifications" -> MockResponse().setResponseCode(200).setBody("[]")
                request.path == "/fan/profile" -> MockResponse()
                    .setResponseCode(200)
                    .setBody("""{"fanId":1,"displayName":"Fan","esp32MacAddress":null,"bluetoothName":null}""")
                request.path == "/fan/subscriptions" && request.method == "GET" ->
                    MockResponse().setResponseCode(200).setBody(subscriptionsJson)
                request.path == "/fan/subscriptions/join" && request.method == "POST" -> {
                    subscriptionsJson = """[
                        {"artistId":7,"stageName":"Nova","bio":"Synth","profilePicture":null,"subscribedAt":"2026-05-01"},
                        {"artistId":8,"stageName":"Echo","bio":"Indie","profilePicture":null,"subscribedAt":"2026-12-08"}
                    ]"""
                    MockResponse().setResponseCode(200)
                }
                request.path == "/fan/subscriptions/7" && request.method == "DELETE" -> {
                    subscriptionsJson =
                        """[{"artistId":8,"stageName":"Echo","bio":"Indie","profilePicture":null,"subscribedAt":"2026-12-08"}]"""
                    MockResponse().setResponseCode(200)
                }
                else -> MockResponse().setResponseCode(404)
            }
        }

        val activity = Robolectric.buildActivity(FanDashboardActivity::class.java).setup().get()
        activity.findViewById<BottomNavigationView>(R.id.bottomNavigation).selectedItemId = R.id.nav_subscriptions

        awaitUntil {
            val list = activity.findViewById<ListView?>(R.id.subscriptionListView)
            list != null && list.adapter.count == 1
        }
        val listView = activity.findViewById<ListView>(R.id.subscriptionListView)
        assertTrue(listView.adapter.getItem(0).toString().contains("Nova"))

        // Join with invite code dialog
        activity.findViewById<Button>(R.id.btnJoin).performClick()
        shadowOf(Looper.getMainLooper()).idle()

        val joinDialog = ShadowAlertDialog.getLatestDialog() as AlertDialog
        val input = findEditText(joinDialog.window!!.decorView)
        assertNotNull(input)
        input!!.setText("ECHO-2026")
        joinDialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()

        awaitUntil { listView.adapter.count == 2 }
        assertTrue(listView.adapter.getItem(1).toString().contains("Echo"))

        // Long-press to unsubscribe
        listView.onItemLongClickListener!!.onItemLongClick(listView, View(activity), 0, 0L)
        shadowOf(Looper.getMainLooper()).idle()

        val unsubDialog = ShadowAlertDialog.getLatestDialog() as AlertDialog
        unsubDialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()

        awaitUntil { listView.adapter.count == 1 }
        assertTrue(listView.adapter.getItem(0).toString().contains("Echo"))
    }

    @Test
    fun esp32Fragment_connects_autoSelectsCharacteristic_controlsLed_savesAndForgetsDevice() {
        var forgetCalled = false
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when {
                request.path == "/fan/notifications" -> MockResponse().setResponseCode(200).setBody("[]")
                request.path == "/fan/profile" && request.method == "GET" -> MockResponse()
                    .setResponseCode(200)
                    .setBody("""{"fanId":1,"displayName":"Fan","esp32MacAddress":"AA:BB:CC:11:22:33","bluetoothName":"OldESP32"}""")
                request.path == "/fan/profile/esp32" && request.method == "PUT" -> MockResponse()
                    .setResponseCode(200)
                    .setBody("""{"fanId":1,"displayName":"Fan","esp32MacAddress":"11:22:33:44:55:66","bluetoothName":"FanESP32"}""")
                request.path == "/fan/profile/esp32" && request.method == "DELETE" -> {
                    forgetCalled = true
                    MockResponse().setResponseCode(200)
                }
                else -> MockResponse().setResponseCode(404)
            }
        }

        val mockBle = mockk<BleManager>(relaxed = true)
        var onFound: ((BluetoothDevice) -> Unit)? = null
        var onConnected: (() -> Unit)? = null
        var onServices: ((List<Pair<String, String>>) -> Unit)? = null
        var onDisconnected: (() -> Unit)? = null
        every { mockBle.onDeviceFound = any() } answers { onFound = firstArg() }
        every { mockBle.onConnected = any() } answers { onConnected = firstArg() }
        every { mockBle.onServicesDiscovered = any() } answers { onServices = firstArg() }
        every { mockBle.onDisconnected = any() } answers { onDisconnected = firstArg() }
        every { mockBle.isConnected() } returns false
        BleForegroundService.setBleManagerForTesting(mockBle)

        val activity = Robolectric.buildActivity(FanDashboardActivity::class.java).setup().get()
        activity.findViewById<BottomNavigationView>(R.id.bottomNavigation).selectedItemId = R.id.nav_esp32

        awaitUntil {
            val tvMac = activity.findViewById<TextView?>(R.id.tvMac)
            tvMac != null && tvMac.text.toString().contains("AA:BB:CC:11:22:33")
        }
        verify(atLeast = 1) { mockBle.connectToSavedMac("AA:BB:CC:11:22:33") }

        // Simulate discovering an ESP32 device
        val device = mockk<BluetoothDevice>(relaxed = true)
        every { device.name } returns "FanESP32"
        every { device.address } returns "11:22:33:44:55:66"
        onFound?.invoke(device)
        shadowOf(Looper.getMainLooper()).idle()

        val listView = activity.findViewById<ListView>(R.id.deviceListView)
        assertEquals(1, listView.adapter.count)

        // Tap discovered device -> connects
        listView.performItemClick(View(activity), 0, 0L)
        verify(exactly = 1) { mockBle.connect(device) }

        // Simulate connected + services discovered
        onConnected?.invoke()
        shadowOf(Looper.getMainLooper()).idle()
        val btnSave = activity.findViewById<Button>(R.id.btnSave)
        assertTrue(btnSave.isEnabled)

        val svcUuid = "0000ffe0-0000-1000-8000-00805f9b34fb"
        val charUuid = "0000ffe1-0000-1000-8000-00805f9b34fb"
        onServices?.invoke(listOf(Pair(svcUuid, charUuid)))
        shadowOf(Looper.getMainLooper()).idle()
        verify(exactly = 1) { mockBle.selectCharacteristic(svcUuid, charUuid) }
        assertEquals("Connected to FanESP32", activity.findViewById<TextView>(R.id.tvStatus).text.toString())

        // Exercise Solid On, Blink, Off, and Heartbeat buttons
        activity.findViewById<Button>(R.id.btnLedSolidOn).performClick()
        activity.findViewById<Button>(R.id.btnLedBlink).performClick()
        activity.findViewById<Button>(R.id.btnLedOff).performClick()
        activity.findViewById<Button>(R.id.btnHeartbeat).performClick()
        verify(exactly = 1) { mockBle.setLedSolidOn() }
        verify(exactly = 1) { mockBle.setLedBlink() }
        verify(exactly = 1) { mockBle.setLedOff() }
        verify(exactly = 1) { mockBle.sendHeartbeat() }

        // Save ESP32 to account -> PUT /fan/profile/esp32
        btnSave.performClick()
        awaitUntil {
            activity.findViewById<TextView>(R.id.tvMac).text.toString() == "Saved MAC: 11:22:33:44:55:66"
        }

        // Forget ESP32 -> confirmation dialog -> DELETE /fan/profile/esp32
        activity.findViewById<Button>(R.id.btnForget).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val forgetDialog = ShadowAlertDialog.getLatestDialog() as AlertDialog
        forgetDialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick()

        awaitUntil { forgetCalled && TokenManager.getSavedEsp32Mac() == null }
        assertNull(TokenManager.getSavedEsp32Mac())
        assertFalse(activity.findViewById<Button>(R.id.btnForget).isEnabled)

        // Simulate disconnect -> disables save button
        onDisconnected?.invoke()
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse(btnSave.isEnabled)
    }

    @Test
    fun esp32Fragment_scanWithoutPermissions_showsPermissionRationaleDialog() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/fan/notifications" -> MockResponse().setResponseCode(200).setBody("[]")
                "/fan/profile" -> MockResponse()
                    .setResponseCode(200)
                    .setBody("""{"fanId":1,"displayName":"Fan","esp32MacAddress":null,"bluetoothName":null}""")
                else -> MockResponse().setResponseCode(404)
            }
        }
        val activity = Robolectric.buildActivity(FanDashboardActivity::class.java).setup().get()
        activity.findViewById<BottomNavigationView>(R.id.bottomNavigation).selectedItemId = R.id.nav_esp32
        awaitUntil { activity.supportFragmentManager.findFragmentById(R.id.fragmentContainer) is Esp32Fragment }

        activity.findViewById<Button>(R.id.btnScan).performClick()
        shadowOf(Looper.getMainLooper()).idle()

        val dialog = ShadowAlertDialog.getLatestDialog() as AlertDialog
        assertTrue(dialog.isShowing)
        assertEquals("Grant", dialog.getButton(AlertDialog.BUTTON_POSITIVE).text.toString())
        assertEquals("Cancel", dialog.getButton(AlertDialog.BUTTON_NEGATIVE).text.toString())
    }

    @Test
    fun fanViews_displayArtistGroupBadgesAndMembershipDetails() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.path) {
                "/fan/notifications" -> MockResponse()
                    .setResponseCode(200)
                    .setBody(
                        """[
                            {
                              "notificationId": 201,
                              "artistId": 2,
                              "title": "VIP Soundcheck",
                              "message": "Doors open early",
                              "createdAt": "2 mins ago",
                              "readStatus": false,
                              "delivered": true,
                              "artistName": "DJ Nova",
                              "groupName": "VIP Backstage",
                              "inviteCode": "VIP-BACKSTAGE"
                            },
                            {
                              "notificationId": 202,
                              "artistId": 2,
                              "title": "Global Tour Drop",
                              "message": "Tickets live",
                              "createdAt": "1 hr ago",
                              "readStatus": true,
                              "delivered": true,
                              "artistName": "DJ Nova"
                            }
                        ]""",
                    )
                "/fan/profile" -> MockResponse()
                    .setResponseCode(200)
                    .setBody("""{"fanId":1,"displayName":"Alex Fan","esp32MacAddress":null,"bluetoothName":null}""")
                "/fan/subscriptions" -> MockResponse()
                    .setResponseCode(200)
                    .setBody(
                        """[{
                            "artistId": 2,
                            "stageName": "DJ Nova",
                            "bio": "Synthwave sets",
                            "profilePicture": null,
                            "subscribedAt": "2026-09-18",
                            "inviteCode": "VIP-BACKSTAGE",
                            "groupName": "VIP Backstage",
                            "groupDescription": "Backstage soundcheck perks",
                            "groupMemberCount": 14
                        }]""",
                    )
                else -> MockResponse().setResponseCode(404)
            }
        }

        val activity = Robolectric.buildActivity(FanDashboardActivity::class.java).setup().get()
        val notifList = activity.findViewById<ListView>(R.id.notificationListView)
        awaitUntil { notifList.adapter.count == 2 }

        val groupAlertRow = notifList.adapter.getView(0, null, notifList)
        val tvGroupSource = groupAlertRow.findViewById<TextView>(R.id.tvAlertSource)
        assertEquals(View.VISIBLE, tvGroupSource.visibility)
        assertEquals("DJ Nova • VIP Backstage (VIP-BACKSTAGE)", tvGroupSource.text.toString())

        val globalAlertRow = notifList.adapter.getView(1, null, notifList)
        val tvGlobalSource = globalAlertRow.findViewById<TextView>(R.id.tvAlertSource)
        assertEquals(View.VISIBLE, tvGlobalSource.visibility)
        assertEquals("DJ Nova • Global Broadcast", tvGlobalSource.text.toString())

        // Switch to My Artists -> check group badge + membership dialog on tap
        activity.findViewById<BottomNavigationView>(R.id.bottomNavigation).selectedItemId = R.id.nav_subscriptions
        awaitUntil {
            val list = activity.findViewById<ListView?>(R.id.subscriptionListView)
            list != null && list.adapter.count == 1
        }
        val subList = activity.findViewById<ListView>(R.id.subscriptionListView)
        val subRow = subList.adapter.getView(0, null, subList)
        assertEquals("Group: VIP Backstage (VIP-BACKSTAGE)", subRow.findViewById<TextView>(R.id.tvGroupBadge).text.toString())

        subList.performItemClick(subRow, 0, 0L)
        shadowOf(Looper.getMainLooper()).idle()
        val detailDialog = ShadowAlertDialog.getLatestDialog() as AlertDialog
        assertTrue(detailDialog.isShowing)
    }

    private fun findEditText(view: View): EditText? {
        if (view is EditText) return view
        if (view is android.view.ViewGroup) {
            for (i in 0 until view.childCount) {
                val found = findEditText(view.getChildAt(i))
                if (found != null) return found
            }
        }
        return null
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
