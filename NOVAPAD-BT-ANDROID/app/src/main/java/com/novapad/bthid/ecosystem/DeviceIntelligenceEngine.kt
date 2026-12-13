package com.novapad.bthid.ecosystem

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import com.novapad.bthid.core.connections.TransportType

/**
 * Capability-detection and target-resolution engine.
 * Never fabricates hardware values or marks unsupported/unauthorized capabilities as active.
 */
class DeviceIntelligenceEngine(private val context: Context) {

    fun buildLocalManifest(
        deviceId: String,
        displayName: String = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
        bluetoothHidSupported: Boolean,
        wifiAvailable: Boolean,
        usbAvailable: Boolean,
        screenCaptureGranted: Boolean = false,
        notificationsGranted: Boolean = false
    ): CapabilityManifest {
        val transports = buildList {
            if (wifiAvailable) add("wifi.tls_tcp")
            if (bluetoothHidSupported) add("bluetooth.hid")
            if (usbAvailable) add("usb")
        }

        val capabilities = buildList {
            add(NexusCapabilityId.TELEMETRY_ANDROID.wireId)
            add(NexusCapabilityId.FILE_TRANSFER.wireId)
            add(NexusCapabilityId.CLIPBOARD_SHARE.wireId)
            add(NexusCapabilityId.MEDIA_CONTROL.wireId)
            add(NexusCapabilityId.SCREEN_SHARE.wireId)
            add(NexusCapabilityId.NOTIFICATIONS_SYNC.wireId)
            if (bluetoothHidSupported) {
                add(NexusCapabilityId.INPUT_MOUSE.wireId)
                add(NexusCapabilityId.INPUT_KEYBOARD.wireId)
                add(NexusCapabilityId.INPUT_GAMEPAD.wireId)
                val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
                if (sm?.getDefaultSensor(Sensor.TYPE_GYROSCOPE) != null) {
                    add(NexusCapabilityId.INPUT_AIR_MOUSE.wireId)
                }
            }
        }

        val permissions = mapOf(
            "deviceInfo" to "granted",
            "fileAccess" to "scoped_picker",
            "clipboard" to "foreground_user_initiated",
            "remoteInput" to if (bluetoothHidSupported) "granted" else "unavailable",
            "screenCapture" to if (screenCaptureGranted) "granted" else "requires_consent",
            "notifications" to if (notificationsGranted) "granted" else "not_granted"
        )

        return CapabilityManifest(
            deviceId = deviceId,
            displayName = displayName.ifBlank { "Android Phone" },
            deviceType = NexusDeviceType.ANDROID_PHONE,
            platform = "android",
            osVersion = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            manufacturer = Build.MANUFACTURER,
            model = Build.MODEL,
            appVersion = "1.0.0",
            protocolVersion = NexusProtocol.PROTOCOL_VERSION,
            transports = transports,
            capabilities = capabilities,
            permissions = permissions
        )
    }

    fun buildDefaultWindowsManifest(
        deviceId: String,
        hostname: String,
        osDescription: String = "Windows",
        hasBluetoothHid: Boolean,
        hasTelemetryChannel: Boolean
    ): CapabilityManifest {
        val transports = buildList {
            if (hasTelemetryChannel) add("wifi.tls_tcp")
            if (hasBluetoothHid) add("bluetooth.hid")
        }
        val capabilities = buildList {
            if (hasBluetoothHid) {
                add(NexusCapabilityId.INPUT_MOUSE.wireId)
                add(NexusCapabilityId.INPUT_KEYBOARD.wireId)
                add(NexusCapabilityId.INPUT_AIR_MOUSE.wireId)
                add(NexusCapabilityId.INPUT_GAMEPAD.wireId)
            }
            if (hasTelemetryChannel) {
                add(NexusCapabilityId.TELEMETRY_PC.wireId)
                add(NexusCapabilityId.WINDOWS_TOOLS.wireId)
                add(NexusCapabilityId.FILE_TRANSFER.wireId)
                add(NexusCapabilityId.CLIPBOARD_SHARE.wireId)
                add(NexusCapabilityId.MEDIA_CONTROL.wireId)
            }
        }
        val perms = mapOf(
            "deviceInfo" to if (hasTelemetryChannel) "granted" else "not_connected",
            "remoteInput" to if (hasBluetoothHid) "granted" else "unavailable",
            "remoteAssistance" to if (hasTelemetryChannel) "allowlisted" else "not_connected",
            "fileAccess" to if (hasTelemetryChannel) "granted" else "not_connected",
            "clipboard" to if (hasTelemetryChannel) "user_initiated" else "not_connected"
        )
        return CapabilityManifest(
            deviceId = deviceId,
            displayName = hostname.ifBlank { "Windows PC" },
            deviceType = NexusDeviceType.WINDOWS_PC,
            platform = "windows",
            osVersion = osDescription,
            model = hostname,
            transports = transports,
            capabilities = capabilities,
            permissions = perms
        )
    }

