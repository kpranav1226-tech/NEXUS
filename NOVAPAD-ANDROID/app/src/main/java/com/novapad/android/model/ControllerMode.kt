package com.novapad.android.model

/**
 * Controller mode enum matching the protocol spec byte values.
 */
enum class ControllerMode(val value: Byte, val displayName: String, val icon: String) {
    GAMEPAD(0x00, "Gamepad", "🎮"),
    RACING(0x01, "Racing", "🏎️"),
    KEYBOARD_MOUSE(0x02, "Keyboard+Mouse", "⌨️"),
    CUSTOM(0x03, "Custom", "⚙️");

    companion object {
        fun fromByte(value: Byte): ControllerMode {
            return entries.firstOrNull { it.value == value } ?: GAMEPAD
        }
    }
}
