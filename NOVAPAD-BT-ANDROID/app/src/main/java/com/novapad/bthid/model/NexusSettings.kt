package com.novapad.bthid.model

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.novapad.bthid.bluetooth.HidKeycodes
import com.novapad.bthid.core.bluetooth.GamepadCompatibilityMode

enum class OrientationMode(val label: String) {
    AUTO("Auto-Rotate"),
    PORTRAIT("Portrait Lock"),
    LANDSCAPE("Landscape Lock")
}

enum class ThemeMode(val label: String) {
    DARK("Dark"),
    LIGHT("Light"),
    SYSTEM("System")
}

data class MacroAction(
    val id: String,
    val name: String,
    val shortcutLabel: String,
    val modifier: Byte,
    val keyCode: Byte
)

class NexusSettings(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("nexus_prefs", Context.MODE_PRIVATE)

    // Onboarding
    var hasCompletedOnboarding by mutableStateOf(prefs.getBoolean("onboarding_done", false))

    // Mouse settings (validated ranges)
    var pointerSpeed by mutableFloatStateOf(prefs.getFloat("pointer_speed", 1.5f).coerceIn(0.5f, 3.0f))
    var pointerAcceleration by mutableStateOf(prefs.getBoolean("pointer_accel", true))
    var scrollSpeed by mutableFloatStateOf(prefs.getFloat("scroll_speed", 1.0f).coerceIn(0.5f, 3.0f))
    var tapToClick by mutableStateOf(prefs.getBoolean("tap_to_click", true))
    var naturalScrolling by mutableStateOf(prefs.getBoolean("natural_scrolling", false))
    var leftHandedMouse by mutableStateOf(prefs.getBoolean("left_handed_mouse", false))
    var dragLock by mutableStateOf(prefs.getBoolean("drag_lock", false))

    // Keyboard settings
    var mechSoundEnabled by mutableStateOf(prefs.getBoolean("mech_sound", true))
    var hapticEnabled by mutableStateOf(prefs.getBoolean("haptic_enabled", true))
    var spacebarCursorEnabled by mutableStateOf(prefs.getBoolean("spacebar_cursor_enabled", true))
    var composeAndSendMode by mutableStateOf(prefs.getBoolean("compose_send_mode", false))

    // Gamepad settings (validated ranges)
    var gamepadVibration by mutableStateOf(prefs.getBoolean("gp_vibration", true))
    var gamepadDeadzone by mutableFloatStateOf(prefs.getFloat("gp_deadzone", 0.08f).coerceIn(0.0f, 0.25f))
    var gamepadSensitivity by mutableFloatStateOf(prefs.getFloat("gp_sensitivity", 1.0f).coerceIn(0.5f, 2.0f))
    var gamepadExponential by mutableStateOf(prefs.getBoolean("gp_exponential", false))
    var gamepadPrecision by mutableStateOf(prefs.getBoolean("gp_precision", false))
    var analogTriggers by mutableStateOf(prefs.getBoolean("gp_analog_triggers", true))
    var invertRightY by mutableStateOf(prefs.getBoolean("invert_right_y", false))
    var compatibilityMode by mutableStateOf(
        GamepadCompatibilityMode.entries.getOrElse(prefs.getInt("gp_compat_mode", 1)) {
            GamepadCompatibilityMode.PC_CONTROLLER
        }
    )

    // General / Appearance
    var orientationMode by mutableStateOf(
        OrientationMode.entries.getOrElse(prefs.getInt("orientation_mode", 0)) { OrientationMode.AUTO }
    )
    var themeMode by mutableStateOf(
        ThemeMode.entries.getOrElse(prefs.getInt("theme_mode", 0)) { ThemeMode.DARK }
    )

    val macros = mutableStateListOf(
        MacroAction("copy", "Copy", "Ctrl + C", HidKeycodes.MOD_LEFT_CTRL, HidKeycodes.KEY_C),
        MacroAction("paste", "Paste", "Ctrl + V", HidKeycodes.MOD_LEFT_CTRL, HidKeycodes.KEY_V),
        MacroAction("undo", "Undo", "Ctrl + Z", HidKeycodes.MOD_LEFT_CTRL, HidKeycodes.KEY_Z),
        MacroAction("redo", "Redo", "Ctrl + Y", HidKeycodes.MOD_LEFT_CTRL, HidKeycodes.KEY_Y),
        MacroAction("alttab", "Switch App", "Alt + Tab", HidKeycodes.MOD_LEFT_ALT, HidKeycodes.KEY_TAB),
        MacroAction("wind", "Show Desktop", "Win + D", HidKeycodes.MOD_LEFT_GUI, HidKeycodes.KEY_D),
        MacroAction("taskmgr", "Task Manager", "Ctrl+Shift+Esc", (HidKeycodes.MOD_LEFT_CTRL.toInt() or HidKeycodes.MOD_LEFT_SHIFT.toInt()).toByte(), HidKeycodes.KEY_ESC),
        MacroAction("selectall", "Select All", "Ctrl + A", HidKeycodes.MOD_LEFT_CTRL, HidKeycodes.KEY_A)
    )

    fun resetMouseDefaults() {
        pointerSpeed = 1.5f
        pointerAcceleration = true
        scrollSpeed = 1.0f
        tapToClick = true
        naturalScrolling = false
        leftHandedMouse = false
        dragLock = false
        save()
    }

    fun resetGamepadDefaults() {
        gamepadVibration = true
        gamepadDeadzone = 0.08f
        gamepadSensitivity = 1.0f
        gamepadExponential = false
        gamepadPrecision = false
        analogTriggers = true
        invertRightY = false
        save()
    }

    fun save() {
        pointerSpeed = pointerSpeed.coerceIn(0.5f, 3.0f)
        scrollSpeed = scrollSpeed.coerceIn(0.5f, 3.0f)
        gamepadDeadzone = gamepadDeadzone.coerceIn(0.0f, 0.25f)
        gamepadSensitivity = gamepadSensitivity.coerceIn(0.5f, 2.0f)
        prefs.edit()
            .putBoolean("onboarding_done", hasCompletedOnboarding)
            .putFloat("pointer_speed", pointerSpeed)
            .putBoolean("pointer_accel", pointerAcceleration)
            .putFloat("scroll_speed", scrollSpeed)
            .putBoolean("tap_to_click", tapToClick)
            .putBoolean("natural_scrolling", naturalScrolling)
            .putBoolean("left_handed_mouse", leftHandedMouse)
            .putBoolean("drag_lock", dragLock)
            .putBoolean("mech_sound", mechSoundEnabled)
            .putBoolean("haptic_enabled", hapticEnabled)
            .putBoolean("spacebar_cursor_enabled", spacebarCursorEnabled)
            .putBoolean("compose_send_mode", composeAndSendMode)
            .putBoolean("gp_vibration", gamepadVibration)
            .putFloat("gp_deadzone", gamepadDeadzone)
            .putFloat("gp_sensitivity", gamepadSensitivity)
            .putBoolean("gp_exponential", gamepadExponential)
            .putBoolean("gp_precision", gamepadPrecision)
            .putBoolean("gp_analog_triggers", analogTriggers)
            .putBoolean("invert_right_y", invertRightY)
            .putInt("gp_compat_mode", compatibilityMode.ordinal)
            .putInt("orientation_mode", orientationMode.ordinal)
            .putInt("theme_mode", themeMode.ordinal)
            .apply()
    }
}
