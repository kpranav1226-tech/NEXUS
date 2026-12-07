package com.novapad.bthid.features.airmouse.data

enum class AirMouseMode(
    val title: String,
    val description: String
) {
    GYRO(
        title = "Gyroscope Air Mouse",
        description = "Rotate phone in air to move cursor smoothly"
    )
}

enum class VolumeButtonAction(val label: String, val mouseButtonIndex: Int?) {
    LEFT_CLICK("Left Click", 0),
    RIGHT_CLICK("Right Click", 1),
    MIDDLE_CLICK("Middle Click", 2),
    SCROLL_UP("Scroll Up", null),
    SCROLL_DOWN("Scroll Down", null),
    NEXT_SLIDE("Next Slide", null),
    PREV_SLIDE("Prev Slide", null),
    NONE("No Action", null)
}

enum class AirMouseProfileId(val title: String) {
    PRODUCTIVITY("Productivity"),
    PRECISION("Precision"),
    GAMING("Gaming"),
    PRESENTATION("Presentation"),
    CUSTOM("Custom")
}

enum class SamplingRatePreset(val label: String, val delayUs: Int) {
    BATTERY_SAVER("Battery Saver (33Hz)", 30_000),
    BALANCED("Balanced (60Hz)", 16_666),
    GAMING("High Precision (120Hz)", 8_333)
}

enum class AirMouseRunState {
    STOPPED,
    RUNNING,
    PAUSED
}

enum class CalibrationState {
    IDLE,
    COLLECTING,
    UNSTABLE,
    SUCCESS,
    FAILED
}

enum class TiltClickAction(val label: String, val mouseButtonIndex: Int?) {
    LEFT_CLICK("Left Click", 0),
    RIGHT_CLICK("Right Click", 1),
    MIDDLE_CLICK("Middle Click", 2),
    NONE("Disabled", null)
}

enum class TiltGestureState {
    NEUTRAL,
    LEFT_CANDIDATE,
    RIGHT_CANDIDATE,
    CONFIRMED,
    CLICK_DOWN,
    CLICK_UP,
    WAIT_FOR_NEUTRAL
}

enum class DpiPreset(val dpi: Int, val label: String) {
    VERY_SLOW(400, "Very Slow"),
    SLOW(800, "Slow"),
    NORMAL(1200, "Normal"),
    FAST(1600, "Fast"),
    VERY_FAST(2400, "Very Fast"),
    MAX(3200, "Maximum")
}

data class Quaternion(
    val w: Float = 1f,
    val x: Float = 0f,
    val y: Float = 0f,
    val z: Float = 0f
)

data class TiltCalibrationData(
    val isCalibrated: Boolean = false,
    val neutralQuaternion: Quaternion = Quaternion(),
    val lastCalibratedAtMs: Long = 0L
)

data class GyroCalibrationData(
    val isCalibrated: Boolean = false,
    val biasX: Float = 0f,
    val biasY: Float = 0f,
    val biasZ: Float = 0f,
    val lastCalibratedAtMs: Long = 0L
)

