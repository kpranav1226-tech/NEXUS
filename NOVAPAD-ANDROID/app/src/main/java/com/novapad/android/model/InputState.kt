package com.novapad.android.model

/**
 * Data class matching the 48-byte InputState packet structure.
 * Holds all controller input values for one frame.
 */
data class InputState(
    val sequence: Int = 0,
    val timestampUs: Long = 0L,
    val controllerMode: ControllerMode = ControllerMode.GAMEPAD,

    // Buttons — bitfield decomposed for Kotlin convenience
    val buttonA: Boolean = false,
    val buttonB: Boolean = false,
    val buttonX: Boolean = false,
    val buttonY: Boolean = false,
    val buttonL1: Boolean = false,
    val buttonR1: Boolean = false,
    val buttonStart: Boolean = false,
    val buttonSelect: Boolean = false,

    val dpadUp: Boolean = false,
    val dpadDown: Boolean = false,
    val dpadLeft: Boolean = false,
    val dpadRight: Boolean = false,
    val buttonL3: Boolean = false,
    val buttonR3: Boolean = false,

    // Analog sticks (-32767 to 32767)
    val leftStickX: Short = 0,
    val leftStickY: Short = 0,
    val rightStickX: Short = 0,
    val rightStickY: Short = 0,

    // Triggers (0-255)
    val leftTrigger: Int = 0,
    val rightTrigger: Int = 0,

    // Gyroscope
    val gyroX: Short = 0,
    val gyroY: Short = 0,
    val gyroZ: Short = 0,

    // Mouse
    val mouseDeltaX: Short = 0,
    val mouseDeltaY: Short = 0,
    val mouseLeft: Boolean = false,
    val mouseRight: Boolean = false,
    val mouseMiddle: Boolean = false,
    val scrollDelta: Byte = 0
) {
    /** Pack button states into the low bitfield byte (byte 21). */
    val buttonBitfieldLow: Byte
        get() {
            var bits = 0
            if (buttonA) bits = bits or (1 shl 0)
            if (buttonB) bits = bits or (1 shl 1)
            if (buttonX) bits = bits or (1 shl 2)
            if (buttonY) bits = bits or (1 shl 3)
            if (buttonL1) bits = bits or (1 shl 4)
            if (buttonR1) bits = bits or (1 shl 5)
            if (buttonStart) bits = bits or (1 shl 6)
            if (buttonSelect) bits = bits or (1 shl 7)
            return bits.toByte()
        }

    /** Pack button states into the high bitfield byte (byte 22). */
    val buttonBitfieldHigh: Byte
        get() {
            var bits = 0
            if (dpadUp) bits = bits or (1 shl 0)
            if (dpadDown) bits = bits or (1 shl 1)
            if (dpadLeft) bits = bits or (1 shl 2)
            if (dpadRight) bits = bits or (1 shl 3)
            if (buttonL3) bits = bits or (1 shl 4)
            if (buttonR3) bits = bits or (1 shl 5)
            return bits.toByte()
        }

    /** Pack mouse buttons into a single byte (byte 44). */
    val mouseButtonsByte: Byte
        get() {
            var bits = 0
            if (mouseLeft) bits = bits or (1 shl 0)
            if (mouseRight) bits = bits or (1 shl 1)
            if (mouseMiddle) bits = bits or (1 shl 2)
            return bits.toByte()
        }

    val mouseButtonByte: Byte
        get() = mouseButtonsByte
}
