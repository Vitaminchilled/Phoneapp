package com.example.phoneapp.api

import com.example.phoneapp.model.FanProfile
import com.example.phoneapp.model.Notification
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path

interface ApiService {

    // ── Auth ──────────────────────────────────────────────
    @POST("auth/login")
    suspend fun login(@Body request: LoginRequest): Response<LoginResponse>

    @POST("auth/register")
    suspend fun register(@Body request: RegisterRequest): Response<LoginResponse>

    @POST("auth/forgot-password")
    suspend fun requestPasswordReset(@Body request: ForgotPasswordRequest): Response<MessageResponse>

    @POST("auth/reset-password")
    suspend fun resetPassword(@Body request: ResetPasswordRequest): Response<MessageResponse>

    // ── Fan Profile & ESP32 ───────────────────────────────
    @GET("fan/profile")
    suspend fun getFanProfile(): Response<FanProfile>

    @PUT("fan/profile/esp32")
    suspend fun updateEsp32(@Body request: Esp32UpdateRequest): Response<FanProfile>

    @DELETE("fan/profile/esp32")
    suspend fun forgetEsp32(): Response<Unit>

    // ── Fan Notifications ─────────────────────────────────
    @GET("fan/notifications")
    suspend fun getNotifications(): Response<List<Notification>>

    @PUT("fan/notifications/{id}/read")
    suspend fun markAsRead(@Path("id") notificationId: Int): Response<Unit>

    // ── Fan Subscriptions ─────────────────────────────────
    @GET("fan/subscriptions")
    suspend fun getSubscriptions(): Response<List<ArtistSummary>>

    @POST("fan/subscriptions/join")
    suspend fun joinWithInviteCode(@Body request: InviteCodeRequest): Response<Unit>

    @DELETE("fan/subscriptions/{artistId}")
    suspend fun unsubscribe(@Path("artistId") artistId: Int): Response<Unit>

    // ── Artist Dashboard ──────────────────────────────────
    @POST("artist/notifications/broadcast")
    suspend fun broadcastNotification(@Body request: BroadcastRequest): Response<BroadcastResponse>

    @POST("artist/invite-codes")
    suspend fun createInviteCode(@Body request: CreateInviteCodeRequest): Response<InviteCodeResponse>

    @GET("artist/invite-codes")
    suspend fun getInviteCodes(): Response<List<InviteCodeResponse>>

    @GET("artist/invite-codes/{code}")
    suspend fun getInviteGroupDetail(@Path("code") code: String): Response<InviteGroupDetailResponse>

    @PATCH("artist/invite-codes/{code}")
    suspend fun updateInviteCodeStatus(
        @Path("code") code: String,
        @Body request: UpdateInviteCodeStatusRequest,
    ): Response<InviteCodeResponse>

    @GET("artist/analytics")
    suspend fun getArtistAnalytics(): Response<ArtistAnalyticsResponse>

    // ── Admin Dashboard ───────────────────────────────────
    @GET("admin/artists/pending")
    suspend fun getArtistVerificationQueue(): Response<List<ArtistVerificationItem>>

    @PATCH("admin/artists/{id}/verify")
    suspend fun verifyArtist(
        @Path("id") artistId: Int,
        @Body request: VerifyArtistRequest,
    ): Response<ArtistVerificationItem>

    @GET("admin/moderation")
    suspend fun getModerationQueue(): Response<List<ModerationItem>>

    @POST("admin/moderation/{id}/action")
    suspend fun submitModerationAction(
        @Path("id") itemId: Int,
        @Body request: ModerationActionRequest,
    ): Response<Unit>

    @GET("admin/telemetry/ble")
    suspend fun getBleTelemetry(): Response<BleTelemetrySummary>

    @GET("admin/analytics")
    suspend fun getAdminAnalytics(): Response<AdminPlatformAnalytics>
}

// Auth models
data class LoginRequest(val email: String, val password: String)
data class LoginResponse(val token: String, val userId: Int, val role: String)
data class RegisterRequest(
    val username: String,
    val email: String,
    val password: String,
    val role: String = "FAN",
)
data class ForgotPasswordRequest(val email: String)
data class ResetPasswordRequest(
    val email: String,
    val resetCode: String,
    val newPassword: String,
)
data class MessageResponse(val message: String)

// Fan models
data class Esp32UpdateRequest(val macAddress: String, val bluetoothName: String)
data class InviteCodeRequest(val inviteCode: String)
data class ArtistSummary(
    val artistId: Int,
    val stageName: String,
    val bio: String?,
    val profilePicture: String?,
    val subscribedAt: String,
    val inviteCode: String? = null,
    val groupName: String? = null,
    val groupDescription: String? = null,
    val groupMemberCount: Int = 0,
)

