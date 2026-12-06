package com.novapad.bthid.features.protools

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.novapad.bthid.bluetooth.HidKeycodes
import com.novapad.bthid.model.NexusSettings
import org.json.JSONArray
import org.json.JSONObject

class ProToolsRepository(context: Context, private val settings: NexusSettings) {
    private val prefs: SharedPreferences = context.getSharedPreferences("nexus_protools", Context.MODE_PRIVATE)

    val layoutControls = mutableStateListOf<LayoutControlItem>()
    val macroSequences = mutableStateListOf<MacroSequence>()
    val calibrationProfiles = mutableStateListOf<CalibrationProfile>()

    var activeProfileId by mutableStateOf(prefs.getString("active_profile_id", "standard") ?: "standard")
    var lastDiagnosticSummary by mutableStateOf(prefs.getString("last_diag_summary", "Not run yet") ?: "Not run yet")

    val profilePresets = listOf(
        NexusProfilePreset("standard", "Standard", "Balanced mouse, keyboard & gamepad", 1.5f, 0.08f, 1.0f, false),
        NexusProfilePreset("fps", "FPS Gaming", "Fast aim & exponential precision curve", 2.0f, 0.06f, 1.35f, true),
        NexusProfilePreset("racing", "Racing", "Smooth steering & zero deadzone drift", 1.2f, 0.04f, 1.1f, false),
        NexusProfilePreset("productivity", "Productivity", "Precision cursor & Windows shortcuts", 1.3f, 0.08f, 1.0f, false),
        NexusProfilePreset("custom", "Custom", "User-calibrated Pro Tools profile", settings.pointerSpeed, settings.gamepadDeadzone, settings.gamepadSensitivity, settings.gamepadExponential)
    )

    init {
        loadLayouts()
        loadMacros()
        loadCalibrationProfiles()
    }

    fun applyProfilePreset(preset: NexusProfilePreset) {
        activeProfileId = preset.id
        settings.pointerSpeed = preset.pointerSpeed
        settings.gamepadDeadzone = preset.deadzone
        settings.gamepadSensitivity = preset.sensitivity
        settings.gamepadExponential = preset.exponential
        settings.save()
        prefs.edit().putString("active_profile_id", preset.id).apply()
    }

    fun saveDiagnosticSummary(summary: String) {
        lastDiagnosticSummary = summary
        prefs.edit().putString("last_diag_summary", summary).apply()
    }

    // ── Layout Persistence (Normalized 0..1 Coordinates) ──────────────────

