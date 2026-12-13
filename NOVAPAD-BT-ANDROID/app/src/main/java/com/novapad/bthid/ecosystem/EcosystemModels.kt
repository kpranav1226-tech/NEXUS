package com.novapad.bthid.ecosystem

import com.novapad.bthid.core.connections.TransportType
import org.json.JSONArray
import org.json.JSONObject

enum class NexusDeviceType(val label: String) {
    WINDOWS_PC("Windows PC"),
    ANDROID_PHONE("Android Phone"),
    UNKNOWN("Unknown Device")
}

enum class EcosystemConnectionState(val label: String) {
    DISCOVERED("Discovered"),
    PAIRING("Pairing"),
    AUTHENTICATING("Authenticating"),
    CONNECTED("Connected"),
    PARTIALLY_AUTHORIZED("Partially Authorized"),
    RECONNECTING("Reconnecting"),
    DISCONNECTED("Disconnected"),
    FAILED("Failed")
}

enum class CapabilityAvailability(val label: String) {
    ACTIVE("Active"),
    CONNECTED("Connected"),
    AUTHORIZED("Authorized"),
    AVAILABLE("Available"),
    SUPPORTED("Supported"),
    UNAVAILABLE("Unavailable"),
    UNSUPPORTED("Unsupported")
}

enum class NexusCapabilityId(
    val wireId: String,
    val title: String,
    val permissionKey: String? = null
) {
    INPUT_MOUSE("input.mouse", "Wireless Mouse", "remoteInput"),
    INPUT_KEYBOARD("input.keyboard", "Wireless Keyboard", "remoteInput"),
    INPUT_AIR_MOUSE("input.air_mouse", "Gyroscope Air Mouse", "remoteInput"),
    INPUT_GAMEPAD("input.gamepad", "Universal Gamepad", "remoteInput"),
    TELEMETRY_PC("telemetry.pc", "PC System Monitor", "deviceInfo"),
    TELEMETRY_ANDROID("telemetry.android", "Phone Dashboard", "deviceInfo"),
    WINDOWS_TOOLS("windows.tools", "Windows Tools", "remoteAssistance"),
    FILE_TRANSFER("file.transfer", "File Transfer", "fileAccess"),
    CLIPBOARD_SHARE("clipboard.share", "Universal Clipboard", "clipboard"),
    MEDIA_CONTROL("media.control", "Media Controls", "remoteInput"),
    SCREEN_SHARE("screen.share", "Screen Sharing", "screenCapture"),
    NOTIFICATIONS_SYNC("notifications.sync", "Notification Sync", "notifications"),
    REMOTE_ASSISTANCE("remote.assistance", "Remote Assistance", "remoteAssistance");

    companion object {
        fun fromWireId(id: String): NexusCapabilityId? =
            entries.firstOrNull { it.wireId == id }
    }
}

data class CapabilityManifest(
    val deviceId: String,
    val displayName: String,
    val deviceType: NexusDeviceType,
    val platform: String,
    val osVersion: String,
    val manufacturer: String = "",
    val model: String = "",
    val appVersion: String = "1.0.0",
    val protocolVersion: String = NexusProtocol.PROTOCOL_VERSION,
    val transports: List<String> = emptyList(),
    val capabilities: List<String> = emptyList(),
    val permissions: Map<String, String> = emptyMap(),
    val generatedAtMs: Long = System.currentTimeMillis()
) {
    fun supports(capability: NexusCapabilityId): Boolean =
        capabilities.contains(capability.wireId)

    fun permissionState(key: String): String =
        permissions[key] ?: "not_requested"

    fun toJson(): JSONObject = JSONObject().apply {
        put("deviceId", deviceId)
        put("displayName", displayName)
        put("deviceType", deviceType.name)
        put("platform", platform)
        put("osVersion", osVersion)
        put("manufacturer", manufacturer)
        put("model", model)
        put("appVersion", appVersion)
        put("protocolVersion", protocolVersion)
        put("transports", JSONArray(transports))
        put("capabilities", JSONArray(capabilities))
        put("permissions", JSONObject(permissions))
        put("generatedAtMs", generatedAtMs)
    }

    companion object {
        fun fromJson(obj: JSONObject): CapabilityManifest {
            val transportsArr = obj.optJSONArray("transports") ?: JSONArray()
            val capsArr = obj.optJSONArray("capabilities") ?: JSONArray()
            val permsObj = obj.optJSONObject("permissions") ?: JSONObject()

            val transports = buildList {
                for (i in 0 until transportsArr.length()) {
                    add(transportsArr.optString(i))
                }
            }.filter { it.isNotBlank() }

            val caps = buildList {
                for (i in 0 until capsArr.length()) {
                    add(capsArr.optString(i))
                }
            }.filter { it.isNotBlank() }

            val perms = buildMap {
                permsObj.keys().forEach { k ->
                    put(k, permsObj.optString(k))
                }
            }

            val rawType = obj.optString("deviceType", "")
            val platform = obj.optString("platform", "unknown")
            val resolvedType = when {
                rawType.equals("WINDOWS_PC", ignoreCase = true) || platform.equals("windows", ignoreCase = true) ->
                    NexusDeviceType.WINDOWS_PC
                rawType.equals("ANDROID_PHONE", ignoreCase = true) || platform.equals("android", ignoreCase = true) ->
                    NexusDeviceType.ANDROID_PHONE
                else -> NexusDeviceType.UNKNOWN
            }

            return CapabilityManifest(
                deviceId = obj.optString("deviceId", ""),
                displayName = obj.optString("displayName", "NEXUS Device"),
                deviceType = resolvedType,
                platform = platform,
                osVersion = obj.optString("osVersion", ""),
                manufacturer = obj.optString("manufacturer", ""),
                model = obj.optString("model", ""),
                appVersion = obj.optString("appVersion", "1.0.0"),
                protocolVersion = obj.optString("protocolVersion", NexusProtocol.PROTOCOL_VERSION),
                transports = transports,
                capabilities = caps,
                permissions = perms,
                generatedAtMs = obj.optLong("generatedAtMs", System.currentTimeMillis())
            )
        }
    }
}

