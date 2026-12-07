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
        val DPI = intPreferencesKey("effective_dpi")
        val HORIZ_SENS = floatPreferencesKey("horiz_sens")
        val VERT_SENS = floatPreferencesKey("vert_sens")
        val TILT_SENS = floatPreferencesKey("tilt_sens")
        val GYRO_SENS = floatPreferencesKey("gyro_sens")
        val CURSOR_ACCEL = floatPreferencesKey("cursor_accel")

        val DEAD_ZONE = floatPreferencesKey("dead_zone")
        val SMOOTHING = floatPreferencesKey("smoothing")
        val MOTION_STAB = floatPreferencesKey("motion_stab")
        val SMART_ACCEL = booleanPreferencesKey("smart_accel")
        val DRIFT_SUPPRESSION = booleanPreferencesKey("drift_suppression")
        val MOTION_RESPONSE = floatPreferencesKey("motion_response")
        val PRECISION_SCALE = floatPreferencesKey("precision_scale")
        val DRAG_LOCK_TIMEOUT = intPreferencesKey("drag_lock_timeout")
        val SCROLL_SENS = floatPreferencesKey("scroll_sens")
        val NATURAL_SCROLL = booleanPreferencesKey("natural_scroll")
        val ACTIVE_PROFILE = stringPreferencesKey("active_profile")
        val PRESENTATION_MODE = booleanPreferencesKey("presentation_mode")

        val INVERT_X = booleanPreferencesKey("invert_x")
        val INVERT_Y = booleanPreferencesKey("invert_y")
        val REVERSE_TILT = booleanPreferencesKey("reverse_tilt")
        val REVERSE_GYRO = booleanPreferencesKey("reverse_gyro")

        val SAMPLING_RATE = stringPreferencesKey("sampling_rate")
        val BATTERY_SAVER = booleanPreferencesKey("battery_saver")
        val AUTO_STOP_DISCONNECT = booleanPreferencesKey("auto_stop_disconnect")
        val COMPANION_HOST = stringPreferencesKey("companion_host")
        val COMPANION_PORT = intPreferencesKey("companion_port")
        val COMPANION_TOKEN = stringPreferencesKey("companion_token")
        val VOL_BTN_ENABLED = booleanPreferencesKey("vol_btn_enabled")
        val VOL_UP_ACTION = stringPreferencesKey("vol_up_action")
        val VOL_DOWN_ACTION = stringPreferencesKey("vol_down_action")
        val VOL_RESTORE_NORMAL = booleanPreferencesKey("vol_restore_normal")
        val VOL_HOLD_DRAG = booleanPreferencesKey("vol_hold_drag")
        val VOL_HAPTIC = booleanPreferencesKey("vol_haptic")

        val TILT_CLICK_ENABLED = booleanPreferencesKey("tilt_click_enabled")
        val LEFT_TILT_DEG = floatPreferencesKey("left_tilt_deg")
        val RIGHT_TILT_DEG = floatPreferencesKey("right_tilt_deg")
        val NEUTRAL_REARM_DEG = floatPreferencesKey("neutral_rearm_deg")
        val TILT_HOLD_MS = longPreferencesKey("tilt_hold_ms")
        val LEFT_TILT_ACTION = stringPreferencesKey("left_tilt_action")
        val RIGHT_TILT_ACTION = stringPreferencesKey("right_tilt_action")
        val TILT_CLICK_HAPTIC = booleanPreferencesKey("tilt_click_haptic")
        val SCREEN_LOCK_ENABLED = booleanPreferencesKey("screen_lock_enabled")
        val AUTO_STOP_INACTIVITY_SEC = intPreferencesKey("auto_stop_inactivity_sec")

        // Separate Tilt & Gyro calibration references
        val TILT_CALIBRATED = booleanPreferencesKey("tilt_calibrated")
        val TILT_QW = floatPreferencesKey("tilt_qw")
        val TILT_QX = floatPreferencesKey("tilt_qx")
        val TILT_QY = floatPreferencesKey("tilt_qy")
        val TILT_QZ = floatPreferencesKey("tilt_qz")
        val TILT_CAL_TIME = longPreferencesKey("tilt_cal_time")

        val GYRO_CALIBRATED = booleanPreferencesKey("gyro_calibrated")
        val GYRO_BX = floatPreferencesKey("gyro_bx")
        val GYRO_BY = floatPreferencesKey("gyro_by")
        val GYRO_BZ = floatPreferencesKey("gyro_bz")
        val GYRO_CAL_TIME = longPreferencesKey("gyro_cal_time")
    }

    val settingsFlow: Flow<AirMouseSettingsData> = context.airMouseDataStore.data.map { p ->
        val mode = runCatching {
            AirMouseMode.valueOf(p[Keys.DEFAULT_MODE] ?: AirMouseMode.GYRO.name)
        }.getOrDefault(AirMouseMode.GYRO)

        val rate = runCatching {
            SamplingRatePreset.valueOf(p[Keys.SAMPLING_RATE] ?: SamplingRatePreset.BALANCED.name)
        }.getOrDefault(SamplingRatePreset.BALANCED)

        val leftAction = runCatching {
            TiltClickAction.valueOf(p[Keys.LEFT_TILT_ACTION] ?: TiltClickAction.LEFT_CLICK.name)
        }.getOrDefault(TiltClickAction.LEFT_CLICK)

        val rightAction = runCatching {
            TiltClickAction.valueOf(p[Keys.RIGHT_TILT_ACTION] ?: TiltClickAction.RIGHT_CLICK.name)
        }.getOrDefault(TiltClickAction.RIGHT_CLICK)

        AirMouseSettingsData(
            airMouseEnabled = p[Keys.AIR_MOUSE_ENABLED] ?: true,
            defaultMode = mode,
            autoRecenterOnStart = p[Keys.AUTO_RECENTER] ?: true,
            hapticEnabled = p[Keys.HAPTIC_ENABLED] ?: true,
            dpi = (p[Keys.DPI] ?: 1200).coerceIn(400, 3200),
            overallSensitivity = p[Keys.OVERALL_SENS] ?: 1.0f,
            horizontalSensitivity = p[Keys.HORIZ_SENS] ?: 1.0f,
            verticalSensitivity = p[Keys.VERT_SENS] ?: 1.0f,
            tiltSensitivity = p[Keys.TILT_SENS] ?: 1.15f,
            gyroSensitivity = p[Keys.GYRO_SENS] ?: 1.25f,
            cursorAcceleration = p[Keys.CURSOR_ACCEL] ?: 0.35f,
            tiltClickEnabled = p[Keys.TILT_CLICK_ENABLED] ?: true,
            leftTiltThresholdDeg = p[Keys.LEFT_TILT_DEG] ?: 70f,
            rightTiltThresholdDeg = p[Keys.RIGHT_TILT_DEG] ?: 70f,
            neutralRearmDeg = p[Keys.NEUTRAL_REARM_DEG] ?: 15f,
            tiltHoldDurationMs = p[Keys.TILT_HOLD_MS] ?: 240L,
            leftTiltAction = leftAction,
            rightTiltAction = rightAction,
            tiltClickHaptic = p[Keys.TILT_CLICK_HAPTIC] ?: true,
            screenLockEnabled = p[Keys.SCREEN_LOCK_ENABLED] ?: false,
            autoStopInactivitySec = p[Keys.AUTO_STOP_INACTIVITY_SEC] ?: 0,
            deadZone = p[Keys.DEAD_ZONE] ?: 0.04f,
            smoothingStrength = p[Keys.SMOOTHING] ?: 0.45f,
            motionStabilization = (p[Keys.MOTION_STAB] ?: 0.35f).coerceIn(0f, 0.8f),
            smartAccelerationEnabled = p[Keys.SMART_ACCEL] ?: true,
            driftSuppression = p[Keys.DRIFT_SUPPRESSION] ?: true,
            motionResponse = p[Keys.MOTION_RESPONSE] ?: 1.0f,
            precisionModeScale = (p[Keys.PRECISION_SCALE] ?: 0.35f).coerceIn(0.15f, 0.75f),
            dragLockTimeoutSec = (p[Keys.DRAG_LOCK_TIMEOUT] ?: 15).coerceIn(5, 60),
            scrollSensitivity = (p[Keys.SCROLL_SENS] ?: 1.0f).coerceIn(0.4f, 2.5f),
            naturalScrolling = p[Keys.NATURAL_SCROLL] ?: false,
            activeProfile = runCatching { AirMouseProfileId.valueOf(p[Keys.ACTIVE_PROFILE] ?: AirMouseProfileId.PRODUCTIVITY.name) }.getOrDefault(AirMouseProfileId.PRODUCTIVITY),
            presentationModeEnabled = p[Keys.PRESENTATION_MODE] ?: false,
            invertX = p[Keys.INVERT_X] ?: false,
            invertY = p[Keys.INVERT_Y] ?: false,
            reverseTiltDirection = p[Keys.REVERSE_TILT] ?: false,
            reverseGyroDirection = p[Keys.REVERSE_GYRO] ?: false,
            samplingRate = rate,
            batterySavingMode = p[Keys.BATTERY_SAVER] ?: false,
            autoStopOnDisconnect = p[Keys.AUTO_STOP_DISCONNECT] ?: true,
            companionHost = p[Keys.COMPANION_HOST] ?: "",
            companionPort = (p[Keys.COMPANION_PORT] ?: 51724).coerceIn(1024, 65535),
            companionToken = p[Keys.COMPANION_TOKEN] ?: "",
            volumeButtonsEnabled = p[Keys.VOL_BTN_ENABLED] ?: true,
            volumeUpAction = runCatching { VolumeButtonAction.valueOf(p[Keys.VOL_UP_ACTION] ?: VolumeButtonAction.LEFT_CLICK.name) }.getOrDefault(VolumeButtonAction.LEFT_CLICK),
            volumeDownAction = runCatching { VolumeButtonAction.valueOf(p[Keys.VOL_DOWN_ACTION] ?: VolumeButtonAction.RIGHT_CLICK.name) }.getOrDefault(VolumeButtonAction.RIGHT_CLICK),
            restoreNormalVolume = p[Keys.VOL_RESTORE_NORMAL] ?: false,
            volumeHoldToDrag = p[Keys.VOL_HOLD_DRAG] ?: false,
            volumeHapticFeedback = p[Keys.VOL_HAPTIC] ?: true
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
            ),
            lastCalibratedAtMs = p[Keys.TILT_CAL_TIME] ?: 0L
        )
    }

    val gyroCalibrationFlow: Flow<GyroCalibrationData> = context.airMouseDataStore.data.map { p ->
        GyroCalibrationData(
            isCalibrated = p[Keys.GYRO_CALIBRATED] ?: false,
            biasX = p[Keys.GYRO_BX] ?: 0f,
            biasY = p[Keys.GYRO_BY] ?: 0f,
            biasZ = p[Keys.GYRO_BZ] ?: 0f,
            lastCalibratedAtMs = p[Keys.GYRO_CAL_TIME] ?: 0L
        )
    }

    suspend fun updateSettings(transform: (AirMouseSettingsData) -> AirMouseSettingsData) {
        context.airMouseDataStore.edit { prefs ->
            val current = AirMouseSettingsData(
                airMouseEnabled = prefs[Keys.AIR_MOUSE_ENABLED] ?: true,
                defaultMode = runCatching { AirMouseMode.valueOf(prefs[Keys.DEFAULT_MODE] ?: AirMouseMode.GYRO.name) }.getOrDefault(AirMouseMode.GYRO),
                autoRecenterOnStart = prefs[Keys.AUTO_RECENTER] ?: true,
                hapticEnabled = prefs[Keys.HAPTIC_ENABLED] ?: true,
                dpi = (prefs[Keys.DPI] ?: 1200).coerceIn(400, 3200),
                overallSensitivity = prefs[Keys.OVERALL_SENS] ?: 1.0f,
                horizontalSensitivity = prefs[Keys.HORIZ_SENS] ?: 1.0f,
                verticalSensitivity = prefs[Keys.VERT_SENS] ?: 1.0f,
                tiltSensitivity = prefs[Keys.TILT_SENS] ?: 1.15f,
                gyroSensitivity = prefs[Keys.GYRO_SENS] ?: 1.25f,
                cursorAcceleration = prefs[Keys.CURSOR_ACCEL] ?: 0.35f,
                tiltClickEnabled = prefs[Keys.TILT_CLICK_ENABLED] ?: true,
                leftTiltThresholdDeg = prefs[Keys.LEFT_TILT_DEG] ?: 70f,
                rightTiltThresholdDeg = prefs[Keys.RIGHT_TILT_DEG] ?: 70f,
                neutralRearmDeg = prefs[Keys.NEUTRAL_REARM_DEG] ?: 15f,
                tiltHoldDurationMs = prefs[Keys.TILT_HOLD_MS] ?: 240L,
                leftTiltAction = runCatching { TiltClickAction.valueOf(prefs[Keys.LEFT_TILT_ACTION] ?: TiltClickAction.LEFT_CLICK.name) }.getOrDefault(TiltClickAction.LEFT_CLICK),
                rightTiltAction = runCatching { TiltClickAction.valueOf(prefs[Keys.RIGHT_TILT_ACTION] ?: TiltClickAction.RIGHT_CLICK.name) }.getOrDefault(TiltClickAction.RIGHT_CLICK),
                tiltClickHaptic = prefs[Keys.TILT_CLICK_HAPTIC] ?: true,
                screenLockEnabled = prefs[Keys.SCREEN_LOCK_ENABLED] ?: false,
                autoStopInactivitySec = prefs[Keys.AUTO_STOP_INACTIVITY_SEC] ?: 0,
                deadZone = prefs[Keys.DEAD_ZONE] ?: 0.04f,
                smoothingStrength = prefs[Keys.SMOOTHING] ?: 0.45f,
                motionStabilization = (prefs[Keys.MOTION_STAB] ?: 0.35f).coerceIn(0f, 0.8f),
                smartAccelerationEnabled = prefs[Keys.SMART_ACCEL] ?: true,
                driftSuppression = prefs[Keys.DRIFT_SUPPRESSION] ?: true,
                motionResponse = prefs[Keys.MOTION_RESPONSE] ?: 1.0f,
                precisionModeScale = (prefs[Keys.PRECISION_SCALE] ?: 0.35f).coerceIn(0.15f, 0.75f),
                dragLockTimeoutSec = (prefs[Keys.DRAG_LOCK_TIMEOUT] ?: 15).coerceIn(5, 60),
                scrollSensitivity = (prefs[Keys.SCROLL_SENS] ?: 1.0f).coerceIn(0.4f, 2.5f),
                naturalScrolling = prefs[Keys.NATURAL_SCROLL] ?: false,
                activeProfile = runCatching { AirMouseProfileId.valueOf(prefs[Keys.ACTIVE_PROFILE] ?: AirMouseProfileId.PRODUCTIVITY.name) }.getOrDefault(AirMouseProfileId.PRODUCTIVITY),
                presentationModeEnabled = prefs[Keys.PRESENTATION_MODE] ?: false,
                invertX = prefs[Keys.INVERT_X] ?: false,
                invertY = prefs[Keys.INVERT_Y] ?: false,
                reverseTiltDirection = prefs[Keys.REVERSE_TILT] ?: false,
                reverseGyroDirection = prefs[Keys.REVERSE_GYRO] ?: false,
                samplingRate = runCatching { SamplingRatePreset.valueOf(prefs[Keys.SAMPLING_RATE] ?: SamplingRatePreset.BALANCED.name) }.getOrDefault(SamplingRatePreset.BALANCED),
                batterySavingMode = prefs[Keys.BATTERY_SAVER] ?: false,
                autoStopOnDisconnect = prefs[Keys.AUTO_STOP_DISCONNECT] ?: true,
                companionHost = prefs[Keys.COMPANION_HOST] ?: "",
                companionPort = (prefs[Keys.COMPANION_PORT] ?: 51724).coerceIn(1024, 65535),
                companionToken = prefs[Keys.COMPANION_TOKEN] ?: "",
                volumeButtonsEnabled = prefs[Keys.VOL_BTN_ENABLED] ?: true,
                volumeUpAction = runCatching { VolumeButtonAction.valueOf(prefs[Keys.VOL_UP_ACTION] ?: VolumeButtonAction.LEFT_CLICK.name) }.getOrDefault(VolumeButtonAction.LEFT_CLICK),
                volumeDownAction = runCatching { VolumeButtonAction.valueOf(prefs[Keys.VOL_DOWN_ACTION] ?: VolumeButtonAction.RIGHT_CLICK.name) }.getOrDefault(VolumeButtonAction.RIGHT_CLICK),
                restoreNormalVolume = prefs[Keys.VOL_RESTORE_NORMAL] ?: false,
                volumeHoldToDrag = prefs[Keys.VOL_HOLD_DRAG] ?: false,
                volumeHapticFeedback = prefs[Keys.VOL_HAPTIC] ?: true
            )
            val next = transform(current)
            prefs[Keys.AIR_MOUSE_ENABLED] = next.airMouseEnabled
            prefs[Keys.DEFAULT_MODE] = next.defaultMode.name
            prefs[Keys.AUTO_RECENTER] = next.autoRecenterOnStart
            prefs[Keys.HAPTIC_ENABLED] = next.hapticEnabled
            prefs[Keys.DPI] = next.dpi.coerceIn(400, 3200)
            prefs[Keys.OVERALL_SENS] = next.overallSensitivity
            prefs[Keys.HORIZ_SENS] = next.horizontalSensitivity
            prefs[Keys.VERT_SENS] = next.verticalSensitivity
            prefs[Keys.TILT_SENS] = next.tiltSensitivity
            prefs[Keys.GYRO_SENS] = next.gyroSensitivity
            prefs[Keys.CURSOR_ACCEL] = next.cursorAcceleration
            prefs[Keys.TILT_CLICK_ENABLED] = next.tiltClickEnabled
            prefs[Keys.LEFT_TILT_DEG] = next.leftTiltThresholdDeg
            prefs[Keys.RIGHT_TILT_DEG] = next.rightTiltThresholdDeg
            prefs[Keys.NEUTRAL_REARM_DEG] = next.neutralRearmDeg
            prefs[Keys.TILT_HOLD_MS] = next.tiltHoldDurationMs
            prefs[Keys.LEFT_TILT_ACTION] = next.leftTiltAction.name
            prefs[Keys.RIGHT_TILT_ACTION] = next.rightTiltAction.name
            prefs[Keys.TILT_CLICK_HAPTIC] = next.tiltClickHaptic
            prefs[Keys.SCREEN_LOCK_ENABLED] = next.screenLockEnabled
            prefs[Keys.AUTO_STOP_INACTIVITY_SEC] = next.autoStopInactivitySec
            prefs[Keys.DEAD_ZONE] = next.deadZone
            prefs[Keys.SMOOTHING] = next.smoothingStrength
            prefs[Keys.MOTION_STAB] = next.motionStabilization
            prefs[Keys.SMART_ACCEL] = next.smartAccelerationEnabled
            prefs[Keys.DRIFT_SUPPRESSION] = next.driftSuppression
            prefs[Keys.MOTION_RESPONSE] = next.motionResponse
            prefs[Keys.PRECISION_SCALE] = next.precisionModeScale
            prefs[Keys.DRAG_LOCK_TIMEOUT] = next.dragLockTimeoutSec
            prefs[Keys.SCROLL_SENS] = next.scrollSensitivity
            prefs[Keys.NATURAL_SCROLL] = next.naturalScrolling
            prefs[Keys.ACTIVE_PROFILE] = next.activeProfile.name
            prefs[Keys.PRESENTATION_MODE] = next.presentationModeEnabled
            prefs[Keys.INVERT_X] = next.invertX
            prefs[Keys.INVERT_Y] = next.invertY
            prefs[Keys.REVERSE_TILT] = next.reverseTiltDirection
            prefs[Keys.REVERSE_GYRO] = next.reverseGyroDirection
            prefs[Keys.SAMPLING_RATE] = next.samplingRate.name
            prefs[Keys.BATTERY_SAVER] = next.batterySavingMode
            prefs[Keys.AUTO_STOP_DISCONNECT] = next.autoStopOnDisconnect
            prefs[Keys.COMPANION_HOST] = next.companionHost.trim()
            prefs[Keys.COMPANION_PORT] = next.companionPort.coerceIn(1024, 65535)
            prefs[Keys.COMPANION_TOKEN] = next.companionToken.trim()
            prefs[Keys.VOL_BTN_ENABLED] = next.volumeButtonsEnabled
            prefs[Keys.VOL_UP_ACTION] = next.volumeUpAction.name
            prefs[Keys.VOL_DOWN_ACTION] = next.volumeDownAction.name
            prefs[Keys.VOL_RESTORE_NORMAL] = next.restoreNormalVolume
            prefs[Keys.VOL_HOLD_DRAG] = next.volumeHoldToDrag
            prefs[Keys.VOL_HAPTIC] = next.volumeHapticFeedback
        }
    }

    suspend fun saveTiltCalibration(calibration: TiltCalibrationData) {
        context.airMouseDataStore.edit { p ->
            p[Keys.TILT_CALIBRATED] = calibration.isCalibrated
            p[Keys.TILT_QW] = calibration.neutralQuaternion.w
            p[Keys.TILT_QX] = calibration.neutralQuaternion.x
            p[Keys.TILT_QY] = calibration.neutralQuaternion.y
            p[Keys.TILT_QZ] = calibration.neutralQuaternion.z
            p[Keys.TILT_CAL_TIME] = calibration.lastCalibratedAtMs
        }
    }

    suspend fun saveGyroCalibration(calibration: GyroCalibrationData) {
        context.airMouseDataStore.edit { p ->
            p[Keys.GYRO_CALIBRATED] = calibration.isCalibrated
            p[Keys.GYRO_BX] = calibration.biasX
            p[Keys.GYRO_BY] = calibration.biasY
            p[Keys.GYRO_BZ] = calibration.biasZ
            p[Keys.GYRO_CAL_TIME] = calibration.lastCalibratedAtMs
        }
    }
}
