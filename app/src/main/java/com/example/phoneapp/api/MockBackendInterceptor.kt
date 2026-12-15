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
 * In-memory stateful OkHttp interceptor that mocks all ApiService endpoints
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
    private val inviteGroupMembers = mutableMapOf<String, MutableList<InviteGroupMember>>()
    private val inviteGroupMonthlyActivity = mutableMapOf<String, MutableList<MonthlyActivityPoint>>()
    private val fanJoinedCodes = mutableSetOf<String>()
    private val fanRoster = mutableListOf<FanRosterEntry>()
    private val artistMonthlyActivity = mutableListOf<MonthlyActivityPoint>()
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
        nextUserId = 40
        nextNotificationId = 300
        nextBroadcastId = 600
        nextInviteSuffix = 100
        activeNodesCount = 248
        solidOnNodesCount = 64
        blinkingNodesCount = 42

        accounts.clear()
        accounts.addAll(
            listOf(
                MockAccount(1, "Alex Fan", "fan@mock.com", "password", "FAN"),
                MockAccount(2, "DJ Nova", "artist@mock.com", "password", "ARTIST"),
                MockAccount(3, "Platform Admin", "admin@mock.com", "password", "ADMIN"),
                MockAccount(4, "Echo Pulse", "echo@creators.example.com", "password", "ARTIST"),
                MockAccount(5, "Solaris Live", "solaris@creators.example.com", "password", "ARTIST"),
                MockAccount(6, "Luna Synth", "luna@creators.example.com", "password", "ARTIST"),
                MockAccount(7, "Midnight Drift", "drift@creators.example.com", "password", "ARTIST"),
                MockAccount(8, "Kai Horizon", "kai@creators.example.com", "password", "ARTIST"),
                MockAccount(9, "Aurora Bass", "aurora@creators.example.com", "password", "ARTIST"),
                MockAccount(10, "Velvet Circuit", "velvet@creators.example.com", "password", "ARTIST"),
                MockAccount(21, "Prism Echo", "prism@creators.example.com", "password", "ARTIST"),
                MockAccount(22, "Koda Waves", "koda@creators.example.com", "password", "ARTIST"),
                MockAccount(11, "Maya Chen", "maya@fans.example.com", "password", "FAN"),
                MockAccount(12, "Jordan Lee", "jordan.lee@fans.example.com", "password", "FAN"),
            ),
        )

        fanProfile = FanProfile(
            fanId = 1,
            displayName = "Alex Fan",
            esp32MacAddress = "AA:BB:CC:11:22:33",
            bluetoothName = "ESP32_Command_Node",
        )

        fanJoinedCodes.clear()
        fanJoinedCodes.addAll(
            setOf(
                "NOVA-2026",
                "VIP-BACKSTAGE",
                "TOUR-NYC",
                "ECHO-VINYL",
                "DRIFT-VIP",
                "VELVET-LIVE",
                "PRISM-CLUB",
            ),
        )

        notifications.clear()
        notifications.addAll(
            listOf(
                // ── Visible to seeded Alex Fan (12 alerts: 5 unread, 7 read) ──
                Notification(
                    notificationId = 101,
                    artistId = 2,
                    title = "Live Studio Stream Starting!",
                    message = "DJ Nova just went live with a 90-minute modular synth session.",
                    linkUrl = "https://example.com/live",
                    linkLabel = "Watch Stream",
                    createdAt = "2026-12-08 20:15",
                    readStatus = false,
                    delivered = true,
                    artistName = "DJ Nova",
                    groupName = null,
                    inviteCode = null,
                ),
                Notification(
                    notificationId = 102,
                    artistId = 4,
                    title = "Limited Vinyl Pre-Order Open",
                    message = "Echo Pulse dropped 250 signed pressings exclusively for Vinyl Collectors.",
                    linkUrl = "https://example.com/vinyl",
                    linkLabel = "Pre-Order",
                    createdAt = "2026-12-08 18:30",
                    readStatus = false,
                    delivered = true,
                    artistName = "Echo Pulse",
                    groupName = "Vinyl Collectors",
                    inviteCode = "ECHO-VINYL",
                ),
                Notification(
                    notificationId = 104,
                    artistId = 7,
                    title = "Secret Rooftop Set Tonight",
                    message = "Midnight Drift is unlocking 40 VIP wristbands at 9 PM sharp.",
                    linkUrl = "https://example.com/rooftop",
                    linkLabel = "Claim Pass",
                    createdAt = "2026-12-08 16:45",
                    readStatus = false,
                    delivered = true,
                    artistName = "Midnight Drift",
                    groupName = "Rooftop Insiders",
                    inviteCode = "DRIFT-VIP",
                ),
                Notification(
                    notificationId = 107,
                    artistId = 2,
                    title = "Brooklyn Pop-Up Doors Moving Up",
                    message = "NYC Tour Pop-Up early entry now starts at 7:15 PM at Warehouse 9.",
                    linkUrl = "https://example.com/nyc-popup",
                    linkLabel = "View Map",
                    createdAt = "2026-12-08 15:20",
                    readStatus = false,
                    delivered = true,
                    artistName = "DJ Nova",
                    groupName = "NYC Tour Pop-Up",
                    inviteCode = "TOUR-NYC",
                ),
                Notification(
                    notificationId = 108,
                    artistId = 2,
                    title = "Soundcheck Pass QR Ready",
                    message = "Your VIP Backstage check-in code is live—bring your Blink node for light sync.",
                    linkUrl = "https://example.com/vip-checkin",
                    linkLabel = "Open Pass",
                    createdAt = "2026-12-08 13:50",
                    readStatus = false,
                    delivered = true,
                    artistName = "DJ Nova",
                    groupName = "VIP Backstage",
                    inviteCode = "VIP-BACKSTAGE",
                ),
                Notification(
                    notificationId = 105,
                    artistId = 2,
                    title = "New Analog Synth Pack Released",
                    message = "Download 32 studio stems free for VIP Backstage members.",
                    linkUrl = "https://example.com/stems",
                    linkLabel = "Download Pack",
                    createdAt = "2026-12-08 11:20",
                    readStatus = true,
                    delivered = true,
                    artistName = "DJ Nova",
                    groupName = "VIP Backstage",
                    inviteCode = "VIP-BACKSTAGE",
                ),
                Notification(
                    notificationId = 109,
                    artistId = 10,
                    title = "Warm Tape Session Replay",
                    message = "Velvet Circuit uploaded last night's full reel-to-reel performance.",
                    linkUrl = "https://example.com/velvet-tape",
                    linkLabel = "Listen Now",
                    createdAt = "2026-12-08 09:40",
                    readStatus = true,
                    delivered = true,
                    artistName = "Velvet Circuit",
                    groupName = "Analog Lounge",
                    inviteCode = "VELVET-LIVE",
                ),
                Notification(
                    notificationId = 110,
                    artistId = 21,
                    title = "Hologram Stage Lighting Test",
                    message = "Prism Echo synced 60+ ESP32 nodes during rehearsal—clip inside.",
                    linkUrl = "https://example.com/prism-clip",
                    linkLabel = "Watch Clip",
                    createdAt = "2026-12-08 08:15",
                    readStatus = true,
                    delivered = true,
                    artistName = "Prism Echo",
                    groupName = "Hologram Sessions",
                    inviteCode = "PRISM-CLUB",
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
                    artistName = "Echo Pulse",
                    groupName = "Vinyl Collectors",
                    inviteCode = "ECHO-VINYL",
                ),
                Notification(
                    notificationId = 111,
                    artistId = 4,
                    title = "2027 World Tour Dates Announced",
                    message = "Echo Pulse announced 18 cities across North America, Europe & Japan.",
                    linkUrl = "https://example.com/echo-tour",
                    linkLabel = "See Dates",
                    createdAt = "2026-12-07 19:00",
                    readStatus = true,
                    delivered = true,
                    artistName = "Echo Pulse",
                    groupName = null,
                    inviteCode = null,
                ),
                Notification(
                    notificationId = 112,
                    artistId = 7,
                    title = "Afterhours Mix Vol. 4",
                    message = "Stream the unreleased 45-minute rooftop warm-up set.",
                    linkUrl = "https://example.com/drift-mix",
                    linkLabel = "Play Mix",
                    createdAt = "2026-12-07 16:30",
                    readStatus = true,
                    delivered = true,
                    artistName = "Midnight Drift",
                    groupName = "Rooftop Insiders",
                    inviteCode = "DRIFT-VIP",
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
                    artistName = "DJ Nova",
                    groupName = "Main Fan Club",
                    inviteCode = "NOVA-2026",
                ),
                // ── Group-locked alerts that unlock when the fan redeems these invite codes ──
                Notification(
                    notificationId = 113,
                    artistId = 2,
                    title = "Early Bird Tour Presale Password",
                    message = "Use code BLINK2026 at noon for floor tickets before general sale.",
                    linkUrl = "https://example.com/presale",
                    linkLabel = "Get Tickets",
                    createdAt = "2026-12-08 12:00",
                    readStatus = false,
                    delivered = true,
                    artistName = "DJ Nova",
                    groupName = "Early Bird Crew",
                    inviteCode = "BLINK-EARLY",
                ),
                Notification(
                    notificationId = 114,
                    artistId = 2,
                    title = "Eurorack Patch Notes + WAV Stems",
                    message = "Complete signal routing diagram from last Friday's studio livestream.",
                    linkUrl = "https://example.com/patch-notes",
                    linkLabel = "Download PDF",
                    createdAt = "2026-12-07 18:10",
                    readStatus = false,
                    delivered = true,
                    artistName = "DJ Nova",
                    groupName = "Modular Synth Crew",
                    inviteCode = "SYNTH-CREW",
                ),
                Notification(
                    notificationId = 115,
                    artistId = 2,
                    title = "Midnight FM Listener Call-In",
                    message = "Afterhours Radio Club members can queue live track requests tonight.",
                    linkUrl = "https://example.com/afterhours",
                    linkLabel = "Request Track",
                    createdAt = "2026-12-08 21:10",
                    readStatus = false,
                    delivered = true,
                    artistName = "DJ Nova",
                    groupName = "Afterhours Radio Club",
                    inviteCode = "AFTERHOURS-FM",
                ),
                Notification(
                    notificationId = 116,
                    artistId = 5,
                    title = "Solaris Ambient Visuals Premiere",
                    message = "Launch Squad members get front-row stream access at 10 PM.",
                    linkUrl = "https://example.com/solaris-premiere",
                    linkLabel = "Join Premiere",
                    createdAt = "2026-12-08 17:40",
                    readStatus = false,
                    delivered = true,
                    artistName = "Solaris Live",
                    groupName = "Solaris Launch Squad",
                    inviteCode = "SOLAR-2026",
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
                    inviteCode = "VIP-BACKSTAGE",
                    groupName = "VIP Backstage",
                    groupDescription = "Backstage passes, soundcheck drops & private vinyl pressings",
                    groupMemberCount = 14,
                ),
                ArtistSummary(
                    artistId = 4,
                    stageName = "Echo Pulse",
                    bio = "Indie electronic duo",
                    profilePicture = null,
                    subscribedAt = "2026-11-03",
                    inviteCode = "ECHO-VINYL",
                    groupName = "Vinyl Collectors",
                    groupDescription = "Signed vinyl pre-orders & Tokyo Dome rehearsal exclusives",
                    groupMemberCount = 42,
                ),
                ArtistSummary(
                    artistId = 7,
                    stageName = "Midnight Drift",
                    bio = "Deep house & rooftop sessions",
                    profilePicture = null,
                    subscribedAt = "2026-11-19",
                    inviteCode = "DRIFT-VIP",
                    groupName = "Rooftop Insiders",
                    groupDescription = "Secret rooftop sets & late-night VIP wristbands",
                    groupMemberCount = 31,
                ),
                ArtistSummary(
                    artistId = 10,
                    stageName = "Velvet Circuit",
                    bio = "Analog tape loops & lo-fi synth jazz",
                    profilePicture = null,
                    subscribedAt = "2026-11-26",
                    inviteCode = "VELVET-LIVE",
                    groupName = "Analog Lounge",
                    groupDescription = "Private tape-session recordings & intimate listening rooms",
                    groupMemberCount = 28,
                ),
                ArtistSummary(
                    artistId = 21,
                    stageName = "Prism Echo",
                    bio = "Audiovisual synthpop & synced stage LEDs",
                    profilePicture = null,
                    subscribedAt = "2026-12-02",
                    inviteCode = "PRISM-CLUB",
                    groupName = "Hologram Sessions",
                    groupDescription = "Live stage lighting sync tests & pre-release music videos",
                    groupMemberCount = 36,
                ),
            ),
        )

        inviteCodes.clear()
        inviteCodes.addAll(
            listOf(
                InviteCodeResponse(
                    code = "NOVA-2026",
                    uses = 38,
                    maxUses = 100,
                    expiresAt = "2026-12-31",
                    active = true,
                    groupName = "Main Fan Club",
                    description = "Core synthwave community & studio livestream alerts",
                    activeEsp32Count = 29,
                    broadcastsSent = 18,
                ),
                InviteCodeResponse(
                    code = "VIP-BACKSTAGE",
                    uses = 14,
                    maxUses = 20,
                    expiresAt = "2026-12-20",
                    active = true,
                    groupName = "VIP Backstage",
                    description = "Backstage passes, soundcheck drops & private vinyl pressings",
                    activeEsp32Count = 12,
                    broadcastsSent = 11,
                ),
                InviteCodeResponse(
                    code = "BLINK-EARLY",
                    uses = 27,
                    maxUses = 30,
                    expiresAt = "2026-12-28",
                    active = true,
                    groupName = "Early Bird Crew",
                    description = "First-access tour alerts & early merch releases",
                    activeEsp32Count = 21,
                    broadcastsSent = 7,
                ),
                InviteCodeResponse(
                    code = "SYNTH-CREW",
                    uses = 16,
                    maxUses = 25,
                    expiresAt = "2027-01-15",
                    active = true,
                    groupName = "Modular Synth Crew",
                    description = "Analog patch notes, stems & studio workshops",
                    activeEsp32Count = 13,
                    broadcastsSent = 6,
                ),
                InviteCodeResponse(
                    code = "TOUR-NYC",
                    uses = 22,
                    maxUses = 40,
                    expiresAt = "2027-01-31",
                    active = true,
                    groupName = "NYC Tour Pop-Up",
                    description = "Brooklyn warehouse pop-up entry, set times & afterparty cues",
                    activeEsp32Count = 17,
                    broadcastsSent = 5,
                ),
                InviteCodeResponse(
                    code = "AFTERHOURS-FM",
                    uses = 19,
                    maxUses = 35,
                    expiresAt = "2027-02-14",
                    active = true,
                    groupName = "Afterhours Radio Club",
                    description = "Late-night stream cues, listener requests & live mix drops",
                    activeEsp32Count = 14,
                    broadcastsSent = 4,
                ),
                InviteCodeResponse(
                    code = "VINYL-VAULT",
                    uses = 10,
                    maxUses = 10,
                    expiresAt = "2026-12-24",
                    active = true,
                    groupName = "Signed Vinyl Vault",
                    description = "Sold-out numbered pressing collectors (max capacity reached)",
                    activeEsp32Count = 9,
                    broadcastsSent = 5,
                ),
                InviteCodeResponse(
                    code = "STUDIO-BETA",
                    uses = 9,
                    maxUses = 15,
                    expiresAt = "2027-01-10",
                    active = false,
                    groupName = "Studio Firmware Beta",
                    description = "Paused closed beta testing new ESP32 blink patterns",
                    activeEsp32Count = 9,
                    broadcastsSent = 4,
                ),
            ),
        )

        inviteGroupMembers.clear()
        inviteGroupMembers["NOVA-2026"] = mutableListOf(
            InviteGroupMember(1, "Alex Fan", "fan@mock.com", true, "ESP32_Command_Node", "AA:BB:CC:11:22:33", "2026-10-12", 16, 18, "10m ago"),
            InviteGroupMember(11, "Maya Chen", "maya@fans.example.com", true, "Maya_Blink_Cube", "DD:EE:FF:44:55:66", "2026-10-20", 17, 18, "25m ago"),
            InviteGroupMember(12, "Jordan Lee", "jordan.lee@fans.example.com", false, null, null, "2026-11-05", 12, 16, "Yesterday"),
            InviteGroupMember(18, "Elena Alvarez", "elena.a@fans.example.com", true, "Studio_Halo_01", "AA:10:20:30:40:51", "2026-11-09", 15, 16, "42m ago"),
            InviteGroupMember(19, "Marcus Vance", "marcus.v@fans.example.com", true, "Vance_LED_Strip", "AA:10:20:30:40:52", "2026-11-14", 13, 15, "2h ago"),
            InviteGroupMember(20, "Tessa Nguyen", "tessa.n@fans.example.com", false, null, null, "2026-11-21", 9, 14, "3d ago"),
            InviteGroupMember(23, "Owen Carter", "owen.c@fans.example.com", true, "Desk_Beacon_07", "AA:10:20:30:40:53", "2026-11-29", 11, 12, "5h ago"),
            InviteGroupMember(24, "Priya Nair", "priya.n@fans.example.com", true, "Priya_Synth_Orb", "AA:10:20:30:40:54", "2026-12-04", 7, 8, "18m ago"),
        )
        inviteGroupMembers["VIP-BACKSTAGE"] = mutableListOf(
            InviteGroupMember(1, "Alex Fan", "fan@mock.com", true, "ESP32_Command_Node", "AA:BB:CC:11:22:33", "2026-10-14", 11, 11, "10m ago"),
            InviteGroupMember(13, "Samira Patel", "samira.p@fans.example.com", true, "Samira_Desk_LED", "44:55:66:AA:BB:01", "2026-11-01", 10, 11, "35m ago"),
            InviteGroupMember(14, "Liam Brooks", "liam.b@fans.example.com", true, "Studio_Node_04", "77:88:99:CC:DD:02", "2026-11-11", 9, 10, "3h ago"),
            InviteGroupMember(25, "Hannah Okafor", "hannah.o@fans.example.com", true, "Okafor_Stage_Bar", "BB:21:32:43:54:01", "2026-11-18", 10, 10, "14m ago"),
            InviteGroupMember(26, "Lucas Meyer", "lucas.m@fans.example.com", true, "Meyer_Blink_Mini", "BB:21:32:43:54:02", "2026-11-25", 8, 9, "6h ago"),
            InviteGroupMember(27, "Zoe Lindqvist", "zoe.l@fans.example.com", false, null, null, "2026-12-01", 6, 8, null),
            InviteGroupMember(28, "Mateo Silva", "mateo.s@fans.example.com", true, "Mateo_Lamp_V2", "BB:21:32:43:54:03", "2026-12-05", 5, 5, "50m ago"),
        )
        inviteGroupMembers["BLINK-EARLY"] = mutableListOf(
            InviteGroupMember(15, "Chloe Rivera", "chloe.r@fans.example.com", true, "Chloe_Blink_Bar", "22:33:44:EE:FF:05", "2026-11-08", 7, 7, "1h ago"),
            InviteGroupMember(16, "Devon Park", "devon.p@fans.example.com", false, null, null, "2026-11-12", 5, 7, "2d ago"),
            InviteGroupMember(29, "Sienna Bell", "sienna.b@fans.example.com", true, "Sienna_Cube", "CC:31:42:53:64:01", "2026-11-19", 6, 7, "45m ago"),
            InviteGroupMember(30, "Caleb Ross", "caleb.r@fans.example.com", true, "Caleb_Desk_Ring", "CC:31:42:53:64:02", "2026-11-24", 6, 6, "4h ago"),
            InviteGroupMember(31, "Amara Mensah", "amara.m@fans.example.com", true, "Amara_Node", "CC:31:42:53:64:03", "2026-12-02", 4, 5, "22m ago"),
            InviteGroupMember(32, "Noah Kim", "noah.k@fans.example.com", false, null, null, "2026-12-06", 2, 4, "Yesterday"),
        )
        inviteGroupMembers["SYNTH-CREW"] = mutableListOf(
            InviteGroupMember(17, "Nadia Kim", "nadia.k@fans.example.com", true, "Eurorack_Beacon", "11:22:33:77:88:99", "2026-11-04", 6, 6, "20m ago"),
            InviteGroupMember(33, "Viktor Petrov", "viktor.p@fans.example.com", true, "Modular_Sync_02", "DD:41:52:63:74:01", "2026-11-16", 5, 6, "2h ago"),
            InviteGroupMember(34, "Claire Bennett", "claire.b@fans.example.com", true, "Synth_Lamp_Pro", "DD:41:52:63:74:02", "2026-11-27", 5, 5, "30m ago"),
            InviteGroupMember(35, "Tariq Hassan", "tariq.h@fans.example.com", false, null, null, "2026-12-03", 3, 5, null),
            InviteGroupMember(36, "Freya Lind", "freya.l@fans.example.com", true, "Freya_LED_Matrix", "DD:41:52:63:74:03", "2026-12-07", 4, 4, "12m ago"),
        )
        inviteGroupMembers["TOUR-NYC"] = mutableListOf(
            InviteGroupMember(1, "Alex Fan", "fan@mock.com", true, "ESP32_Command_Node", "AA:BB:CC:11:22:33", "2026-11-20", 5, 5, "10m ago"),
            InviteGroupMember(11, "Maya Chen", "maya@fans.example.com", true, "Maya_Blink_Cube", "DD:EE:FF:44:55:66", "2026-11-21", 5, 5, "25m ago"),
            InviteGroupMember(37, "Dante Morales", "dante.m@fans.example.com", true, "BK_Loft_Node", "EE:51:62:73:84:01", "2026-11-25", 4, 5, "1h ago"),
            InviteGroupMember(38, "Rachel Cho", "rachel.c@fans.example.com", false, null, null, "2026-12-01", 3, 4, "8h ago"),
            InviteGroupMember(39, "Isaac Wright", "isaac.w@fans.example.com", true, "Wright_Pocket_BLE", "EE:51:62:73:84:02", "2026-12-06", 4, 4, "19m ago"),
        )
        inviteGroupMembers["AFTERHOURS-FM"] = mutableListOf(
            InviteGroupMember(18, "Elena Alvarez", "elena.a@fans.example.com", true, "Studio_Halo_01", "AA:10:20:30:40:51", "2026-11-15", 4, 4, "42m ago"),
            InviteGroupMember(25, "Hannah Okafor", "hannah.o@fans.example.com", true, "Okafor_Stage_Bar", "BB:21:32:43:54:01", "2026-11-22", 4, 4, "14m ago"),
            InviteGroupMember(32, "Noah Kim", "noah.k@fans.example.com", false, null, null, "2026-12-02", 2, 4, "Yesterday"),
            InviteGroupMember(36, "Freya Lind", "freya.l@fans.example.com", true, "Freya_LED_Matrix", "DD:41:52:63:74:03", "2026-12-06", 3, 4, "12m ago"),
        )
        inviteGroupMembers["VINYL-VAULT"] = mutableListOf(
            InviteGroupMember(13, "Samira Patel", "samira.p@fans.example.com", true, "Samira_Desk_LED", "44:55:66:AA:BB:01", "2026-10-19", 5, 5, "35m ago"),
            InviteGroupMember(14, "Liam Brooks", "liam.b@fans.example.com", true, "Studio_Node_04", "77:88:99:CC:DD:02", "2026-10-22", 5, 5, "3h ago"),
            InviteGroupMember(17, "Nadia Kim", "nadia.k@fans.example.com", true, "Eurorack_Beacon", "11:22:33:77:88:99", "2026-10-28", 4, 5, "20m ago"),
            InviteGroupMember(26, "Lucas Meyer", "lucas.m@fans.example.com", true, "Meyer_Blink_Mini", "BB:21:32:43:54:02", "2026-11-03", 5, 5, "6h ago"),
            InviteGroupMember(28, "Mateo Silva", "mateo.s@fans.example.com", true, "Mateo_Lamp_V2", "BB:21:32:43:54:03", "2026-11-10", 4, 5, "50m ago"),
        )
        inviteGroupMembers["STUDIO-BETA"] = mutableListOf(
            InviteGroupMember(11, "Maya Chen", "maya@fans.example.com", true, "Maya_Blink_Cube", "DD:EE:FF:44:55:66", "2026-10-25", 4, 4, "25m ago"),
            InviteGroupMember(17, "Nadia Kim", "nadia.k@fans.example.com", true, "Eurorack_Beacon", "11:22:33:77:88:99", "2026-11-01", 4, 4, "20m ago"),
            InviteGroupMember(33, "Viktor Petrov", "viktor.p@fans.example.com", true, "Modular_Sync_02", "DD:41:52:63:74:01", "2026-11-09", 3, 4, "2h ago"),
            InviteGroupMember(34, "Claire Bennett", "claire.b@fans.example.com", true, "Synth_Lamp_Pro", "DD:41:52:63:74:02", "2026-11-18", 4, 4, "30m ago"),
        )

        inviteGroupMonthlyActivity.clear()
        inviteGroupMonthlyActivity["NOVA-2026"] = mutableListOf(
            MonthlyActivityPoint("May", broadcasts = 2, opens = 28, newFans = 4),
            MonthlyActivityPoint("Jun", broadcasts = 2, opens = 35, newFans = 5),
            MonthlyActivityPoint("Jul", broadcasts = 3, opens = 44, newFans = 6),
            MonthlyActivityPoint("Aug", broadcasts = 3, opens = 52, newFans = 7),
            MonthlyActivityPoint("Sep", broadcasts = 4, opens = 61, newFans = 6),
            MonthlyActivityPoint("Oct", broadcasts = 4, opens = 73, newFans = 8),
            MonthlyActivityPoint("Nov", broadcasts = 5, opens = 84, newFans = 9),
            MonthlyActivityPoint("Dec", broadcasts = 6, opens = 98, newFans = 11),
        )
        inviteGroupMonthlyActivity["VIP-BACKSTAGE"] = mutableListOf(
            MonthlyActivityPoint("May", broadcasts = 1, opens = 12, newFans = 1),
            MonthlyActivityPoint("Jun", broadcasts = 1, opens = 16, newFans = 2),
            MonthlyActivityPoint("Jul", broadcasts = 2, opens = 22, newFans = 2),
            MonthlyActivityPoint("Aug", broadcasts = 2, opens = 27, newFans = 2),
            MonthlyActivityPoint("Sep", broadcasts = 2, opens = 31, newFans = 2),
            MonthlyActivityPoint("Oct", broadcasts = 3, opens = 41, newFans = 3),
            MonthlyActivityPoint("Nov", broadcasts = 3, opens = 46, newFans = 3),
            MonthlyActivityPoint("Dec", broadcasts = 4, opens = 56, newFans = 4),
        )
        inviteGroupMonthlyActivity["BLINK-EARLY"] = mutableListOf(
            MonthlyActivityPoint("May", broadcasts = 1, opens = 14, newFans = 2),
            MonthlyActivityPoint("Jun", broadcasts = 1, opens = 19, newFans = 3),
            MonthlyActivityPoint("Jul", broadcasts = 1, opens = 24, newFans = 4),
            MonthlyActivityPoint("Aug", broadcasts = 2, opens = 33, newFans = 5),
            MonthlyActivityPoint("Sep", broadcasts = 2, opens = 42, newFans = 6),
            MonthlyActivityPoint("Oct", broadcasts = 2, opens = 49, newFans = 5),
            MonthlyActivityPoint("Nov", broadcasts = 3, opens = 63, newFans = 7),
            MonthlyActivityPoint("Dec", broadcasts = 4, opens = 76, newFans = 9),
        )
        inviteGroupMonthlyActivity["SYNTH-CREW"] = mutableListOf(
            MonthlyActivityPoint("May", broadcasts = 0, opens = 5, newFans = 1),
            MonthlyActivityPoint("Jun", broadcasts = 1, opens = 11, newFans = 2),
            MonthlyActivityPoint("Jul", broadcasts = 1, opens = 15, newFans = 2),
            MonthlyActivityPoint("Aug", broadcasts = 1, opens = 19, newFans = 2),
            MonthlyActivityPoint("Sep", broadcasts = 2, opens = 26, newFans = 3),
            MonthlyActivityPoint("Oct", broadcasts = 2, opens = 31, newFans = 3),
            MonthlyActivityPoint("Nov", broadcasts = 2, opens = 37, newFans = 4),
            MonthlyActivityPoint("Dec", broadcasts = 3, opens = 46, newFans = 5),
        )
        inviteGroupMonthlyActivity["TOUR-NYC"] = mutableListOf(
            MonthlyActivityPoint("May", broadcasts = 0, opens = 0, newFans = 0),
            MonthlyActivityPoint("Jun", broadcasts = 0, opens = 4, newFans = 2),
            MonthlyActivityPoint("Jul", broadcasts = 1, opens = 12, newFans = 3),
            MonthlyActivityPoint("Aug", broadcasts = 1, opens = 18, newFans = 4),
            MonthlyActivityPoint("Sep", broadcasts = 1, opens = 24, newFans = 4),
            MonthlyActivityPoint("Oct", broadcasts = 2, opens = 35, newFans = 5),
            MonthlyActivityPoint("Nov", broadcasts = 3, opens = 52, newFans = 8),
            MonthlyActivityPoint("Dec", broadcasts = 4, opens = 69, newFans = 10),
        )
        inviteGroupMonthlyActivity["AFTERHOURS-FM"] = mutableListOf(
            MonthlyActivityPoint("May", broadcasts = 1, opens = 9, newFans = 2),
            MonthlyActivityPoint("Jun", broadcasts = 1, opens = 13, newFans = 2),
            MonthlyActivityPoint("Jul", broadcasts = 1, opens = 17, newFans = 3),
            MonthlyActivityPoint("Aug", broadcasts = 1, opens = 21, newFans = 3),
            MonthlyActivityPoint("Sep", broadcasts = 2, opens = 29, newFans = 4),
            MonthlyActivityPoint("Oct", broadcasts = 2, opens = 34, newFans = 4),
            MonthlyActivityPoint("Nov", broadcasts = 2, opens = 40, newFans = 5),
            MonthlyActivityPoint("Dec", broadcasts = 3, opens = 49, newFans = 6),
        )
        inviteGroupMonthlyActivity["VINYL-VAULT"] = mutableListOf(
            MonthlyActivityPoint("May", broadcasts = 1, opens = 10, newFans = 2),
            MonthlyActivityPoint("Jun", broadcasts = 1, opens = 12, newFans = 2),
            MonthlyActivityPoint("Jul", broadcasts = 1, opens = 14, newFans = 2),
            MonthlyActivityPoint("Aug", broadcasts = 1, opens = 16, newFans = 1),
            MonthlyActivityPoint("Sep", broadcasts = 1, opens = 17, newFans = 1),
            MonthlyActivityPoint("Oct", broadcasts = 2, opens = 21, newFans = 1),
            MonthlyActivityPoint("Nov", broadcasts = 2, opens = 23, newFans = 1),
            MonthlyActivityPoint("Dec", broadcasts = 2, opens = 25, newFans = 0),
        )
        inviteGroupMonthlyActivity["STUDIO-BETA"] = mutableListOf(
            MonthlyActivityPoint("May", broadcasts = 1, opens = 8, newFans = 2),
            MonthlyActivityPoint("Jun", broadcasts = 1, opens = 11, newFans = 2),
            MonthlyActivityPoint("Jul", broadcasts = 1, opens = 13, newFans = 2),
            MonthlyActivityPoint("Aug", broadcasts = 2, opens = 18, newFans = 1),
            MonthlyActivityPoint("Sep", broadcasts = 1, opens = 15, newFans = 1),
            MonthlyActivityPoint("Oct", broadcasts = 1, opens = 14, newFans = 1),
            MonthlyActivityPoint("Nov", broadcasts = 1, opens = 12, newFans = 0),
            MonthlyActivityPoint("Dec", broadcasts = 0, opens = 6, newFans = 0),
        )

        inviteCodeToArtist.clear()
        inviteCodeToArtist["NOVA-2026"] = ArtistSummary(2, "DJ Nova", "Synthwave & live modular sets", null, "2026-12-08", "NOVA-2026", "Main Fan Club", "Core synthwave community & studio livestream alerts", 38)
        inviteCodeToArtist["VIP-BACKSTAGE"] = ArtistSummary(2, "DJ Nova", "Synthwave & live modular sets", null, "2026-12-08", "VIP-BACKSTAGE", "VIP Backstage", "Backstage passes, soundcheck drops & private vinyl pressings", 14)
        inviteCodeToArtist["BLINK-EARLY"] = ArtistSummary(2, "DJ Nova", "Synthwave & live modular sets", null, "2026-12-08", "BLINK-EARLY", "Early Bird Crew", "First-access tour alerts & early merch releases", 27)
        inviteCodeToArtist["SYNTH-CREW"] = ArtistSummary(2, "DJ Nova", "Synthwave & live modular sets", null, "2026-12-08", "SYNTH-CREW", "Modular Synth Crew", "Analog patch notes, stems & studio workshops", 16)
        inviteCodeToArtist["TOUR-NYC"] = ArtistSummary(2, "DJ Nova", "Synthwave & live modular sets", null, "2026-12-08", "TOUR-NYC", "NYC Tour Pop-Up", "Brooklyn warehouse pop-up entry, set times & afterparty cues", 22)
        inviteCodeToArtist["AFTERHOURS-FM"] = ArtistSummary(2, "DJ Nova", "Synthwave & live modular sets", null, "2026-12-08", "AFTERHOURS-FM", "Afterhours Radio Club", "Late-night stream cues, listener requests & live mix drops", 19)
        inviteCodeToArtist["VINYL-VAULT"] = ArtistSummary(2, "DJ Nova", "Synthwave & live modular sets", null, "2026-12-08", "VINYL-VAULT", "Signed Vinyl Vault", "Sold-out numbered pressing collectors (max capacity reached)", 10)
        inviteCodeToArtist["STUDIO-BETA"] = ArtistSummary(2, "DJ Nova", "Synthwave & live modular sets", null, "2026-12-08", "STUDIO-BETA", "Studio Firmware Beta", "Paused closed beta testing new ESP32 blink patterns", 9)
        inviteCodeToArtist["ECHO-VINYL"] = ArtistSummary(4, "Echo Pulse", "Indie electronic duo", null, "2026-12-08", "ECHO-VINYL", "Vinyl Collectors", "Signed vinyl pre-orders & Tokyo Dome rehearsal exclusives", 42)
        inviteCodeToArtist["DRIFT-VIP"] = ArtistSummary(7, "Midnight Drift", "Deep house & rooftop sessions", null, "2026-12-08", "DRIFT-VIP", "Rooftop Insiders", "Secret rooftop sets & late-night VIP wristbands", 31)
        inviteCodeToArtist["VELVET-LIVE"] = ArtistSummary(10, "Velvet Circuit", "Analog tape loops & lo-fi synth jazz", null, "2026-12-08", "VELVET-LIVE", "Analog Lounge", "Private tape-session recordings & intimate listening rooms", 28)
        inviteCodeToArtist["PRISM-CLUB"] = ArtistSummary(21, "Prism Echo", "Audiovisual synthpop & synced stage LEDs", null, "2026-12-08", "PRISM-CLUB", "Hologram Sessions", "Live stage lighting sync tests & pre-release music videos", 36)
        inviteCodeToArtist["SOLAR-2026"] = ArtistSummary(5, "Solaris Live", "Ambient guitar & analog visuals", null, "2026-12-08", "SOLAR-2026", "Solaris Launch Squad", "Early ambient show invites & live visual sessions", 24)
        inviteCodeToArtist["LUNA-VIP"] = ArtistSummary(6, "Luna Synth", "Dream pop & midnight sessions", null, "2026-12-08", "LUNA-VIP", "Midnight Dreamers", "Late-night listening parties & dream pop exclusives", 33)
        inviteCodeToArtist["KAI-LIVE"] = ArtistSummary(8, "Kai Horizon", "Melodic techno & laser lighting", null, "2026-12-08", "KAI-LIVE", "Laser Floor Pass", "Warehouse techno drops & synchronized light cues", 41)
        inviteCodeToArtist["AURORA-99"] = ArtistSummary(9, "Aurora Bass", "Future bass & drum pads", null, "2026-12-08", "AURORA-99", "Bassline Founders", "Unreleased drum kits & livestream beat battles", 29)
        inviteCodeToArtist["KODA-2026"] = ArtistSummary(22, "Koda Waves", "Organic house & modular percussion", null, "2026-12-08", "KODA-2026", "Tidepool Sessions", "Sunset stream alerts & acoustic sample packs", 21)

        fanRoster.clear()
        fanRoster.addAll(
            listOf(
                FanRosterEntry(1, "Alex Fan", true, "2026-10-12", "VIP Backstage", "VIP-BACKSTAGE"),
                FanRosterEntry(11, "Maya Chen", true, "2026-10-20", "Main Fan Club", "NOVA-2026"),
                FanRosterEntry(12, "Jordan Lee", false, "2026-11-05", "Main Fan Club", "NOVA-2026"),
                FanRosterEntry(13, "Samira Patel", true, "2026-11-01", "VIP Backstage", "VIP-BACKSTAGE"),
                FanRosterEntry(14, "Liam Brooks", true, "2026-11-11", "VIP Backstage", "VIP-BACKSTAGE"),
                FanRosterEntry(15, "Chloe Rivera", true, "2026-11-08", "Early Bird Crew", "BLINK-EARLY"),
                FanRosterEntry(16, "Devon Park", false, "2026-11-12", "Early Bird Crew", "BLINK-EARLY"),
                FanRosterEntry(17, "Nadia Kim", true, "2026-11-04", "Modular Synth Crew", "SYNTH-CREW"),
                FanRosterEntry(18, "Elena Alvarez", true, "2026-11-09", "Main Fan Club", "NOVA-2026"),
                FanRosterEntry(19, "Marcus Vance", true, "2026-11-14", "Main Fan Club", "NOVA-2026"),
                FanRosterEntry(20, "Tessa Nguyen", false, "2026-11-21", "Main Fan Club", "NOVA-2026"),
                FanRosterEntry(23, "Owen Carter", true, "2026-11-29", "Main Fan Club", "NOVA-2026"),
                FanRosterEntry(24, "Priya Nair", true, "2026-12-04", "Main Fan Club", "NOVA-2026"),
                FanRosterEntry(25, "Hannah Okafor", true, "2026-11-18", "VIP Backstage", "VIP-BACKSTAGE"),
                FanRosterEntry(26, "Lucas Meyer", true, "2026-11-25", "Signed Vinyl Vault", "VINYL-VAULT"),
                FanRosterEntry(27, "Zoe Lindqvist", false, "2026-12-01", "VIP Backstage", null),
                FanRosterEntry(33, "Viktor Petrov", true, "2026-11-16", "Modular Synth Crew", "SYNTH-CREW"),
                FanRosterEntry(34, "Claire Bennett", true, "2026-11-27", "Studio Firmware Beta", "STUDIO-BETA"),
                FanRosterEntry(37, "Dante Morales", true, "2026-11-25", null, "TOUR-NYC"),
                FanRosterEntry(39, "Isaac Wright", true, "2026-12-06", null, null),
            ),
        )
        broadcastsSent = 60

        artistMonthlyActivity.clear()
        artistMonthlyActivity.addAll(
            listOf(
                MonthlyActivityPoint("May", broadcasts = 7, opens = 96, newFans = 13),
                MonthlyActivityPoint("Jun", broadcasts = 8, opens = 121, newFans = 17),
                MonthlyActivityPoint("Jul", broadcasts = 10, opens = 152, newFans = 21),
                MonthlyActivityPoint("Aug", broadcasts = 13, opens = 198, newFans = 26),
                MonthlyActivityPoint("Sep", broadcasts = 14, opens = 229, newFans = 29),
                MonthlyActivityPoint("Oct", broadcasts = 18, opens = 289, newFans = 35),
                MonthlyActivityPoint("Nov", broadcasts = 21, opens = 342, newFans = 41),
                MonthlyActivityPoint("Dec", broadcasts = 26, opens = 415, newFans = 49),
            ),
        )

        verificationQueue.clear()
        verificationQueue.addAll(
            listOf(
                ArtistVerificationItem(5, "Solaris Live", "solaris@creators.example.com", "PENDING", "2026-12-08 09:10"),
                ArtistVerificationItem(6, "Luna Synth", "luna@creators.example.com", "PENDING", "2026-12-08 11:45"),
                ArtistVerificationItem(8, "Kai Horizon", "kai@creators.example.com", "PENDING", "2026-12-08 14:20"),
                ArtistVerificationItem(9, "Aurora Bass", "aurora@creators.example.com", "PENDING", "2026-12-08 16:05"),
                ArtistVerificationItem(22, "Koda Waves", "koda@creators.example.com", "PENDING", "2026-12-08 17:30"),
                ArtistVerificationItem(23, "Neon Horizon", "neon@creators.example.com", "PENDING", "2026-12-08 19:15"),
                ArtistVerificationItem(2, "DJ Nova", "artist@mock.com", "APPROVED", "2026-09-14 16:00"),
                ArtistVerificationItem(4, "Echo Pulse", "echo@creators.example.com", "APPROVED", "2026-09-22 10:30"),
                ArtistVerificationItem(7, "Midnight Drift", "drift@creators.example.com", "APPROVED", "2026-10-03 14:45"),
                ArtistVerificationItem(10, "Velvet Circuit", "velvet@creators.example.com", "APPROVED", "2026-10-18 11:20"),
                ArtistVerificationItem(21, "Prism Echo", "prism@creators.example.com", "APPROVED", "2026-11-02 15:10"),
                ArtistVerificationItem(24, "Static Wave", "static@creators.example.com", "REVOKED", "2026-11-12 13:15"),
            ),
        )

        moderationQueue.clear()
        moderationQueue.addAll(
            listOf(
                ModerationItem(301, "Neon Beats", "Flash Sale Spam Link", "Reported for repetitive promotional links", "2026-12-08 17:20"),
                ModerationItem(302, "Static Wave", "Unverified Giveaway URL", "External URL failed safety check", "2026-12-08 19:05"),
                ModerationItem(303, "Bassline Bot", "Mass Blink LED Flood", "Triggered 12 rapid alert broadcasts in 5 minutes", "2026-12-08 20:10"),
                ModerationItem(304, "Glitch Promo", "Misleading Concert Ticket Link", "Flagged by 6 fans for broken checkout domain", "2026-12-08 21:02"),
                ModerationItem(305, "Subzero Drops", "Duplicate Merch Blast", "Sent identical global push 4 times in 10 minutes", "2026-12-08 21:18"),
                ModerationItem(306, "Fake Nova Promo", "Artist Impersonation Alert", "Mimicked DJ Nova VIP Backstage link domain", "2026-12-08 21:35"),
                ModerationItem(307, "HyperPulse Ads", "Third-Party Crypto Link", "Off-topic affiliate redirect flagged by 9 fans", "2026-12-08 21:50"),
                ModerationItem(308, "Midnight Scalper", "Unofficial Wristband Resale", "Unsolicited ticket resale link in rooftop channel", "2026-12-08 22:04"),
                ModerationItem(309, "Echo Bot 99", "Automated Nighttime Solid-On Spam", "Triggered continuous SOLID_ON alerts at 3 AM", "2026-12-08 22:15"),
            ),
        )

        telemetryEvents.clear()
        telemetryEvents.addAll(
            listOf(
                BleTelemetryEvent("AA:BB:CC:11:22:33", "BROADCAST_BLINK_VIP-BACKSTAGE", "2026-12-08 22:22"),
                BleTelemetryEvent("DD:EE:FF:44:55:66", "STATE_BLINK_ACK", "2026-12-08 22:21"),
                BleTelemetryEvent("BB:21:32:43:54:01", "HEARTBEAT_OK", "2026-12-08 22:19"),
                BleTelemetryEvent("22:33:44:EE:FF:05", "STATE_BLINK_ACK", "2026-12-08 22:18"),
                BleTelemetryEvent("ARTIST-GROUP", "INVITE_STUDIO-BETA_PAUSED", "2026-12-08 22:16"),
                BleTelemetryEvent("AA:BB:CC:11:22:33", "STATE_OFF_ACK", "2026-12-08 22:14"),
                BleTelemetryEvent("EE:51:62:73:84:02", "CONNECTED", "2026-12-08 22:13"),
                BleTelemetryEvent("77:88:99:CC:DD:02", "WRITE_RETRY_SUCCESS", "2026-12-08 22:11"),
                BleTelemetryEvent("44:55:66:AA:BB:01", "HEARTBEAT_OK", "2026-12-08 22:09"),
                BleTelemetryEvent("CC:31:42:53:64:01", "STATE_ON_ACK", "2026-12-08 22:07"),
                BleTelemetryEvent("44:55:66:AA:BB:01", "CONNECTED", "2026-12-08 22:06"),
                BleTelemetryEvent("AA:BB:CC:11:22:33", "STATE_BLINK_ACK", "2026-12-08 22:04"),
                BleTelemetryEvent("ADMIN-AUDIT", "ARTIST_21_APPROVED", "2026-12-08 22:02"),
                BleTelemetryEvent("11:22:33:77:88:99", "RECONNECT_BACKOFF", "2026-12-08 22:01"),
                BleTelemetryEvent("DD:EE:FF:44:55:66", "STATE_ON_ACK", "2026-12-08 21:59"),
                BleTelemetryEvent("AA:BB:CC:11:22:33", "HEARTBEAT_OK", "2026-12-08 21:58"),
                BleTelemetryEvent("DD:41:52:63:74:03", "DEVICE_PAIRED", "2026-12-08 21:57"),
                BleTelemetryEvent("AA:BB:CC:11:22:33", "CONNECTED", "2026-12-08 21:55"),
                BleTelemetryEvent("AA:10:20:30:40:54", "BROADCAST_SOLID_ON_NOVA-2026", "2026-12-08 21:50"),
                BleTelemetryEvent("CC:31:42:53:64:03", "HEARTBEAT_OK", "2026-12-08 21:46"),
                BleTelemetryEvent("BB:21:32:43:54:03", "WRITE_RETRY_SUCCESS", "2026-12-08 21:41"),
                BleTelemetryEvent("EE:51:62:73:84:01", "RECONNECT_BACKOFF", "2026-12-08 21:38"),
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
                syncFanEsp32State(
                    hasEsp32 = req.macAddress.isNotBlank(),
                    macAddress = req.macAddress,
                    bluetoothName = req.bluetoothName,
                )
                telemetryEvents.add(0, BleTelemetryEvent(req.macAddress, "DEVICE_PAIRED", "Just now"))
                jsonResponse(request, 200, fanProfile)
            }
            method == "DELETE" && path == "/fan/profile/esp32" -> {
                val oldMac = fanProfile.esp32MacAddress ?: "UNKNOWN"
                if (!fanProfile.esp32MacAddress.isNullOrBlank() && activeNodesCount > 0) {
                    activeNodesCount -= 1
                }
                fanProfile = fanProfile.copy(esp32MacAddress = null, bluetoothName = null)
                syncFanEsp32State(hasEsp32 = false, macAddress = null, bluetoothName = null)
                telemetryEvents.add(0, BleTelemetryEvent(oldMac, "DEVICE_UNPAIRED", "Just now"))
                jsonResponse(request, 200, MessageResponse("ESP32 unpaired"))
            }

            // ── Fan Notifications ─────────────────────────────────
            method == "GET" && path == "/fan/notifications" -> {
                val subscribedArtistIds = subscriptions.map { it.artistId }.toSet()
                val visible = notifications.filter { notif ->
                    notif.artistId in subscribedArtistIds &&
                        (notif.inviteCode == null || fanJoinedCodes.contains(notif.inviteCode.uppercase(Locale.US)))
                }
                jsonResponse(request, 200, visible)
            }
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
                val removedSubCodes = subscriptions
                    .filter { it.artistId == artistId }
                    .mapNotNull { it.inviteCode?.uppercase(Locale.US) }
                val mappedArtistCodes = inviteCodeToArtist
                    .filterValues { it.artistId == artistId }
                    .keys
                    .map { it.uppercase(Locale.US) }
                val artistCodes = (removedSubCodes + mappedArtistCodes).toSet()
                artistCodes.forEach { code ->
                    val wasJoined = fanJoinedCodes.remove(code)
                    val members = inviteGroupMembers[code]
                    val existingMember = members?.firstOrNull { it.fanId == fanProfile.fanId }
                    val removedMember = members?.removeAll { it.fanId == fanProfile.fanId } == true
                    val codeIdx = inviteCodes.indexOfFirst { it.code.equals(code, ignoreCase = true) }
                    if (codeIdx >= 0 && (wasJoined || removedMember)) {
                        val current = inviteCodes[codeIdx]
                        val updatedUses = (current.uses - 1).coerceAtLeast(0)
                        val memberHadEsp = existingMember?.hasEsp32Connected ?: !fanProfile.esp32MacAddress.isNullOrBlank()
                        val updatedEsp = if (memberHadEsp) {
                            (current.activeEsp32Count - 1).coerceAtLeast(0)
                        } else {
                            current.activeEsp32Count
                        }
                        inviteCodes[codeIdx] = current.copy(
                            uses = updatedUses,
                            activeEsp32Count = updatedEsp,
                        )
                    } else if (wasJoined) {
                        inviteCodeToArtist[code]?.let { mapped ->
                            inviteCodeToArtist[code] = mapped.copy(
                                groupMemberCount = (mapped.groupMemberCount - 1).coerceAtLeast(0),
                            )
                        }
                    }
                }
                subscriptions.removeAll { it.artistId == artistId }
                if (artistId == 2) {
                    fanRoster.removeAll { it.fanId == fanProfile.fanId }
                }
                jsonResponse(request, 200, MessageResponse("Unsubscribed"))
            }

            // ── Artist Dashboard ──────────────────────────────────
            method == "POST" && path == "/artist/notifications/broadcast" ->
                handleBroadcast(request, bodyText)
            method == "POST" && path == "/artist/invite-codes" ->
                handleCreateInviteCode(request, bodyText)
            method == "GET" && path == "/artist/invite-codes" ->
                jsonResponse(request, 200, inviteCodes.toList())
            method == "GET" && path.matches(Regex("^/artist/invite-codes/[^/]+$")) ->
                handleGetInviteGroupDetail(request, request.url.pathSegments.last())
            method == "PATCH" && path.matches(Regex("^/artist/invite-codes/[^/]+$")) ->
                handleUpdateInviteCodeStatus(request, request.url.pathSegments.last(), bodyText)
            method == "GET" && path == "/artist/analytics" ->
                jsonResponse(request, 200, buildArtistAnalytics())

            // ── Admin Dashboard ───────────────────────────────────
            method == "GET" && path == "/admin/artists/pending" ->
                jsonResponse(request, 200, verificationQueue.toList())
            method == "PATCH" && path.matches(Regex("^/admin/artists/\\d+/verify$")) ->
                handleVerifyArtist(request, path, bodyText)
            method == "GET" && path == "/admin/moderation" ->
                jsonResponse(request, 200, moderationQueue.toList())
            method == "POST" && path.matches(Regex("^/admin/moderation/\\d+/action$")) ->
                handleModerationAction(request, path, bodyText)
            method == "GET" && path == "/admin/analytics" ->
                jsonResponse(request, 200, buildAdminPlatformAnalytics())
            method == "GET" && path == "/admin/telemetry/ble" -> {
                val summary = BleTelemetrySummary(
                    activeNodes = activeNodesCount,
                    disconnectsLast24h = 6,
                    writeRetriesLast24h = 11,
                    solidOnNodes = solidOnNodesCount,
                    blinkingNodes = blinkingNodesCount,
                    recentEvents = telemetryEvents.take(20),
                    platformAnalytics = buildAdminPlatformAnalytics(),
                )
                jsonResponse(request, 200, summary)
            }

            else -> jsonResponse(request, 404, MessageResponse("No mock handler for $method $path"))
        }
    }

    private fun buildArtistAnalytics(): ArtistAnalyticsResponse {
        val activeDevices = fanRoster.count { it.hasEsp32Connected } + 88
        val groupActivity = inviteCodes.map { group ->
            val members = inviteGroupMembers[group.code].orEmpty()
            val espCount = maxOf(group.activeEsp32Count, members.count { it.hasEsp32Connected })
            val openRate = computeGroupOpenRate(members, fallback = 82)
            InviteGroupActivity(
                code = group.code,
                groupName = group.groupName ?: group.code,
                memberCount = maxOf(group.uses, members.size),
                activeEsp32Count = espCount,
                broadcastsSent = group.broadcastsSent,
                openRatePercent = openRate,
            )
        }
        return ArtistAnalyticsResponse(
            totalSubscribers = fanRoster.size + 140,
            activeEsp32Devices = activeDevices,
            broadcastsSent = broadcastsSent,
            averageOpenRatePercent = 86,
            fans = fanRoster.toList(),
            monthlyActivity = artistMonthlyActivity.toList(),
            groupActivity = groupActivity,
        )
    }

    private fun buildAdminPlatformAnalytics(): AdminPlatformAnalytics {
        val novaAnalytics = buildArtistAnalytics()
        val approved = mutableListOf<AdminArtistAnalyticsItem>()
        val approvedQueueIds = verificationQueue
            .filter { it.status.equals("APPROVED", ignoreCase = true) }
            .map { it.artistId }
            .toSet()

        // Always include DJ Nova (live stateful stats) if approved
        if (2 in approvedQueueIds) {
            approved.add(
                AdminArtistAnalyticsItem(
                    artistId = 2,
                    stageName = "DJ Nova",
                    email = "artist@mock.com",
                    totalSubscribers = novaAnalytics.totalSubscribers,
                    activeEsp32Devices = novaAnalytics.activeEsp32Devices,
                    broadcastsSent = novaAnalytics.broadcastsSent,
                    averageOpenRatePercent = novaAnalytics.averageOpenRatePercent,
                    inviteGroupCount = inviteCodes.size,
                    monthlyActivity = novaAnalytics.monthlyActivity,
                    groupActivity = novaAnalytics.groupActivity,
                ),
            )
        }

        // Established approved platform creators for multi-artist comparison
        if (4 in approvedQueueIds) {
            approved.add(
                AdminArtistAnalyticsItem(
                    artistId = 4,
                    stageName = "Echo Pulse",
                    email = "echo@creators.example.com",
                    totalSubscribers = 268,
                    activeEsp32Devices = 169,
                    broadcastsSent = 38,
                    averageOpenRatePercent = 91,
                    inviteGroupCount = 4,
                    monthlyActivity = listOf(
                        MonthlyActivityPoint("May", broadcasts = 8, opens = 148, newFans = 18),
                        MonthlyActivityPoint("Jun", broadcasts = 9, opens = 169, newFans = 20),
                        MonthlyActivityPoint("Jul", broadcasts = 10, opens = 195, newFans = 22),
                        MonthlyActivityPoint("Aug", broadcasts = 13, opens = 240, newFans = 28),
                        MonthlyActivityPoint("Sep", broadcasts = 12, opens = 228, newFans = 25),
                        MonthlyActivityPoint("Oct", broadcasts = 16, opens = 296, newFans = 34),
                        MonthlyActivityPoint("Nov", broadcasts = 19, opens = 344, newFans = 39),
                        MonthlyActivityPoint("Dec", broadcasts = 23, opens = 412, newFans = 46),
                    ),
                    groupActivity = listOf(
                        InviteGroupActivity("ECHO-VINYL", "Vinyl Collectors", 96, 70, 14, 94),
                        InviteGroupActivity("ECHO-TOUR", "Tokyo Dome VIP", 78, 52, 11, 91),
                        InviteGroupActivity("ECHO-DEMO", "Studio Demos", 56, 28, 8, 88),
                        InviteGroupActivity("ECHO-MERCH", "Limited Merch Club", 38, 19, 5, 85),
                    ),
                ),
            )
        }
        if (7 in approvedQueueIds) {
            approved.add(
                AdminArtistAnalyticsItem(
                    artistId = 7,
                    stageName = "Midnight Drift",
                    email = "drift@creators.example.com",
                    totalSubscribers = 196,
                    activeEsp32Devices = 118,
                    broadcastsSent = 25,
                    averageOpenRatePercent = 84,
                    inviteGroupCount = 3,
                    monthlyActivity = listOf(
                        MonthlyActivityPoint("May", broadcasts = 5, opens = 74, newFans = 9),
                        MonthlyActivityPoint("Jun", broadcasts = 6, opens = 88, newFans = 11),
                        MonthlyActivityPoint("Jul", broadcasts = 6, opens = 96, newFans = 12),
                        MonthlyActivityPoint("Aug", broadcasts = 8, opens = 119, newFans = 16),
                        MonthlyActivityPoint("Sep", broadcasts = 9, opens = 142, newFans = 18),
                        MonthlyActivityPoint("Oct", broadcasts = 11, opens = 168, newFans = 21),
                        MonthlyActivityPoint("Nov", broadcasts = 13, opens = 194, newFans = 25),
                        MonthlyActivityPoint("Dec", broadcasts = 16, opens = 238, newFans = 30),
                    ),
                    groupActivity = listOf(
                        InviteGroupActivity("DRIFT-VIP", "Rooftop Insiders", 94, 61, 11, 87),
                        InviteGroupActivity("DRIFT-LATE", "Afterhours Club", 64, 37, 8, 81),
                        InviteGroupActivity("DRIFT-SUN", "Sunset Sessions", 38, 20, 6, 83),
                    ),
                ),
            )
        }
        if (10 in approvedQueueIds) {
            approved.add(
                AdminArtistAnalyticsItem(
                    artistId = 10,
                    stageName = "Velvet Circuit",
                    email = "velvet@creators.example.com",
                    totalSubscribers = 142,
                    activeEsp32Devices = 89,
                    broadcastsSent = 21,
                    averageOpenRatePercent = 89,
                    inviteGroupCount = 3,
                    monthlyActivity = listOf(
                        MonthlyActivityPoint("May", broadcasts = 4, opens = 56, newFans = 8),
                        MonthlyActivityPoint("Jun", broadcasts = 5, opens = 69, newFans = 10),
                        MonthlyActivityPoint("Jul", broadcasts = 6, opens = 84, newFans = 11),
                        MonthlyActivityPoint("Aug", broadcasts = 7, opens = 98, newFans = 13),
                        MonthlyActivityPoint("Sep", broadcasts = 8, opens = 116, newFans = 15),
                        MonthlyActivityPoint("Oct", broadcasts = 9, opens = 131, newFans = 17),
                        MonthlyActivityPoint("Nov", broadcasts = 10, opens = 152, newFans = 19),
                        MonthlyActivityPoint("Dec", broadcasts = 12, opens = 179, newFans = 22),
                    ),
                    groupActivity = listOf(
                        InviteGroupActivity("VELVET-LIVE", "Analog Lounge", 66, 44, 9, 92),
                        InviteGroupActivity("VELVET-TAPE", "Reel-to-Reel Club", 48, 29, 7, 89),
                        InviteGroupActivity("VELVET-JAZZ", "Midnight Jazz Sync", 28, 16, 5, 84),
                    ),
                ),
            )
        }
        if (21 in approvedQueueIds) {
            approved.add(
                AdminArtistAnalyticsItem(
                    artistId = 21,
                    stageName = "Prism Echo",
                    email = "prism@creators.example.com",
                    totalSubscribers = 184,
                    activeEsp32Devices = 138,
                    broadcastsSent = 29,
                    averageOpenRatePercent = 93,
                    inviteGroupCount = 3,
                    monthlyActivity = listOf(
                        MonthlyActivityPoint("May", broadcasts = 5, opens = 82, newFans = 11),
                        MonthlyActivityPoint("Jun", broadcasts = 6, opens = 101, newFans = 14),
                        MonthlyActivityPoint("Jul", broadcasts = 8, opens = 132, newFans = 16),
                        MonthlyActivityPoint("Aug", broadcasts = 9, opens = 156, newFans = 19),
                        MonthlyActivityPoint("Sep", broadcasts = 11, opens = 188, newFans = 22),
                        MonthlyActivityPoint("Oct", broadcasts = 13, opens = 224, newFans = 26),
                        MonthlyActivityPoint("Nov", broadcasts = 15, opens = 262, newFans = 30),
                        MonthlyActivityPoint("Dec", broadcasts = 18, opens = 310, newFans = 35),
                    ),
                    groupActivity = listOf(
                        InviteGroupActivity("PRISM-CLUB", "Hologram Sessions", 88, 70, 13, 95),
                        InviteGroupActivity("PRISM-LED", "Stage Light Sync", 58, 46, 10, 93),
                        InviteGroupActivity("PRISM-VID", "Video Premieres", 38, 22, 6, 89),
                    ),
                ),
            )
        }

        // Dynamically include any newly approved creators from the Admin Verification Queue
        val alreadyIncluded = approved.map { it.artistId }.toSet()
        verificationQueue
            .filter { it.status.equals("APPROVED", ignoreCase = true) && it.artistId !in alreadyIncluded }
            .forEach { verified ->
                val seedSubs = 52 + (verified.artistId * 7)
                val seedEsp = (seedSubs * 0.65).toInt()
                val prefix = verified.stageName.take(4).uppercase(Locale.US).replace(" ", "")
                approved.add(
                    AdminArtistAnalyticsItem(
                        artistId = verified.artistId,
                        stageName = verified.stageName,
                        email = verified.email,
                        totalSubscribers = seedSubs,
                        activeEsp32Devices = seedEsp,
                        broadcastsSent = 9,
                        averageOpenRatePercent = 85,
                        inviteGroupCount = 3,
                        monthlyActivity = listOf(
                            MonthlyActivityPoint("May", broadcasts = 1, opens = 14, newFans = 4),
                            MonthlyActivityPoint("Jun", broadcasts = 1, opens = 19, newFans = 5),
                            MonthlyActivityPoint("Jul", broadcasts = 2, opens = 28, newFans = 6),
                            MonthlyActivityPoint("Aug", broadcasts = 2, opens = 36, newFans = 7),
                            MonthlyActivityPoint("Sep", broadcasts = 3, opens = 48, newFans = 9),
                            MonthlyActivityPoint("Oct", broadcasts = 3, opens = 58, newFans = 10),
                            MonthlyActivityPoint("Nov", broadcasts = 4, opens = 74, newFans = 13),
                            MonthlyActivityPoint("Dec", broadcasts = 6, opens = 98, newFans = 16),
                        ),
                        groupActivity = listOf(
                            InviteGroupActivity("$prefix-VIP", "Founding Members", seedSubs / 2, seedEsp / 2, 4, 88),
                            InviteGroupActivity("$prefix-LIVE", "Livestream Crew", seedSubs / 3, seedEsp / 3, 3, 85),
                            InviteGroupActivity("$prefix-ALL", "General Access", seedSubs - (seedSubs / 2) - (seedSubs / 3), seedEsp - (seedEsp / 2) - (seedEsp / 3), 2, 81),
                        ),
                    ),
                )
            }

        val months = listOf("May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
        val globalMonthly = months.mapIndexed { idx, month ->
            MonthlyActivityPoint(
                month = month,
                broadcasts = approved.sumOf { it.monthlyActivity.orEmpty().getOrNull(idx)?.broadcasts ?: 0 },
                opens = approved.sumOf { it.monthlyActivity.orEmpty().getOrNull(idx)?.opens ?: 0 },
                newFans = approved.sumOf { it.monthlyActivity.orEmpty().getOrNull(idx)?.newFans ?: 0 },
            )
        }

        val avgOpen = if (approved.isEmpty()) 0 else approved.sumOf { it.averageOpenRatePercent } / approved.size
        return AdminPlatformAnalytics(
            totalApprovedArtists = approved.size,
            totalFans = approved.sumOf { it.totalSubscribers },
            totalBroadcasts = approved.sumOf { it.broadcastsSent },
            totalActiveEsp32s = approved.sumOf { it.activeEsp32Devices },
            globalOpenRatePercent = avgOpen,
            globalMonthlyActivity = globalMonthly,
            approvedArtists = approved,
        )
    }

    private fun computeGroupOpenRate(members: List<InviteGroupMember>, fallback: Int): Int {
        val totalReceived = members.sumOf { it.alertsReceived }
        if (totalReceived <= 0) return fallback
        val totalOpened = members.sumOf { it.alertsOpened }
        return ((totalOpened * 100) / totalReceived).coerceIn(0, 100)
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
                    groupName = "Main Fan Club",
                    inviteCode = "NOVA-2026",
                ),
            )
            val novaMembers = inviteGroupMembers.getOrPut("NOVA-2026") { mutableListOf() }
            if (novaMembers.none { it.fanId == newAccount.userId }) {
                novaMembers.add(
                    0,
                    InviteGroupMember(
                        fanId = newAccount.userId,
                        displayName = newAccount.username,
                        email = newAccount.email,
                        hasEsp32Connected = false,
                        esp32Name = null,
                        esp32MacAddress = null,
                        joinedAt = "Just now",
                        alertsOpened = 0,
                        alertsReceived = 0,
                        lastActiveAt = "Just now",
                    ),
                )
            }
            val novaIdx = inviteCodes.indexOfFirst { it.code.equals("NOVA-2026", ignoreCase = true) }
            if (novaIdx >= 0) {
                val current = inviteCodes[novaIdx]
                inviteCodes[novaIdx] = current.copy(uses = current.uses + 1)
            }
        }
        val token = "mock_${role.lowercase(Locale.US)}_token_${newAccount.userId}"
        return jsonResponse(request, 200, LoginResponse(token, newAccount.userId, role))
    }

    private fun syncFanEsp32State(hasEsp32: Boolean, macAddress: String?, bluetoothName: String?) {
        for (i in fanRoster.indices) {
            if (fanRoster[i].fanId == fanProfile.fanId) {
                fanRoster[i] = fanRoster[i].copy(hasEsp32Connected = hasEsp32)
            }
        }
        inviteGroupMembers.forEach { (code, members) ->
            var delta = 0
            for (i in members.indices) {
                val m = members[i]
                if (m.fanId == fanProfile.fanId) {
                    if (m.hasEsp32Connected != hasEsp32) {
                        delta += if (hasEsp32) 1 else -1
                    }
                    members[i] = m.copy(
                        hasEsp32Connected = hasEsp32,
                        esp32Name = bluetoothName,
                        esp32MacAddress = macAddress,
                    )
                }
            }
            if (delta != 0) {
                val codeIdx = inviteCodes.indexOfFirst { it.code.equals(code, ignoreCase = true) }
                if (codeIdx >= 0) {
                    val current = inviteCodes[codeIdx]
                    inviteCodes[codeIdx] = current.copy(
                        activeEsp32Count = (current.activeEsp32Count + delta).coerceAtLeast(0),
                    )
                }
            }
        }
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
        val updatedUses: Int
        if (codeIdx >= 0) {
            val current = inviteCodes[codeIdx]
            val members = inviteGroupMembers.getOrPut(current.code) { mutableListOf() }
            val alreadyInGroup = members.any { it.fanId == fanProfile.fanId }
            val alreadyJoined = alreadyInGroup || fanJoinedCodes.contains(normalized)
            if (!current.active || (!alreadyJoined && current.uses >= current.maxUses)) {
                return jsonResponse(request, 400, MessageResponse("Invite code has expired or reached max uses"))
            }
            if (!alreadyInGroup) {
                members.add(
                    0,
                    InviteGroupMember(
                        fanId = fanProfile.fanId,
                        displayName = fanProfile.displayName,
                        email = "fan@mock.com",
                        hasEsp32Connected = !fanProfile.esp32MacAddress.isNullOrBlank(),
                        esp32Name = fanProfile.bluetoothName,
                        esp32MacAddress = fanProfile.esp32MacAddress,
                        joinedAt = "Just now",
                        alertsOpened = 0,
                        alertsReceived = 0,
                        lastActiveAt = "Just now",
                    ),
                )
            }
            if (!alreadyJoined) {
                updatedUses = current.uses + 1
                val newEspCount = if (!fanProfile.esp32MacAddress.isNullOrBlank()) {
                    current.activeEsp32Count + 1
                } else {
                    current.activeEsp32Count
                }
                inviteCodes[codeIdx] = current.copy(
                    uses = updatedUses,
                    activeEsp32Count = newEspCount,
                )
            } else {
                updatedUses = current.uses
            }
        } else {
            val alreadyJoined = fanJoinedCodes.contains(normalized)
            updatedUses = if (alreadyJoined) {
                matchedArtist.groupMemberCount
            } else {
                val incremented = matchedArtist.groupMemberCount + 1
                inviteCodeToArtist[normalized] = matchedArtist.copy(groupMemberCount = incremented)
                incremented
            }
        }

        fanJoinedCodes.add(normalized)
        val enrichedArtist = matchedArtist.copy(
            inviteCode = normalized,
            groupMemberCount = updatedUses,
        )
        val existingSubIdx = subscriptions.indexOfFirst { it.artistId == matchedArtist.artistId }
        if (existingSubIdx >= 0) {
            subscriptions[existingSubIdx] = enrichedArtist
        } else {
            subscriptions.add(0, enrichedArtist)
        }
        if (matchedArtist.artistId == 2 && fanRoster.none { it.fanId == fanProfile.fanId }) {
            fanRoster.add(
                0,
                FanRosterEntry(
                    fanId = fanProfile.fanId,
                    displayName = fanProfile.displayName,
                    hasEsp32Connected = !fanProfile.esp32MacAddress.isNullOrBlank(),
                    joinedAt = "Just now",
                    groupName = matchedArtist.groupName,
                    inviteCode = normalized,
                ),
            )
        }
        val groupLabel = enrichedArtist.groupName?.let { " ($it)" } ?: ""
        return jsonResponse(request, 200, MessageResponse("Joined ${enrichedArtist.stageName}$groupLabel"))
    }

    private fun handleBroadcast(request: Request, bodyText: String): Response {
        val req = gson.fromJson(bodyText, BroadcastRequest::class.java)
        val targetCode = req.targetInviteCode?.trim()?.uppercase(Locale.US)?.takeIf { it.isNotEmpty() }
        val targetGroupIndex = if (targetCode != null) {
            inviteCodes.indexOfFirst { it.code.equals(targetCode, ignoreCase = true) }
        } else {
            -1
        }
        val targetGroup = if (targetGroupIndex >= 0) inviteCodes[targetGroupIndex] else null
        if (targetCode != null && targetGroup == null) {
            return jsonResponse(request, 404, MessageResponse("Invite group $targetCode not found"))
        }

        broadcastsSent += 1
        if (artistMonthlyActivity.isNotEmpty()) {
            val lastIdx = artistMonthlyActivity.lastIndex
            val last = artistMonthlyActivity[lastIdx]
            artistMonthlyActivity[lastIdx] = last.copy(
                broadcasts = last.broadcasts + 1,
                opens = last.opens + 12,
            )
        }

        val normalizedMode = req.ledMode.uppercase(Locale.US)
        when (normalizedMode) {
            "BLINK" -> blinkingNodesCount += 1
            "SOLID_ON" -> solidOnNodesCount += 1
            "OFF" -> if (blinkingNodesCount > 0) blinkingNodesCount -= 1
        }

        val recipientCount: Int
        val resolvedGroupName: String?
        if (targetGroup != null) {
            val updatedGroup = targetGroup.copy(broadcastsSent = targetGroup.broadcastsSent + 1)
            inviteCodes[targetGroupIndex] = updatedGroup
            val groupMonthly = inviteGroupMonthlyActivity[targetGroup.code]
            if (!groupMonthly.isNullOrEmpty()) {
                val lastIdx = groupMonthly.lastIndex
                val last = groupMonthly[lastIdx]
                groupMonthly[lastIdx] = last.copy(
                    broadcasts = last.broadcasts + 1,
                    opens = last.opens + maxOf(1, targetGroup.uses / 2),
                )
            }
            val members = inviteGroupMembers[targetGroup.code]
            members?.replaceAll { member ->
                member.copy(alertsReceived = member.alertsReceived + 1)
            }
            recipientCount = maxOf(targetGroup.uses, members?.size ?: 0)
            resolvedGroupName = targetGroup.groupName ?: targetGroup.code
        } else {
            recipientCount = fanRoster.size + 140
            resolvedGroupName = null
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
            artistName = "DJ Nova",
            groupName = resolvedGroupName,
            inviteCode = targetGroup?.code,
        )
        notifications.add(0, newNotif)

        val eventSuffix = targetGroup?.let { "_${it.code}" } ?: ""
        telemetryEvents.add(
            0,
            BleTelemetryEvent(
                macAddress = fanProfile.esp32MacAddress ?: "AA:BB:CC:11:22:33",
                eventType = "BROADCAST_$normalizedMode$eventSuffix",
                timestamp = "Just now",
            ),
        )
        return jsonResponse(
            request,
            200,
            BroadcastResponse(
                broadcastId = nextBroadcastId++,
                recipientCount = recipientCount,
                status = "SENT",
                targetInviteCode = targetGroup?.code,
                targetGroupName = resolvedGroupName ?: "All Subscribers",
            ),
        )
    }

    private fun handleCreateInviteCode(request: Request, bodyText: String): Response {
        val req = gson.fromJson(bodyText, CreateInviteCodeRequest::class.java)
        val suffix = nextInviteSuffix++
        val code = "NOVA-$suffix"
        val cleanGroupName = req.groupName?.trim()?.takeIf { it.isNotEmpty() } ?: "Fan Group #$suffix"
        val cleanDescription = req.description?.trim()?.takeIf { it.isNotEmpty() }
            ?: "Exclusive invite group for DJ Nova subscribers"
        val created = InviteCodeResponse(
            code = code,
            uses = 0,
            maxUses = req.maxUses.coerceAtLeast(1),
            expiresAt = "2026-12-31",
            active = true,
            groupName = cleanGroupName,
            description = cleanDescription,
            activeEsp32Count = 0,
            broadcastsSent = 0,
        )
        inviteCodes.add(0, created)
        inviteGroupMembers[code] = mutableListOf()
        inviteGroupMonthlyActivity[code] = mutableListOf(
            MonthlyActivityPoint("May", broadcasts = 0, opens = 0, newFans = 0),
            MonthlyActivityPoint("Jun", broadcasts = 0, opens = 0, newFans = 0),
            MonthlyActivityPoint("Jul", broadcasts = 0, opens = 0, newFans = 0),
            MonthlyActivityPoint("Aug", broadcasts = 0, opens = 0, newFans = 0),
            MonthlyActivityPoint("Sep", broadcasts = 0, opens = 0, newFans = 0),
            MonthlyActivityPoint("Oct", broadcasts = 0, opens = 0, newFans = 0),
            MonthlyActivityPoint("Nov", broadcasts = 0, opens = 0, newFans = 0),
            MonthlyActivityPoint("Dec", broadcasts = 0, opens = 0, newFans = 0),
        )
        inviteCodeToArtist[code] = ArtistSummary(
            artistId = 2,
            stageName = "DJ Nova",
            bio = "Synthwave & live modular sets",
            profilePicture = null,
            subscribedAt = "2026-12-08",
            inviteCode = code,
            groupName = cleanGroupName,
            groupDescription = cleanDescription,
            groupMemberCount = 0,
        )
        return jsonResponse(request, 200, created)
    }

    private fun handleGetInviteGroupDetail(request: Request, rawCode: String): Response {
        val code = rawCode.trim().uppercase(Locale.US)
        val group = inviteCodes.firstOrNull { it.code.equals(code, ignoreCase = true) }
            ?: return jsonResponse(request, 404, MessageResponse("Invite group $code not found"))

        val members = inviteGroupMembers[group.code].orEmpty().toList()
        val monthly = inviteGroupMonthlyActivity[group.code].orEmpty().toList()
        val detail = InviteGroupDetailResponse(
            code = group.code,
            groupName = group.groupName ?: group.code,
            description = group.description ?: "Artist invite code group",
            uses = group.uses,
            maxUses = group.maxUses,
            expiresAt = group.expiresAt,
            active = group.active,
            activeEsp32Count = maxOf(group.activeEsp32Count, members.count { it.hasEsp32Connected }),
            broadcastsSent = group.broadcastsSent,
            averageOpenRatePercent = computeGroupOpenRate(members, fallback = if (members.isEmpty()) 0 else 85),
            members = members,
            monthlyActivity = monthly,
        )
        return jsonResponse(request, 200, detail)
    }

    private fun handleUpdateInviteCodeStatus(request: Request, rawCode: String, bodyText: String): Response {
        val code = rawCode.trim().uppercase(Locale.US)
        val idx = inviteCodes.indexOfFirst { it.code.equals(code, ignoreCase = true) }
        if (idx < 0) {
            return jsonResponse(request, 404, MessageResponse("Invite group $code not found"))
        }
        val req = gson.fromJson(bodyText, UpdateInviteCodeStatusRequest::class.java)
        val updated = inviteCodes[idx].copy(active = req.active)
        inviteCodes[idx] = updated
        telemetryEvents.add(
            0,
            BleTelemetryEvent(
                macAddress = "ARTIST-GROUP",
                eventType = "INVITE_${updated.code}_${if (req.active) "ACTIVATED" else "PAUSED"}",
                timestamp = "Just now",
            ),
        )
        return jsonResponse(request, 200, updated)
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
