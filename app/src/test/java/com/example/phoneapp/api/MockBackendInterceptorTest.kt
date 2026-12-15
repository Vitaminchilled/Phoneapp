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
        val rosterAfterFanReg = ApiClient.instance.getArtistAnalytics().body()!!.fans.orEmpty()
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
        assertEquals("DEVICE_UNPAIRED", telemetryAfterUnpair.recentEvents.orEmpty().first().eventType)

        // 8 & 9. GET fan/notifications & PUT fan/notifications/{id}/read
        val initialNotifs = ApiClient.instance.getNotifications().body()!!
        assertEquals(12, initialNotifs.size)
        assertFalse(initialNotifs.first { it.notificationId == 101 }.readStatus)

        assertTrue(ApiClient.instance.markAsRead(101).isSuccessful)
        val afterRead = ApiClient.instance.getNotifications().body()!!
        assertTrue(afterRead.first { it.notificationId == 101 }.readStatus)

        // 10, 11, 12. GET fan/subscriptions, POST join (multiple demo codes), DELETE unsubscribe
        val initialSubs = ApiClient.instance.getSubscriptions().body()!!
        assertEquals(5, initialSubs.size)

        assertTrue(ApiClient.instance.joinWithInviteCode(InviteCodeRequest("SOLAR-2026")).isSuccessful)
        assertTrue(ApiClient.instance.joinWithInviteCode(InviteCodeRequest("KAI-LIVE")).isSuccessful)
        val afterJoin = ApiClient.instance.getSubscriptions().body()!!
        assertEquals(7, afterJoin.size)
        assertTrue(afterJoin.any { it.stageName == "Solaris Live" })
        assertTrue(afterJoin.any { it.stageName == "Kai Horizon" })

        assertTrue(ApiClient.instance.unsubscribe(5).isSuccessful)
        val afterUnsub = ApiClient.instance.getSubscriptions().body()!!
        assertEquals(6, afterUnsub.size)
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
        assertEquals("BROADCAST_SOLID_ON", telemetryAfterBroadcast.recentEvents.orEmpty().first().eventType)

        // 14 & 15. POST & GET artist/invite-codes -> fan can redeem generated code
        val createdCode = ApiClient.instance.createInviteCode(CreateInviteCodeRequest(maxUses = 25)).body()!!
        assertTrue(createdCode.code.startsWith("NOVA-"))
        assertEquals(25, createdCode.maxUses)

        val allCodes = ApiClient.instance.getInviteCodes().body()!!
        assertEquals(9, allCodes.size)
        assertTrue(allCodes.any { it.code == createdCode.code })

        assertTrue(ApiClient.instance.joinWithInviteCode(InviteCodeRequest(createdCode.code)).isSuccessful)
        val updatedCode = ApiClient.instance.getInviteCodes().body()!!.first { it.code == createdCode.code }
        assertEquals(1, updatedCode.uses)

        // 16. GET artist/analytics
        val analytics = ApiClient.instance.getArtistAnalytics().body()!!
        assertEquals(61, analytics.broadcastsSent) // 60 initial + 1 broadcast
        assertEquals(20, analytics.fans.orEmpty().size)
        assertTrue(analytics.totalSubscribers >= 160)
    }

    @Test
    fun adminEndpoints_verificationModerationAndBleTelemetry_persistMutations() = runTest {
        // 17 & 18. GET admin/artists/pending & PATCH admin/artists/{id}/verify
        val queue = ApiClient.instance.getArtistVerificationQueue().body()!!
        assertEquals(12, queue.size)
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
        assertEquals(9, modItems.size)

        assertTrue(ApiClient.instance.submitModerationAction(301, ModerationActionRequest("REMOVE")).isSuccessful)
        assertTrue(ApiClient.instance.submitModerationAction(302, ModerationActionRequest("DISMISS")).isSuccessful)
        val remainingMod = ApiClient.instance.getModerationQueue().body()!!
        assertEquals(7, remainingMod.size)
        assertFalse(remainingMod.any { it.itemId == 301 || it.itemId == 302 })

        // 21. GET admin/telemetry/ble -> includes admin audit & moderation events
        val telemetry = ApiClient.instance.getBleTelemetry().body()!!
        assertTrue(telemetry.activeNodes > 0)
        val recentEvents = telemetry.recentEvents.orEmpty()
        assertEquals(20, recentEvents.size)
        assertTrue(recentEvents.any { it.eventType == "ARTIST_5_APPROVED" })
        assertTrue(recentEvents.any { it.eventType == "ARTIST_6_REVOKED" })
        assertTrue(recentEvents.any { it.eventType == "MOD_301_REMOVE" })
        assertTrue(recentEvents.any { it.eventType == "MOD_302_DISMISS" })
    }

    @Test
    fun mockMode_isAutomaticForPlaceholderUrl_andDisabledForCustomLiveUrl() {
        ApiClient.setMockModeForTesting(null)
        assertTrue(ApiClient.isUsingMockBackend())

        ApiClient.updateBaseUrl("https://abc123.execute-api.us-east-1.amazonaws.com/prod/")
        assertFalse(ApiClient.isUsingMockBackend())
    }

    @Test
    fun inviteGroups_targetedBroadcasts_andAdminPlatformAnalytics_workEndToEnd() = runTest {
        // 1. Create named invite group
        val created = ApiClient.instance.createInviteCode(
            CreateInviteCodeRequest(
                maxUses = 15,
                groupName = "Backstage Pass",
                description = "Exclusive venue access",
            ),
        ).body()!!
        assertEquals("Backstage Pass", created.groupName)
        assertEquals("Exclusive venue access", created.description)

        // 2. Inspect seeded VIP-BACKSTAGE group details & members
        val vipDetail = ApiClient.instance.getInviteGroupDetail("VIP-BACKSTAGE").body()!!
        assertEquals("VIP Backstage", vipDetail.groupName)
        assertTrue(vipDetail.members.orEmpty().size >= 6)
        assertEquals(8, vipDetail.monthlyActivity.orEmpty().size)
        assertTrue(vipDetail.members.orEmpty().any { it.displayName == "Alex Fan" && it.hasEsp32Connected })

        // 3. Pause a group -> fan cannot join while paused, succeeds after resume
        val paused = ApiClient.instance.updateInviteCodeStatus(
            created.code,
            UpdateInviteCodeStatusRequest(active = false),
        ).body()!!
        assertFalse(paused.active)
        val blockedJoin = ApiClient.instance.joinWithInviteCode(InviteCodeRequest(created.code))
        assertEquals(400, blockedJoin.code())

        val resumed = ApiClient.instance.updateInviteCodeStatus(
            created.code,
            UpdateInviteCodeStatusRequest(active = true),
        ).body()!!
        assertTrue(resumed.active)

        // 4. Targeted broadcast to SYNTH-CREW (fan not yet a member -> filtered out until joined)
        val targetedResp = ApiClient.instance.broadcastNotification(
            BroadcastRequest(
                title = "Modular Patch Session",
                message = "Only for Synth Crew",
                linkUrl = null,
                linkLabel = null,
                ledMode = "BLINK",
                targetInviteCode = "SYNTH-CREW",
            ),
        )
        assertTrue(targetedResp.isSuccessful)
        assertEquals("SYNTH-CREW", targetedResp.body()?.targetInviteCode)
        assertEquals("Modular Synth Crew", targetedResp.body()?.targetGroupName)

        val notifsBeforeJoin = ApiClient.instance.getNotifications().body()!!
        assertFalse(notifsBeforeJoin.any { it.title == "Modular Patch Session" })

        // Fan joins SYNTH-CREW -> becomes member and receives both newly sent and pre-seeded group alerts
        assertTrue(ApiClient.instance.joinWithInviteCode(InviteCodeRequest("SYNTH-CREW")).isSuccessful)
        val notifsAfterJoin = ApiClient.instance.getNotifications().body()!!
        assertTrue(notifsAfterJoin.any { it.title == "Modular Patch Session" && it.groupName == "Modular Synth Crew" })
        assertTrue(notifsAfterJoin.any { it.title == "Eurorack Patch Notes + WAV Stems" })

        val synthDetail = ApiClient.instance.getInviteGroupDetail("SYNTH-CREW").body()!!
        assertTrue(synthDetail.members.orEmpty().any { it.displayName == "Alex Fan" })

        val subs = ApiClient.instance.getSubscriptions().body()!!
        assertTrue(subs.any { it.stageName == "DJ Nova" && it.inviteCode == "SYNTH-CREW" && it.groupName == "Modular Synth Crew" })

        // 5. Artist analytics includes 8-month history & all invite groups
        val artistAnalytics = ApiClient.instance.getArtistAnalytics().body()!!
        assertEquals(8, artistAnalytics.monthlyActivity.orEmpty().size)
        assertTrue(artistAnalytics.groupActivity.orEmpty().any { it.code == "VIP-BACKSTAGE" })
        assertTrue(artistAnalytics.groupActivity.orEmpty().any { it.code == "STUDIO-BETA" })
        assertTrue(artistAnalytics.groupActivity.orEmpty().any { it.code == created.code })

        // 6. Admin analytics includes 5 pre-approved artists and dynamically updates on approve/revoke
        val adminBefore = ApiClient.instance.getAdminAnalytics().body()!!
        assertEquals(5, adminBefore.totalApprovedArtists)
        assertEquals(8, adminBefore.globalMonthlyActivity.orEmpty().size)
        assertTrue(adminBefore.approvedArtists.orEmpty().any { it.stageName == "DJ Nova" })
        assertTrue(adminBefore.approvedArtists.orEmpty().any { it.stageName == "Echo Pulse" })
        assertTrue(adminBefore.approvedArtists.orEmpty().any { it.stageName == "Velvet Circuit" })
        assertTrue(adminBefore.approvedArtists.orEmpty().any { it.stageName == "Prism Echo" })
        assertFalse(adminBefore.approvedArtists.orEmpty().any { it.stageName == "Solaris Live" })

        assertTrue(ApiClient.instance.verifyArtist(5, VerifyArtistRequest(approved = true)).isSuccessful)
        val adminAfter = ApiClient.instance.getAdminAnalytics().body()!!
        assertEquals(adminBefore.totalApprovedArtists + 1, adminAfter.totalApprovedArtists)
        assertTrue(adminAfter.approvedArtists.orEmpty().any { it.stageName == "Solaris Live" })

        val telemetryWithAnalytics = ApiClient.instance.getBleTelemetry().body()!!
        assertNotNull(telemetryWithAnalytics.platformAnalytics)
        assertEquals(adminAfter.totalApprovedArtists, telemetryWithAnalytics.platformAnalytics?.totalApprovedArtists)
    }

    @Test
    fun expandedMockDataset_exposesPausedFullAndUnlockableGroupFlows() = runTest {
        // 1. Pre-paused group STUDIO-BETA rejects joins until resumed
        val pausedDetail = ApiClient.instance.getInviteGroupDetail("STUDIO-BETA").body()!!
        assertFalse(pausedDetail.active)
        assertEquals(400, ApiClient.instance.joinWithInviteCode(InviteCodeRequest("STUDIO-BETA")).code())

        assertTrue(
            ApiClient.instance.updateInviteCodeStatus("STUDIO-BETA", UpdateInviteCodeStatusRequest(active = true)).isSuccessful,
        )
        assertTrue(ApiClient.instance.joinWithInviteCode(InviteCodeRequest("STUDIO-BETA")).isSuccessful)

        // 2. Sold-out group VINYL-VAULT (10/10) rejects non-members
        val fullDetail = ApiClient.instance.getInviteGroupDetail("VINYL-VAULT").body()!!
        assertEquals(fullDetail.maxUses, fullDetail.uses)
        assertEquals(400, ApiClient.instance.joinWithInviteCode(InviteCodeRequest("VINYL-VAULT")).code())

        // 3. Redeeming BLINK-EARLY and SOLAR-2026 unlocks hidden group-targeted alerts
        val beforeUnlock = ApiClient.instance.getNotifications().body()!!
        assertFalse(beforeUnlock.any { it.inviteCode == "BLINK-EARLY" })
        assertFalse(beforeUnlock.any { it.inviteCode == "SOLAR-2026" })

        assertTrue(ApiClient.instance.joinWithInviteCode(InviteCodeRequest("BLINK-EARLY")).isSuccessful)
        assertTrue(ApiClient.instance.joinWithInviteCode(InviteCodeRequest("SOLAR-2026")).isSuccessful)

        val afterUnlock = ApiClient.instance.getNotifications().body()!!
        assertTrue(afterUnlock.any { it.inviteCode == "BLINK-EARLY" && it.title.contains("Presale") })
        assertTrue(afterUnlock.any { it.inviteCode == "SOLAR-2026" && it.artistName == "Solaris Live" })

        // 4. Revoking an existing approved artist removes them from Admin Platform Analytics
        assertTrue(ApiClient.instance.verifyArtist(4, VerifyArtistRequest(approved = false)).isSuccessful)
        val analyticsAfterRevoke = ApiClient.instance.getAdminAnalytics().body()!!
        assertFalse(analyticsAfterRevoke.approvedArtists.orEmpty().any { it.artistId == 4 })
    }

    @Test
    fun joinWithInviteCode_duplicateJoin_doesNotIncrementUsesOrMemberCounts() = runTest {
        // Pre-seeded code where Alex Fan is already a member
        val beforeVip = ApiClient.instance.getInviteCodes().body()!!.first { it.code == "VIP-BACKSTAGE" }
        assertTrue(ApiClient.instance.joinWithInviteCode(InviteCodeRequest("VIP-BACKSTAGE")).isSuccessful)
        val afterVip = ApiClient.instance.getInviteCodes().body()!!.first { it.code == "VIP-BACKSTAGE" }
        assertEquals(beforeVip.uses, afterVip.uses)
        assertEquals(beforeVip.activeEsp32Count, afterVip.activeEsp32Count)
        val vipSub = ApiClient.instance.getSubscriptions().body()!!.first { it.artistId == 2 }
        assertEquals(beforeVip.uses, vipSub.groupMemberCount)

        // Newly created code with maxUses = 1: second join by same fan stays idempotent
        val created = ApiClient.instance.createInviteCode(
            CreateInviteCodeRequest(maxUses = 1, groupName = "Solo Seat"),
        ).body()!!
        assertTrue(ApiClient.instance.joinWithInviteCode(InviteCodeRequest(created.code)).isSuccessful)
        assertTrue(ApiClient.instance.joinWithInviteCode(InviteCodeRequest(created.code)).isSuccessful)
        val afterDoubleJoin = ApiClient.instance.getInviteCodes().body()!!.first { it.code == created.code }
        assertEquals(1, afterDoubleJoin.uses)
        assertEquals(1, afterDoubleJoin.activeEsp32Count)

        // External artist code: second join does not double-increment groupMemberCount
        assertTrue(ApiClient.instance.joinWithInviteCode(InviteCodeRequest("SOLAR-2026")).isSuccessful)
        val solarAfterFirst = ApiClient.instance.getSubscriptions().body()!!.first { it.artistId == 5 }
        assertTrue(ApiClient.instance.joinWithInviteCode(InviteCodeRequest("SOLAR-2026")).isSuccessful)
        val solarAfterSecond = ApiClient.instance.getSubscriptions().body()!!.first { it.artistId == 5 }
        assertEquals(solarAfterFirst.groupMemberCount, solarAfterSecond.groupMemberCount)
    }

    @Test
    fun unsubscribe_removesAllArtistGroupMemberships_andFiltersGlobalAndGroupNotifications() = runTest {
        // Before unsubscribe, fan is in both NOVA-2026 and VIP-BACKSTAGE and receives DJ Nova alerts
        val notifsBefore = ApiClient.instance.getNotifications().body()!!
        assertTrue(notifsBefore.any { it.artistId == 2 && it.inviteCode == null })
        assertTrue(notifsBefore.any { it.artistId == 2 && it.inviteCode == "VIP-BACKSTAGE" })
        assertTrue(notifsBefore.any { it.artistId == 2 && it.inviteCode == "NOVA-2026" })

        assertTrue(ApiClient.instance.unsubscribe(2).isSuccessful)

        // Fan removed from all DJ Nova invite groups
        val novaMembers = ApiClient.instance.getInviteGroupDetail("NOVA-2026").body()!!.members.orEmpty()
        val vipMembers = ApiClient.instance.getInviteGroupDetail("VIP-BACKSTAGE").body()!!.members.orEmpty()
        assertFalse(novaMembers.any { it.fanId == 1 })
        assertFalse(vipMembers.any { it.fanId == 1 })

        // Both global and group-targeted DJ Nova notifications are filtered out
        val notifsAfter = ApiClient.instance.getNotifications().body()!!
        assertFalse(notifsAfter.any { it.artistId == 2 })
        // Other subscribed artists' notifications remain visible
        assertTrue(notifsAfter.any { it.artistId == 4 })
        assertTrue(notifsAfter.any { it.artistId == 7 })
    }

    @Test
    fun esp32UnpairAndUnsubscribe_syncsFanRosterAndInviteGroupCounts() = runTest {
        val vipBefore = ApiClient.instance.getInviteGroupDetail("VIP-BACKSTAGE").body()!!
        val vipEspBefore = vipBefore.activeEsp32Count
        assertTrue(vipBefore.members.orEmpty().first { it.fanId == 1 }.hasEsp32Connected)

        // Forget ESP32 -> syncs roster, member flag, and group activeEsp32Count
        assertTrue(ApiClient.instance.forgetEsp32().isSuccessful)
        val vipAfterUnpair = ApiClient.instance.getInviteGroupDetail("VIP-BACKSTAGE").body()!!
        assertEquals(vipEspBefore - 1, vipAfterUnpair.activeEsp32Count)
        assertFalse(vipAfterUnpair.members.orEmpty().first { it.fanId == 1 }.hasEsp32Connected)
        assertFalse(ApiClient.instance.getArtistAnalytics().body()!!.fans.orEmpty().first { it.fanId == 1 }.hasEsp32Connected)

        // Unsubscribing while unpaired must NOT decrement activeEsp32Count a second time,
        // and must remove Alex Fan from DJ Nova's fanRoster
        assertTrue(ApiClient.instance.unsubscribe(2).isSuccessful)
        val vipAfterUnsub = ApiClient.instance.getInviteGroupDetail("VIP-BACKSTAGE").body()!!
        assertEquals(vipEspBefore - 1, vipAfterUnsub.activeEsp32Count)
        assertFalse(ApiClient.instance.getArtistAnalytics().body()!!.fans.orEmpty().any { it.fanId == 1 })

        // Re-pair ESP32 and re-join VIP-BACKSTAGE -> restores Alex Fan to roster and increments activeEsp32Count
        assertTrue(ApiClient.instance.updateEsp32(Esp32UpdateRequest("22:33:44:55:66:77", "RePaired_ESP32")).isSuccessful)
        assertTrue(ApiClient.instance.joinWithInviteCode(InviteCodeRequest("VIP-BACKSTAGE")).isSuccessful)
        val vipAfterRejoin = ApiClient.instance.getInviteGroupDetail("VIP-BACKSTAGE").body()!!
        assertEquals(vipEspBefore, vipAfterRejoin.activeEsp32Count)
        assertTrue(vipAfterRejoin.members.orEmpty().any { it.fanId == 1 && it.hasEsp32Connected })
        assertTrue(ApiClient.instance.getArtistAnalytics().body()!!.fans.orEmpty().any { it.fanId == 1 && it.hasEsp32Connected })
    }

    @Test
    fun registerFan_syncsNova2026GroupMembershipAndUses() = runTest {
        val novaBefore = ApiClient.instance.getInviteGroupDetail("NOVA-2026").body()!!
        val usesBefore = novaBefore.uses

        val regResp = ApiClient.instance.register(
            RegisterRequest("Casey Beat", "casey@example.com", "secret123", "FAN"),
        )
        assertTrue(regResp.isSuccessful)

        val novaAfter = ApiClient.instance.getInviteGroupDetail("NOVA-2026").body()!!
        assertEquals(usesBefore + 1, novaAfter.uses)
        assertTrue(novaAfter.members.orEmpty().any { it.displayName == "Casey Beat" && it.email == "casey@example.com" })
    }
}
