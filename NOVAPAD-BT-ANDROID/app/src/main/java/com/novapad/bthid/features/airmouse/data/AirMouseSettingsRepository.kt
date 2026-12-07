package com.novapad.bthid.features.airmouse.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.airMouseDataStore: DataStore<Preferences> by preferencesDataStore(name = "nexus_air_mouse_prefs")

class AirMouseSettingsRepository(private val context: Context) {

    private object Keys {
        val AIR_MOUSE_ENABLED = booleanPreferencesKey("air_mouse_enabled")
        val DEFAULT_MODE = stringPreferencesKey("default_mode")
        val AUTO_RECENTER = booleanPreferencesKey("auto_recenter")
        val HAPTIC_ENABLED = booleanPreferencesKey("haptic_enabled")

        val OVERALL_SENS = floatPreferencesKey("overall_sens")
        val HORIZ_SENS = floatPreferencesKey("horiz_sens")
        val VERT_SENS = floatPreferencesKey("vert_sens")
        val TILT_SENS = floatPreferencesKey("tilt_sens")
        val GYRO_SENS = floatPreferencesKey("gyro_sens")
        val CURSOR_ACCEL = floatPreferencesKey("cursor_accel")

        val DEAD_ZONE = floatPreferencesKey("dead_zone")
        val SMOOTHING = floatPreferencesKey("smoothing")
        val DRIFT_SUPPRESSION = booleanPreferencesKey("drift_suppression")
        val MOTION_RESPONSE = floatPreferencesKey("motion_response")

        val INVERT_X = booleanPreferencesKey("invert_x")
        val INVERT_Y = booleanPreferencesKey("invert_y")
        val REVERSE_TILT = booleanPreferencesKey("reverse_tilt")
        val REVERSE_GYRO = booleanPreferencesKey("reverse_gyro")

        val SAMPLING_RATE = stringPreferencesKey("sampling_rate")
        val BATTERY_SAVER = booleanPreferencesKey("battery_saver")
        val AUTO_STOP_DISCONNECT = booleanPreferencesKey("auto_stop_disconnect")

        // Separate Tilt & Gyro calibration references
        val TILT_CALIBRATED = booleanPreferencesKey("tilt_calibrated")
        val TILT_QW = floatPreferencesKey("tilt_qw")
        val TILT_QX = floatPreferencesKey("tilt_qx")
        val TILT_QY = floatPreferencesKey("tilt_qy")
        val TILT_QZ = floatPreferencesKey("tilt_qz")

        val GYRO_CALIBRATED = booleanPreferencesKey("gyro_calibrated")
        val GYRO_BX = floatPreferencesKey("gyro_bx")
        val GYRO_BY = floatPreferencesKey("gyro_by")
        val GYRO_BZ = floatPreferencesKey("gyro_bz")
    }

    val settingsFlow: Flow<AirMouseSettingsData> = context.airMouseDataStore.data.map { p ->
        val mode = runCatching {
            AirMouseMode.valueOf(p[Keys.DEFAULT_MODE] ?: AirMouseMode.HYBRID.name)
        }.getOrDefault(AirMouseMode.HYBRID)

        val rate = runCatching {
            SamplingRatePreset.valueOf(p[Keys.SAMPLING_RATE] ?: SamplingRatePreset.BALANCED.name)
        }.getOrDefault(SamplingRatePreset.BALANCED)

        AirMouseSettingsData(
            airMouseEnabled = p[Keys.AIR_MOUSE_ENABLED] ?: true,
            defaultMode = mode,
            autoRecenterOnStart = p[Keys.AUTO_RECENTER] ?: true,
            hapticEnabled = p[Keys.HAPTIC_ENABLED] ?: true,
            overallSensitivity = p[Keys.OVERALL_SENS] ?: 1.0f,
            horizontalSensitivity = p[Keys.HORIZ_SENS] ?: 1.0f,
            verticalSensitivity = p[Keys.VERT_SENS] ?: 1.0f,
            tiltSensitivity = p[Keys.TILT_SENS] ?: 1.15f,
            gyroSensitivity = p[Keys.GYRO_SENS] ?: 1.25f,
            cursorAcceleration = p[Keys.CURSOR_ACCEL] ?: 0.35f,
            deadZone = p[Keys.DEAD_ZONE] ?: 0.04f,
            smoothingStrength = p[Keys.SMOOTHING] ?: 0.45f,
            driftSuppression = p[Keys.DRIFT_SUPPRESSION] ?: true,
            motionResponse = p[Keys.MOTION_RESPONSE] ?: 1.0f,
            invertX = p[Keys.INVERT_X] ?: false,
            invertY = p[Keys.INVERT_Y] ?: false,
            reverseTiltDirection = p[Keys.REVERSE_TILT] ?: false,
            reverseGyroDirection = p[Keys.REVERSE_GYRO] ?: false,
            samplingRate = rate,
            batterySavingMode = p[Keys.BATTERY_SAVER] ?: false,
            autoStopOnDisconnect = p[Keys.AUTO_STOP_DISCONNECT] ?: true
        )
    }

    val tiltCalibrationFlow: Flow<TiltCalibrationData> = context.airMouseDataStore.data.map { p ->
        TiltCalibrationData(
            isCalibrated = p[Keys.TILT_CALIBRATED] ?: false,
            neutralQuaternion = Quaternion(
                w = p[Keys.TILT_QW] ?: 1f,
                x = p[Keys.TILT_QX] ?: 0f,
                y = p[Keys.TILT_QY] ?: 0f,
                z = p[Keys.TILT_QZ] ?: 0f
            )
        )
    }

