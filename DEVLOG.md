# Blink — Development Log (`DEVLOG.md`)

A chronological engineering log of all architectural upgrades, new features, firmware extensions, UI/brand redesigns, bug fixes, and testing milestones completed for **Blink** (IoT Fan Notification & ESP32 BLE LED Platform).

---

## Release Summary — `v2.2.0` (Balanced Light Orange & Light Grey Colorway + Verified Artist Screenshots)

### 1. Balanced Light Orange & Light Grey Theme Overhaul
- **Color Palette & Tokens (`colors.xml`, `themes.xml`, `Color.kt`, `Theme.kt`):**
  - Replaced the deep-blue palette with a refined, non-overpowering **Light Orange & Light Grey** theme:
    - Airy light-grey surfaces (`#EFF1F4` app canvas, `#F5F6F8` inputs, `#ECEFF3` secondary tonal containers, `#DDE1E8` card strokes) paired with calm charcoal-slate typography (`#2B2F38` primary, `#69707D` secondary).
    - Warm light-orange brand accents (`#E68443` primary, `#EE9658` mid gradient, `#F6B685` soft peach highlights, `#FCE9DA` pale apricot container, `#B85E25` legible warm-orange text links).
    - Balanced tonal contrast so primary light-orange CTAs stand out cleanly against calm light-grey tonal/secondary controls without clashing.
- **Vector Artwork & Icons (17 Drawables):**
  - Redesigned `bg_dashboard_backdrop.xml` (light-grey aurora canvas with gentle soft-orange waves, orbs, and bottom-right Blink beacon), `bg_auth_wave.xml`, `bg_header_gradient.xml`, `bg_hero_banner_blue.xml`, `bg_hero_banner_overlay.xml`, `bg_card_rounded.xml`, and `bg_hero_tint.xml`.
  - Updated `ic_app_logo.xml`, `ic_launcher_background.xml`, `ic_launcher_foreground.xml`, and all 7 screen hero illustrations (`img_alerts_hero.xml`, `img_esp32_hero.xml`, `img_artists_hero.xml`, `img_broadcast_hero.xml`, `img_invites_hero.xml`, `img_analytics_hero.xml`, `img_admin_shield.xml`) using balanced slate-grey & warm light-orange accents.
  - Applied the same `centerCrop` full-screen backdrop and `adjustViewBounds` top wave framing to `activity_register.xml` (matching `activity_login.xml`).

### 2. Fixed Artist Studio Screenshots & Refreshed README Visuals
- Fixed an issue where `06_artist_broadcast.png`, `07_artist_invites.png`, and `08_artist_analytics.png` previously showed the Fan Hub instead of the Artist Studio.
- Recaptured all **11 live screenshots** on Pixel 10 with strict `mCurrentFocus` verification across `LoginActivity`, `RegisterActivity`, `FanDashboardActivity`, `ArtistDashboardActivity`, and `AdminDashboardActivity`, and visually verified every screenshot.
- Updated `docs/assets/blink-banner.svg` to match the Light Orange & Light Grey identity.
- Verified `:app:assembleDebug`, `:app:testDebugUnitTest` (**36/36 passed**), and `:app:lintDebug` (**0 errors**).

---

## Release Summary — `v2.1.0` (Ultra-Vibrant Electric-Blue Artwork, Cropped Login Backdrop & Tactile Motion)

### 1. Ultra-Vibrant Electric-Blue & Neon-Cyan Visual Overhaul
- **Backgrounds & Aurora Drawables:**
  - Redesigned `bg_dashboard_backdrop.xml` (`112dp × 200dp`, viewport `360 × 640`), `bg_auth_wave.xml` (`180dp × 170dp`, viewport `360 × 340`), `bg_header_gradient.xml`, `bg_hero_banner_blue.xml`, and `bg_hero_banner_overlay.xml` with a vivid deep royal sapphire (`#061D6E`) → electric blue (`#0B47E8` / `#0080FF`) → neon cyan (`#00F0FF`) palette, diagonal light beams, glowing ambient orbs, concentric radar rings, starlight sparkles, and a high-contrast Blink Eye + lightning bolt beacon watermark.
  - Updated `bg_card_rounded.xml` and `bg_hero_tint.xml` to crisp translucent frosted white surfaces (`#F2FFFFFF` / `#EBEEF9FF`) with luminous cyan/ice borders so background artwork shines smoothly around and behind every card.
  - Replaced opaque root background colors on `fragment_artist_analytics.xml` and `fragment_ble_telemetry.xml` with `@android:color/transparent` so the vibrant backdrop spans every dashboard tab consistently.
  - Updated `docs/assets/blink-banner.svg` and recaptured all **11 live screenshots** in `docs/screenshots/` on Pixel 10 (`01_login.png` – `11_admin_telemetry.png`).

