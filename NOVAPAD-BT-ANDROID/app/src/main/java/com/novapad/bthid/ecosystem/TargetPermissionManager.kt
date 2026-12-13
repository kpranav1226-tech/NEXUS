package com.novapad.bthid.ecosystem

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

enum class TargetCapability(
    val wireId: String,
    val label: String,
    val capabilityId: NexusCapabilityId
) {
    REMOTE_MOUSE("input.mouse", "Remote Mouse", NexusCapabilityId.INPUT_MOUSE),
    REMOTE_KEYBOARD("input.keyboard", "Remote Keyboard", NexusCapabilityId.INPUT_KEYBOARD),
    AIR_MOUSE("input.air_mouse", "Air Mouse", NexusCapabilityId.INPUT_AIR_MOUSE),
    GAMEPAD("input.gamepad", "Gamepad", NexusCapabilityId.INPUT_GAMEPAD),
    FILE_TRANSFER("file.transfer", "File Transfer", NexusCapabilityId.FILE_TRANSFER),
    CLIPBOARD_SHARING("clipboard.share", "Clipboard Sharing", NexusCapabilityId.CLIPBOARD_SHARE),
    SCREEN_SHARING("screen.share", "Screen Sharing", NexusCapabilityId.SCREEN_SHARE),
    MEDIA_CONTROL("media.control", "Media Control", NexusCapabilityId.MEDIA_CONTROL),
    REMOTE_APP_LAUNCHER("remote.assistance", "Remote App Launcher", NexusCapabilityId.REMOTE_ASSISTANCE),
    DEVICE_INFORMATION("telemetry.android", "Device Information", NexusCapabilityId.TELEMETRY_ANDROID);

    companion object {
        fun defaultConservativeSet(): Set<TargetCapability> = setOf(
            DEVICE_INFORMATION,
            FILE_TRANSFER,
            CLIPBOARD_SHARING
        )

        fun forProtocolType(type: String): TargetCapability? = when (type) {
            NexusProtocol.MessageType.POINTER_MOVE,
            NexusProtocol.MessageType.POINTER_CLICK -> REMOTE_MOUSE
            NexusProtocol.MessageType.KEYBOARD_INPUT -> REMOTE_KEYBOARD
            NexusProtocol.MessageType.GAMEPAD_INPUT -> GAMEPAD
            NexusProtocol.MessageType.TRANSFER_OFFER,
            NexusProtocol.MessageType.FILE_TRANSFER_REQUEST,
            NexusProtocol.MessageType.TRANSFER_CHUNK,
            NexusProtocol.MessageType.TRANSFER_COMPLETE,
            NexusProtocol.MessageType.FILE_TRANSFER_COMPLETE -> FILE_TRANSFER
            NexusProtocol.MessageType.CLIPBOARD_PUSH,
            NexusProtocol.MessageType.CLIPBOARD_SYNC -> CLIPBOARD_SHARING
            NexusProtocol.MessageType.SCREEN_FRAME_PULL,
            NexusProtocol.MessageType.SCREEN_SHARE_START,
            NexusProtocol.MessageType.SCREEN_SHARE_STOP -> SCREEN_SHARING
            NexusProtocol.MessageType.MEDIA_ACTION,
            NexusProtocol.MessageType.MEDIA_COMMAND -> MEDIA_CONTROL
            NexusProtocol.MessageType.APP_LIST_REQUEST,
            NexusProtocol.MessageType.APP_LAUNCH_REQUEST,
            NexusProtocol.MessageType.NAVIGATION_ACTION -> REMOTE_APP_LAUNCHER
            NexusProtocol.MessageType.DEVICE_INFO,
            NexusProtocol.MessageType.DEVICE_INFO_REQUEST -> DEVICE_INFORMATION
            else -> null
        }
    }
}

data class TargetPermissionGrant(
    val deviceId: String,
    val deviceName: String,
    val sessionId: String,
    val grantedCapabilities: Set<TargetCapability>,
    val grantedAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis(),
    val revoked: Boolean = false
)

/**
 * Authoritative Target-Side Permission Manager (Phone B).
 * Never trusts controller-supplied permission claims.
 * Permission grants and revocations take effect immediately.
 */