    val gyroCalibrationFlow: Flow<GyroCalibrationData> = context.airMouseDataStore.data.map { p ->
        GyroCalibrationData(
            isCalibrated = p[Keys.GYRO_CALIBRATED] ?: false,
            biasX = p[Keys.GYRO_BX] ?: 0f,
            biasY = p[Keys.GYRO_BY] ?: 0f,
            biasZ = p[Keys.GYRO_BZ] ?: 0f
        )
    }

    suspend fun updateSettings(transform: (AirMouseSettingsData) -> AirMouseSettingsData) {
        context.airMouseDataStore.edit { prefs ->
            val current = AirMouseSettingsData(
                airMouseEnabled = prefs[Keys.AIR_MOUSE_ENABLED] ?: true,
                defaultMode = runCatching { AirMouseMode.valueOf(prefs[Keys.DEFAULT_MODE] ?: AirMouseMode.HYBRID.name) }.getOrDefault(AirMouseMode.HYBRID),
                autoRecenterOnStart = prefs[Keys.AUTO_RECENTER] ?: true,
                hapticEnabled = prefs[Keys.HAPTIC_ENABLED] ?: true,
                overallSensitivity = prefs[Keys.OVERALL_SENS] ?: 1.0f,
                horizontalSensitivity = prefs[Keys.HORIZ_SENS] ?: 1.0f,
                verticalSensitivity = prefs[Keys.VERT_SENS] ?: 1.0f,
                tiltSensitivity = prefs[Keys.TILT_SENS] ?: 1.15f,
                gyroSensitivity = prefs[Keys.GYRO_SENS] ?: 1.25f,
                cursorAcceleration = prefs[Keys.CURSOR_ACCEL] ?: 0.35f,
                deadZone = prefs[Keys.DEAD_ZONE] ?: 0.04f,
                smoothingStrength = prefs[Keys.SMOOTHING] ?: 0.45f,
                driftSuppression = prefs[Keys.DRIFT_SUPPRESSION] ?: true,
                motionResponse = prefs[Keys.MOTION_RESPONSE] ?: 1.0f,
                invertX = prefs[Keys.INVERT_X] ?: false,
                invertY = prefs[Keys.INVERT_Y] ?: false,
                reverseTiltDirection = prefs[Keys.REVERSE_TILT] ?: false,
                reverseGyroDirection = prefs[Keys.REVERSE_GYRO] ?: false,
                samplingRate = runCatching { SamplingRatePreset.valueOf(prefs[Keys.SAMPLING_RATE] ?: SamplingRatePreset.BALANCED.name) }.getOrDefault(SamplingRatePreset.BALANCED),
                batterySavingMode = prefs[Keys.BATTERY_SAVER] ?: false,
                autoStopOnDisconnect = prefs[Keys.AUTO_STOP_DISCONNECT] ?: true
            )
            val next = transform(current)
            prefs[Keys.AIR_MOUSE_ENABLED] = next.airMouseEnabled
            prefs[Keys.DEFAULT_MODE] = next.defaultMode.name
            prefs[Keys.AUTO_RECENTER] = next.autoRecenterOnStart
            prefs[Keys.HAPTIC_ENABLED] = next.hapticEnabled
            prefs[Keys.OVERALL_SENS] = next.overallSensitivity
            prefs[Keys.HORIZ_SENS] = next.horizontalSensitivity
            prefs[Keys.VERT_SENS] = next.verticalSensitivity
            prefs[Keys.TILT_SENS] = next.tiltSensitivity
            prefs[Keys.GYRO_SENS] = next.gyroSensitivity
            prefs[Keys.CURSOR_ACCEL] = next.cursorAcceleration
            prefs[Keys.DEAD_ZONE] = next.deadZone
            prefs[Keys.SMOOTHING] = next.smoothingStrength
            prefs[Keys.DRIFT_SUPPRESSION] = next.driftSuppression
            prefs[Keys.MOTION_RESPONSE] = next.motionResponse
            prefs[Keys.INVERT_X] = next.invertX
            prefs[Keys.INVERT_Y] = next.invertY
            prefs[Keys.REVERSE_TILT] = next.reverseTiltDirection
            prefs[Keys.REVERSE_GYRO] = next.reverseGyroDirection
            prefs[Keys.SAMPLING_RATE] = next.samplingRate.name
            prefs[Keys.BATTERY_SAVER] = next.batterySavingMode
            prefs[Keys.AUTO_STOP_DISCONNECT] = next.autoStopOnDisconnect
        }
    }

    suspend fun saveTiltCalibration(calibration: TiltCalibrationData) {
        context.airMouseDataStore.edit { p ->
            p[Keys.TILT_CALIBRATED] = calibration.isCalibrated
            p[Keys.TILT_QW] = calibration.neutralQuaternion.w
            p[Keys.TILT_QX] = calibration.neutralQuaternion.x
            p[Keys.TILT_QY] = calibration.neutralQuaternion.y
            p[Keys.TILT_QZ] = calibration.neutralQuaternion.z
        }
    }

    suspend fun saveGyroCalibration(calibration: GyroCalibrationData) {
        context.airMouseDataStore.edit { p ->
            p[Keys.GYRO_CALIBRATED] = calibration.isCalibrated
            p[Keys.GYRO_BX] = calibration.biasX
            p[Keys.GYRO_BY] = calibration.biasY
            p[Keys.GYRO_BZ] = calibration.biasZ
        }
    }
}
