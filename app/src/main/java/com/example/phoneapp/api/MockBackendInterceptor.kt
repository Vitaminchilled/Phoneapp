package com.example.phoneapp.api

import com.example.phoneapp.model.FanProfile
import com.example.phoneapp.model.Notification
import com.google.gson.Gson
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import java.util.Locale

/**
 * In-memory stateful OkHttp interceptor that mocks all 21 ApiService endpoints
 * whenever the app is running against the placeholder API_BASE_URL (or when
 * mock mode is explicitly enabled). Automatically bypassed as soon as a live
 * AWS endpoint is configured.
 */
object MockBackendInterceptor : Interceptor {

    const val DEMO_RESET_CODE = "123456"

    private val gson = Gson()
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private data class MockAccount(
        val userId: Int,
        val username: String,
        val email: String,
        var password: String,
        val role: String,
    )

    private val lock = Any()
    private var nextUserId = 20
    private var nextNotificationId = 200
    private var nextBroadcastId = 500
    private var nextInviteSuffix = 100

    private val accounts = mutableListOf<MockAccount>()
    private lateinit var fanProfile: FanProfile
    private val notifications = mutableListOf<Notification>()
    private val subscriptions = mutableListOf<ArtistSummary>()
    private val inviteCodes = mutableListOf<InviteCodeResponse>()
    private val inviteCodeToArtist = mutableMapOf<String, ArtistSummary>()
    private val fanRoster = mutableListOf<FanRosterEntry>()
    private var broadcastsSent = 0
    private val verificationQueue = mutableListOf<ArtistVerificationItem>()
    private val moderationQueue = mutableListOf<ModerationItem>()
    private val telemetryEvents = mutableListOf<BleTelemetryEvent>()
    private var activeNodesCount = 94
    private var solidOnNodesCount = 28
    private var blinkingNodesCount = 14

    init {
        reset()
    }