class TargetPermissionManager(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _grants = MutableStateFlow<Map<String, TargetPermissionGrant>>(load())
    val grants: StateFlow<Map<String, TargetPermissionGrant>> = _grants.asStateFlow()

    fun setGrantsForDevice(
        deviceId: String,
        deviceName: String,
        sessionId: String,
        capabilities: Set<TargetCapability>
    ) {
        val now = System.currentTimeMillis()
        val grant = TargetPermissionGrant(
            deviceId = deviceId,
            deviceName = deviceName,
            sessionId = sessionId,
            grantedCapabilities = capabilities,
            grantedAtMs = _grants.value[deviceId]?.grantedAtMs ?: now,
            updatedAtMs = now,
            revoked = false
        )
        val next = _grants.value.toMutableMap().apply { put(deviceId, grant) }
        _grants.value = next
        save(next)
    }

    fun setCapabilityEnabled(deviceId: String, capability: TargetCapability, enabled: Boolean) {
        val cur = _grants.value[deviceId] ?: return
        val updatedCaps = if (enabled) {
            cur.grantedCapabilities + capability
        } else {
            cur.grantedCapabilities - capability
        }
        val next = _grants.value.toMutableMap().apply {
            put(
                deviceId,
                cur.copy(
                    grantedCapabilities = updatedCaps,
                    updatedAtMs = System.currentTimeMillis(),
                    revoked = false
                )
            )
        }
        _grants.value = next
        save(next)
    }

    fun revokeAll(deviceId: String) {
        val cur = _grants.value[deviceId] ?: return
        val next = _grants.value.toMutableMap().apply {
            put(
                deviceId,
                cur.copy(
                    grantedCapabilities = emptySet(),
                    updatedAtMs = System.currentTimeMillis(),
                    revoked = true
                )
            )
        }
        _grants.value = next
        save(next)
    }

    fun isAuthorized(deviceId: String, capability: TargetCapability): Boolean {
        val g = _grants.value[deviceId] ?: return false
        return !g.revoked && g.grantedCapabilities.contains(capability)
    }

    fun authorizedCapabilityWireIds(deviceId: String): List<String> {
        val g = _grants.value[deviceId] ?: return emptyList()
        if (g.revoked) return emptyList()
        return g.grantedCapabilities.map { it.wireId }
    }

    fun grantFor(deviceId: String): TargetPermissionGrant? = _grants.value[deviceId]

    private fun save(map: Map<String, TargetPermissionGrant>) {
        val arr = JSONArray()
        map.values.forEach { g ->
            arr.put(JSONObject().apply {
                put("deviceId", g.deviceId)
                put("deviceName", g.deviceName)
                put("sessionId", g.sessionId)
                put("grantedAtMs", g.grantedAtMs)
                put("updatedAtMs", g.updatedAtMs)
                put("revoked", g.revoked)
                put("caps", JSONArray(g.grantedCapabilities.map { it.name }))
            })
        }
        prefs.edit().putString(KEY_GRANTS, arr.toString()).apply()
    }

    private fun load(): Map<String, TargetPermissionGrant> {
        val raw = prefs.getString(KEY_GRANTS, null) ?: return emptyMap()
        return runCatching {
            val arr = JSONArray(raw)
            buildMap {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("deviceId")
                    if (id.isBlank()) continue
                    val capsArr = o.optJSONArray("caps") ?: JSONArray()
                    val caps = buildSet {
                        for (j in 0 until capsArr.length()) {
                            runCatching { TargetCapability.valueOf(capsArr.optString(j)) }
                                .getOrNull()?.let { add(it) }
                        }
                    }
                    put(
                        id,
                        TargetPermissionGrant(
                            deviceId = id,
                            deviceName = o.optString("deviceName", "Controller"),
                            sessionId = o.optString("sessionId", ""),
                            grantedCapabilities = caps,
                            grantedAtMs = o.optLong("grantedAtMs", 0L),
                            updatedAtMs = o.optLong("updatedAtMs", 0L),
                            revoked = o.optBoolean("revoked", false)
                        )
                    )
                }
            }
        }.getOrDefault(emptyMap())
    }

    companion object {
        private const val PREFS_NAME = "nexus_target_permissions"
        private const val KEY_GRANTS = "grants"
    }
}