// Shared analytics models
data class MonthlyActivityPoint(
    val month: String,
    val broadcasts: Int,
    val opens: Int,
    val newFans: Int,
)

data class InviteGroupActivity(
    val code: String,
    val groupName: String,
    val memberCount: Int,
    val activeEsp32Count: Int,
    val broadcastsSent: Int,
    val openRatePercent: Int,
)

// Artist models
data class BroadcastRequest(
    val title: String,
    val message: String,
    val linkUrl: String? = null,
    val linkLabel: String? = null,
    val ledMode: String = "BLINK",
    val targetInviteCode: String? = null,
)
data class BroadcastResponse(
    val broadcastId: Int,
    val recipientCount: Int,
    val status: String,
    val targetInviteCode: String? = null,
    val targetGroupName: String? = null,
)
data class CreateInviteCodeRequest(
    val maxUses: Int = 50,
    val expiresInDays: Int = 7,
    val groupName: String? = null,
    val description: String? = null,
)
data class InviteCodeResponse(
    val code: String,
    val uses: Int,
    val maxUses: Int,
    val expiresAt: String,
    val active: Boolean = true,
    val groupName: String? = null,
    val description: String? = null,
    val activeEsp32Count: Int = 0,
    val broadcastsSent: Int = 0,
)
data class UpdateInviteCodeStatusRequest(
    val active: Boolean,
)
data class InviteGroupMember(
    val fanId: Int,
    val displayName: String,
    val email: String,
    val hasEsp32Connected: Boolean,
    val esp32Name: String? = null,
    val esp32MacAddress: String? = null,
    val joinedAt: String,
    val alertsOpened: Int = 0,
    val alertsReceived: Int = 0,
    val lastActiveAt: String? = null,
)
data class InviteGroupDetailResponse(
    val code: String,
    val groupName: String,
    val description: String,
    val uses: Int,
    val maxUses: Int,
    val expiresAt: String,
    val active: Boolean,
    val activeEsp32Count: Int,
    val broadcastsSent: Int,
    val averageOpenRatePercent: Int,
    val members: List<InviteGroupMember>? = null,
    val monthlyActivity: List<MonthlyActivityPoint>? = null,
)
data class FanRosterEntry(
    val fanId: Int,
    val displayName: String,
    val hasEsp32Connected: Boolean,
    val joinedAt: String,
    val groupName: String? = null,
    val inviteCode: String? = null,
)
data class ArtistAnalyticsResponse(
    val totalSubscribers: Int,
    val activeEsp32Devices: Int,
    val broadcastsSent: Int,
    val averageOpenRatePercent: Int,
    val fans: List<FanRosterEntry>? = null,
    val monthlyActivity: List<MonthlyActivityPoint>? = null,
    val groupActivity: List<InviteGroupActivity>? = null,
)

// Admin models
data class ArtistVerificationItem(
    val artistId: Int,
    val stageName: String,
    val email: String,
    val status: String,
    val submittedAt: String,
)
data class VerifyArtistRequest(
    val approved: Boolean,
    val reason: String? = null,
)
data class ModerationItem(
    val itemId: Int,
    val artistName: String,
    val title: String,
    val reason: String,
    val reportedAt: String,
)
data class ModerationActionRequest(
    val action: String, // "DISMISS" or "REMOVE"
)
data class BleTelemetryEvent(
    val macAddress: String,
    val eventType: String,
    val timestamp: String,
)
data class AdminArtistAnalyticsItem(
    val artistId: Int,
    val stageName: String,
    val email: String,
    val totalSubscribers: Int,
    val activeEsp32Devices: Int,
    val broadcastsSent: Int,
    val averageOpenRatePercent: Int,
    val inviteGroupCount: Int,
    val monthlyActivity: List<MonthlyActivityPoint>? = null,
    val groupActivity: List<InviteGroupActivity>? = null,
)
data class AdminPlatformAnalytics(
    val totalApprovedArtists: Int,
    val totalFans: Int,
    val totalBroadcasts: Int,
    val totalActiveEsp32s: Int,
    val globalOpenRatePercent: Int,
    val globalMonthlyActivity: List<MonthlyActivityPoint>? = null,
    val approvedArtists: List<AdminArtistAnalyticsItem>? = null,
)
data class BleTelemetrySummary(
    val activeNodes: Int,
    val disconnectsLast24h: Int,
    val writeRetriesLast24h: Int,
    val solidOnNodes: Int,
    val blinkingNodes: Int,
    val recentEvents: List<BleTelemetryEvent> = emptyList(),
    val platformAnalytics: AdminPlatformAnalytics? = null,
)