    fun defaultLayoutFor(deviceType: StudioDeviceType): List<LayoutControlItem> {
        return when (deviceType) {
            StudioDeviceType.MOUSE -> listOf(
                LayoutControlItem("m_pad", "Touchpad", StudioDeviceType.MOUSE, 0.50f, 0.36f, 240f, 170f, cornerRadiusDp = 18f),
                LayoutControlItem("m_left", "Left Click", StudioDeviceType.MOUSE, 0.24f, 0.78f, 100f, 54f),
                LayoutControlItem("m_scroll", "Scroll", StudioDeviceType.MOUSE, 0.50f, 0.78f, 64f, 54f),
                LayoutControlItem("m_right", "Right Click", StudioDeviceType.MOUSE, 0.76f, 0.78f, 100f, 54f),
                LayoutControlItem("m_drag", "Drag", StudioDeviceType.MOUSE, 0.30f, 0.92f, 88f, 38f)
            )
            StudioDeviceType.KEYBOARD -> listOf(
                LayoutControlItem("k_num", "Number Row", StudioDeviceType.KEYBOARD, 0.50f, 0.18f, 290f, 38f),
                LayoutControlItem("k_qwe", "QWERTY Rows", StudioDeviceType.KEYBOARD, 0.50f, 0.45f, 290f, 98f),
                LayoutControlItem("k_mod", "Modifiers", StudioDeviceType.KEYBOARD, 0.22f, 0.78f, 110f, 40f),
                LayoutControlItem("k_space", "Spacebar", StudioDeviceType.KEYBOARD, 0.55f, 0.78f, 130f, 40f),
                LayoutControlItem("k_arr", "Arrow Keys", StudioDeviceType.KEYBOARD, 0.85f, 0.78f, 75f, 40f)
            )
            StudioDeviceType.GAMEPAD -> listOf(
                LayoutControlItem("g_l2", "L2", StudioDeviceType.GAMEPAD, 0.14f, 0.12f, 68f, 36f),
                LayoutControlItem("g_l1", "L1", StudioDeviceType.GAMEPAD, 0.14f, 0.24f, 68f, 32f),
                LayoutControlItem("g_r2", "R2", StudioDeviceType.GAMEPAD, 0.86f, 0.12f, 68f, 36f),
                LayoutControlItem("g_r1", "R1", StudioDeviceType.GAMEPAD, 0.86f, 0.24f, 68f, 32f),
                LayoutControlItem("g_tp", "Touchpad", StudioDeviceType.GAMEPAD, 0.50f, 0.20f, 110f, 50f),
                LayoutControlItem("g_share", "Create", StudioDeviceType.GAMEPAD, 0.30f, 0.20f, 58f, 28f),
                LayoutControlItem("g_opt", "Options", StudioDeviceType.GAMEPAD, 0.70f, 0.20f, 58f, 28f),
                LayoutControlItem("g_dpad", "D-Pad", StudioDeviceType.GAMEPAD, 0.20f, 0.54f, 96f, 96f, cornerRadiusDp = 48f),
                LayoutControlItem("g_face", "△ ○ ✕ □", StudioDeviceType.GAMEPAD, 0.80f, 0.54f, 102f, 102f, cornerRadiusDp = 48f),
                LayoutControlItem("g_lstick", "Left Stick", StudioDeviceType.GAMEPAD, 0.32f, 0.80f, 94f, 94f, cornerRadiusDp = 48f),
                LayoutControlItem("g_rstick", "Right Stick", StudioDeviceType.GAMEPAD, 0.68f, 0.80f, 94f, 94f, cornerRadiusDp = 48f)
            )
        }
    }

