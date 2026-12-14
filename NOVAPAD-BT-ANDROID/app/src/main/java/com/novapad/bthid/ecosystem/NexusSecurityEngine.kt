package com.novapad.bthid.ecosystem

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import java.util.Collections
import java.util.UUID

/**
 * Security, device identity, trusted-device registry, replay protection, and audit log.
 * Never identifies devices by IP or MAC address alone.
 */
class NexusSecurityEngine(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val secureRandom = SecureRandom()

    val localDeviceId: String = prefs.getString(KEY_LOCAL_DEVICE_ID, null)
        ?: UUID.randomUUID().toString().also { generated ->
            prefs.edit().putString(KEY_LOCAL_DEVICE_ID, generated).apply()
        }

    private val _trustedDevices = MutableStateFlow<List<NexusDeviceRecord>>(loadTrustedDevices())
    val trustedDevices: StateFlow<List<NexusDeviceRecord>> = _trustedDevices.asStateFlow()

    private val _auditLog = MutableStateFlow<List<AuditEvent>>(loadAuditLog())
    val auditLog: StateFlow<List<AuditEvent>> = _auditLog.asStateFlow()

    private val seenMessageIds: MutableSet<String> = Collections.synchronizedSet(
        object : LinkedHashMap<String, Boolean>(512, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Boolean>?): Boolean =
                size > MAX_REPLAY_CACHE
        }.keys.let { Collections.newSetFromMap(LinkedHashMap<String, Boolean>()) }
    )

    private val recentIdsQueue = ArrayDeque<String>(MAX_REPLAY_CACHE + 16)
    private val rateWindowTimestamps = mutableMapOf<String, ArrayDeque<Long>>()

    fun generateOpaqueToken(bytes: Int = 24): String {
        val buf = ByteArray(bytes)
        secureRandom.nextBytes(buf)
        return buf.joinToString("") { "%02x".format(it) }
    }

    fun generateSixDigitCode(): String =
        (100000 + secureRandom.nextInt(900000)).toString()

    fun registerOrUpdateDevice(record: NexusDeviceRecord) {
        val current = _trustedDevices.value.toMutableList()
        val idx = current.indexOfFirst { it.deviceId == record.deviceId }
        if (idx >= 0) {
            current[idx] = record
        } else {
            current.add(0, record)
        }
        _trustedDevices.value = current
        saveTrustedDevices(current)
        recordAudit(
            actorDeviceId = localDeviceId,
            targetDeviceId = record.deviceId,
            action = if (record.trusted) "DEVICE_TRUSTED" else "DEVICE_SEEN",
            result = "OK",
            detail = "${record.displayName} (${record.deviceType.label})"
        )
    }

    fun renameDevice(deviceId: String, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        val updated = _trustedDevices.value.map {
            if (it.deviceId == deviceId) it.copy(displayName = trimmed) else it
        }
        _trustedDevices.value = updated
        saveTrustedDevices(updated)
        recordAudit(localDeviceId, deviceId, "DEVICE_RENAMED", "OK", trimmed)
    }

    fun revokeDevice(deviceId: String) {
        val updated = _trustedDevices.value.filterNot { it.deviceId == deviceId }
        _trustedDevices.value = updated
        saveTrustedDevices(updated)
        recordAudit(localDeviceId, deviceId, "DEVICE_REVOKED", "OK", "Trust and token removed")
    }

    fun authenticatePeerToken(deviceId: String, token: String?): Boolean {
        if (deviceId.isBlank() || token.isNullOrBlank()) return false
        val rec = _trustedDevices.value.firstOrNull { it.deviceId == deviceId && it.trusted }
            ?: return false
        val lastConn = rec.lastConnectedMs ?: 0L
        if (lastConn > 0L && (System.currentTimeMillis() - lastConn) > SESSION_TTL_MS) {
            recordAudit(deviceId, localDeviceId, "SESSION_EXPIRED", "REJECTED", "Exceeded 24h session TTL")
            return false
        }
        return constantTimeEquals(rec.authToken, token)
    }

    @Synchronized
    fun checkAndMarkReplay(messageId: String): Boolean {
        if (messageId.isBlank()) return false
        if (seenMessageIds.contains(messageId)) return false
        seenMessageIds.add(messageId)
        recentIdsQueue.addLast(messageId)
        while (recentIdsQueue.size > MAX_REPLAY_CACHE) {
            val evicted = recentIdsQueue.removeFirst()
            seenMessageIds.remove(evicted)
        }
        return true
    }

    @Synchronized
    fun checkRateLimit(actorId: String, maxPerWindow: Int = 120, windowMs: Long = 10_000L): Boolean {
        val now = System.currentTimeMillis()
        val q = rateWindowTimestamps.getOrPut(actorId) { ArrayDeque() }
        while (q.isNotEmpty() && now - q.first() > windowMs) {
            q.removeFirst()
        }
        if (q.size >= maxPerWindow) return false
        q.addLast(now)
        return true
    }

    fun recordAudit(
        actorDeviceId: String,
        targetDeviceId: String,
        action: String,
        result: String,
        detail: String = ""
    ) {
        val ev = AuditEvent(
            eventId = UUID.randomUUID().toString(),
            actorDeviceId = actorDeviceId,
            targetDeviceId = targetDeviceId,
            action = action,
            result = result,
            detail = detail
        )
        val next = (listOf(ev) + _auditLog.value).take(MAX_AUDIT_EVENTS)
        _auditLog.value = next
        saveAuditLog(next)
    }

    fun clearAuditLog() {
        _auditLog.value = emptyList()
        prefs.edit().remove(KEY_AUDIT_LOG).apply()
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var diff = 0
        for (i in a.indices) {
            diff = diff or (a[i].code xor b[i].code)
        }
        return diff == 0
    }

    private fun saveTrustedDevices(list: List<NexusDeviceRecord>) {
        val arr = JSONArray()
        list.forEach { d ->
            arr.put(JSONObject().apply {
                put("deviceId", d.deviceId)
                put("displayName", d.displayName)
                put("deviceType", d.deviceType.name)
                put("platform", d.platform)
                put("model", d.model)
                put("osVersion", d.osVersion)
                put("host", d.host)
                put("port", d.port)
                put("bluetoothAddress", d.bluetoothAddress ?: "")
                put("certSha256", d.certSha256)
                put("authToken", NexusKeystoreCrypto.encryptLocalSecret(d.authToken))
                put("trusted", d.trusted)
                put("oneSessionOnly", d.oneSessionOnly)
                put("lastSeenMs", d.lastSeenMs)
                put("lastConnectedMs", d.lastConnectedMs ?: -1L)
                d.manifest?.let { put("manifest", it.toJson()) }
            })
        }
        prefs.edit().putString(KEY_TRUSTED_DEVICES, arr.toString()).apply()
    }

    private fun loadTrustedDevices(): List<NexusDeviceRecord> {
        val raw = prefs.getString(KEY_TRUSTED_DEVICES, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("deviceId")
                    if (id.isBlank()) continue
                    val type = runCatching { NexusDeviceType.valueOf(o.optString("deviceType")) }
                        .getOrDefault(NexusDeviceType.UNKNOWN)
                    val lastConn = o.optLong("lastConnectedMs", -1L).let { if (it > 0) it else null }
                    val manifest = o.optJSONObject("manifest")?.let { CapabilityManifest.fromJson(it) }
                    add(
                        NexusDeviceRecord(
                            deviceId = id,
                            displayName = o.optString("displayName", "NEXUS Device"),
                            deviceType = type,
                            platform = o.optString("platform", "unknown"),
                            model = o.optString("model", ""),
                            osVersion = o.optString("osVersion", ""),
                            host = o.optString("host", ""),
                            port = o.optInt("port", NexusProtocol.DEFAULT_PORT),
                            bluetoothAddress = o.optString("bluetoothAddress").ifBlank { null },
                            certSha256 = o.optString("certSha256", ""),
                            authToken = NexusKeystoreCrypto.decryptLocalSecret(o.optString("authToken", "")),
                            trusted = o.optBoolean("trusted", false),
                            oneSessionOnly = o.optBoolean("oneSessionOnly", false),
                            lastSeenMs = o.optLong("lastSeenMs", 0L),
                            lastConnectedMs = lastConn,
                            manifest = manifest
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveAuditLog(list: List<AuditEvent>) {
        val arr = JSONArray()
        list.forEach { e ->
            arr.put(JSONObject().apply {
                put("eventId", e.eventId)
                put("actorDeviceId", e.actorDeviceId)
                put("targetDeviceId", e.targetDeviceId)
                put("action", e.action)
                put("timestampMs", e.timestampMs)
                put("result", e.result)
                put("detail", e.detail)
            })
        }
        prefs.edit().putString(KEY_AUDIT_LOG, arr.toString()).apply()
    }

    private fun loadAuditLog(): List<AuditEvent> {
        val raw = prefs.getString(KEY_AUDIT_LOG, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        AuditEvent(
                            eventId = o.optString("eventId"),
                            actorDeviceId = o.optString("actorDeviceId"),
                            targetDeviceId = o.optString("targetDeviceId"),
                            action = o.optString("action"),
                            timestampMs = o.optLong("timestampMs", 0L),
                            result = o.optString("result"),
                            detail = o.optString("detail", "")
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    companion object {
        private const val PREFS_NAME = "nexus_security_store"
        private const val KEY_LOCAL_DEVICE_ID = "local_device_id"
        private const val KEY_TRUSTED_DEVICES = "trusted_devices"
        private const val KEY_AUDIT_LOG = "audit_log"
        private const val MAX_REPLAY_CACHE = 512
        private const val MAX_AUDIT_EVENTS = 200
        private const val SESSION_TTL_MS = 24L * 60L * 60L * 1000L
    }
}