    /** Resets all in-memory mock data back to the initial rich seed dataset. */
    fun reset() = synchronized(lock) {
        nextUserId = 20
        nextNotificationId = 200
        nextBroadcastId = 500
        nextInviteSuffix = 100
        activeNodesCount = 94
        solidOnNodesCount = 28
        blinkingNodesCount = 14

        accounts.clear()
        accounts.addAll(
            listOf(
                MockAccount(1, "Alex Fan", "fan@mock.com", "password", "FAN"),
                MockAccount(2, "DJ Nova", "artist@mock.com", "password", "ARTIST"),
                MockAccount(3, "Platform Admin", "admin@mock.com", "password", "ADMIN"),
                MockAccount(5, "Solaris Live", "solaris@creators.example.com", "password", "ARTIST"),
                MockAccount(6, "Luna Synth", "luna@creators.example.com", "password", "ARTIST"),
                MockAccount(11, "Maya Chen", "maya@fans.example.com", "password", "FAN"),
            ),
        )

        fanProfile = FanProfile(
            fanId = 1,
            displayName = "Alex Fan",
            esp32MacAddress = "AA:BB:CC:11:22:33",
            bluetoothName = "ESP32_Command_Node",
        )

        notifications.clear()
        notifications.addAll(
            listOf(
                Notification(
                    notificationId = 101,
                    artistId = 2,
                    title = "Live Studio Stream Starting!",
                    message = "DJ Nova just went live with a new modular synth set.",
                    linkUrl = "https://example.com/live",
                    linkLabel = "Watch Stream",
                    createdAt = "2026-12-08 20:15",
                    readStatus = false,
                    delivered = true,
                ),
                Notification(
                    notificationId = 102,
                    artistId = 4,
                    title = "Limited Vinyl Pre-Order Open",
                    message = "Echo Pulse dropped 250 signed pressings for subscribers.",
                    linkUrl = "https://example.com/vinyl",
                    linkLabel = "Pre-Order",
                    createdAt = "2026-12-08 18:30",
                    readStatus = false,
                    delivered = true,
                ),
                Notification(
                    notificationId = 104,
                    artistId = 7,
                    title = "Secret Rooftop Set Tonight",
                    message = "Midnight Drift is unlocking 40 VIP wristbands at 9 PM.",
                    linkUrl = "https://example.com/rooftop",
                    linkLabel = "Claim Pass",
                    createdAt = "2026-12-08 16:45",
                    readStatus = false,
                    delivered = true,
                ),
                Notification(
                    notificationId = 105,
                    artistId = 2,
                    title = "New Analog Synth Pack Released",
                    message = "Download 32 studio stems free for Blink subscribers.",
                    linkUrl = "https://example.com/stems",
                    linkLabel = "Download Pack",
                    createdAt = "2026-12-08 11:20",
                    readStatus = true,
                    delivered = true,
                ),
                Notification(
                    notificationId = 106,
                    artistId = 4,
                    title = "Soundcheck Behind-the-Scenes",
                    message = "Echo Pulse shared rehearsal photos from Tokyo Dome.",
                    linkUrl = null,
                    linkLabel = null,
                    createdAt = "2026-12-07 22:10",
                    readStatus = true,
                    delivered = true,
                ),
                Notification(
                    notificationId = 103,
                    artistId = 2,
                    title = "Welcome to Blink ESP32 Alerts",
                    message = "Pair your ESP32_Command_Node to blink when artists go live.",
                    linkUrl = null,
                    linkLabel = null,
                    createdAt = "2026-12-07 14:00",
                    readStatus = true,
                    delivered = true,
                ),
            ),
        )

        subscriptions.clear()
        subscriptions.addAll(
            listOf(
                ArtistSummary(
                    artistId = 2,
                    stageName = "DJ Nova",
                    bio = "Synthwave & live modular sets",
                    profilePicture = null,
                    subscribedAt = "2026-10-12",
                ),
                ArtistSummary(
                    artistId = 4,
                    stageName = "Echo Pulse",
                    bio = "Indie electronic duo",
                    profilePicture = null,
                    subscribedAt = "2026-11-03",
                ),
                ArtistSummary(
                    artistId = 7,
                    stageName = "Midnight Drift",
                    bio = "Deep house & rooftop sessions",
                    profilePicture = null,
                    subscribedAt = "2026-11-19",
                ),
            ),
        )

        inviteCodes.clear()
        inviteCodes.addAll(
            listOf(
                InviteCodeResponse("NOVA-2026", uses = 12, maxUses = 50, expiresAt = "2026-12-31", active = true),
                InviteCodeResponse("VIP-BACKSTAGE", uses = 5, maxUses = 10, expiresAt = "2026-12-20", active = true),
                InviteCodeResponse("BLINK-EARLY", uses = 24, maxUses = 30, expiresAt = "2026-12-28", active = true),
                InviteCodeResponse("SYNTH-CREW", uses = 8, maxUses = 25, expiresAt = "2027-01-15", active = true),
            ),
        )

        inviteCodeToArtist.clear()
        inviteCodeToArtist["NOVA-2026"] = ArtistSummary(
            artistId = 2,
            stageName = "DJ Nova",
            bio = "Synthwave & live modular sets",
            profilePicture = null,
            subscribedAt = "2026-12-08",
        )
        inviteCodeToArtist["SOLAR-2026"] = ArtistSummary(
            artistId = 5,
            stageName = "Solaris Live",
            bio = "Ambient guitar & analog visuals",
            profilePicture = null,
            subscribedAt = "2026-12-08",
        )
        inviteCodeToArtist["LUNA-VIP"] = ArtistSummary(
            artistId = 6,
            stageName = "Luna Synth",
            bio = "Dream pop & midnight sessions",
            profilePicture = null,
            subscribedAt = "2026-12-08",
        )
        inviteCodeToArtist["KAI-LIVE"] = ArtistSummary(
            artistId = 8,
            stageName = "Kai Horizon",
            bio = "Melodic techno & laser lighting",
            profilePicture = null,
            subscribedAt = "2026-12-08",
        )
        inviteCodeToArtist["AURORA-99"] = ArtistSummary(
            artistId = 9,
            stageName = "Aurora Bass",
            bio = "Future bass & drum pads",
            profilePicture = null,
            subscribedAt = "2026-12-08",
        )

        fanRoster.clear()
        fanRoster.addAll(
            listOf(
                FanRosterEntry(1, "Alex Fan", hasEsp32Connected = true, joinedAt = "2026-10-12"),
                FanRosterEntry(11, "Maya Chen", hasEsp32Connected = true, joinedAt = "2026-10-20"),
                FanRosterEntry(12, "Jordan Lee", hasEsp32Connected = false, joinedAt = "2026-11-05"),
                FanRosterEntry(13, "Samira Patel", hasEsp32Connected = true, joinedAt = "2026-11-28"),
                FanRosterEntry(14, "Liam Brooks", hasEsp32Connected = true, joinedAt = "2026-12-01"),
                FanRosterEntry(15, "Chloe Rivera", hasEsp32Connected = true, joinedAt = "2026-12-03"),
                FanRosterEntry(16, "Devon Park", hasEsp32Connected = false, joinedAt = "2026-12-05"),
                FanRosterEntry(17, "Nadia Kim", hasEsp32Connected = true, joinedAt = "2026-12-07"),
            ),
        )
        broadcastsSent = 19

        verificationQueue.clear()
        verificationQueue.addAll(
            listOf(
                ArtistVerificationItem(
                    artistId = 5,
                    stageName = "Solaris Live",
                    email = "solaris@creators.example.com",
                    status = "PENDING",
                    submittedAt = "2026-12-08 09:10",
                ),
                ArtistVerificationItem(
                    artistId = 6,
                    stageName = "Luna Synth",
                    email = "luna@creators.example.com",
                    status = "PENDING",
                    submittedAt = "2026-12-08 11:45",
                ),
                ArtistVerificationItem(
                    artistId = 8,
                    stageName = "Kai Horizon",
                    email = "kai@creators.example.com",
                    status = "PENDING",
                    submittedAt = "2026-12-08 14:20",
                ),
                ArtistVerificationItem(
                    artistId = 9,
                    stageName = "Aurora Bass",
                    email = "aurora@creators.example.com",
                    status = "PENDING",
                    submittedAt = "2026-12-08 16:05",
                ),
                ArtistVerificationItem(
                    artistId = 2,
                    stageName = "DJ Nova",
                    email = "artist@mock.com",
                    status = "APPROVED",
                    submittedAt = "2026-10-01 16:00",
                ),
                ArtistVerificationItem(
                    artistId = 10,
                    stageName = "Static Wave",
                    email = "static@creators.example.com",
                    status = "REVOKED",
                    submittedAt = "2026-11-12 13:15",
                ),
            ),
        )

        moderationQueue.clear()
        moderationQueue.addAll(
            listOf(
                ModerationItem(
                    itemId = 301,
                    artistName = "Neon Beats",
                    title = "Flash Sale Spam Link",
                    reason = "Reported for repetitive promotional links",
                    reportedAt = "2026-12-08 17:20",
                ),
                ModerationItem(
                    itemId = 302,
                    artistName = "Static Wave",
                    title = "Unverified Giveaway URL",
                    reason = "External URL failed safety check",
                    reportedAt = "2026-12-08 19:05",
                ),
                ModerationItem(
                    itemId = 303,
                    artistName = "Bassline Bot",
                    title = "Mass Blink LED Flood",
                    reason = "Triggered 12 rapid alert broadcasts in 5 minutes",
                    reportedAt = "2026-12-08 20:10",
                ),
                ModerationItem(
                    itemId = 304,
                    artistName = "Glitch Promo",
                    title = "Misleading Concert Ticket Link",
                    reason = "Flagged by 6 fans for broken checkout domain",
                    reportedAt = "2026-12-08 21:02",
                ),
            ),
        )

        telemetryEvents.clear()
        telemetryEvents.addAll(
            listOf(
                BleTelemetryEvent("AA:BB:CC:11:22:33", "CONNECTED", "2026-12-08 21:55"),
                BleTelemetryEvent("AA:BB:CC:11:22:33", "HEARTBEAT_OK", "2026-12-08 21:58"),
                BleTelemetryEvent("DD:EE:FF:44:55:66", "STATE_ON_ACK", "2026-12-08 21:59"),
                BleTelemetryEvent("11:22:33:77:88:99", "RECONNECT_BACKOFF", "2026-12-08 22:01"),
                BleTelemetryEvent("AA:BB:CC:11:22:33", "STATE_BLINK_ACK", "2026-12-08 22:04"),
                BleTelemetryEvent("44:55:66:AA:BB:01", "CONNECTED", "2026-12-08 22:06"),
                BleTelemetryEvent("44:55:66:AA:BB:01", "HEARTBEAT_OK", "2026-12-08 22:09"),
                BleTelemetryEvent("77:88:99:CC:DD:02", "WRITE_RETRY_SUCCESS", "2026-12-08 22:11"),
                BleTelemetryEvent("AA:BB:CC:11:22:33", "STATE_OFF_ACK", "2026-12-08 22:14"),
                BleTelemetryEvent("22:33:44:EE:FF:05", "STATE_BLINK_ACK", "2026-12-08 22:18"),
            ),
        )
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (!ApiClient.isUsingMockBackend()) {
            return chain.proceed(request)
        }
        return handleMockRequest(request)
    }

