package com.example.phoneapp.api

import com.example.phoneapp.model.FanProfile
import com.example.phoneapp.model.Notification
import com.example.phoneapp.model.User
import retrofit2.Response
import retrofit2.http.*

interface ApiService {

    // Auth
    @POST("auth/login")
    suspend fun login(@Body request: LoginRequest): Response<LoginResponse>

    // Fan profile
    @GET("fan/profile")
    suspend fun getFanProfile(): Response<FanProfile>

    @PUT("fan/profile/esp32")
    suspend fun updateEsp32(@Body request: Esp32UpdateRequest): Response<FanProfile>

    // Notifications
    @GET("fan/notifications")
    suspend fun getNotifications(): Response<List<Notification>>

    @PUT("fan/notifications/{id}/read")
    suspend fun markAsRead(@Path("id") notificationId: Int): Response<Unit>

    // Subscriptions
    @GET("fan/subscriptions")
    suspend fun getSubscriptions(): Response<List<ArtistSummary>>

    @POST("fan/subscriptions/join")
    suspend fun joinWithInviteCode(@Body request: InviteCodeRequest): Response<Unit>

    @DELETE("fan/subscriptions/{artistId}")
    suspend fun unsubscribe(@Path("artistId") artistId: Int): Response<Unit>
}

// Request/Response data classes
data class LoginRequest(val email: String, val password: String)
data class LoginResponse(val token: String, val userId: Int, val role: String)
data class Esp32UpdateRequest(val macAddress: String, val bluetoothName: String)
data class InviteCodeRequest(val inviteCode: String)
data class ArtistSummary(
    val artistId: Int,
    val stageName: String,
    val bio: String?,
    val profilePicture: String?,
    val subscribedAt: String
)