    fun resolveCapabilities(
        manifest: CapabilityManifest?,
        connectionState: EcosystemConnectionState,
        activeTransport: TransportType?,
        hidConnected: Boolean
    ): List<ResolvedCapability> {
        if (manifest == null) {
            return NexusCapabilityId.entries.map {
                ResolvedCapability(it, CapabilityAvailability.UNAVAILABLE, "No active target device")
            }
        }

        return NexusCapabilityId.entries.map { cap ->
            val supported = manifest.supports(cap)
            if (!supported) {
                return@map ResolvedCapability(
                    cap,
                    CapabilityAvailability.UNSUPPORTED,
                    "Not supported by ${manifest.displayName}"
                )
            }

            val isInputCap = cap in setOf(
                NexusCapabilityId.INPUT_MOUSE,
                NexusCapabilityId.INPUT_KEYBOARD,
                NexusCapabilityId.INPUT_AIR_MOUSE,
                NexusCapabilityId.INPUT_GAMEPAD
            )

            if (isInputCap && manifest.deviceType == NexusDeviceType.WINDOWS_PC) {
                return@map if (hidConnected) {
                    ResolvedCapability(cap, CapabilityAvailability.ACTIVE, "Bluetooth HID connected")
                } else {
                    ResolvedCapability(cap, CapabilityAvailability.AVAILABLE, "Pair/connect Bluetooth HID to use")
                }
            }

            if (connectionState != EcosystemConnectionState.CONNECTED &&
                connectionState != EcosystemConnectionState.PARTIALLY_AUTHORIZED
            ) {
                return@map ResolvedCapability(
                    cap,
                    CapabilityAvailability.UNAVAILABLE,
                    "Target is ${connectionState.label.lowercase()}"
                )
            }

            val permKey = cap.permissionKey
            val permState = if (permKey != null) manifest.permissionState(permKey) else "granted"
            when (permState) {
                "granted", "allowlisted", "scoped_picker", "foreground_user_initiated", "user_initiated" ->
                    ResolvedCapability(
                        cap,
                        CapabilityAvailability.AUTHORIZED,
                        "Ready via ${activeTransport?.label ?: "active session"}"
                    )
                "requires_consent", "not_granted", "not_requested" ->
                    ResolvedCapability(
                        cap,
                        CapabilityAvailability.AVAILABLE,
                        "Requires target permission/consent ($permState)"
                    )
                else ->
                    ResolvedCapability(
                        cap,
                        CapabilityAvailability.UNAVAILABLE,
                        "Permission state: $permState"
                    )
            }
        }
    }

    fun captureLocalTelemetry(deviceId: String, displayName: String): AndroidDeviceTelemetry {
        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val batteryPct = if (level >= 0 && scale > 0) (level * 100) / scale else -1
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val stat = StatFs(Environment.getDataDirectory().path)
        val totalStorage = stat.blockCountLong * stat.blockSizeLong
        val freeStorage = stat.availableBlocksLong * stat.blockSizeLong

        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)

        val dm = context.resources.displayMetrics
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
        val netSummary = when {
            caps == null -> "Offline"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi Connected"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Connected"
        }

        return AndroidDeviceTelemetry(
            deviceId = deviceId,
            displayName = displayName,
            manufacturer = Build.MANUFACTURER,
            model = Build.MODEL,
            androidVersion = Build.VERSION.RELEASE ?: "Unknown",
            sdkInt = Build.VERSION.SDK_INT,
            batteryPercent = batteryPct,
            isCharging = charging,
            storageTotalBytes = totalStorage,
            storageFreeBytes = freeStorage,
            ramTotalBytes = memInfo.totalMem,
            ramAvailableBytes = memInfo.availMem,
            screenWidthPx = dm.widthPixels,
            screenHeightPx = dm.heightPixels,
            screenDensityDpi = dm.densityDpi,
            networkSummary = netSummary,
            appVersion = "1.0.0"
        )
    }
}
