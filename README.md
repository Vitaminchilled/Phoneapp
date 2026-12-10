<p align="center">
  <img src="docs/assets/blink-banner.svg" alt="Blink — IoT Fan Notification & ESP32 BLE LED Platform" width="100%"/>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Android-Kotlin-1D4ED8?style=for-the-badge&logo=android&logoColor=white" alt="Android Kotlin"/>
  <img src="https://img.shields.io/badge/Hardware-ESP32%20BLE%20GATT-0B2E8A?style=for-the-badge&logo=espressif&logoColor=white" alt="ESP32 BLE"/>
  <img src="https://img.shields.io/badge/Sync-WorkManager%20%2B%20Foreground%20BLE-0284C7?style=for-the-badge" alt="Background Sync"/>
  <img src="https://img.shields.io/badge/Unit%20%26%20UI%20Tests-36%2F36%20Passing-16A34A?style=for-the-badge" alt="Tests Passing"/>
</p>

**Blink** is an end-to-end **IoT Fan Notification & Hardware Beacon Platform** built for Android (Kotlin) and ESP32 (Arduino C++). Creators broadcast live announcements and LED triggers (`Blink`, `Solid On`, `Off`), fans sync with their favorite artists and pair personal ESP32 BLE beacons that light up automatically—even while the app runs in the background—and platform admins manage creator verification, content moderation, and BLE fleet health.