    private fun handleMockRequest(request: Request): Response = synchronized(lock) {
        val method = request.method.uppercase(Locale.US)
        val path = normalizeEndpointPath(request.url.encodedPath)
        val bodyText = readRequestBody(request)

        return when {
            // ── Auth ──────────────────────────────────────────────
            method == "POST" && path == "/auth/login" -> handleLogin(request, bodyText)
            method == "POST" && path == "/auth/register" -> handleRegister(request, bodyText)
            method == "POST" && path == "/auth/forgot-password" -> handleForgotPassword(request, bodyText)
            method == "POST" && path == "/auth/reset-password" -> handleResetPassword(request, bodyText)

            // ── Fan Profile & ESP32 ───────────────────────────────
            method == "GET" && path == "/fan/profile" ->
                jsonResponse(request, 200, fanProfile)
            method == "PUT" && path == "/fan/profile/esp32" -> {
                val req = gson.fromJson(bodyText, Esp32UpdateRequest::class.java)
                val wasUnpaired = fanProfile.esp32MacAddress.isNullOrBlank()
                fanProfile = fanProfile.copy(
                    esp32MacAddress = req.macAddress,
                    bluetoothName = req.bluetoothName,
                )
                if (wasUnpaired) activeNodesCount += 1
                telemetryEvents.add(0, BleTelemetryEvent(req.macAddress, "DEVICE_PAIRED", "Just now"))
                jsonResponse(request, 200, fanProfile)
            }
            method == "DELETE" && path == "/fan/profile/esp32" -> {
                val oldMac = fanProfile.esp32MacAddress ?: "UNKNOWN"
                if (!fanProfile.esp32MacAddress.isNullOrBlank() && activeNodesCount > 0) {
                    activeNodesCount -= 1
                }
                fanProfile = fanProfile.copy(esp32MacAddress = null, bluetoothName = null)
                telemetryEvents.add(0, BleTelemetryEvent(oldMac, "DEVICE_UNPAIRED", "Just now"))
                jsonResponse(request, 200, MessageResponse("ESP32 unpaired"))
            }

            // ── Fan Notifications ─────────────────────────────────
            method == "GET" && path == "/fan/notifications" ->
                jsonResponse(request, 200, notifications.toList())
            method == "PUT" && path.matches(Regex("^/fan/notifications/\\d+/read$")) -> {
                val id = path.split("/")[3].toInt()
                val found = notifications.firstOrNull { it.notificationId == id }
                if (found != null) {
                    found.readStatus = true
                    jsonResponse(request, 200, MessageResponse("Marked as read"))
                } else {
                    jsonResponse(request, 404, MessageResponse("Notification not found"))
                }
            }

            // ── Fan Subscriptions ─────────────────────────────────
            method == "GET" && path == "/fan/subscriptions" ->
                jsonResponse(request, 200, subscriptions.toList())
            method == "POST" && path == "/fan/subscriptions/join" ->
                handleJoinWithInviteCode(request, bodyText)
            method == "DELETE" && path.matches(Regex("^/fan/subscriptions/\\d+$")) -> {
                val artistId = path.substringAfterLast("/").toInt()
                subscriptions.removeAll { it.artistId == artistId }
                jsonResponse(request, 200, MessageResponse("Unsubscribed"))
            }

            // ── Artist Dashboard ──────────────────────────────────
            method == "POST" && path == "/artist/notifications/broadcast" ->
                handleBroadcast(request, bodyText)
            method == "POST" && path == "/artist/invite-codes" ->
                handleCreateInviteCode(request, bodyText)
            method == "GET" && path == "/artist/invite-codes" ->
                jsonResponse(request, 200, inviteCodes.toList())
            method == "GET" && path == "/artist/analytics" -> {
                val activeDevices = fanRoster.count { it.hasEsp32Connected } + 88
                val summary = ArtistAnalyticsResponse(
                    totalSubscribers = fanRoster.size + 140,
                    activeEsp32Devices = activeDevices,
                    broadcastsSent = broadcastsSent,
                    averageOpenRatePercent = 86,
                    fans = fanRoster.toList(),
                )
                jsonResponse(request, 200, summary)
            }

            // ── Admin Dashboard ───────────────────────────────────
            method == "GET" && path == "/admin/artists/pending" ->
                jsonResponse(request, 200, verificationQueue.toList())
            method == "PATCH" && path.matches(Regex("^/admin/artists/\\d+/verify$")) ->
                handleVerifyArtist(request, path, bodyText)
            method == "GET" && path == "/admin/moderation" ->
                jsonResponse(request, 200, moderationQueue.toList())
            method == "POST" && path.matches(Regex("^/admin/moderation/\\d+/action$")) ->
                handleModerationAction(request, path, bodyText)
            method == "GET" && path == "/admin/telemetry/ble" -> {
                val summary = BleTelemetrySummary(
                    activeNodes = activeNodesCount,
                    disconnectsLast24h = 6,
                    writeRetriesLast24h = 11,
                    solidOnNodes = solidOnNodesCount,
                    blinkingNodes = blinkingNodesCount,
                    recentEvents = telemetryEvents.take(20),
                )
                jsonResponse(request, 200, summary)
            }

            else -> jsonResponse(request, 404, MessageResponse("No mock handler for $method $path"))
        }
    }

