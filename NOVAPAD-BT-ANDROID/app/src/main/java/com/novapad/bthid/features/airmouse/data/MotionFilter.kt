package com.novapad.bthid.features.airmouse.data

import android.view.Surface
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Pure-Kotlin quaternion, dead-zone, low-pass smoothing, and cursor acceleration math.
 * Independent of Android UI / Compose for deterministic unit testing and low-latency sensor execution.
 */
object MotionFilter {

    fun normalizeQuaternion(q: Quaternion): Quaternion {
        val norm = sqrt(q.w * q.w + q.x * q.x + q.y * q.y + q.z * q.z)
        if (norm < 1e-6f) return Quaternion(1f, 0f, 0f, 0f)
        return Quaternion(q.w / norm, q.x / norm, q.y / norm, q.z / norm)
    }

    fun conjugate(q: Quaternion): Quaternion = Quaternion(q.w, -q.x, -q.y, -q.z)

    fun multiply(a: Quaternion, b: Quaternion): Quaternion {
        return Quaternion(
            w = a.w * b.w - a.x * b.x - a.y * b.y - a.z * b.z,
            x = a.w * b.x + a.x * b.w + a.y * b.z - a.z * b.y,
            y = a.w * b.y - a.x * b.z + a.y * b.w + a.z * b.x,
            z = a.w * b.z + a.x * b.y - a.y * b.x + a.z * b.w
        )
    }

    /**
     * Computes relative rotation from [neutral] to [current]: q_rel = conj(neutral) * current.
     */
    fun relativeRotation(current: Quaternion, neutral: Quaternion): Quaternion {
        return normalizeQuaternion(multiply(conjugate(normalizeQuaternion(neutral)), normalizeQuaternion(current)))
    }

    /**
     * Extracts horizontal (yaw/roll) and vertical (pitch) tilt angles in radians from a relative quaternion.
     * Avoids gimbal lock for normal handheld tilt ranges.
     */
    fun extractRelativeTilt(qRel: Quaternion): Pair<Float, Float> {
        val sinrCosp = 2f * (qRel.w * qRel.x + qRel.y * qRel.z)
        val cosrCosp = 1f - 2f * (qRel.x * qRel.x + qRel.y * qRel.y)
        val pitchX = atan2(sinrCosp, cosrCosp)

        val sinp = (2f * (qRel.w * qRel.y - qRel.z * qRel.x)).coerceIn(-1f, 1f)
        val rollY = asin(sinp)

        val sinyCosp = 2f * (qRel.w * qRel.z + qRel.x * qRel.y)
        val cosyCosp = 1f - 2f * (qRel.y * qRel.y + qRel.z * qRel.z)
        val yawZ = atan2(sinyCosp, cosyCosp)

        // Combine yaw + roll gently so both wrist twist and lateral tilt map intuitively to X,
        // and pitch maps to Y.
        val horiz = -(yawZ * 0.75f - rollY * 0.55f)
        val vert = -pitchX
        return horiz to vert
    }

    /**
     * Extracts roll and pitch angles in degrees from a relative quaternion.
     * Negative roll = tilted left, positive roll = tilted right.
     */
    fun extractRollPitchDegrees(qRel: Quaternion): Pair<Float, Float> {
        val sinrCosp = 2f * (qRel.w * qRel.x + qRel.y * qRel.z)
        val cosrCosp = 1f - 2f * (qRel.x * qRel.x + qRel.y * qRel.y)
        val pitchRad = atan2(sinrCosp, cosrCosp)

        val sinp = (2f * (qRel.w * qRel.y - qRel.z * qRel.x)).coerceIn(-1f, 1f)
        val rollRad = asin(sinp)

        val radToDeg = 57.29578f
        return (rollRad * radToDeg) to (pitchRad * radToDeg)
    }

    /**
     * Converts effective DPI (400..3200, baseline 1200) into a cursor speed multiplier.
     */
    fun dpiMultiplier(dpi: Int): Float = (dpi.coerceIn(400, 3200) / 1200f)

    /**
     * Remaps sensor X/Y axes according to Android display rotation (portrait/landscape).
     */
    fun remapForDisplayRotation(x: Float, y: Float, displayRotation: Int): Pair<Float, Float> {
        return when (displayRotation) {
            Surface.ROTATION_90 -> -y to x
            Surface.ROTATION_180 -> -x to -y
            Surface.ROTATION_270 -> y to -x
            else -> x to y
        }
    }

    /**
     * Applies a radial dead-zone with smooth rescaling so stationary phones settle cleanly to zero.
     */
    fun applyDeadZone(x: Float, y: Float, deadZone: Float): Pair<Float, Float> {
        val mag = hypot(x, y)
        if (mag <= deadZone || mag < 1e-6f) return 0f to 0f
        val rescaled = ((mag - deadZone) / (1f - deadZone).coerceAtLeast(0.05f)).coerceAtLeast(0f)
        return (x / mag) * rescaled to (y / mag) * rescaled
    }

    /**
     * Exponential low-pass smoothing filter.
     * [smoothingStrength] in 0.0 (no smoothing) .. 0.90 (heavy smoothing).
     */
    fun lowPass(previous: Float, current: Float, smoothingStrength: Float): Float {
        val alpha = (1f - smoothingStrength.coerceIn(0f, 0.90f)).coerceIn(0.10f, 1.0f)
        return previous + alpha * (current - previous)
    }

    /**
     * Adaptive motion stabilization: filters small hand tremor strongly while allowing
     * fast intentional rotations to pass with minimal latency.
     */
    fun stabilizeMotion(previous: Float, current: Float, stabilization: Float): Float {
        val stab = stabilization.coerceIn(0f, 0.85f)
        if (stab <= 0.01f) return current
        val delta = abs(current - previous)
        // High delta -> lower effective smoothing so fast swings stay snappy
        val adaptive = (stab * (1f - (delta / 18f).coerceIn(0f, 0.75f))).coerceIn(0f, 0.85f)
        return previous + (1f - adaptive) * (current - previous)
    }

    /**
     * Applies sensitivity, non-linear acceleration, and hard output clamping.
     */
    fun applySensitivityAndAcceleration(
        value: Float,
        sensitivity: Float,
        acceleration: Float,
        maxStep: Float = 85f
    ): Float {
        val absV = abs(value)
        if (absV < 1e-6f) return 0f
        val accelFactor = 1f + acceleration.coerceIn(0f, 1.5f) * absV.pow(0.85f)
        val scaled = value * sensitivity * accelFactor
        return scaled.coerceIn(-maxStep, maxStep)
    }
}