    private fun loadLayouts() {
        val raw = prefs.getString("layouts_json", null)
        if (raw.isNullOrBlank()) {
            layoutControls.clear()
            StudioDeviceType.entries.forEach { layoutControls.addAll(defaultLayoutFor(it)) }
            return
        }
        try {
            val arr = JSONArray(raw)
            layoutControls.clear()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                layoutControls.add(
                    LayoutControlItem(
                        id = o.getString("id"),
                        label = o.getString("label"),
                        deviceType = StudioDeviceType.valueOf(o.getString("deviceType")),
                        normX = o.getDouble("normX").toFloat(),
                        normY = o.getDouble("normY").toFloat(),
                        widthDp = o.getDouble("widthDp").toFloat(),
                        heightDp = o.getDouble("heightDp").toFloat(),
                        scale = o.optDouble("scale", 1.0).toFloat(),
                        opacity = o.optDouble("opacity", 1.0).toFloat(),
                        cornerRadiusDp = o.optDouble("cornerRadiusDp", 12.0).toFloat(),
                        showLabel = o.optBoolean("showLabel", true),
                        visible = o.optBoolean("visible", true),
                        locked = o.optBoolean("locked", false)
                    )
                )
            }
        } catch (_: Exception) {
            layoutControls.clear()
            StudioDeviceType.entries.forEach { layoutControls.addAll(defaultLayoutFor(it)) }
        }
    }

    fun saveLayouts(updatedList: List<LayoutControlItem>) {
        layoutControls.clear()
        layoutControls.addAll(updatedList)
        val arr = JSONArray()
        updatedList.forEach { item ->
            arr.put(JSONObject().apply {
                put("id", item.id)
                put("label", item.label)
                put("deviceType", item.deviceType.name)
                put("normX", item.normX.toDouble())
                put("normY", item.normY.toDouble())
                put("widthDp", item.widthDp.toDouble())
                put("heightDp", item.heightDp.toDouble())
                put("scale", item.scale.toDouble())
                put("opacity", item.opacity.toDouble())
                put("cornerRadiusDp", item.cornerRadiusDp.toDouble())
                put("showLabel", item.showLabel)
                put("visible", item.visible)
                put("locked", item.locked)
            })
        }
        prefs.edit().putString("layouts_json", arr.toString()).apply()
    }

    // ── Calibration Profiles ──────────────────────────────────────────────

    private fun loadCalibrationProfiles() {
        calibrationProfiles.clear()
        calibrationProfiles.addAll(
            listOf(
                CalibrationProfile("std", "Standard", 0.08f, 0.02f, 0.08f, 0.02f, 1.0f, 1.0f, ResponseCurveType.LINEAR),
                CalibrationProfile("fps", "FPS Profile", 0.06f, 0.02f, 0.05f, 0.01f, 1.25f, 1.35f, ResponseCurveType.EXPONENTIAL),
                CalibrationProfile("race", "Racing Profile", 0.04f, 0.02f, 0.10f, 0.02f, 1.15f, 1.0f, ResponseCurveType.LINEAR),
                CalibrationProfile("prec", "Precision Profile", 0.10f, 0.03f, 0.10f, 0.03f, 0.75f, 0.75f, ResponseCurveType.PRECISION)
            )
        )
    }

    // ── Macro Sequences + JSON Import/Export ──────────────────────────────

    private fun defaultMacros(): List<MacroSequence> = listOf(
        MacroSequence(
            id = "m_copy",
            name = "Copy",
            description = "Ctrl + C",
            category = MacroCategory.PRODUCTIVITY,
            deviceType = StudioDeviceType.KEYBOARD,
            steps = listOf(MacroStep.KeyPress(keyLabel = "Ctrl+C", keyCode = HidKeycodes.KEY_C, modifier = HidKeycodes.MOD_LEFT_CTRL))
        ),
        MacroSequence(
            id = "m_paste",
            name = "Paste",
            description = "Ctrl + V",
            category = MacroCategory.PRODUCTIVITY,
            deviceType = StudioDeviceType.KEYBOARD,
            steps = listOf(MacroStep.KeyPress(keyLabel = "Ctrl+V", keyCode = HidKeycodes.KEY_V, modifier = HidKeycodes.MOD_LEFT_CTRL))
        ),
        MacroSequence(
            id = "m_wind",
            name = "Show Desktop",
            description = "Win + D",
            category = MacroCategory.WINDOWS,
            deviceType = StudioDeviceType.KEYBOARD,
            steps = listOf(MacroStep.KeyPress(keyLabel = "Win+D", keyCode = HidKeycodes.KEY_D, modifier = HidKeycodes.MOD_LEFT_GUI))
        ),
        MacroSequence(
            id = "m_alttab",
            name = "Switch Window",
            description = "Alt + Tab",
            category = MacroCategory.WINDOWS,
            deviceType = StudioDeviceType.KEYBOARD,
            steps = listOf(MacroStep.KeyPress(keyLabel = "Alt+Tab", keyCode = HidKeycodes.KEY_TAB, modifier = HidKeycodes.MOD_LEFT_ALT))
        ),
        MacroSequence(
            id = "m_combo_dodge",
            name = "Quick Dodge + Strike",
            description = "Circle then Square",
            category = MacroCategory.GAMING,
            deviceType = StudioDeviceType.GAMEPAD,
            steps = listOf(
                MacroStep.GamepadButton(buttonName = "Circle (○)", buttonIndex = 2, holdMs = 60L),
                MacroStep.DelayStep(delayMs = 80L),
                MacroStep.GamepadButton(buttonName = "Square (□)", buttonIndex = 0, holdMs = 80L)
            )
        )
    )

    private fun loadMacros() {
        val raw = prefs.getString("macros_json", null)
        if (raw.isNullOrBlank()) {
            macroSequences.clear()
            macroSequences.addAll(defaultMacros())
            return
        }
        val parsed = parseMacrosJson(raw)
        macroSequences.clear()
        macroSequences.addAll(if (parsed.isEmpty()) defaultMacros() else parsed)
    }

    fun saveMacros() {
        prefs.edit().putString("macros_json", exportMacrosJson()).apply()
    }

    fun exportMacrosJson(): String {
        val arr = JSONArray()
        macroSequences.forEach { m ->
            val stepsArr = JSONArray()
            m.steps.forEach { s ->
                val so = JSONObject()
                when (s) {
                    is MacroStep.KeyPress -> {
                        so.put("type", "KEY")
                        so.put("keyLabel", s.keyLabel)
                        so.put("keyCode", s.keyCode.toInt())
                        so.put("modifier", s.modifier.toInt())
                        so.put("holdMs", s.holdMs)
                    }
                    is MacroStep.MouseClick -> {
                        so.put("type", "MOUSE")
                        so.put("buttonIndex", s.buttonIndex)
                        so.put("clickCount", s.clickCount)
                    }
                    is MacroStep.GamepadButton -> {
                        so.put("type", "GAMEPAD")
                        so.put("buttonName", s.buttonName)
                        so.put("buttonIndex", s.buttonIndex)
                        so.put("holdMs", s.holdMs)
                    }
                    is MacroStep.DelayStep -> {
                        so.put("type", "DELAY")
                        so.put("delayMs", s.delayMs)
                    }
                }
                stepsArr.put(so)
            }
            arr.put(JSONObject().apply {
                put("id", m.id)
                put("name", m.name)
                put("description", m.description)
                put("category", m.category.name)
                put("deviceType", m.deviceType.name)
                put("repeatCount", m.repeatCount)
                put("steps", stepsArr)
            })
        }
        return arr.toString(2)
    }

    fun importMacrosJson(json: String): Int {
        val parsed = parseMacrosJson(json)
        if (parsed.isEmpty()) return 0
        macroSequences.addAll(parsed)
        saveMacros()
        return parsed.size
    }

    private fun parseMacrosJson(json: String): List<MacroSequence> {
        return try {
            val arr = JSONArray(json)
            val result = mutableListOf<MacroSequence>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val stepsArr = o.getJSONArray("steps")
                val steps = mutableListOf<MacroStep>()
                for (j in 0 until stepsArr.length()) {
                    val so = stepsArr.getJSONObject(j)
                    when (so.getString("type")) {
                        "KEY" -> steps.add(
                            MacroStep.KeyPress(
                                keyLabel = so.getString("keyLabel"),
                                keyCode = so.getInt("keyCode").toByte(),
                                modifier = so.optInt("modifier", 0).toByte(),
                                holdMs = so.optLong("holdMs", 35L)
                            )
                        )
                        "MOUSE" -> steps.add(
                            MacroStep.MouseClick(
                                buttonIndex = so.getInt("buttonIndex"),
                                clickCount = so.optInt("clickCount", 1)
                            )
                        )
                        "GAMEPAD" -> steps.add(
                            MacroStep.GamepadButton(
                                buttonName = so.getString("buttonName"),
                                buttonIndex = so.getInt("buttonIndex"),
                                holdMs = so.optLong("holdMs", 60L)
                            )
                        )
                        "DELAY" -> steps.add(
                            MacroStep.DelayStep(delayMs = so.optLong("delayMs", 100L))
                        )
                    }
                }
                result.add(
                    MacroSequence(
                        id = o.optString("id", java.util.UUID.randomUUID().toString()),
                        name = o.getString("name"),
                        description = o.optString("description", ""),
                        category = MacroCategory.valueOf(o.optString("category", MacroCategory.CUSTOM.name)),
                        deviceType = StudioDeviceType.valueOf(o.optString("deviceType", StudioDeviceType.KEYBOARD.name)),
                        steps = steps,
                        repeatCount = o.optInt("repeatCount", 1).coerceIn(1, 10)
                    )
                )
            }
            result
        } catch (_: Exception) {
            emptyList()
        }
    }
}
