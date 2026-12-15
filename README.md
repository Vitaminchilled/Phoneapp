<p align="center">
  <img src="docs/assets/blink-banner.svg" alt="Blink — IoT Fan Notification & ESP32 BLE LED Platform" width="100%"/>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Android-Kotlin-E68443?style=for-the-badge&logo=android&logoColor=white" alt="Android Kotlin"/>
  <img src="https://img.shields.io/badge/Hardware-ESP32%20BLE%20GATT-69707D?style=for-the-badge&logo=espressif&logoColor=white" alt="ESP32 BLE"/>
  <img src="https://img.shields.io/badge/API-24%20REST%20Endpoints-B85E25?style=for-the-badge" alt="24 REST Endpoints"/>
  <img src="https://img.shields.io/badge/Unit%20%26%20UI%20Tests-63%2F63%20Passing-2A9D7C?style=for-the-badge" alt="63/63 Tests Passing"/>
</p>

**Blink** is an end-to-end **IoT Fan Notification, Invite-Group Community & Hardware Beacon Platform** built for Android (Kotlin) and ESP32 (Arduino C++). Creators organize fans into named **Invite Code Groups**, broadcast global or group-targeted alerts with ESP32 LED triggers (`Blink`, `Solid On`, `Off`), and inspect month-by-month engagement graphs; fans redeem invite codes, view artist/group-badged alerts, and pair personal ESP32 BLE beacons that light up automatically—even in the background; and platform admins verify creators, moderate flagged alerts, monitor BLE fleet health, and drill into global and per-artist platform analytics.

