# NEXUS — Security, Android Build & Google Play Compliance Report

**Date:** 2026-12-14  
**Package:** `com.novapad.bthid`  
**Version:** `1.0.0` (`versionCode = 1`)  
**SDK Targets:** `minSdk = 28`, `compileSdk = 36`, `targetSdk = 36`  
**Build & Unit Tests:** `testDebugUnitTest` PASSED, `assembleDebug` PASSED (Gradle 8.12.1)

> **Important:** This report documents technical compliance controls implemented in the codebase. It does **not** constitute Google Play Store approval or Play Protect clearance, which can only be granted by Google Play / Play Protect review systems.

---

## 1. Manifest Permission Inventory

| Permission | Feature / Purpose | Scope / Mitigation |
|---|---|---|
| `BLUETOOTH`, `BLUETOOTH_ADMIN` (`maxSdkVersion=30`) | Legacy Bluetooth HID & RFCOMM on Android ≤11 | Capped at API 30 |
| `BLUETOOTH_CONNECT`, `BLUETOOTH_ADVERTISE`, `BLUETOOTH_SCAN` | Bluetooth HID input & RFCOMM peer transport on Android 12+ | Requested only when Bluetooth features are used |
| `VIBRATE` | Haptic feedback on button/touchpad press | Standard normal permission |
| `CAMERA` | CameraX QR code scanning (`MobileQrScannerDialog`, `PcMonitorQrScanner`) | Requested only when QR scanner is opened |
| `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE` | Authenticated LAN Wi-Fi control, PC Monitor, and File Transfer | Standard network permissions |
| `CHANGE_WIFI_STATE`, `CHANGE_WIFI_MULTICAST_STATE` | mDNS/UDP local device discovery | Local LAN discovery only |
| `NEARBY_WIFI_DEVICES` (`neverForLocation`) | Wi-Fi Direct / local discovery on Android 13+ | Annotated `neverForLocation` |
| `ACCESS_FINE_LOCATION` (`maxSdkVersion=32`) | Wi-Fi P2P discovery on Android ≤12 only | Capped at API 32 |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PROJECTION` | Explicit-consent `MediaProjection` screen sharing (`NexusScreenCaptureService`) | Started only after system consent; stopped immediately on Stop/Revoke |
| `POST_NOTIFICATIONS` | Visible foreground notification while screen sharing is active | User-visible transparency |
| `<queries>` (`ACTION_MAIN` / `CATEGORY_LAUNCHER`) | Enumerating launchable apps for Remote App Launcher | Narrowed to launcher activities; no `QUERY_ALL_PACKAGES` |

---

## 2. Accessibility API Audit
- **Service:** `com.novapad.bthid.ecosystem.mobile.NexusAccessibilityService` (`BIND_ACCESSIBILITY_SERVICE`).
- **Config (`nexus_accessibility_config.xml`):** `android:isAccessibilityTool` is **NOT** set (NEXUS does not falsely claim to be an accessibility tool).
- **Capabilities Used:** `performGlobalAction` (`BACK`, `HOME`, `RECENTS`), `dispatchGesture` (pointer tap/swipe), and `ACTION_SET_TEXT` on focused editable nodes when explicitly enabled by the user on the target phone.
- **In-App Disclosure:** `AccessibilityDisclosureDialog` (`MobileExtrasScreens.kt`, `MobileScreensPart2.kt`) is shown before opening `Settings.ACTION_ACCESSIBILITY_SETTINGS`, explaining what is accessed, why it is needed, that no screen content/passwords are collected, and requiring `"I Understand, Continue"` consent.
- **Play Console Requirement:** Requires completing the Google Play Accessibility API declaration and video demonstration if distributed on Google Play with this service included.

---

## 3. Foreground Service & Exported Component Audit
- **`NexusScreenCaptureService`**: `android:exported="false"`, `android:foregroundServiceType="mediaProjection"`, started only after `MediaProjectionManager.createScreenCaptureIntent()` returns `RESULT_OK`, displays persistent notification, and stops cleanly on `ACTION_STOP`, `MediaProjection.Callback.onStop`, or target permission revocation.
- **`NexusNotificationListenerService`**: System-bound (`BIND_NOTIFICATION_LISTENER_SERVICE`), opt-in only, bounded 50-item history, package filterable.
- **`MainActivity`**: Single `exported="true"` launcher activity.
- **Backup & Cleartext Policy:** `android:allowBackup="false"`, `android:networkSecurityConfig="@xml/network_security_config"` (`cleartextTrafficPermitted="false"`).

---

## 4. Network Security, Credential Storage & Protocol
- **Credential Storage:** `NexusSecurityEngine` encrypts stored peer `authToken`s at rest using **Android Keystore AES-256-GCM** (`NexusKeystoreCrypto.encryptLocalSecret` / `decryptLocalSecret`, key alias `nexus_device_master_key`).
- **Session Expiration & Replay Protection:** 24-hour session TTL (`SESSION_TTL_MS`), constant-time token comparison, bounded 512-ID replay cache, per-actor rate limiting (120 req / 10s), `HEARTBEAT` monitoring, and authoritative `TargetPermissionManager` capability enforcement on every incoming command.
- **PC Monitor Channel:** Uses TLS 1.2+ (`SSLSocket`) with SHA-256 certificate pinning (`certSha256`).
- **Dependency Inventory:** Standard AndroidX (`core-ktx`, `lifecycle-*`, `activity-compose`, `compose-bom:2024.09.02`, `datastore-preferences`, `camera-*`), `kotlinx-coroutines-android`, `com.google.zxing:core:3.5.3`. No ad SDKs, dynamic code loading, or reflection-based loaders.

---

## 5. Google Play Protect Investigation (Sideloaded Debug APK)
- **Current Build Signing:** `app/build.gradle.kts` `release` buildType currently uses `signingConfigs.getByName("debug")` (standard Android Studio/Gradle debug keystore).
- **Why Play Protect Prompts on Sideloaded Builds:**
  1. **Unknown Sideloaded App + Debug Keystore:** APKs installed via ADB or direct file transfer signed with a debug certificate (rather than a registered Play App Signing / release upload keystore) trigger Play Protect's standard "Unknown app" / "Unsafe app" sideloading verification prompt.
  2. **Sensitive Capabilities:** Declaring `BIND_ACCESSIBILITY_SERVICE`, `BIND_NOTIFICATION_LISTENER_SERVICE`, and `FOREGROUND_SERVICE_MEDIA_PROJECTION` increases scrutiny during automated scanning if not accompanied by a production release signing key and Play Console declarations.
- **Remediation Before Public Distribution:**
  1. Configure a dedicated private release keystore (`signingConfigs.release`) and enable `isMinifyEnabled = true` (`R8`) for release builds.
  2. Complete Google Play's Data Safety form, Privacy Policy URL, and Accessibility / MediaProjection / Notification Listener declarations in Play Console.
  3. Never instruct users to disable Play Protect.