### 2. Non-Squeezed Edge-Cropped Login Page Backdrop (`activity_login.xml`)
- **Problem:** Setting `@drawable/bg_dashboard_backdrop` directly on `ScrollView`'s `android:background` caused Android to stretch/squeeze the `9:16` vector via `fitXY` on taller screen aspect ratios, distorting circular radar rings and the bottom-right Blink beacon emblem; `ivAuthWave` also used `scaleType="fitXY"`.
- **Fix (without changing `bg_dashboard_backdrop.xml` dimensions):**
  - Wrapped `activity_login.xml` in a root `FrameLayout` with a full-screen `ImageView` (`ivLoginBackdrop`) rendering `@drawable/bg_dashboard_backdrop` using `android:scaleType="centerCrop"`, preserving exact proportions and cleanly cutting off overflowing edges.
  - Made `mainLoginLayout` (`ScrollView`) transparent over the backdrop so window insets and `UiAnimations.enhanceScreen` continue targeting the scrollable content cleanly.
  - Updated `ivAuthWave` (`@drawable/bg_auth_wave`) to `android:layout_height="wrap_content"`, `android:adjustViewBounds="true"`, and `android:scaleType="fitCenter"` so the concentric radar rings behind the Blink logo remain perfectly circular.

### 3. Tactile Motion & Micro-Interaction Engine (`UiAnimations.kt`)
- Created `app/src/main/java/com/example/phoneapp/ui/UiAnimations.kt`, `res/anim/blink_fade_slide_in.xml`, `res/anim/blink_fade_slide_out.xml`, and `res/values/ids.xml`, wired across all **5 Activities** (`Login`, `Register`, `FanDashboard`, `ArtistDashboard`, `AdminDashboard`) and **9 Fragments**:
  - **Springy Button Bounce + Haptics (`attachButtonBounce`):** Scales buttons to `0.93x` with `HapticFeedbackConstants.VIRTUAL_KEY` on touch-down and springs back with `OvershootInterpolator(2.1f)` on release.
  - **Input Focus Lift (`attachInputFocusLift`):** Gently scales focused `EditText` inputs (`1.015x`) with a `3dp` `translationZ` lift.
  - **Staggered Screen/Tab Entrances (`animateStaggeredEntrance`):** Cascades direct child sections into view with smooth alpha and `18dp` upward slide.
  - **Ambient Floating Hero Pulse & Wave Drift (`startFloatingPulse`, `startAmbientWaveDrift`):** Gently pulses the Blink logo, hero illustrations, and auth wave artwork with lifecycle-safe window-detach cancellation.
  - **Action Confirmation Pop & Validation Error Shake (`animatePulseTap`, `animateErrorShake`):** Adds celebratory scale-pop on actions/toggles and horizontal shake on error banners.
  - **Interactive List Rows (`attachInteractiveRow`):** Adds press-depth feedback on `ListView` items and resets `scaleX`/`scaleY` cleanly for recycled rows.