data class AirMouseSettingsData(
    // General
    val airMouseEnabled: Boolean = true,
    val defaultMode: AirMouseMode = AirMouseMode.GYRO,
    val autoRecenterOnStart: Boolean = true,
    val hapticEnabled: Boolean = true,

    // Effective DPI & Sensitivity
    val dpi: Int = 1200,
    val overallSensitivity: Float = 1.0f,
    val horizontalSensitivity: Float = 1.0f,
    val verticalSensitivity: Float = 1.0f,
    val tiltSensitivity: Float = 1.15f,
    val gyroSensitivity: Float = 1.25f,
    val cursorAcceleration: Float = 0.35f,

    // Tilt-to-Click Gesture System
    val tiltClickEnabled: Boolean = true,
    val leftTiltThresholdDeg: Float = 70f,
    val rightTiltThresholdDeg: Float = 70f,
    val neutralRearmDeg: Float = 15f,
    val tiltHoldDurationMs: Long = 240L,
    val leftTiltAction: TiltClickAction = TiltClickAction.LEFT_CLICK,
    val rightTiltAction: TiltClickAction = TiltClickAction.RIGHT_CLICK,
    val tiltClickHaptic: Boolean = true,

    // Screen Lock / Touch Guard & Safety
    val screenLockEnabled: Boolean = false,
    val autoStopInactivitySec: Int = 0, // 0 = Off

    // Motion Filtering & Stabilization
    val deadZone: Float = 0.04f,
    val smoothingStrength: Float = 0.45f,
    val motionStabilization: Float = 0.35f,
    val smartAccelerationEnabled: Boolean = true,
    val driftSuppression: Boolean = true,
    val motionResponse: Float = 1.0f,

    // Precision Mode & Drag Lock & Scroll
    val precisionModeScale: Float = 0.35f,
    val dragLockTimeoutSec: Int = 15,
    val scrollSensitivity: Float = 1.0f,
    val naturalScrolling: Boolean = false,

    // Profiles & Presentation Mode
    val activeProfile: AirMouseProfileId = AirMouseProfileId.PRODUCTIVITY,
    val presentationModeEnabled: Boolean = false,

    // Axis
    val invertX: Boolean = false,
    val invertY: Boolean = false,
    val reverseTiltDirection: Boolean = false,
    val reverseGyroDirection: Boolean = false,

    // Power
    val samplingRate: SamplingRatePreset = SamplingRatePreset.BALANCED,
    val batterySavingMode: Boolean = false,
    val autoStopOnDisconnect: Boolean = true,

    // Optional Host Companion for true screen-center cursor recentering
    val companionHost: String = "",
    val companionPort: Int = 51724,
    val companionToken: String = "",

    // Physical Volume Button Mouse Controls
    val volumeButtonsEnabled: Boolean = true,
    val volumeUpAction: VolumeButtonAction = VolumeButtonAction.LEFT_CLICK,
    val volumeDownAction: VolumeButtonAction = VolumeButtonAction.RIGHT_CLICK,
    val restoreNormalVolume: Boolean = false,
    val volumeHoldToDrag: Boolean = false,
    val volumeHapticFeedback: Boolean = true
)

data class SensorAvailability(
    val hasRotationVector: Boolean = false,
    val hasGameRotationVector: Boolean = false,
    val hasGyroscope: Boolean = false,
    val hasGravity: Boolean = false,
    val hasAccelerometer: Boolean = false
) {
    val canRunTilt: Boolean get() = hasRotationVector || hasGameRotationVector || hasGravity || hasAccelerometer
    val canRunGyro: Boolean get() = hasGyroscope
    val anyMotionSensor: Boolean get() = canRunTilt || canRunGyro
}

data class AirMouseDiagnosticSnapshot(
    val runState: AirMouseRunState = AirMouseRunState.STOPPED,
    val activeMode: AirMouseMode = AirMouseMode.GYRO,
    val availability: SensorAvailability = SensorAvailability(),
    val sensorAccuracy: Int = -1,
    val sensorEventReceived: Boolean = false,
    val motionProcessed: Boolean = false,
    val rawOrientationOrVelocity: Triple<Float, Float, Float> = Triple(0f, 0f, 0f),
    val filteredDeltaX: Float = 0f,
    val filteredDeltaY: Float = 0f,
    val lastReportDx: Int = 0,
    val lastReportDy: Int = 0,
    val eventTimestampNs: Long = 0L,
    val tiltCalibrated: Boolean = false,
    val gyroCalibrated: Boolean = false,
    val isStationary: Boolean = true,
    val rollDeg: Float = 0f,
    val pitchDeg: Float = 0f,
    val tiltGestureState: TiltGestureState = TiltGestureState.NEUTRAL,
    val lastTiltClickLabel: String = "None",
    val activeMouseButtons: Int = 0
)