    private fun handleLogin(request: Request, bodyText: String): Response {
        val req = gson.fromJson(bodyText, LoginRequest::class.java)
        val account = accounts.firstOrNull {
            it.email.equals(req.email.trim(), ignoreCase = true) && it.password == req.password
        } ?: return jsonResponse(request, 401, MessageResponse("Invalid email or password"))

        val token = "mock_${account.role.lowercase(Locale.US)}_token_${account.userId}"
        return jsonResponse(request, 200, LoginResponse(token, account.userId, account.role))
    }

    private fun handleRegister(request: Request, bodyText: String): Response {
        val req = gson.fromJson(bodyText, RegisterRequest::class.java)
        val email = req.email.trim()
        if (accounts.any { it.email.equals(email, ignoreCase = true) }) {
            return jsonResponse(request, 409, MessageResponse("An account with this email already exists"))
        }
        val role = req.role.uppercase(Locale.US).ifBlank { "FAN" }
        val newAccount = MockAccount(
            userId = nextUserId++,
            username = req.username.trim().ifBlank { "New User" },
            email = email,
            password = req.password,
            role = role,
        )
        accounts.add(newAccount)
        if (role == "ARTIST") {
            verificationQueue.add(
                0,
                ArtistVerificationItem(
                    artistId = newAccount.userId,
                    stageName = newAccount.username,
                    email = newAccount.email,
                    status = "PENDING",
                    submittedAt = "Just now",
                ),
            )
        } else if (role == "FAN") {
            fanRoster.add(
                0,
                FanRosterEntry(
                    fanId = newAccount.userId,
                    displayName = newAccount.username,
                    hasEsp32Connected = false,
                    joinedAt = "Just now",
                ),
            )
        }
        val token = "mock_${role.lowercase(Locale.US)}_token_${newAccount.userId}"
        return jsonResponse(request, 200, LoginResponse(token, newAccount.userId, role))
    }