### 4. Stability & Lint Fixes
- Fixed `UiAnimations.findPrimaryContentColumn` to unwrap only 2-child `FrameLayout` containers (preventing unintended unwrapping of `BroadcastFragment`'s 2-child `LinearLayout`).
- Reset recycled `ListView` row scale in `attachInteractiveRow` and added missing `headerLayout` IDs on `activity_artist_dashboard.xml` and `activity_admin_dashboard.xml`.
- Kept `bg_dashboard_backdrop.xml` within Android Lint's `200dp` vector size guideline (`112dp × 200dp`, `0` lint errors).
- Verified `:app:assembleDebug`, `:app:testDebugUnitTest` (**36/36 passed**), and `:app:lintDebug` (**0 errors**).

---

## Release Summary — `v2.0.0` (Blink Full-Role Platform & Live Demo Release)

### 1. Project Cleanup & Package Restructuring
- **Removed duplicate & legacy files:**
  - Deleted duplicate root layout `app/activity_main.xml` and misplaced `app/src/main/res/xml/androidmanifast.xml`.
  - Retired legacy `MainActivity.kt` and `app/src/main/res/layout/activity_main.xml` after consolidating BLE runtime permission handling cleanly inside `FanDashboardActivity` and `Esp32Fragment`.
- **Normalized UI package hierarchy:**
  - Moved UI activities/fragments out of `com.example.phoneapp.ui.theme.*` into dedicated role packages:
    - `com.example.phoneapp.ui.login` (`LoginActivity`, `RegisterActivity`)
    - `com.example.phoneapp.ui.fan` (`FanDashboardActivity`, `NotificationsFragment`, `Esp32Fragment`, `SubscriptionsFragment`)
    - `com.example.phoneapp.ui.artist` (`ArtistDashboardActivity`, `BroadcastFragment`, `InviteCodesFragment`, `ArtistAnalyticsFragment`)
    - `com.example.phoneapp.ui.admin` (`AdminDashboardActivity`, `ArtistVerificationFragment`, `ModerationFragment`, `BleTelemetryFragment`)

---

### 2. Role-Specific Experiences (Fan, Artist & Admin)
- **Role-Based Authentication Routing (`LoginActivity`):**
  - Routes `FAN` → `FanDashboardActivity`, `ARTIST` → `ArtistDashboardActivity`, and `ADMIN` → `AdminDashboardActivity` on both login and saved-session startup.
  - Added one-tap **Quick Demo Sign-In** buttons (`Fan`, `Artist`, `Admin`) for instant role switching.
- **Artist Studio (`ArtistDashboardActivity`):**
  - **Broadcast Composer (`BroadcastFragment`):** Drafts alert title, message, optional CTA link/label, and ESP32 LED mode (`Blink`, `Solid On`, `Off`), dispatching `POST artist/notifications/broadcast`.
  - **Invite Code Generator (`InviteCodesFragment`):** Lists active codes (`GET artist/invite-codes`), generates new codes with configurable max uses (`POST artist/invite-codes`), and copies codes on tap.
  - **Subscriber Analytics (`ArtistAnalyticsFragment`):** Displays total subscribers, active ESP32 count, broadcasts sent, open rate, and fan roster with hardware connection badges (`GET artist/analytics`).
- **Admin Console (`AdminDashboardActivity`):**
  - **Creator Verification Queue (`ArtistVerificationFragment`):** Lists pending/processed creator accounts (`GET admin/artists/pending`) with one-tap **Approve** and **Revoke** actions (`PATCH admin/artists/{id}/verify`).
  - **Platform Moderation (`ModerationFragment`):** Reviews flagged broadcasts (`GET admin/moderation`) with **Dismiss** and **Remove Content** actions (`POST admin/moderation/{id}/action`).
  - **BLE Fleet Telemetry (`BleTelemetryFragment`):** Monitors active ESP32 nodes, blinking/solid-on counts, 24h disconnects, write retries, and live platform audit events (`GET admin/telemetry/ble`).

---

### 3. Background Execution, Foreground BLE Service & Auto-Reconnection
- **Persistent Foreground BLE Service (`BleForegroundService`):**
  - Registered in `AndroidManifest.xml` with `android:foregroundServiceType="connectedDevice"` and required Android 14+ (API 34+) `FOREGROUND_SERVICE_CONNECTED_DEVICE` permission so Android keeps GATT links alive when the app is backgrounded.
  - Displays an ongoing status notification showing live ESP32 connection state.
- **Auto-Reconnect & Bluetooth State Recovery (`BluetoothStateReceiver`, `BleManager`):**
  - Automatically reconnects to a fan's saved ESP32 MAC address on app launch, foreground service start, and whenever the device Bluetooth adapter toggles back ON.
  - Added exponential backoff reconnection (`2s → 4s → 8s → 16s → 30s`) and an in-memory **BLE write-retry queue** so LED alerts are not lost when walking temporarily out of range.
- **Background Notification Sync (`NotificationSyncWorker`, `NotificationSyncScheduler`):**
  - Scheduled periodic `WorkManager` sync (`15m` interval, network-constrained) to poll `GET fan/notifications` while minimized and safely trigger `BleForegroundService` / `BleManager` without leaking `Activity` context.

---

### 4. Account Flows & Configurable Cloud Endpoint
- **User Registration & Password Recovery:**
  - Added `RegisterActivity` (`POST auth/register`) supporting `FAN` and `ARTIST` role registration.
  - Added in-app Forgot Password & Reset Code dialog flow (`POST auth/forgot-password` and `POST auth/reset-password`) in `LoginActivity`.
- **Logout & Device Unpairing:**
  - Added **Logout** buttons across Fan, Artist, and Admin dashboards (clears `TokenManager`, cancels periodic sync, disconnects BLE, stops `BleForegroundService`, and returns to `LoginActivity`).
  - Added **Forget ESP32** confirmation flow in `Esp32Fragment` (`DELETE fan/profile/esp32`), clearing local saved MAC and disconnecting GATT cleanly.
- **Configurable AWS Base URL:**
  - Externalized `API_BASE_URL` via `gradle.properties` / `local.properties` / `-PAPI_BASE_URL=...` into `BuildConfig.API_BASE_URL`.
  - Updated `ApiClient` so switching from the placeholder URL automatically disables mock interception and routes traffic directly to your live AWS API Gateway.

---

### 5. ESP32 Firmware Extensions (`firmware/esp32_command_node.ino`)
- Added **`STATE_ON` (`'2'`)** command handler in `onWrite()` for continuous solid-on LED mode alongside existing **`STATE_BLINK` (`'1'`)** and **`STATE_OFF` (`'0'`)**.
- Added **`'P'` heartbeat ping** command handler emitting `ACK:<state>` GATT notifications so the Android client can confirm live hardware health and LED state.

---

### 6. Stateful In-App Mock Backend (`MockBackendInterceptor`)
- Built a complete, thread-safe, in-memory OkHttp mock backend covering all **21 REST API endpoints** so every role and feature works out-of-the-box without external cloud provisioning:
  - **6 demo accounts** + live registration (`POST auth/register` appends new artists to the Admin verification queue and new fans to the Artist roster).
  - **6 notifications** (3 unread, 3 read) + real-time delivery of newly sent Artist broadcasts to the Fan alert feed.
  - **3 subscribed artists** and **5 redeemable invite codes** (`NOVA-2026`, `SOLAR-2026`, `LUNA-VIP`, `KAI-LIVE`, `AURORA-99`).
  - **4 Artist invite codes** + dynamic code generation (`NOVA-100`, etc.) + **8-fan roster** + live analytics counters.
  - **6 Admin verification queue entries**, **4 moderation items**, and **10+ BLE telemetry events** with live audit trails (`ARTIST_{id}_APPROVED`, `ARTIST_{id}_REVOKED`, `MOD_{id}_{ACTION}`) and dynamic fleet counters.

---

### 7. Brand Redesign — **Blink** Deep-Blue Visual Identity
- Rebranded the application to **Blink** across all titles, strings, headers, launcher icons, and documentation.
- Built a cohesive **vibrant deep-blue colorway** (`#051338` midnight navy → `#0B2E8A` cobalt → `#1D4ED8` royal blue → `#38BDF8` electric sky cyan) across `colors.xml` and `themes.xml`.
- Created custom vector drawables and artwork:
  - Adaptive launcher icon (`ic_launcher_foreground.xml`, `ic_launcher_background.xml`) and app logo (`ic_app_logo.xml`).
  - Deep-blue wave backdrops & gradient banners (`bg_auth_wave.xml`, `bg_dashboard_backdrop.xml`, `bg_header_gradient.xml`, `bg_hero_banner_blue.xml`).
  - Custom hero illustrations for every screen (`img_alerts_hero.xml`, `img_esp32_hero.xml`, `img_artists_hero.xml`, `img_broadcast_hero.xml`, `img_invites_hero.xml`, `img_analytics_hero.xml`, `img_admin_shield.xml`).
  - Custom Material bottom navigation icons (`ic_nav_*.xml`) and rounded card/input shapes (`bg_card_rounded.xml`, `bg_input_rounded.xml`, `bg_unread_dot.xml`).

---

### 8. Bug Fixes Discovered & Resolved During Live Testing
- **ListView Button Focus & Vertical Scroll-Jump Fix:**
  - *Symptom:* During live emulator testing of Admin Verification and Moderation queues, tapping **Approve**, **Revoke**, **Dismiss**, or **Remove Content** inside `ListView` cards occasionally caused the list to jump or swallow the first tap.
  - *Root Cause:* Material `Button` widgets inside `ListView` rows defaulted to `focusable="true"`, and toggling an inline `ProgressBar` between `VISIBLE`/`GONE` above the `ListView` shifted row geometry mid-tap.
  - *Fix:* Added `android:focusable="false"` and `android:focusableInTouchMode="false"` to row action buttons in `item_artist_verification.xml`, `item_moderation.xml`, and `item_notification.xml`; updated `ArtistVerificationFragment`, `ModerationFragment`, and `NotificationsFragment` to locate items by stable ID instead of adapter index and removed list-shifting inline progress toggling.
  - *Verification:* Confirmed single-tap immediate updates with zero jump across all Admin and Fan lists on `emulator-5554`.

---

### 9. Automated & Live Verification Summary
- **Unit & Robolectric Tests:** **36/36 passed, 0 failed** (`./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug`) across 8 test suites:
  - `ApiClientTest`
  - `MockBackendInterceptorTest` (full cross-role mutation & persistence verification across all 21 routes)
  - `TokenManagerTest`
  - `BleManagerTest`
  - `BackgroundSyncAndBleServiceTest`
  - `LoginActivityTest` & `RegisterActivityTest`
  - `FanDashboardAndFragmentsTest`, `ArtistDashboardTest`, `AdminDashboardTest`
- **Live Emulator E2E (`emulator-5554`):** Verified every role transition, Admin approve/revoke/moderation + live BLE audit trail, Artist broadcast/invite/analytics, and Fan cross-role alert delivery/mark-read/ESP32 unpair/invite redemption with **zero crashes or uncaught exceptions in Logcat**.
