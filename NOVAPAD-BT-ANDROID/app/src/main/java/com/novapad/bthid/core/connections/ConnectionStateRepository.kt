package com.novapad.bthid.core.connections

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.connectionsDataStore by preferencesDataStore(name = "nexus_universal_connections")

/**
 * Persists trusted computer identities, preferred transport, and connection preferences.
 * Pairing tokens are encrypted at rest using AndroidKeyStore AES-256-GCM so no secret
 * is stored in plaintext.
 */
class ConnectionStateRepository(private val context: Context) {

    companion object {
        private const val KEY_ALIAS = "nexus_connection_creds_aes_v1"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val AES_MODE = "AES/GCM/NoPadding"
    }

    private object Keys {
        val SAVED_COMPUTERS_JSON = stringPreferencesKey("saved_computers_json")
        val ENCRYPTED_TOKENS_JSON = stringPreferencesKey("encrypted_tokens_json")
        val PREFERRED_TRANSPORT = stringPreferencesKey("preferred_telemetry_transport")
        val AUTO_RECONNECT = booleanPreferencesKey("auto_reconnect_trusted")
        val AUTO_FAILOVER = booleanPreferencesKey("auto_failover")
    }

    val savedComputersFlow: Flow<List<SavedComputerProfile>> = context.connectionsDataStore.data.map { prefs ->
        decodeProfiles(prefs[Keys.SAVED_COMPUTERS_JSON])
    }

    val preferencesFlow: Flow<ConnectionPreferences> = context.connectionsDataStore.data.map { prefs ->
        val prefTransport = runCatching {
            TransportType.valueOf(prefs[Keys.PREFERRED_TRANSPORT] ?: TransportType.SAME_WIFI.name)
        }.getOrDefault(TransportType.SAME_WIFI)
        ConnectionPreferences(
            preferredTelemetryTransport = prefTransport,
            autoReconnectTrusted = prefs[Keys.AUTO_RECONNECT] ?: true,
            autoFailover = prefs[Keys.AUTO_FAILOVER] ?: true
        )
    }

    suspend fun upsertSavedComputer(profile: SavedComputerProfile, rawToken: String? = null) {
        context.connectionsDataStore.edit { prefs ->
            val current = decodeProfiles(prefs[Keys.SAVED_COMPUTERS_JSON]).toMutableList()
            val idx = current.indexOfFirst {
                it.id == profile.id ||
                    (profile.companionId.isNotBlank() && it.companionId == profile.companionId)
            }
            if (idx >= 0) {
                current[idx] = profile
            } else {
                current.add(profile)
            }
            prefs[Keys.SAVED_COMPUTERS_JSON] = encodeProfiles(current)

            if (!rawToken.isNullOrBlank()) {
                val encMap = decodeStringMap(prefs[Keys.ENCRYPTED_TOKENS_JSON]).toMutableMap()
                encMap[profile.id] = encryptSecret(rawToken)
                prefs[Keys.ENCRYPTED_TOKENS_JSON] = encodeStringMap(encMap)
            }
        }
    }

    suspend fun removeSavedComputer(id: String) {
        context.connectionsDataStore.edit { prefs ->
            val remaining = decodeProfiles(prefs[Keys.SAVED_COMPUTERS_JSON]).filterNot { it.id == id }
            prefs[Keys.SAVED_COMPUTERS_JSON] = encodeProfiles(remaining)
            val encMap = decodeStringMap(prefs[Keys.ENCRYPTED_TOKENS_JSON]).toMutableMap()
            encMap.remove(id)
            prefs[Keys.ENCRYPTED_TOKENS_JSON] = encodeStringMap(encMap)
        }
    }

    suspend fun setPreferredTransport(transport: TransportType) {
        context.connectionsDataStore.edit { it[Keys.PREFERRED_TRANSPORT] = transport.name }
    }

    suspend fun setAutoReconnect(enabled: Boolean) {
        context.connectionsDataStore.edit { it[Keys.AUTO_RECONNECT] = enabled }
    }

    suspend fun setAutoFailover(enabled: Boolean) {
        context.connectionsDataStore.edit { it[Keys.AUTO_FAILOVER] = enabled }
    }

