package com.novapad.bthid.features.mouse.gestures

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject

private val Context.gestureDataStore: DataStore<Preferences> by preferencesDataStore(name = "nexus_gesture_prefs")

class GestureSettingsRepository(private val context: Context) {

    private object Keys {
        val ENABLED = booleanPreferencesKey("gestures_enabled")
        val HOST_OS = stringPreferencesKey("host_os")
        val SWIPE_THRESHOLD = floatPreferencesKey("swipe_threshold")
        val TAP_DURATION = longPreferencesKey("tap_duration")
        val PINCH_SENS = floatPreferencesKey("pinch_sens")
        val SCROLL_SENS = floatPreferencesKey("scroll_sens")
        val HAPTIC = booleanPreferencesKey("gesture_haptic")
        val MAPPINGS_JSON = stringPreferencesKey("mappings_json")
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _settings = MutableStateFlow(GestureSettingsData())
    val settings: StateFlow<GestureSettingsData> = _settings.asStateFlow()

    init {
        scope.launch {
            context.gestureDataStore.data.collect { p ->
                val os = runCatching {
                    HostOsProfile.valueOf(p[Keys.HOST_OS] ?: HostOsProfile.WINDOWS.name)
                }.getOrDefault(HostOsProfile.WINDOWS)
                val defaults = defaultMappingsFor(os)
                val custom = parseMappingsJson(p[Keys.MAPPINGS_JSON], defaults)

                _settings.value = GestureSettingsData(
                    gesturesEnabled = p[Keys.ENABLED] ?: true,
                    hostOs = os,
                    swipeThresholdPx = (p[Keys.SWIPE_THRESHOLD] ?: 85f).coerceIn(40f, 180f),
                    tapMaxDurationMs = (p[Keys.TAP_DURATION] ?: 230L).coerceIn(120L, 400L),
                    pinchSensitivity = (p[Keys.PINCH_SENS] ?: 1.0f).coerceIn(0.4f, 2.2f),
                    scrollSensitivity = (p[Keys.SCROLL_SENS] ?: 1.0f).coerceIn(0.4f, 2.5f),
                    hapticFeedback = p[Keys.HAPTIC] ?: true,
                    mappings = custom
                )
            }
        }
    }

    fun updateSettings(transform: (GestureSettingsData) -> GestureSettingsData) {
        val next = transform(_settings.value)
        _settings.value = next
        scope.launch {
            context.gestureDataStore.edit { p ->
                p[Keys.ENABLED] = next.gesturesEnabled
                p[Keys.HOST_OS] = next.hostOs.name
                p[Keys.SWIPE_THRESHOLD] = next.swipeThresholdPx
                p[Keys.TAP_DURATION] = next.tapMaxDurationMs
                p[Keys.PINCH_SENS] = next.pinchSensitivity
                p[Keys.SCROLL_SENS] = next.scrollSensitivity
                p[Keys.HAPTIC] = next.hapticFeedback
                p[Keys.MAPPINGS_JSON] = encodeMappingsJson(next.mappings)
            }
        }
    }

    fun selectOsProfile(os: HostOsProfile) {
        updateSettings {
            it.copy(
                hostOs = os,
                mappings = defaultMappingsFor(os)
            )
        }
    }

    fun resetToDefault() {
        updateSettings {
            GestureSettingsData(hostOs = it.hostOs, mappings = defaultMappingsFor(it.hostOs))
        }
    }

    private fun encodeMappingsJson(map: Map<GestureType, GestureAction>): String {
        val root = JSONObject()
        map.forEach { (type, act) ->
            root.put(type.name, JSONObject().apply {
                put("type", act.type.name)
                put("label", act.label)
                put("mod", act.modifierMask.toInt())
                put("key", act.keyCode.toInt())
            })
        }
        return root.toString()
    }

    private fun parseMappingsJson(raw: String?, fallback: Map<GestureType, GestureAction>): Map<GestureType, GestureAction> {
        if (raw.isNullOrBlank()) return fallback
        return try {
            val root = JSONObject(raw)
            val result = fallback.toMutableMap()
            for (type in GestureType.entries) {
                val obj = root.optJSONObject(type.name) ?: continue
                val actType = GestureActionType.valueOf(obj.getString("type"))
                result[type] = GestureAction(
                    type = actType,
                    label = obj.optString("label", actType.name),
                    modifierMask = obj.optInt("mod", 0).toByte(),
                    keyCode = obj.optInt("key", 0).toByte()
                )
            }
            result
        } catch (_: Exception) {
            fallback
        }
    }
}
