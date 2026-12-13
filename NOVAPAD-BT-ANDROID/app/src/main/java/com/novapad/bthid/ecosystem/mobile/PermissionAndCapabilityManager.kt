package com.novapad.bthid.ecosystem.mobile

import android.Manifest
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.novapad.bthid.ecosystem.NotificationSyncRepository

enum class PermissionGrantState(val label: String) {
    GRANTED("Granted"),
    DENIED("Denied / Not Enabled"),
    REQUIRED("Permission Required"),
    UNSUPPORTED("Unsupported")
}

data class FeaturePermissionStatus(
    val featureName: String,
    val requiredIntegration: String,
    val grantState: PermissionGrantState,
    val featureAvailable: Boolean,
    val actionHint: String
)

/**
 * Centralized Permission and Capability Manager for Mobile-to-Mobile capabilities.
 * Never reports a feature as active when its required service or permission is unavailable.
 */
object PermissionAndCapabilityManager {

    fun inspectAll(
        context: Context,
        screenShareConsentGranted: Boolean
    ): List<FeaturePermissionStatus> {
        val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val hasBtHardware = btManager?.adapter != null
        val btConnectGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        val accessibilityEnabled = NexusAccessibilityService.isEnabled(context)
        val notifListenerEnabled = NotificationSyncRepository.hasListenerPermission(context)

        return listOf(
            FeaturePermissionStatus(
                featureName = "Secure Pairing",
                requiredIntegration = "NEXUS Keystore & LAN Authentication",
                grantState = PermissionGrantState.GRANTED,
                featureAvailable = true,
                actionHint = "Active"
            ),
            FeaturePermissionStatus(
                featureName = "File Transfer",
                requiredIntegration = "Scoped Storage / Document Picker",
                grantState = PermissionGrantState.GRANTED,
                featureAvailable = true,
                actionHint = "User-selected files & app-private receive store"
            ),
            FeaturePermissionStatus(
                featureName = "Clipboard Sharing",
                requiredIntegration = "Foreground ClipboardManager",
                grantState = PermissionGrantState.GRANTED,
                featureAvailable = true,
                actionHint = "User-initiated foreground sync"
            ),
            FeaturePermissionStatus(
                featureName = "Remote Touchpad",
                requiredIntegration = "Accessibility Gesture / Bluetooth HID",
                grantState = if (accessibilityEnabled || (hasBtHardware && btConnectGranted)) PermissionGrantState.GRANTED else PermissionGrantState.REQUIRED,
                featureAvailable = accessibilityEnabled || (hasBtHardware && btConnectGranted),
                actionHint = if (accessibilityEnabled) "Accessibility active" else "Enable Accessibility or pair BT HID"
            ),
            FeaturePermissionStatus(
                featureName = "Remote Keyboard",
                requiredIntegration = "Accessibility Text / Bluetooth HID",
                grantState = if (accessibilityEnabled || (hasBtHardware && btConnectGranted)) PermissionGrantState.GRANTED else PermissionGrantState.REQUIRED,
                featureAvailable = accessibilityEnabled || (hasBtHardware && btConnectGranted),
                actionHint = if (accessibilityEnabled) "Accessibility text input active" else "Enable Accessibility or pair BT HID"
            ),
            FeaturePermissionStatus(
                featureName = "Navigation Control",
                requiredIntegration = "Android AccessibilityService (Back/Home/Recents)",
                grantState = if (accessibilityEnabled) PermissionGrantState.GRANTED else PermissionGrantState.REQUIRED,
                featureAvailable = accessibilityEnabled,
                actionHint = if (accessibilityEnabled) "Global actions active" else "Enable NEXUS Accessibility in Android Settings"
            ),
            FeaturePermissionStatus(
                featureName = "Gamepad",
                requiredIntegration = "Bluetooth HID / Peer Gamepad Protocol",
                grantState = if (hasBtHardware && btConnectGranted) PermissionGrantState.GRANTED else PermissionGrantState.REQUIRED,
                featureAvailable = true,
                actionHint = "Peer protocol active; BT HID depends on target host"
            ),
            FeaturePermissionStatus(
                featureName = "Screen Sharing",
                requiredIntegration = "MediaProjection Explicit Consent",
                grantState = if (screenShareConsentGranted) PermissionGrantState.GRANTED else PermissionGrantState.REQUIRED,
                featureAvailable = true,
                actionHint = if (screenShareConsentGranted) "MediaProjection active" else "Prompted per session"
            ),
            FeaturePermissionStatus(
                featureName = "Media Control",
                requiredIntegration = "NotificationListener / MediaSession",
                grantState = if (notifListenerEnabled) PermissionGrantState.GRANTED else PermissionGrantState.REQUIRED,
                featureAvailable = true,
                actionHint = if (notifListenerEnabled) "MediaSession metadata active" else "AudioManager keys active; grant Notification Access for metadata"
            ),
            FeaturePermissionStatus(
                featureName = "App Launching",
                requiredIntegration = "PackageManager Launch Intents",
                grantState = PermissionGrantState.GRANTED,
                featureAvailable = true,
                actionHint = "Launchable apps via QUERY_ALL_PACKAGES / launcher intents"
            )
        )
    }
}
