package com.example.phoneapp.api

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MockBackendInterceptorTest {

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        TokenManager.init(context)
        TokenManager.clear()
        TokenManager.clearApiBaseUrl()
        ApiClient.resetForTesting()
        ApiClient.setMockModeForTesting(true)
    }

    @After
    fun tearDown() {
        ApiClient.resetForTesting()
        TokenManager.clear()
        TokenManager.clearApiBaseUrl()
    }

    @Test
    fun authEndpoints_loginRegisterForgotAndResetPassword_workEndToEnd() = runTest {
        // 1. POST auth/login (seeded accounts)
        val fanLogin = ApiClient.instance.login(LoginRequest("fan@mock.com", "password"))
        assertTrue(fanLogin.isSuccessful)
        assertEquals("FAN", fanLogin.body()?.role)

        val badLogin = ApiClient.instance.login(LoginRequest("fan@mock.com", "wrong"))
        assertEquals(401, badLogin.code())

        // 2. POST auth/register (new artist -> also enters admin verification queue)
        val registerResp = ApiClient.instance.register(
            RegisterRequest("Aria Pulse", "aria@example.com", "initial123", "ARTIST"),
        )
        assertTrue(registerResp.isSuccessful)
        assertEquals("ARTIST", registerResp.body()?.role)
        assertNotNull(registerResp.body()?.token)

        val queueAfterArtistReg = ApiClient.instance.getArtistVerificationQueue().body()!!
        assertTrue(queueAfterArtistReg.any { it.stageName == "Aria Pulse" && it.status == "PENDING" })

        // New fan registration -> also enters artist fan roster
        val fanRegResp = ApiClient.instance.register(
            RegisterRequest("Taylor Wave", "taylor@example.com", "fanpass123", "FAN"),
        )
        assertTrue(fanRegResp.isSuccessful)
        val rosterAfterFanReg = ApiClient.instance.getArtistAnalytics().body()!!.fans
        assertTrue(rosterAfterFanReg.any { it.displayName == "Taylor Wave" })

        // 3. POST auth/forgot-password
        val forgotResp = ApiClient.instance.requestPasswordReset(ForgotPasswordRequest("aria@example.com"))
        assertTrue(forgotResp.isSuccessful)
        assertTrue(forgotResp.body()!!.message.contains(MockBackendInterceptor.DEMO_RESET_CODE))

        // 4. POST auth/reset-password
        val resetResp = ApiClient.instance.resetPassword(
            ResetPasswordRequest("aria@example.com", MockBackendInterceptor.DEMO_RESET_CODE, "newpass456"),
        )
        assertTrue(resetResp.isSuccessful)

        // Verify login works with updated password
        val updatedLogin = ApiClient.instance.login(LoginRequest("aria@example.com", "newpass456"))
        assertTrue(updatedLogin.isSuccessful)
        assertEquals("ARTIST", updatedLogin.body()?.role)
    }

    @Test
    fun fanEndpoints_profileEsp32NotificationsAndSubscriptions_areStateful() = runTest {
        // 5. GET fan/profile
        val initialProfile = ApiClient.instance.getFanProfile()
        assertTrue(initialProfile.isSuccessful)
        assertEquals("AA:BB:CC:11:22:33", initialProfile.body()?.esp32MacAddress)

        // 6. PUT fan/profile/esp32
        val updatedProfile = ApiClient.instance.updateEsp32(
            Esp32UpdateRequest("11:22:33:44:55:66", "My_ESP32"),
        )
        assertTrue(updatedProfile.isSuccessful)
        assertEquals("11:22:33:44:55:66", updatedProfile.body()?.esp32MacAddress)
        assertEquals("My_ESP32", updatedProfile.body()?.bluetoothName)

        // 7. DELETE fan/profile/esp32 -> decrements active BLE nodes & logs event
        val nodesBeforeUnpair = ApiClient.instance.getBleTelemetry().body()!!.activeNodes
        assertTrue(ApiClient.instance.forgetEsp32().isSuccessful)
        val clearedProfile = ApiClient.instance.getFanProfile()
        assertNull(clearedProfile.body()?.esp32MacAddress)
        assertNull(clearedProfile.body()?.bluetoothName)
        val telemetryAfterUnpair = ApiClient.instance.getBleTelemetry().body()!!
        assertEquals(nodesBeforeUnpair - 1, telemetryAfterUnpair.activeNodes)
        assertEquals("DEVICE_UNPAIRED", telemetryAfterUnpair.recentEvents.first().eventType)

        // 8 & 9. GET fan/notifications & PUT fan/notifications/{id}/read
        val initialNotifs = ApiClient.instance.getNotifications().body()!!
        assertEquals(6, initialNotifs.size)
        assertFalse(initialNotifs.first { it.notificationId == 101 }.readStatus)

        assertTrue(ApiClient.instance.markAsRead(101).isSuccessful)
        val afterRead = ApiClient.instance.getNotifications().body()!!
        assertTrue(afterRead.first { it.notificationId == 101 }.readStatus)

        // 10, 11, 12. GET fan/subscriptions, POST join (multiple demo codes), DELETE unsubscribe
        val initialSubs = ApiClient.instance.getSubscriptions().body()!!
        assertEquals(3, initialSubs.size)

        assertTrue(ApiClient.instance.joinWithInviteCode(InviteCodeRequest("SOLAR-2026")).isSuccessful)
        assertTrue(ApiClient.instance.joinWithInviteCode(InviteCodeRequest("KAI-LIVE")).isSuccessful)
        val afterJoin = ApiClient.instance.getSubscriptions().body()!!
        assertEquals(5, afterJoin.size)
        assertTrue(afterJoin.any { it.stageName == "Solaris Live" })
        assertTrue(afterJoin.any { it.stageName == "Kai Horizon" })

        assertTrue(ApiClient.instance.unsubscribe(5).isSuccessful)
        val afterUnsub = ApiClient.instance.getSubscriptions().body()!!
        assertEquals(4, afterUnsub.size)
        assertFalse(afterUnsub.any { it.artistId == 5 })
    }

    @Test
    fun artistEndpoints_broadcastInviteCodesAndAnalytics_updateSharedState() = runTest {
        val solidBefore = ApiClient.instance.getBleTelemetry().body()!!.solidOnNodes

        // 13. POST artist/notifications/broadcast -> adds notification visible to fans & updates BLE telemetry
        val broadcastResp = ApiClient.instance.broadcastNotification(
            BroadcastRequest(
                title = "Surprise Encore!",
                message = "Jump back in for track #2",
                linkUrl = "https://example.com/encore",
                linkLabel = "Watch",
                ledMode = "SOLID_ON",
            ),
        )
        assertTrue(broadcastResp.isSuccessful)
        assertEquals("SENT", broadcastResp.body()?.status)

        val fanNotifs = ApiClient.instance.getNotifications().body()!!
        assertEquals("Surprise Encore!", fanNotifs.first().title)
        assertFalse(fanNotifs.first().readStatus)

        val telemetryAfterBroadcast = ApiClient.instance.getBleTelemetry().body()!!
        assertEquals(solidBefore + 1, telemetryAfterBroadcast.solidOnNodes)
        assertEquals("BROADCAST_SOLID_ON", telemetryAfterBroadcast.recentEvents.first().eventType)

        // 14 & 15. POST & GET artist/invite-codes -> fan can redeem generated code
        val createdCode = ApiClient.instance.createInviteCode(CreateInviteCodeRequest(maxUses = 25)).body()!!
        assertTrue(createdCode.code.startsWith("NOVA-"))
        assertEquals(25, createdCode.maxUses)

        val allCodes = ApiClient.instance.getInviteCodes().body()!!
        assertEquals(5, allCodes.size)
        assertTrue(allCodes.any { it.code == createdCode.code })

        assertTrue(ApiClient.instance.joinWithInviteCode(InviteCodeRequest(createdCode.code)).isSuccessful)
        val updatedCode = ApiClient.instance.getInviteCodes().body()!!.first { it.code == createdCode.code }
        assertEquals(1, updatedCode.uses)

        // 16. GET artist/analytics
        val analytics = ApiClient.instance.getArtistAnalytics().body()!!
        assertEquals(20, analytics.broadcastsSent) // 19 initial + 1 broadcast
        assertEquals(8, analytics.fans.size)
        assertTrue(analytics.totalSubscribers >= 148)
    }

    @Test
    fun adminEndpoints_verificationModerationAndBleTelemetry_persistMutations() = runTest {
        // 17 & 18. GET admin/artists/pending & PATCH admin/artists/{id}/verify
        val queue = ApiClient.instance.getArtistVerificationQueue().body()!!
        assertEquals(6, queue.size)
        assertTrue(queue.any { it.artistId == 5 && it.status == "PENDING" })
        assertTrue(queue.any { it.artistId == 6 && it.status == "PENDING" })

        // Approve artist 5 and verify persistence on fresh GET
        val approved = ApiClient.instance.verifyArtist(5, VerifyArtistRequest(approved = true)).body()!!
        assertEquals("APPROVED", approved.status)
        val afterApproveQueue = ApiClient.instance.getArtistVerificationQueue().body()!!
        assertEquals("APPROVED", afterApproveQueue.first { it.artistId == 5 }.status)

        // Reject/Revoke artist 6 and verify persistence on fresh GET
        val revoked = ApiClient.instance.verifyArtist(6, VerifyArtistRequest(approved = false)).body()!!
        assertEquals("REVOKED", revoked.status)
        val afterRevokeQueue = ApiClient.instance.getArtistVerificationQueue().body()!!
        assertEquals("REVOKED", afterRevokeQueue.first { it.artistId == 6 }.status)

        // 19 & 20. GET admin/moderation & POST admin/moderation/{id}/action
        val modItems = ApiClient.instance.getModerationQueue().body()!!
        assertEquals(4, modItems.size)

        assertTrue(ApiClient.instance.submitModerationAction(301, ModerationActionRequest("REMOVE")).isSuccessful)
        assertTrue(ApiClient.instance.submitModerationAction(302, ModerationActionRequest("DISMISS")).isSuccessful)
        val remainingMod = ApiClient.instance.getModerationQueue().body()!!
        assertEquals(2, remainingMod.size)
        assertFalse(remainingMod.any { it.itemId == 301 || it.itemId == 302 })

        // 21. GET admin/telemetry/ble -> includes admin audit & moderation events
        val telemetry = ApiClient.instance.getBleTelemetry().body()!!
        assertTrue(telemetry.activeNodes > 0)
        assertTrue(telemetry.recentEvents.size >= 10)
        assertTrue(telemetry.recentEvents.any { it.eventType == "ARTIST_5_APPROVED" })
        assertTrue(telemetry.recentEvents.any { it.eventType == "ARTIST_6_REVOKED" })
        assertTrue(telemetry.recentEvents.any { it.eventType == "MOD_301_REMOVE" })
        assertTrue(telemetry.recentEvents.any { it.eventType == "MOD_302_DISMISS" })
    }

    @Test
    fun mockMode_isAutomaticForPlaceholderUrl_andDisabledForCustomLiveUrl() {
        ApiClient.setMockModeForTesting(null)
        assertTrue(ApiClient.isUsingMockBackend())

        ApiClient.updateBaseUrl("https://abc123.execute-api.us-east-1.amazonaws.com/prod/")
        assertFalse(ApiClient.isUsingMockBackend())
    }
}
