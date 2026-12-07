package com.novapad.bthid.features.airmouse.domain

import com.novapad.bthid.features.airmouse.data.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.sqrt

/**
 * Implements the 6-step Motion Calibration workflow:
 * 1. User holds phone comfortably
 * 2. Collects orientation & gyro samples
 * 3. Detects excessive motion (stability check)
 * 4. Computes neutral quaternion (Tilt) and angular-velocity bias (Gyro)
 * 5. Saves references separately via AirMouseSettingsRepository
 * 6. Confirms calibration status
 */
class MotionCalibrationManager(
    private val settingsRepo: AirMouseSettingsRepository
) {
    companion object {
        private const val TARGET_SAMPLES = 40
        private const val MAX_STABLE_GYRO_MAG = 0.22f // rad/s
    }

    data class CalibrationProgress(
        val state: CalibrationState = CalibrationState.IDLE,
        val progress: Float = 0f,
        val stabilityScore: Float = 1f,
        val message: String = "Hold phone in a comfortable neutral position"
    )

    private val _progress = MutableStateFlow(CalibrationProgress())
    val progress: StateFlow<CalibrationProgress> = _progress.asStateFlow()

    private val quatSamples = mutableListOf<Quaternion>()
    private val gyroSamples = mutableListOf<Triple<Float, Float, Float>>()
    private var calibratingTilt = true
    private var calibratingGyro = true

    @Synchronized
    fun beginCalibration(forTilt: Boolean = true, forGyro: Boolean = true) {
        calibratingTilt = forTilt
        calibratingGyro = forGyro
        quatSamples.clear()
        gyroSamples.clear()
        _progress.value = CalibrationProgress(
            state = CalibrationState.COLLECTING,
            progress = 0f,
            stabilityScore = 1f,
            message = "Hold still... collecting neutral samples"
        )
    }

    @Synchronized
    fun cancel() {
        quatSamples.clear()
        gyroSamples.clear()
        _progress.value = CalibrationProgress(CalibrationState.IDLE, 0f, 1f, "Calibration cancelled")
    }

    /**
     * Feeds live samples while [CalibrationState.COLLECTING] or [CalibrationState.UNSTABLE].
     * Returns completed (TiltCalibrationData?, GyroCalibrationData?) when target sample count is reached.
     */
    @Synchronized
    fun onSample(
        quat: Quaternion?,
        gyro: Triple<Float, Float, Float>?
    ): Pair<TiltCalibrationData?, GyroCalibrationData?>? {
        val currentState = _progress.value.state
        if (currentState != CalibrationState.COLLECTING && currentState != CalibrationState.UNSTABLE) {
            return null
        }

        if (gyro != null) {
            val mag = sqrt(gyro.first * gyro.first + gyro.second * gyro.second + gyro.third * gyro.third)
            if (mag > MAX_STABLE_GYRO_MAG) {
                quatSamples.clear()
                gyroSamples.clear()
                _progress.value = CalibrationProgress(
                    state = CalibrationState.UNSTABLE,
                    progress = 0f,
                    stabilityScore = (1f - (mag / 1.5f)).coerceIn(0f, 1f),
                    message = "Too much movement — hold phone steady"
                )
                return null
            }
            if (calibratingGyro) gyroSamples.add(gyro)
        }

        if (quat != null && calibratingTilt) {
            quatSamples.add(MotionFilter.normalizeQuaternion(quat))
        }

        val count = maxOf(
            if (calibratingTilt) quatSamples.size else 0,
            if (calibratingGyro) gyroSamples.size else 0
        )
        val pct = (count.toFloat() / TARGET_SAMPLES).coerceIn(0f, 1f)
        _progress.value = CalibrationProgress(
            state = CalibrationState.COLLECTING,
            progress = pct,
            stabilityScore = 1f,
            message = "Calibrating... ${(pct * 100).toInt()}%"
        )

        if (count < TARGET_SAMPLES) return null

        val now = System.currentTimeMillis()
        val tiltCal = if (calibratingTilt && quatSamples.isNotEmpty()) {
            val avg = averageQuaternions(quatSamples)
            TiltCalibrationData(isCalibrated = true, neutralQuaternion = avg, lastCalibratedAtMs = now)
        } else null

        val gyroCal = if (calibratingGyro && gyroSamples.isNotEmpty()) {
            val n = gyroSamples.size.toFloat()
            val bx = gyroSamples.sumOf { it.first.toDouble() }.toFloat() / n
            val by = gyroSamples.sumOf { it.second.toDouble() }.toFloat() / n
            val bz = gyroSamples.sumOf { it.third.toDouble() }.toFloat() / n
            GyroCalibrationData(isCalibrated = true, biasX = bx, biasY = by, biasZ = bz, lastCalibratedAtMs = now)
        } else null

        quatSamples.clear()
        gyroSamples.clear()
        _progress.value = CalibrationProgress(
            state = CalibrationState.SUCCESS,
            progress = 1f,
            stabilityScore = 1f,
            message = "Calibration complete — neutral reference saved"
        )
        return tiltCal to gyroCal
    }

    suspend fun persistCalibration(tilt: TiltCalibrationData?, gyro: GyroCalibrationData?) {
        if (tilt != null) settingsRepo.saveTiltCalibration(tilt)
        if (gyro != null) settingsRepo.saveGyroCalibration(gyro)
    }

    private fun averageQuaternions(list: List<Quaternion>): Quaternion {
        val ref = list.first()
        var w = 0f; var x = 0f; var y = 0f; var z = 0f
        for (q in list) {
            val dot = ref.w * q.w + ref.x * q.x + ref.y * q.y + ref.z * q.z
            val sign = if (dot < 0f) -1f else 1f
            w += q.w * sign
            x += q.x * sign
            y += q.y * sign
            z += q.z * sign
        }
        return MotionFilter.normalizeQuaternion(Quaternion(w, x, y, z))
    }
}