    private fun handleForgotPassword(request: Request, bodyText: String): Response {
        val req = gson.fromJson(bodyText, ForgotPasswordRequest::class.java)
        return jsonResponse(
            request,
            200,
            MessageResponse("Reset code sent to ${req.email.trim()} (Demo code: $DEMO_RESET_CODE)"),
        )
    }

    private fun handleResetPassword(request: Request, bodyText: String): Response {
        val req = gson.fromJson(bodyText, ResetPasswordRequest::class.java)
        if (req.resetCode.trim() != DEMO_RESET_CODE) {
            return jsonResponse(request, 400, MessageResponse("Invalid reset code (try $DEMO_RESET_CODE)"))
        }
        val account = accounts.firstOrNull { it.email.equals(req.email.trim(), ignoreCase = true) }
        if (account != null) {
            account.password = req.newPassword
        }
        return jsonResponse(request, 200, MessageResponse("Password updated successfully"))
    }

    private fun handleJoinWithInviteCode(request: Request, bodyText: String): Response {
        val req = gson.fromJson(bodyText, InviteCodeRequest::class.java)
        val normalized = req.inviteCode.trim().uppercase(Locale.US)
        val matchedArtist = inviteCodeToArtist[normalized]
            ?: return jsonResponse(request, 404, MessageResponse("Invalid invite code"))

        val codeIdx = inviteCodes.indexOfFirst { it.code.equals(normalized, ignoreCase = true) }
        if (codeIdx >= 0) {
            val current = inviteCodes[codeIdx]
            if (!current.active || current.uses >= current.maxUses) {
                return jsonResponse(request, 400, MessageResponse("Invite code has expired or reached max uses"))
            }
            inviteCodes[codeIdx] = current.copy(uses = current.uses + 1)
        }

        if (subscriptions.none { it.artistId == matchedArtist.artistId }) {
            subscriptions.add(0, matchedArtist)
        }
        return jsonResponse(request, 200, MessageResponse("Joined ${matchedArtist.stageName}"))
    }