    fun decryptToken(encryptedMapRaw: String?, profileId: String): String? {
        val enc = decodeStringMap(encryptedMapRaw)[profileId] ?: return null
        return runCatching { decryptSecret(enc) }.getOrNull()
    }

    suspend fun getDecryptedToken(profileId: String): String? {
        var result: String? = null
        context.connectionsDataStore.edit { prefs ->
            result = decryptToken(prefs[Keys.ENCRYPTED_TOKENS_JSON], profileId)
        }
        return result
    }

    private fun getOrCreateAesKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (ks.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        keyGen.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return keyGen.generateKey()
    }

    private fun encryptSecret(plaintext: String): String {
        val cipher = Cipher.getInstance(AES_MODE)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateAesKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        val ctB64 = Base64.encodeToString(ciphertext, Base64.NO_WRAP)
        return "$ivB64:$ctB64"
    }

    private fun decryptSecret(encoded: String): String {
        val parts = encoded.split(":", limit = 2)
        require(parts.size == 2) { "Invalid encrypted secret format" }
        val iv = Base64.decode(parts[0], Base64.NO_WRAP)
        val ct = Base64.decode(parts[1], Base64.NO_WRAP)
        val cipher = Cipher.getInstance(AES_MODE)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateAesKey(), GCMParameterSpec(128, iv))
        return String(cipher.doFinal(ct), Charsets.UTF_8)
    }

    private fun encodeProfiles(list: List<SavedComputerProfile>): String {
        val arr = JSONArray()
        list.forEach { p ->
            arr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("companionId", p.companionId)
                    put("hostname", p.hostname)
                    put("os", p.os)
                    put("bluetoothAddress", p.bluetoothAddress ?: "")
                    put("lastLanHost", p.lastLanHost ?: "")
                    put("lastWifiDirectHost", p.lastWifiDirectHost ?: "")
                    put("lastUsbHost", p.lastUsbHost ?: "")
                    put("port", p.port)
                    put("certSha256", p.certSha256)
                    put("preferredTransport", p.preferredTransport.name)
                    put("trusted", p.trusted)
                    put("lastConnectedMs", p.lastConnectedMs ?: -1L)
                    put("availableTransports", JSONArray(p.availableTransports.map { it.name }))
                }
            )
        }
        return arr.toString()
    }

    private fun decodeProfiles(raw: String?): List<SavedComputerProfile> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id", "")
                    val host = o.optString("hostname", "")
                    if (id.isBlank() || host.isBlank()) continue
                    val pref = runCatching {
                        TransportType.valueOf(o.optString("preferredTransport", TransportType.SAME_WIFI.name))
                    }.getOrDefault(TransportType.SAME_WIFI)
                    val availArr = o.optJSONArray("availableTransports") ?: JSONArray()
                    val avail = buildSet {
                        for (j in 0 until availArr.length()) {
                            runCatching { add(TransportType.valueOf(availArr.getString(j))) }
                        }
                    }
                    val lastMs = o.optLong("lastConnectedMs", -1L).takeIf { it > 0L }
                    add(
                        SavedComputerProfile(
                            id = id,
                            companionId = o.optString("companionId", ""),
                            hostname = host,
                            os = o.optString("os", "Windows"),
                            bluetoothAddress = o.optString("bluetoothAddress", "").ifBlank { null },
                            lastLanHost = o.optString("lastLanHost", "").ifBlank { null },
                            lastWifiDirectHost = o.optString("lastWifiDirectHost", "").ifBlank { null },
                            lastUsbHost = o.optString("lastUsbHost", "").ifBlank { null },
                            port = o.optInt("port", 47725),
                            certSha256 = o.optString("certSha256", ""),
                            preferredTransport = pref,
                            trusted = o.optBoolean("trusted", true),
                            lastConnectedMs = lastMs,
                            availableTransports = avail
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeStringMap(map: Map<String, String>): String {
        val obj = JSONObject()
        map.forEach { (k, v) -> obj.put(k, v) }
        return obj.toString()
    }

    private fun decodeStringMap(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            buildMap {
                obj.keys().forEach { key ->
                    put(key, obj.optString(key, ""))
                }
            }
        }.getOrDefault(emptyMap())
    }
}
