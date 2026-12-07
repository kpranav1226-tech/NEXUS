package com.novapad.bthid.features.mouse.gestures

import com.novapad.bthid.bluetooth.HidKeycodes

enum class HostOsProfile(val label: String, val note: String) {
    WINDOWS("Windows", "Uses Windows shortcuts (Win+Tab, Win+D, Alt+Tab, Ctrl+Win+Arrows)"),
    MACOS("macOS", "Uses Cmd/Mission Control shortcuts (Cmd+Up/Down/Tab; depends on macOS Mission Control keys)"),
    LINUX("Linux", "Uses GNOME/KDE shortcuts (Super+S/D, Alt+Tab, Ctrl+Alt+Arrows; depends on DE)"),
    CUSTOM("Custom", "User-customized gesture mappings")
}

enum class GestureType(val label: String, val fingerCount: Int) {
    ONE_FINGER_TAP("1-Finger Tap", 1),
    ONE_FINGER_DOUBLE_TAP("1-Finger Double Tap", 1),
    TWO_FINGER_TAP("2-Finger Tap", 2),
    PINCH_IN("2-Finger Pinch In", 2),
    PINCH_OUT("2-Finger Pinch Out", 2),
    THREE_FINGER_TAP("3-Finger Tap", 3),
    THREE_FINGER_SWIPE_UP("3-Finger Swipe Up", 3),
    THREE_FINGER_SWIPE_DOWN("3-Finger Swipe Down", 3),
    THREE_FINGER_SWIPE_LEFT("3-Finger Swipe Left", 3),
    THREE_FINGER_SWIPE_RIGHT("3-Finger Swipe Right", 3),
    FOUR_FINGER_TAP("4-Finger Tap", 4),
    FOUR_FINGER_SWIPE_UP("4-Finger Swipe Up", 4),
    FOUR_FINGER_SWIPE_DOWN("4-Finger Swipe Down", 4),
    FOUR_FINGER_SWIPE_LEFT("4-Finger Swipe Left", 4),
    FOUR_FINGER_SWIPE_RIGHT("4-Finger Swipe Right", 4)
}

enum class GestureActionType {
    LEFT_CLICK,
    RIGHT_CLICK,
    MIDDLE_CLICK,
    DOUBLE_CLICK,
    KEY_SHORTCUT,
    NONE
}

data class GestureAction(
    val type: GestureActionType,
    val label: String,
    val modifierMask: Byte = HidKeycodes.MOD_NONE,
    val keyCode: Byte = 0x00
)

enum class GestureState {
    IDLE,
    TRACKING,
    TAP_CANDIDATE,
    SWIPE_CANDIDATE,
    PINCH_CANDIDATE,
    GESTURE_CONFIRMED,
    ACTION_EXECUTING,
    COMPLETED,
    CANCELLED
}

data class GestureSettingsData(
    val gesturesEnabled: Boolean = true,
    val hostOs: HostOsProfile = HostOsProfile.WINDOWS,
    val swipeThresholdPx: Float = 85f,
    val tapMaxDurationMs: Long = 230L,
    val pinchSensitivity: Float = 1.0f,
    val scrollSensitivity: Float = 1.0f,
    val hapticFeedback: Boolean = true,
    val mappings: Map<GestureType, GestureAction> = defaultMappingsFor(HostOsProfile.WINDOWS)
)

data class GestureDiagnosticSnapshot(
    val state: GestureState = GestureState.IDLE,
    val fingerCount: Int = 0,
    val swipeDistancePx: Float = 0f,
    val pinchScale: Float = 1.0f,
    val lastGestureLabel: String = "None",
    val lastActionLabel: String = "Idle",
    val durationMs: Long = 0L
)

private val MOD_CTRL_SHIFT: Byte = (HidKeycodes.MOD_LEFT_CTRL.toInt() or HidKeycodes.MOD_LEFT_SHIFT.toInt()).toByte()
private val MOD_ALT_SHIFT: Byte = (HidKeycodes.MOD_LEFT_ALT.toInt() or HidKeycodes.MOD_LEFT_SHIFT.toInt()).toByte()
private val MOD_CTRL_WIN: Byte = (HidKeycodes.MOD_LEFT_CTRL.toInt() or HidKeycodes.MOD_LEFT_GUI.toInt()).toByte()
private val MOD_CTRL_ALT: Byte = (HidKeycodes.MOD_LEFT_CTRL.toInt() or HidKeycodes.MOD_LEFT_ALT.toInt()).toByte()

