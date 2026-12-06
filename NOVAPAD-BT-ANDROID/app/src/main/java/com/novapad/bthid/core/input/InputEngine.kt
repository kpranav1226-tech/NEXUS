package com.novapad.bthid.core.input

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.pow

/**
 * Pure input math and central processing utilities for Mouse, Keyboard, and Gamepad.
 * Kept independent of Android UI/Compose for testability and low-latency execution.
 */
object InputEngine {

    /**
     * Radial dead-zone + sensitivity + optional exponential response curve + precision scaling.
     * Input: raw normalized (x, y) in [-1.0, 1.0].
     * Output: processed normalized (x, y) in [-1.0, 1.0].
     */
    fun processAnalogStick(
        rawX: Float,
        rawY: Float,
        innerDeadzone: Float = 0.08f,
        outerDeadzone: Float = 0.02f,
        sensitivity: Float = 1.0f,
        exponential: Boolean = false,
        precisionMode: Boolean = false,
        invertY: Boolean = false
    ): Pair<Float, Float> {
        val yIn = if (invertY) -rawY else rawY
        val mag = hypot(rawX.toDouble(), yIn.toDouble()).toFloat()
        if (mag <= innerDeadzone || mag == 0f) {
            return 0f to 0f
        }

        val effectiveMax = (1.0f - outerDeadzone).coerceAtLeast(innerDeadzone + 0.05f)
        val rescaled = ((mag - innerDeadzone) / (effectiveMax - innerDeadzone)).coerceIn(0f, 1f)
        val curved = if (exponential) rescaled.toDouble().pow(1.85).toFloat() else rescaled
        val scaled = (curved * sensitivity * if (precisionMode) 0.55f else 1.0f).coerceIn(0f, 1f)

        val nx = (rawX / mag) * scaled
        val ny = (yIn / mag) * scaled
        return nx.coerceIn(-1f, 1f) to ny.coerceIn(-1f, 1f)
    }

    /**
     * Converts normalized [-1.0, 1.0] axis value to unsigned 0..255 HID byte (center = 128).
     */
    fun normalizedToHidByte(value: Float): Int {
        return ((value.coerceIn(-1f, 1f) + 1f) * 127.5f).toInt().coerceIn(0, 255)
    }

    /**
     * Applies pointer speed and optional acceleration to touch delta.
     */
    fun processMouseDelta(
        delta: Float,
        speed: Float,
        accelerationEnabled: Boolean
    ): Float {
        if (!accelerationEnabled) return delta * speed
        val absD = abs(delta)
        val accelBoost = when {
            absD > 24f -> 1.55f
            absD > 10f -> 1.25f
            else -> 1.0f
        }
        return delta * speed * accelBoost
    }
}
