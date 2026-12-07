package com.novapad.bthid.features.pcmonitor

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.pcMonitorDataStore by preferencesDataStore(name = "nexus_pc_monitor")

class PcMonitorRepository(private val context: Context) {

    private object Keys {
        val REFRESH_INTERVAL = stringPreferencesKey("refresh_interval")
        val GRAPH_RANGE = stringPreferencesKey("graph_range")
        val CPU_THRESHOLD = floatPreferencesKey("cpu_threshold")
        val RAM_THRESHOLD = floatPreferencesKey("ram_threshold")
        val TEMP_THRESHOLD = floatPreferencesKey("temp_threshold")
        val DISK_THRESHOLD = floatPreferencesKey("disk_threshold")
        val BATTERY_THRESHOLD = floatPreferencesKey("battery_threshold")
        val AUTO_RECONNECT = booleanPreferencesKey("auto_reconnect")
        val PAIRED_PCS_JSON = stringPreferencesKey("paired_pcs_json")
        val ACTIVE_PC_ID = stringPreferencesKey("active_pc_id")
    }

    val preferencesFlow: Flow<PcMonitorPreferences> = context.pcMonitorDataStore.data.map { prefs ->
        val refresh = runCatching {
            RefreshIntervalOption.valueOf(prefs[Keys.REFRESH_INTERVAL] ?: RefreshIntervalOption.TWO_SEC.name)
        }.getOrDefault(RefreshIntervalOption.TWO_SEC)

        val range = runCatching {
            GraphTimeRange.valueOf(prefs[Keys.GRAPH_RANGE] ?: GraphTimeRange.FIVE_MIN.name)
        }.getOrDefault(GraphTimeRange.FIVE_MIN)

        val thresholds = AlertThresholds(
            cpuHighPercent = prefs[Keys.CPU_THRESHOLD] ?: 90f,
            ramHighPercent = prefs[Keys.RAM_THRESHOLD] ?: 85f,
            tempHighC = prefs[Keys.TEMP_THRESHOLD] ?: 85f,
            diskHighPercent = prefs[Keys.DISK_THRESHOLD] ?: 90f,
            batteryLowPercent = prefs[Keys.BATTERY_THRESHOLD] ?: 20f
        )

        val pcs = decodePairedPcs(prefs[Keys.PAIRED_PCS_JSON])
        PcMonitorPreferences(
            refreshInterval = refresh,
            graphRange = range,
            thresholds = thresholds,
            autoReconnect = prefs[Keys.AUTO_RECONNECT] ?: true,
            pairedPcs = pcs,
            activePcId = prefs[Keys.ACTIVE_PC_ID]
        )
    }

    suspend fun setRefreshInterval(option: RefreshIntervalOption) {
        context.pcMonitorDataStore.edit { it[Keys.REFRESH_INTERVAL] = option.name }
    }

    suspend fun setGraphRange(range: GraphTimeRange) {
        context.pcMonitorDataStore.edit { it[Keys.GRAPH_RANGE] = range.name }
    }

    suspend fun setAutoReconnect(enabled: Boolean) {
        context.pcMonitorDataStore.edit { it[Keys.AUTO_RECONNECT] = enabled }
    }

    suspend fun updateThresholds(thresholds: AlertThresholds) {
        context.pcMonitorDataStore.edit {
            it[Keys.CPU_THRESHOLD] = thresholds.cpuHighPercent
            it[Keys.RAM_THRESHOLD] = thresholds.ramHighPercent
            it[Keys.TEMP_THRESHOLD] = thresholds.tempHighC
            it[Keys.DISK_THRESHOLD] = thresholds.diskHighPercent
            it[Keys.BATTERY_THRESHOLD] = thresholds.batteryLowPercent
        }
    }

    suspend fun upsertPairedPc(profile: PairedPcProfile) {
        context.pcMonitorDataStore.edit { prefs ->
            val current = decodePairedPcs(prefs[Keys.PAIRED_PCS_JSON]).toMutableList()
            val idx = current.indexOfFirst {
                it.id == profile.id ||
                    (profile.companionId.isNotBlank() && it.companionId == profile.companionId) ||
                    (it.host == profile.host && it.port == profile.port)
            }
            val saved = if (idx >= 0) {
                profile.copy(id = current[idx].id).also { current[idx] = it }
            } else {
                profile.also { current.add(it) }
            }
            prefs[Keys.PAIRED_PCS_JSON] = encodePairedPcs(current)
            prefs[Keys.ACTIVE_PC_ID] = saved.id
        }
    }

    suspend fun setActivePc(id: String) {
        context.pcMonitorDataStore.edit { it[Keys.ACTIVE_PC_ID] = id }
    }

    suspend fun removePairedPc(id: String) {
        context.pcMonitorDataStore.edit { prefs ->
            val remaining = decodePairedPcs(prefs[Keys.PAIRED_PCS_JSON]).filterNot { it.id == id }
            prefs[Keys.PAIRED_PCS_JSON] = encodePairedPcs(remaining)
            if (prefs[Keys.ACTIVE_PC_ID] == id) {
                prefs[Keys.ACTIVE_PC_ID] = remaining.firstOrNull()?.id ?: ""
            }
        }
    }

    private fun encodePairedPcs(list: List<PairedPcProfile>): String {
        val arr = JSONArray()
        list.forEach { pc ->
            arr.put(
                JSONObject().apply {
                    put("id", pc.id)
                    put("companionId", pc.companionId)
                    put("hostname", pc.hostname)
                    put("os", pc.os)
                    put("host", pc.host)
                    put("port", pc.port)
                    put("token", pc.token)
                    put("certSha256", pc.certSha256)
                }
            )
        }
        return arr.toString()
    }

    private fun decodePairedPcs(raw: String?): List<PairedPcProfile> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val host = o.optString("host", "")
                    val token = o.optString("token", "")
                    if (host.isNotBlank() && token.isNotBlank()) {
                        add(
                            PairedPcProfile(
                                id = o.optString("id", ""),
                                companionId = o.optString("companionId", ""),
                                hostname = o.optString("hostname", host),
                                os = o.optString("os", "Windows"),
                                host = host,
                                port = o.optInt("port", 47725),
                                token = token,
                                certSha256 = o.optString("certSha256", "")
                            )
                        )
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