val PRESET_GESTURE_ACTIONS: List<GestureAction> = listOf(
    GestureAction(GestureActionType.LEFT_CLICK, "Left Click"),
    GestureAction(GestureActionType.RIGHT_CLICK, "Right Click"),
    GestureAction(GestureActionType.MIDDLE_CLICK, "Middle Click"),
    GestureAction(GestureActionType.DOUBLE_CLICK, "Double Click"),
    GestureAction(GestureActionType.KEY_SHORTCUT, "Task View (Win+Tab)", HidKeycodes.MOD_LEFT_GUI, HidKeycodes.KEY_TAB),
    GestureAction(GestureActionType.KEY_SHORTCUT, "Show Desktop (Win+D)", HidKeycodes.MOD_LEFT_GUI, HidKeycodes.KEY_D),
    GestureAction(GestureActionType.KEY_SHORTCUT, "Next App (Alt+Tab)", HidKeycodes.MOD_LEFT_ALT, HidKeycodes.KEY_TAB),
    GestureAction(GestureActionType.KEY_SHORTCUT, "Prev App (Alt+Shift+Tab)", MOD_ALT_SHIFT, HidKeycodes.KEY_TAB),
    GestureAction(GestureActionType.KEY_SHORTCUT, "Prev Desktop (Ctrl+Win+Left)", MOD_CTRL_WIN, HidKeycodes.KEY_LEFT),
    GestureAction(GestureActionType.KEY_SHORTCUT, "Next Desktop (Ctrl+Win+Right)", MOD_CTRL_WIN, HidKeycodes.KEY_RIGHT),
    GestureAction(GestureActionType.KEY_SHORTCUT, "Zoom In (Ctrl + +)", HidKeycodes.MOD_LEFT_CTRL, HidKeycodes.KEY_EQUAL),
    GestureAction(GestureActionType.KEY_SHORTCUT, "Zoom Out (Ctrl + -)", HidKeycodes.MOD_LEFT_CTRL, HidKeycodes.KEY_MINUS),
    GestureAction(GestureActionType.KEY_SHORTCUT, "Action Center (Win+A)", HidKeycodes.MOD_LEFT_GUI, HidKeycodes.KEY_A),
    GestureAction(GestureActionType.NONE, "Disabled")
)