    private fun handleBroadcast(request: Request, bodyText: String): Response {
        val req = gson.fromJson(bodyText, BroadcastRequest::class.java)
        broadcastsSent += 1
        val normalizedMode = req.ledMode.uppercase(Locale.US)
        when (normalizedMode) {
            "BLINK" -> blinkingNodesCount += 1
            "SOLID_ON" -> solidOnNodesCount += 1
            "OFF" -> if (blinkingNodesCount > 0) blinkingNodesCount -= 1
        }
        val newNotif = Notification(
            notificationId = nextNotificationId++,
            artistId = 2,
            title = req.title,
            message = req.message,
            linkUrl = req.linkUrl,
            linkLabel = req.linkLabel,
            createdAt = "Just now",
            readStatus = false,
            delivered = true,
        )
        notifications.add(0, newNotif)
        telemetryEvents.add(
            0,
            BleTelemetryEvent(
                macAddress = fanProfile.esp32MacAddress ?: "AA:BB:CC:11:22:33",
                eventType = "BROADCAST_$normalizedMode",
                timestamp = "Just now",
            ),
        )
        return jsonResponse(
            request,
            200,
            BroadcastResponse(
                broadcastId = nextBroadcastId++,
                recipientCount = fanRoster.size + 140,
                status = "SENT",
            ),
        )
    }