> 📋 For a full chronological breakdown of features, UI/motion upgrades, bug fixes, and architectural decisions, see **[DEVLOG.md](DEVLOG.md)**.
> 🍎 Looking for iPhone, iPad, or Mac? See the native SwiftUI & CoreBluetooth port at **[Vitaminchilled/PhoneappAPPLEPORT](https://github.com/Vitaminchilled/PhoneappAPPLEPORT)**.

---

## What's New in `v2.1.0` — Vibrant Visual Identity & Tactile Motion

- **Ultra-Vibrant Electric-Blue & Neon-Cyan Backdrops:** Redesigned all screen backgrounds, headers, and hero banners (`bg_dashboard_backdrop.xml`, `bg_auth_wave.xml`, `bg_header_gradient.xml`, `bg_hero_banner_blue.xml`) with a high-contrast royal sapphire → electric blue → neon cyan aurora palette, diagonal light beams, concentric radar rings, starlight sparkles, and a luminous Blink Eye beacon watermark, paired with crisp translucent frosted cards (`bg_card_rounded.xml`, `bg_hero_tint.xml`).
- **Undistorted Edge-Cropped Login Backdrop:** Moved `bg_dashboard_backdrop` in `activity_login.xml` into a full-screen `ImageView` (`scaleType="centerCrop"`) behind the transparent `ScrollView` and updated `ivAuthWave` to `adjustViewBounds="true"` + `scaleType="fitCenter"`. The artwork preserves its exact vector proportions and cleanly crops overflowing edges instead of squeezing on tall screens.
- **Tactile Motion & Micro-Interaction Engine (`UiAnimations.kt`):**
  - **Springy Button Bounce + Haptics:** Tactile press-down scale (`0.93x`) with virtual-key haptic feedback and overshoot spring release on every button across all 5 Activities and 9 Fragments.
  - **Input Focus Lift:** Text fields subtly scale (`1.015x`) and lift (`3dp`) when focused.
  - **Staggered Screen & Tab Entrances:** Cards and sections cascade smoothly upward into view on screen/tab switch, paired with custom cross-activity slide-fade transitions (`blink_fade_slide_in.xml`, `blink_fade_slide_out.xml`).
  - **Ambient Hero & Artwork Motion:** Continuous floating pulse on the Blink logo and screen hero illustrations plus subtle breathing drift on the authentication wave.
  - **Action Pop & Error Shake Feedback:** Celebratory scale-pop (`animatePulseTap`) on successful actions/LED toggles and horizontal shake (`animateErrorShake`) on validation errors.
  - **Interactive List Rows:** Subtle press-depth scaling on `ListView` cards with safe recycled-row scale resets.

---

## Screenshots (Updated for `v2.1.0`)

### Authentication & Onboarding
| Blink Sign-In (Cropped Backdrop & Quick Demo Roles) | Create Account (Fan / Artist) |
| :---: | :---: |
| <img src="docs/screenshots/01_login.png" alt="Blink Login Screen" width="270"/> | <img src="docs/screenshots/02_register.png" alt="Blink Register Screen" width="270"/> |

### Fan Hub (`FAN` Role)
| Live Alerts Feed | My ESP32 Beacon & LED Controls | My Artists & Invite Redemption |
| :---: | :---: | :---: |
| <img src="docs/screenshots/03_fan_alerts.png" alt="Fan Hub Live Alerts" width="250"/> | <img src="docs/screenshots/04_fan_esp32.png" alt="Fan Hub My ESP32" width="250"/> | <img src="docs/screenshots/05_fan_artists.png" alt="Fan Hub My Artists" width="250"/> |

### Artist Studio (`ARTIST` Role)
| Broadcast Alert Composer | Invite Code Generator | Subscriber Analytics & Roster |
| :---: | :---: | :---: |
| <img src="docs/screenshots/06_artist_broadcast.png" alt="Artist Broadcast Composer" width="250"/> | <img src="docs/screenshots/07_artist_invites.png" alt="Artist Invite Codes" width="250"/> | <img src="docs/screenshots/08_artist_analytics.png" alt="Artist Subscriber Analytics" width="250"/> |

### Admin Console (`ADMIN` Role)
| Creator Verification Queue | Content Moderation Queue | BLE Fleet Telemetry & Audit Log |
| :---: | :---: | :---: |
| <img src="docs/screenshots/09_admin_verify.png" alt="Admin Verification Queue" width="250"/> | <img src="docs/screenshots/10_admin_moderation.png" alt="Admin Moderation Queue" width="250"/> | <img src="docs/screenshots/11_admin_telemetry.png" alt="Admin BLE Fleet Telemetry" width="250"/> |

---

## System Architecture

```mermaid
flowchart LR
    subgraph Android["Blink Android App (Kotlin)"]
        UI["Role Dashboards\nFan Hub • Artist Studio • Admin Console"]
        API["Retrofit + OkHttp (ApiClient)\nBearer JWT Auth"]
        MOCK["Stateful MockBackendInterceptor\n(Active on Placeholder URL)"]
        SYNC["WorkManager Periodic Sync\n(NotificationSyncWorker)"]
        FGS["BleForegroundService\n(connectedDevice, API 34+)"]
        BLE["BleManager\nAuto-Reconnect • Backoff • Write Queue"]
        BTR["BluetoothStateReceiver"]
    end

    CLOUD["AWS API Gateway / Live Backend\n(Auto-enabled via API_BASE_URL)"]
    ESP["ESP32 Command Node\nBLE GATT LED Controller\n'1' Blink | '2' Solid | '0' Off | 'P' Ping"]

    UI --> API
    SYNC --> API
    API -->|Placeholder URL| MOCK
    API -->|Custom API_BASE_URL| CLOUD
    UI --> FGS
    SYNC --> FGS
    BTR --> FGS
    FGS --> BLE
    BLE <-->|BLE GATT Write / Notify| ESP
```

---

## Key Features

### Multi-Role Dashboards
- **Blink Fan Hub (`FanDashboardActivity`):**
  - Real-time alert inbox with unread indicators, CTA link buttons, and tap-to-mark-read LED clearing.
  - BLE scanner, saved MAC auto-reconnect, **Forget ESP32** unpairing, manual **Blink / Solid On / Off** controls, and **Heartbeat Ping**.
  - Subscribed artist list with invite-code redemption and long-press unsubscribe.
- **Blink Studio (`ArtistDashboardActivity`):**
  - Broadcast composer supporting title, message, optional link CTA, and ESP32 LED mode (`BLINK`, `SOLID_ON`, `OFF`).
  - Invite code generator with customizable max uses and tap-to-copy clipboard support.
  - Subscriber analytics summary (`Subscribers`, `Active ESP32s`, `Broadcasts Sent`, `Avg Open Rate`) and fan hardware roster.
- **Blink Admin Console (`AdminDashboardActivity`):**
  - Creator verification queue with one-tap **Approve** / **Revoke** actions.
  - Platform moderation queue with **Dismiss** / **Remove Content** actions.
  - Live BLE fleet telemetry counters and chronological audit event stream.

### Background Execution & Resilient BLE
- **Foreground BLE Service (`BleForegroundService`):** Uses `foregroundServiceType="connectedDevice"` for Android 14+ compliance so GATT connections persist while minimized.
- **Auto-Reconnect & Write Queue (`BleManager` & `BluetoothStateReceiver`):** Reconnects automatically to a fan's saved ESP32 MAC on startup or Bluetooth toggle-on with exponential backoff (`2s → 30s`) and queued write retries.
- **Periodic Background Sync (`NotificationSyncWorker`):** Runs on a 15-minute WorkManager cadence to fetch unread alerts and drive the ESP32 LED automatically.

### Full Account & Cloud Readiness
- Role-aware Login, Registration (`FAN` / `ARTIST`), Forgot/Reset Password flow, and Logout across all three dashboards.
- Built-in stateful **Mock Backend** (`MockBackendInterceptor`) covering all **21 REST API endpoints** out-of-the-box—cross-role actions (such as an Artist sending a broadcast or an Admin approving an artist) immediately persist across screens in the running session.
- **Zero-rewrite live cloud switch:** Setting a real `API_BASE_URL` automatically disables the mock interceptor and points Retrofit straight to your deployed backend.

---

## Quick Start & Demo Credentials

1. Open the project in **Android Studio** and run `:app` on an Android emulator or physical device.
2. On the **Blink** login screen, tap any **Quick Demo Sign-In** button (or enter credentials manually):

| Role | Email | Password | Experience |
| :--- | :--- | :--- | :--- |
| **Fan** | `fan@mock.com` | `password` | Blink Fan Hub (Alerts, ESP32, Artists) |
| **Artist** | `artist@mock.com` | `password` | Blink Studio (Broadcast, Invites, Analytics) |
| **Admin** | `admin@mock.com` | `password` | Blink Admin Console (Verify, Moderation, BLE Fleet) |

3. **Demo Fan Invite Codes** (redeemable in *Fan Hub → Artists → Join with Invite Code*):
   - `SOLAR-2026` (Solaris Live) • `LUNA-VIP` (Luna Synth) • `KAI-LIVE` (Kai Horizon) • `AURORA-99` (Aurora Bass) • `NOVA-2026` (DJ Nova)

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
All 21 expected routes and JSON payloads are defined in [`app/src/main/java/com/example/phoneapp/api/ApiService.kt`](app/src/main/java/com/example/phoneapp/api/ApiService.kt).

---

## ESP32 Firmware (`firmware/esp32_command_node.ino`)

Flash [`firmware/esp32_command_node.ino`](firmware/esp32_command_node.ino) to an ESP32 board using the Arduino IDE (`ESP32` board package).

| Command Byte | Firmware State | Behavior |
| :---: | :--- | :--- |
| `'0'` | `STATE_OFF` | Turns LED off |
| `'1'` | `STATE_BLINK` | Blinks LED on unread artist alert |
| `'2'` | `STATE_ON` | Solid-on continuous LED mode |
| `'P'` | Heartbeat Ping | Sends BLE GATT notify reply `ACK:<state>` |

- **BLE Device Name:** `ESP32_Command_Node`
- **Service UUID:** `4fafc201-1fb5-459e-8fcc-c5c9c331914b`
- **Characteristic UUID:** `beb5483e-36e1-4688-b7f5-ea07361b26a8`

---

## Building & Running Tests

```bash
# Build Debug APK, run all 36 Unit & Robolectric tests, and run Android Lint
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

Test suites live under `app/src/test/java/com/example/phoneapp/` and verify `ApiClient`, `MockBackendInterceptor` (all 21 endpoints + cross-role mutations), `TokenManager`, `BleManager`, `BleForegroundService` / `NotificationSyncWorker`, and all UI Activities & Fragments (`Login`, `Register`, `Fan`, `Artist`, `Admin`).

---

## Project Structure

```text
Phoneapp/
├── app/
│   └── src/
│       ├── main/
│       │   ├── java/com/example/phoneapp/
│       │   │   ├── api/        # ApiClient, ApiService (21 endpoints), TokenManager, MockBackendInterceptor
│       │   │   ├── ble/        # BleManager, BleForegroundService, BluetoothStateReceiver
│       │   │   ├── model/      # FanProfile, Notification
│       │   │   ├── sync/       # NotificationSyncWorker, NotificationSyncScheduler
│       │   │   └── ui/
│       │   │       ├── UiAnimations.kt # Spring button bounce, focus lift, staggered entrances, hero pulse & error shake
│       │   │       ├── login/  # LoginActivity, RegisterActivity
│       │   │       ├── fan/    # FanDashboardActivity, NotificationsFragment, Esp32Fragment, SubscriptionsFragment
│       │   │       ├── artist/ # ArtistDashboardActivity, BroadcastFragment, InviteCodesFragment, ArtistAnalyticsFragment
│       │   │       └── admin/  # AdminDashboardActivity, ArtistVerificationFragment, ModerationFragment, BleTelemetryFragment
│       │   └── res/            # Ultra-vibrant electric-blue theme, custom vector backdrops, anims, layouts, nav menus
│       └── test/               # 36 unit & Robolectric tests across 8 test files
├── firmware/
│   └── esp32_command_node.ino  # ESP32 BLE GATT LED & Heartbeat firmware
├── docs/
│   ├── assets/blink-banner.svg # Custom GitHub hero banner
│   └── screenshots/            # 11 live screenshots across Auth, Fan, Artist, and Admin flows
├── DEVLOG.md                   # Complete chronological development log
└── README.md
```