fun defaultMappingsFor(os: HostOsProfile): Map<GestureType, GestureAction> {
    val base = mutableMapOf(
        GestureType.ONE_FINGER_TAP to GestureAction(GestureActionType.LEFT_CLICK, "Left Click"),
        GestureType.ONE_FINGER_DOUBLE_TAP to GestureAction(GestureActionType.DOUBLE_CLICK, "Double Click"),
        GestureType.TWO_FINGER_TAP to GestureAction(GestureActionType.RIGHT_CLICK, "Right Click"),
        GestureType.THREE_FINGER_TAP to GestureAction(GestureActionType.MIDDLE_CLICK, "Middle Click")
    )
    when (os) {
        HostOsProfile.WINDOWS, HostOsProfile.CUSTOM -> {
            base[GestureType.PINCH_OUT] = GestureAction(GestureActionType.KEY_SHORTCUT, "Zoom In (Ctrl + +)", HidKeycodes.MOD_LEFT_CTRL, HidKeycodes.KEY_EQUAL)
            base[GestureType.PINCH_IN] = GestureAction(GestureActionType.KEY_SHORTCUT, "Zoom Out (Ctrl + -)", HidKeycodes.MOD_LEFT_CTRL, HidKeycodes.KEY_MINUS)
            base[GestureType.THREE_FINGER_SWIPE_UP] = GestureAction(GestureActionType.KEY_SHORTCUT, "Task View (Win+Tab)", HidKeycodes.MOD_LEFT_GUI, HidKeycodes.KEY_TAB)
            base[GestureType.THREE_FINGER_SWIPE_DOWN] = GestureAction(GestureActionType.KEY_SHORTCUT, "Show Desktop (Win+D)", HidKeycodes.MOD_LEFT_GUI, HidKeycodes.KEY_D)
            base[GestureType.THREE_FINGER_SWIPE_LEFT] = GestureAction(GestureActionType.KEY_SHORTCUT, "Prev App (Alt+Shift+Tab)", MOD_ALT_SHIFT, HidKeycodes.KEY_TAB)
            base[GestureType.THREE_FINGER_SWIPE_RIGHT] = GestureAction(GestureActionType.KEY_SHORTCUT, "Next App (Alt+Tab)", HidKeycodes.MOD_LEFT_ALT, HidKeycodes.KEY_TAB)
            base[GestureType.FOUR_FINGER_TAP] = GestureAction(GestureActionType.KEY_SHORTCUT, "Action Center (Win+A)", HidKeycodes.MOD_LEFT_GUI, HidKeycodes.KEY_A)
            base[GestureType.FOUR_FINGER_SWIPE_UP] = GestureAction(GestureActionType.KEY_SHORTCUT, "Task View (Win+Tab)", HidKeycodes.MOD_LEFT_GUI, HidKeycodes.KEY_TAB)
            base[GestureType.FOUR_FINGER_SWIPE_DOWN] = GestureAction(GestureActionType.KEY_SHORTCUT, "Show Desktop (Win+D)", HidKeycodes.MOD_LEFT_GUI, HidKeycodes.KEY_D)
            base[GestureType.FOUR_FINGER_SWIPE_LEFT] = GestureAction(GestureActionType.KEY_SHORTCUT, "Prev Desktop (Ctrl+Win+Left)", MOD_CTRL_WIN, HidKeycodes.KEY_LEFT)
            base[GestureType.FOUR_FINGER_SWIPE_RIGHT] = GestureAction(GestureActionType.KEY_SHORTCUT, "Next Desktop (Ctrl+Win+Right)", MOD_CTRL_WIN, HidKeycodes.KEY_RIGHT)
        }
        HostOsProfile.MACOS -> {
            base[GestureType.PINCH_OUT] = GestureAction(GestureActionType.KEY_SHORTCUT, "Zoom In (Cmd + +)", HidKeycodes.MOD_LEFT_GUI, HidKeycodes.KEY_EQUAL)
            base[GestureType.PINCH_IN] = GestureAction(GestureActionType.KEY_SHORTCUT, "Zoom Out (Cmd + -)", HidKeycodes.MOD_LEFT_GUI, HidKeycodes.KEY_MINUS)
            base[GestureType.THREE_FINGER_SWIPE_UP] = GestureAction(GestureActionType.KEY_SHORTCUT, "Mission Control (Ctrl+Up)", HidKeycodes.MOD_LEFT_CTRL, HidKeycodes.KEY_UP)
            base[GestureType.THREE_FINGER_SWIPE_DOWN] = GestureAction(GestureActionType.KEY_SHORTCUT, "App Expose (Ctrl+Down)", HidKeycodes.MOD_LEFT_CTRL, HidKeycodes.KEY_DOWN)
            base[GestureType.THREE_FINGER_SWIPE_LEFT] = GestureAction(GestureActionType.KEY_SHORTCUT, "Prev App (Cmd+Shift+Tab)", (HidKeycodes.MOD_LEFT_GUI.toInt() or HidKeycodes.MOD_LEFT_SHIFT.toInt()).toByte(), HidKeycodes.KEY_TAB)
            base[GestureType.THREE_FINGER_SWIPE_RIGHT] = GestureAction(GestureActionType.KEY_SHORTCUT, "Next App (Cmd+Tab)", HidKeycodes.MOD_LEFT_GUI, HidKeycodes.KEY_TAB)
            base[GestureType.FOUR_FINGER_TAP] = GestureAction(GestureActionType.KEY_SHORTCUT, "Spotlight (Cmd+Space)", HidKeycodes.MOD_LEFT_GUI, HidKeycodes.KEY_SPACE)
            base[GestureType.FOUR_FINGER_SWIPE_UP] = GestureAction(GestureActionType.KEY_SHORTCUT, "Mission Control (Ctrl+Up)", HidKeycodes.MOD_LEFT_CTRL, HidKeycodes.KEY_UP)
            base[GestureType.FOUR_FINGER_SWIPE_DOWN] = GestureAction(GestureActionType.KEY_SHORTCUT, "Show Desktop (F11)", HidKeycodes.MOD_NONE, HidKeycodes.KEY_F11)
            base[GestureType.FOUR_FINGER_SWIPE_LEFT] = GestureAction(GestureActionType.KEY_SHORTCUT, "Prev Space (Ctrl+Left)", HidKeycodes.MOD_LEFT_CTRL, HidKeycodes.KEY_LEFT)
            base[GestureType.FOUR_FINGER_SWIPE_RIGHT] = GestureAction(GestureActionType.KEY_SHORTCUT, "Next Space (Ctrl+Right)", HidKeycodes.MOD_LEFT_CTRL, HidKeycodes.KEY_RIGHT)
        }
        HostOsProfile.LINUX -> {
            base[GestureType.PINCH_OUT] = GestureAction(GestureActionType.KEY_SHORTCUT, "Zoom In (Ctrl + +)", HidKeycodes.MOD_LEFT_CTRL, HidKeycodes.KEY_EQUAL)
            base[GestureType.PINCH_IN] = GestureAction(GestureActionType.KEY_SHORTCUT, "Zoom Out (Ctrl + -)", HidKeycodes.MOD_LEFT_CTRL, HidKeycodes.KEY_MINUS)
            base[GestureType.THREE_FINGER_SWIPE_UP] = GestureAction(GestureActionType.KEY_SHORTCUT, "Activities (Super)", HidKeycodes.MOD_LEFT_GUI, HidKeycodes.KEY_S)
            base[GestureType.THREE_FINGER_SWIPE_DOWN] = GestureAction(GestureActionType.KEY_SHORTCUT, "Show Desktop (Super+D)", HidKeycodes.MOD_LEFT_GUI, HidKeycodes.KEY_D)
            base[GestureType.THREE_FINGER_SWIPE_LEFT] = GestureAction(GestureActionType.KEY_SHORTCUT, "Prev App (Alt+Shift+Tab)", MOD_ALT_SHIFT, HidKeycodes.KEY_TAB)
            base[GestureType.THREE_FINGER_SWIPE_RIGHT] = GestureAction(GestureActionType.KEY_SHORTCUT, "Next App (Alt+Tab)", HidKeycodes.MOD_LEFT_ALT, HidKeycodes.KEY_TAB)
            base[GestureType.FOUR_FINGER_TAP] = GestureAction(GestureActionType.KEY_SHORTCUT, "Launcher (Super+A)", HidKeycodes.MOD_LEFT_GUI, HidKeycodes.KEY_A)
            base[GestureType.FOUR_FINGER_SWIPE_UP] = GestureAction(GestureActionType.KEY_SHORTCUT, "Overview (Super+S)", HidKeycodes.MOD_LEFT_GUI, HidKeycodes.KEY_S)
            base[GestureType.FOUR_FINGER_SWIPE_DOWN] = GestureAction(GestureActionType.KEY_SHORTCUT, "Show Desktop (Super+D)", HidKeycodes.MOD_LEFT_GUI, HidKeycodes.KEY_D)
            base[GestureType.FOUR_FINGER_SWIPE_LEFT] = GestureAction(GestureActionType.KEY_SHORTCUT, "Prev Workspace (Ctrl+Alt+Left)", MOD_CTRL_ALT, HidKeycodes.KEY_LEFT)
            base[GestureType.FOUR_FINGER_SWIPE_RIGHT] = GestureAction(GestureActionType.KEY_SHORTCUT, "Next Workspace (Ctrl+Alt+Right)", MOD_CTRL_ALT, HidKeycodes.KEY_RIGHT)
        }
    }
    return base
}