    private fun handleCreateInviteCode(request: Request, bodyText: String): Response {
        val req = gson.fromJson(bodyText, CreateInviteCodeRequest::class.java)
        val code = "NOVA-${nextInviteSuffix++}"
        val created = InviteCodeResponse(
            code = code,
            uses = 0,
            maxUses = req.maxUses.coerceAtLeast(1),
            expiresAt = "2026-12-31",
            active = true,
        )
        inviteCodes.add(0, created)
        inviteCodeToArtist[code] = ArtistSummary(
            artistId = 2,
            stageName = "DJ Nova",
            bio = "Synthwave & live modular sets",
            profilePicture = null,
            subscribedAt = "2026-12-08",
        )
        return jsonResponse(request, 200, created)
    }

    private fun handleVerifyArtist(request: Request, path: String, bodyText: String): Response {
        val artistId = path.split("/")[3].toInt()
        val req = gson.fromJson(bodyText, VerifyArtistRequest::class.java)
        val idx = verificationQueue.indexOfFirst { it.artistId == artistId }
        if (idx < 0) {
            return jsonResponse(request, 404, MessageResponse("Artist not found"))
        }
        val updated = verificationQueue[idx].copy(
            status = if (req.approved) "APPROVED" else "REVOKED",
        )
        verificationQueue[idx] = updated
        telemetryEvents.add(
            0,
            BleTelemetryEvent(
                macAddress = "ADMIN-AUDIT",
                eventType = if (req.approved) "ARTIST_${artistId}_APPROVED" else "ARTIST_${artistId}_REVOKED",
                timestamp = "Just now",
            ),
        )
        return jsonResponse(request, 200, updated)
    }

    private fun handleModerationAction(request: Request, path: String, bodyText: String): Response {
        val itemId = path.split("/")[3].toInt()
        val req = gson.fromJson(bodyText, ModerationActionRequest::class.java)
        val target = moderationQueue.firstOrNull { it.itemId == itemId }
            ?: return jsonResponse(request, 404, MessageResponse("Moderation item not found"))

        moderationQueue.removeAll { it.itemId == itemId }
        if (req.action.equals("REMOVE", ignoreCase = true)) {
            notifications.removeAll { it.title.equals(target.title, ignoreCase = true) }
        }
        telemetryEvents.add(
            0,
            BleTelemetryEvent(
                macAddress = "ADMIN-MOD",
                eventType = "MOD_${itemId}_${req.action.uppercase(Locale.US)}",
                timestamp = "Just now",
            ),
        )
        return jsonResponse(request, 200, MessageResponse("Moderation action ${req.action} applied"))
    }

    private fun normalizeEndpointPath(encodedPath: String): String {
        val trimmed = if (encodedPath.startsWith("/prod/")) {
            encodedPath.removePrefix("/prod")
        } else {
            encodedPath
        }
        return if (trimmed.startsWith("/")) trimmed else "/$trimmed"
    }

    private fun readRequestBody(request: Request): String {
        val body = request.body ?: return ""
        val buffer = Buffer()
        body.writeTo(buffer)
        return buffer.readUtf8()
    }

    private fun jsonResponse(request: Request, code: Int, payload: Any): Response {
        val json = gson.toJson(payload)
        return Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message(if (code in 200..299) "OK" else "Error")
            .body(json.toResponseBody(jsonMediaType))
            .build()
    }
}