data class ResolvedCapability(
    val capability: NexusCapabilityId,
    val availability: CapabilityAvailability,
    val reason: String
)

data class NexusDeviceRecord(
    val deviceId: String,
    val displayName: String,
    val deviceType: NexusDeviceType,
    val platform: String,
    val model: String = "",
    val osVersion: String = "",
    val host: String = "",
    val port: Int = NexusProtocol.DEFAULT_PORT,
    val bluetoothAddress: String? = null,
    val certSha256: String = "",
    val authToken: String = "",
    val trusted: Boolean = false,
    val oneSessionOnly: Boolean = false,
    val lastSeenMs: Long = System.currentTimeMillis(),
    val lastConnectedMs: Long? = null,
    val manifest: CapabilityManifest? = null
)

data class NexusSession(
    val sessionId: String,
    val controllerId: String,
    val targetDeviceId: String,
    val transport: TransportType,
    val state: EcosystemConnectionState,
    val grantedCapabilities: Set<NexusCapabilityId> = emptySet(),
    val startedAtMs: Long = System.currentTimeMillis()
)

data class AuditEvent(
    val eventId: String,
    val actorDeviceId: String,
    val targetDeviceId: String,
    val action: String,
    val timestampMs: Long = System.currentTimeMillis(),
    val result: String,
    val detail: String = ""
)

data class AndroidDeviceTelemetry(
    val deviceId: String,
    val displayName: String,
    val manufacturer: String,
    val model: String,
    val androidVersion: String,
    val sdkInt: Int,
    val batteryPercent: Int,
    val isCharging: Boolean,
    val storageTotalBytes: Long,
    val storageFreeBytes: Long,
    val ramTotalBytes: Long,
    val ramAvailableBytes: Long,
    val screenWidthPx: Int,
    val screenHeightPx: Int,
    val screenDensityDpi: Int,
    val networkSummary: String,
    val appVersion: String,
    val timestampMs: Long = System.currentTimeMillis()
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("deviceId", deviceId)
        put("displayName", displayName)
        put("manufacturer", manufacturer)
        put("model", model)
        put("androidVersion", androidVersion)
        put("sdkInt", sdkInt)
        put("batteryPercent", batteryPercent)
        put("isCharging", isCharging)
        put("storageTotalBytes", storageTotalBytes)
        put("storageFreeBytes", storageFreeBytes)
        put("ramTotalBytes", ramTotalBytes)
        put("ramAvailableBytes", ramAvailableBytes)
        put("screenWidthPx", screenWidthPx)
        put("screenHeightPx", screenHeightPx)
        put("screenDensityDpi", screenDensityDpi)
        put("networkSummary", networkSummary)
        put("appVersion", appVersion)
        put("timestampMs", timestampMs)
    }

    companion object {
        fun fromJson(obj: JSONObject): AndroidDeviceTelemetry = AndroidDeviceTelemetry(
            deviceId = obj.optString("deviceId", ""),
            displayName = obj.optString("displayName", "Android Device"),
            manufacturer = obj.optString("manufacturer", ""),
            model = obj.optString("model", ""),
            androidVersion = obj.optString("androidVersion", ""),
            sdkInt = obj.optInt("sdkInt", 0),
            batteryPercent = obj.optInt("batteryPercent", -1),
            isCharging = obj.optBoolean("isCharging", false),
            storageTotalBytes = obj.optLong("storageTotalBytes", 0L),
            storageFreeBytes = obj.optLong("storageFreeBytes", 0L),
            ramTotalBytes = obj.optLong("ramTotalBytes", 0L),
            ramAvailableBytes = obj.optLong("ramAvailableBytes", 0L),
            screenWidthPx = obj.optInt("screenWidthPx", 0),
            screenHeightPx = obj.optInt("screenHeightPx", 0),
            screenDensityDpi = obj.optInt("screenDensityDpi", 0),
            networkSummary = obj.optString("networkSummary", "Unknown"),
            appVersion = obj.optString("appVersion", "1.0.0"),
            timestampMs = obj.optLong("timestampMs", System.currentTimeMillis())
        )
    }
}