> 📋 For a chronological breakdown of engineering releases, bug fixes, and architecture notes, see **[DEVLOG.md](DEVLOG.md)**.
> 🍎 Looking for iPhone, iPad, or Mac? See the native SwiftUI & CoreBluetooth port at **[Vitaminchilled/PhoneappAPPLEPORT](https://github.com/Vitaminchilled/PhoneappAPPLEPORT)**.

---

## What's New in `v2.3.0` — Named Invite Groups, Targeted Broadcasts, Interactive Charts & Admin Platform Analytics

- **Named Invite Code Groups & Group Detail Drill-Down (`InviteCodesFragment`, `InviteGroupDetailActivity`):** Create named invite groups with custom descriptions and seat caps, copy codes to clipboard, pause/resume code redemptions (`PATCH /artist/invite-codes/{code}`), inspect per-group KPIs, month-by-month group activity charts, and per-member ESP32 hardware & alert open-rate stats (`GET /artist/invite-codes/{code}`).
- **Global & Group-Targeted Broadcast Composer (`BroadcastFragment`):** Target alerts globally to all subscribers or to any specific invite group via the Target Audience selector, or jump straight from an Invite Group Detail page with the target group prefilled—complete with safe-guarding against silent global fallback if a prefilled group fails to load, plus configuration-change audience preservation.
- **Custom Native Canvas Charts (`BlinkMonthlyBarChartView`, `BlinkGroupBreakdownChartView`):** Allocation-free monthly broadcast bar + alert-open trend line charts with collision-aware value labels, and interactive horizontal comparison charts with font-metrics row sizing and tap-to-drill-down support.
- **Admin Platform & Per-Artist Analytics (`BleTelemetryFragment`):** Toggle between **Global Platform** totals across all approved artists and **Per-Artist** deep-dives (monthly trend chart + invite-group breakdown chart + KPIs) with automatic fallback to `GET /admin/analytics` and config-change filter preservation.
- **Expanded 24-Endpoint Stateful Mock Dataset (`MockBackendInterceptor`):** Pre-seeded with 12 artists, 8 DJ Nova invite groups (including active, pre-paused `STUDIO-BETA`, and full `VINYL-VAULT`), 20 fan roster entries, 12 visible + group-locked alerts, 5 pre-approved artists with 8-month histories, and synchronized ESP32 pair/unpair/unsubscribe/registration state across all endpoints.

---

## Screenshots (`v2.3.0`)

### Authentication & Onboarding
| Blink Sign-In (Quick Demo Roles) | Create Account (Fan / Artist) |
| :---: | :---: |
| <img src="docs/screenshots/01_login.png" alt="Blink Login Screen" width="270"/> | <img src="docs/screenshots/02_register.png" alt="Blink Register Screen" width="270"/> |

### Fan Hub (`FAN` Role)
| Live Alerts Feed (Artist & Group Badges) | My ESP32 Beacon & LED Controls | My Artists & Invite Group Membership |
| :---: | :---: | :---: |
| <img src="docs/screenshots/03_fan_alerts.png" alt="Fan Hub Live Alerts" width="250"/> | <img src="docs/screenshots/04_fan_esp32.png" alt="Fan Hub My ESP32" width="250"/> | <img src="docs/screenshots/05_fan_artists.png" alt="Fan Hub My Artists" width="250"/> |

### Artist Studio (`ARTIST` Role)
| Global & Targeted Broadcast Composer | Named Invite Code Groups | Invite Group Detail & Member Hardware | Subscriber Analytics & Charts |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/06_artist_broadcast.png" alt="Artist Targeted Broadcast Composer" width="210"/> | <img src="docs/screenshots/07_artist_invites.png" alt="Artist Invite Code Groups" width="210"/> | <img src="docs/screenshots/12_artist_group_detail.png" alt="Artist Invite Group Detail Screen" width="210"/> | <img src="docs/screenshots/08_artist_analytics.png" alt="Artist Subscriber Analytics Charts" width="210"/> |

### Admin Console (`ADMIN` Role)
| Creator Verification Queue | Content Moderation Queue | BLE Fleet & Global Platform Analytics | Per-Artist Analytics Drill-Down |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/09_admin_verify.png" alt="Admin Verification Queue" width="210"/> | <img src="docs/screenshots/10_admin_moderation.png" alt="Admin Moderation Queue" width="210"/> | <img src="docs/screenshots/11_admin_telemetry.png" alt="Admin BLE Fleet & Global Platform Analytics" width="210"/> | <img src="docs/screenshots/13_admin_artist_analytics.png" alt="Admin Per-Artist Analytics Drill-Down" width="210"/> |

---

## System Architecture

```mermaid
flowchart LR
    subgraph Android["Blink Android App (Kotlin)"]
        UI["Role Dashboards\nFan Hub • Artist Studio • Invite Group Detail • Admin Console"]
        CHARTS["Custom Canvas Charts\nBlinkMonthlyBarChartView • BlinkGroupBreakdownChartView"]
        API["Retrofit + OkHttp (ApiClient)\n24 REST Endpoints • Bearer JWT"]
        MOCK["Stateful MockBackendInterceptor\n(Active on Placeholder URL)"]
        SYNC["WorkManager Periodic Sync\n(NotificationSyncWorker)"]
        FGS["BleForegroundService\n(connectedDevice, API 34+)"]
        BLE["BleManager\nAuto-Reconnect • Backoff • Write Queue"]
        BTR["BluetoothStateReceiver"]
    end

    CLOUD["AWS API Gateway / Live Backend\n(Auto-enabled via API_BASE_URL)"]
    ESP["ESP32 Command Node\nBLE GATT Service FFE0 / Char FFE1\n'1' Blink | '2' Solid | '0' Off | 'H' Heartbeat"]

    UI --> CHARTS
    UI --> API
    SYNC --> API
    API -->|Placeholder URL| MOCK
    API -->|Custom API_BASE_URL| CLOUD
    UI --> FGS
    SYNC --> FGS
    BTR --> FGS
    FGS --> BLE
    BLE <-->|BLE GATT Write| ESP
```

---

## Complete Feature Inventory

### 1. Authentication, Accounts & Session Security
- **Role-Based Sign-In (`LoginActivity`):** Email/password authentication with Bearer JWT persistence (`TokenManager` backed by `SharedPreferences`), automatic session routing to `FanDashboardActivity`, `ArtistDashboardActivity`, or `AdminDashboardActivity`, and validation error shake animations.
- **Quick Demo Sign-In:** One-tap credential pre-fill buttons for **Fan**, **Artist**, and **Admin** demo accounts directly on the login screen.
- **Account Registration (`RegisterActivity`):** Create new **Fan** or **Artist** accounts with email/password validation, duplicate-email conflict handling (`409`), automatic Admin verification queue enrollment for new artists, and automatic fan roster + `NOVA-2026` group enrollment for new fans.
- **Self-Service Password Recovery:** Two-step **Forgot Password → Reset Code Verification & Password Update** dialog flow (`POST /auth/forgot-password`, `POST /auth/reset-password`, demo reset code `123456`).
- **Clean Role Logout:** One-tap logout across all three dashboards that clears persisted JWT credentials, cancels periodic background sync, disconnects the BLE foreground service, and returns to `LoginActivity`.

### 2. Blink Fan Hub (`FanDashboardActivity`)
- **Live Alerts Inbox (`NotificationsFragment`):**
  - Displays chronological alerts filtered strictly by the fan's active artist subscriptions and redeemed invite group memberships.
  - Shows **Artist & Group Source Badges** (e.g., `DJ Nova • Global Broadcast` or `Echo Pulse • Vinyl Collectors (ECHO-VINYL)`), unread dot indicators, and formatted timestamps.
  - **Tap-to-Mark-Read & Automatic LED Clearing:** Tapping an unread alert marks it read (`PUT /fan/notifications/{id}/read`) and automatically switches the paired ESP32 LED to `OFF` once no unread alerts remain.
  - **Interactive CTA Links:** Opens attached stream/drop/ticket URLs directly in the browser with custom button labels.
  - **Pull-to-Refresh & Auto-Sync:** Syncs fresh alerts and triggers ESP32 `BLINK` automatically whenever unread alerts are present.
- **My ESP32 Beacon Controller (`Esp32Fragment`):**
  - **BLE Device Scanner:** Runtime permission handling (Android 12+ `BLUETOOTH_SCAN` / `BLUETOOTH_CONNECT` & legacy location permissions) with live nearby ESP32 discovery and device selection.
  - **Account-Synced Device Pairing & Unpairing:** Saves paired ESP32 MAC & Bluetooth name to the fan's backend profile (`PUT /fan/profile/esp32`), auto-reconnects on app launch, and supports **Forget ESP32** (`DELETE /fan/profile/esp32`) with live telemetry/roster sync.
  - **Manual LED Mode Controls:** Direct **Blink (`'1'`)**, **Solid On (`'2'`)**, **Turn Off (`'0'`)**, and **Heartbeat Ping (`'H'`)** command buttons with live connection state badges.
- **My Artists & Invite Groups (`SubscriptionsFragment`):**
  - **Invite Code Redemption (`POST /fan/subscriptions/join`):** Redeem global or group-specific invite codes to join an artist's community and unlock group-targeted alerts (idempotent on duplicate joins; enforces active status and seat limits).
  - **Rich Subscription Cards:** Displays artist stage name, bio, subscription date, **Invite Group badge & code**, group description, and live member count.
  - **Tap Group Info & Long-Press Unsubscribe:** Tap any subscribed artist card for full group details, or long-press to confirm unsubscribe (`DELETE /fan/subscriptions/{artistId}`), cleanly removing group memberships and filtering out that artist's alerts.

### 3. Blink Artist Studio (`ArtistDashboardActivity`)
- **Global & Group-Targeted Broadcast Composer (`BroadcastFragment`):**
  - Compose alert title, message body, optional CTA link URL & button label, and choose an **ESP32 LED Mode** (`Blink`, `Solid On`, `Off`).
  - **Target Audience Selector:** Broadcast globally to **All Subscribers** or target any specific **Invite Code Group** with live member and connected-ESP32 reach hints.
  - **Safe Prefill & State Persistence:** Jumping from an Invite Group Detail screen prefills that group, prevents accidental silent global broadcasts if loading fails or the group is missing, guards against duplicate in-flight sends, and preserves target audience selection across screen rotations.
- **Invite Code Groups Manager (`InviteCodesFragment`):**
  - Create named invite groups with custom **Group Name**, optional **Description**, and configurable **Max Uses** (`POST /artist/invite-codes`).
  - Displays all artist invite groups with **Active / Paused** status badges, group descriptions, seat usage (`uses/maxUses`), connected ESP32 count, broadcasts sent, expiration date, and one-tap **Copy** to clipboard.
  - Tap any invite group card to open its full **Invite Group Detail** screen.
- **Invite Group Detail Screen (`InviteGroupDetailActivity`):**
  - **Group Controls:** Copy invite code, **Pause / Resume Code** (`PATCH /artist/invite-codes/{code}`), and **Broadcast Alert to This Group** (jumps directly to the Broadcast composer with the group pre-selected).
  - **Group KPI Snapshot:** Seats used vs. max seats, active ESP32 beacons, total targeted broadcasts sent, and average member open rate.
  - **Month-by-Month Group Activity Chart:** Visualizes targeted broadcasts vs. member alert opens over time.
  - **Per-Member Roster & Hardware Telemetry:** Lists every member in the group with display name, email, **ESP32 Connected / No ESP32** badge, paired device name & MAC address, alerts opened/received with clamped open percentage, join date, and last active timestamp.
- **Subscriber Analytics & Interactive Charts (`ArtistAnalyticsFragment`):**
  - **KPI Summary Card:** Total subscribers, active ESP32 devices, total broadcasts sent, and average open rate with live refresh (overlapping refreshes safely cancelled).
  - **Month-by-Month Activity Chart (`BlinkMonthlyBarChartView`):** Orange vertical broadcast bars overlaid with a green alert-open trend line and collision-free labels.
  - **Specific Invite Group Breakdown Chart (`BlinkGroupBreakdownChartView`):** Horizontal comparison bars highlighting the top group by member reach—**tap any group bar** to jump directly into `InviteGroupDetailActivity`.
  - **Fan Hardware Roster:** Full subscriber list showing join date, group/code attribution, and ESP32 hardware pairing status.

### 4. Blink Admin Console (`AdminDashboardActivity`)
- **Creator Verification Queue (`ArtistVerificationFragment`):**
  - Lists pending, approved, and revoked creator applications with stage name, email, status badge, and submission date.
  - One-tap **Approve** and **Revoke** actions (`PATCH /admin/artists/{id}/verify`) that persist immediately to Admin Platform Analytics and the audit log.
- **Content Moderation Queue (`ModerationFragment`):**
  - Reviews flagged creator broadcasts with artist name, alert title, report reason, and timestamp.
  - Supports **Dismiss** and **Remove Content** (`POST /admin/moderation/{id}/action`); removing content also purges the matching broadcast from fan inboxes and records an audit event.
- **BLE Fleet Telemetry & Platform Analytics (`BleTelemetryFragment`):**
  - **Live BLE Fleet Summary:** Active ESP32 nodes, currently blinking nodes, solid-on nodes, 24h disconnects, and 24h write retries.
  - **Global vs. Approved-Artist Scope Selector:** Switch between **Global Platform** totals across all approved creators and any individual **Approved Artist** (`GET /admin/telemetry/ble` with automatic fallback to `GET /admin/analytics`), preserving the selected artist across refreshes and configuration changes.
  - **Interactive Global & Per-Artist Charts:** View global monthly broadcast/open trends and compare approved artists by reach (tap any artist bar to drill straight into that artist's monthly chart and invite-group breakdown).
  - **Chronological Audit & BLE Event Stream:** Real-time feed of BLE connections, LED mode ACKs, pairing/unpairing events, invite pause/resume events, artist approvals/revocations, and moderation actions.

### 5. Resilient BLE Hardware, Background Sync & Design System
- **Foreground BLE Service (`BleForegroundService`):** Android 14+ compliant `connectedDevice` foreground service with persistent notification channel so ESP32 GATT connections remain active while the app is minimized.
- **Auto-Reconnect, Backoff & Write Queue (`BleManager` & `BluetoothStateReceiver`):** Exponential reconnect backoff (`2s → 30s`), automatic reconnect when Bluetooth powers back on, and a queued GATT write retry pipeline.
- **Periodic Background Sync (`NotificationSyncWorker` & `NotificationSyncScheduler`):** 15-minute `WorkManager` cadence that polls unread alerts in the background and drives the connected ESP32 LED automatically.
- **Balanced Light Orange & Light Grey Theme + Tactile Motion (`UiAnimations.kt`):** Harmonized light-grey canvas (`#EFF1F4`) + warm light-orange accents (`#E68443` / `#EE9658`), edge-to-edge window inset handling, springy button bounce with haptics, input focus lift, staggered screen/tab entrances, ambient hero pulses, validation error shakes, and tab state preservation across configuration changes across all 3 dashboards.
- **Zero-Rewrite Cloud Switch:** Built-in stateful `MockBackendInterceptor` covers all **24 REST endpoints** out-of-the-box on the placeholder URL and automatically steps aside when a live `API_BASE_URL` is configured.

---

## Quick Start & Demo Credentials

1. Open the project in **Android Studio** and run `:app` on an Android emulator or physical device.
2. On the **Blink** login screen, tap any **Quick Demo Sign-In** button (or enter credentials manually):

| Role | Email | Password | Experience |
| :--- | :--- | :--- | :--- |
| **Fan** | `fan@mock.com` | `password` | Blink Fan Hub (Alerts, My ESP32, Artists) |
| **Artist** | `artist@mock.com` | `password` | Blink Studio (Broadcast, Invite Groups, Group Details, Analytics) |
| **Admin** | `admin@mock.com` | `password` | Blink Admin Console (Verify, Moderation, BLE Fleet & Platform Analytics) |

3. **Demo Invite Codes** (redeemable in *Fan Hub → Artists → Join with Invite Code*):
   - **External Artists:** `SOLAR-2026` (Solaris Live) • `LUNA-VIP` (Luna Synth) • `KAI-LIVE` (Kai Horizon) • `AURORA-99` (Aurora Bass)
   - **DJ Nova Groups:** `NOVA-2026` (Main Fan Club) • `VIP-BACKSTAGE` (VIP Backstage) • `SYNTH-CREW` (Modular Synth Crew) • `BLINK-EARLY` (Early Ticket Drops) • `STUDIO-BETA` (Pre-paused — resume in Artist Studio to unlock) • `VINYL-VAULT` (Sold-out 10/10 demo)
4. **Password Recovery Demo Code:** `123456`

---

## Connecting a Live Cloud Backend

By default, `gradle.properties` sets the placeholder URL:
```properties
API_BASE_URL=https://api.phoneapp.example.com/prod/
```
While the placeholder URL is active, `ApiClient` routes calls to `MockBackendInterceptor`. To switch to your live AWS API Gateway or custom backend, override `API_BASE_URL` in `local.properties` or via Gradle property:
```bash
./gradlew assembleDebug -PAPI_BASE_URL=https://your-live-api.execute-api.us-east-1.amazonaws.com/prod/
```
All **24** expected routes and JSON payloads are defined in [`app/src/main/java/com/example/phoneapp/api/ApiService.kt`](app/src/main/java/com/example/phoneapp/api/ApiService.kt).

---

## ESP32 Firmware (`firmware/esp32_command_node.ino`)

Flash [`firmware/esp32_command_node.ino`](firmware/esp32_command_node.ino) to an ESP32 board using the Arduino IDE (`ESP32` board package).

| Command Byte | Firmware State | Behavior |
| :---: | :--- | :--- |
| `'0'` | `STATE_OFF` | Turns LED off |
| `'1'` | `STATE_BLINK` | Blinks LED on unread artist alert |
| `'2'` | `STATE_ON` | Solid-on continuous LED mode |
| `'H'` | `HEARTBEAT` | Refreshes 90-second heartbeat watchdog timer |

- **BLE Device Name:** `ESP32_Command_Node`
- **Service UUID:** `0000ffe0-0000-1000-8000-00805f9b34fb`
- **Characteristic UUID:** `0000ffe1-0000-1000-8000-00805f9b34fb`

---

## Building & Running Tests

```bash
# Build Debug APK, run all 63 Unit & Robolectric tests, and run Android Lint
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

Test suites live under `app/src/test/java/com/example/phoneapp/` across **12 test files** covering `ApiClient`, `MockBackendInterceptor` (all 24 endpoints + cross-role & ESP32 sync mutations), `TokenManager`, `BleManager`, `BleForegroundService`, `NotificationSyncWorker`, `BlinkChartViews`, and all UI Activities & Fragments (`Login`, `Register`, `Fan`, `Artist`, `InviteGroupDetail`, `Admin`).

---

## Project Structure

```text
Phoneapp/
├── app/
│   └── src/
│       ├── main/
│       │   ├── java/com/example/phoneapp/
│       │   │   ├── api/        # ApiClient, ApiService (24 endpoints), TokenManager, MockBackendInterceptor
│       │   │   ├── ble/        # BleManager, BleForegroundService, BluetoothStateReceiver
│       │   │   ├── model/      # FanProfile, Notification
│       │   │   ├── sync/       # NotificationSyncWorker, NotificationSyncScheduler
│       │   │   └── ui/
│       │   │       ├── UiAnimations.kt # Spring button bounce, focus lift, staggered entrances, hero pulse & error shake
│       │   │       ├── charts/ # BlinkMonthlyBarChartView, BlinkGroupBreakdownChartView, expandListViewHeight
│       │   │       ├── login/  # LoginActivity, RegisterActivity
│       │   │       ├── fan/    # FanDashboardActivity, NotificationsFragment, Esp32Fragment, SubscriptionsFragment
│       │   │       ├── artist/ # ArtistDashboardActivity, BroadcastFragment, InviteCodesFragment, InviteGroupDetailActivity, ArtistAnalyticsFragment
│       │   │       └── admin/  # AdminDashboardActivity, ArtistVerificationFragment, ModerationFragment, BleTelemetryFragment
│       │   └── res/            # Balanced light-orange & light-grey theme, vector backdrops, anims, layouts, nav menus
│       └── test/               # 63 unit & Robolectric tests across 12 test files
├── firmware/
│   └── esp32_command_node.ino  # ESP32 BLE GATT LED & Heartbeat firmware
├── docs/
│   ├── assets/blink-banner.svg # Custom GitHub hero banner
│   └── screenshots/            # 13 live screenshots across Auth, Fan, Artist, Group Detail & Admin flows
├── DEVLOG.md                   # Complete chronological development log
└── README.md
```
