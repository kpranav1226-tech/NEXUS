package com.novapad.bthid.features.airmouse.data

enum class AirMouseMode(
    val title: String,
    val description: String
) {
    TILT(
        title = "Tilt Control",
        description = "Move cursor by tilting phone from calibrated neutral"
    ),
    GYRO(
        title = "Gyroscope Control",
        description = "Rotate phone in air like a laser pointer"
    ),
    HYBRID(
        title = "Hybrid Control",
        description = "Motion cursor + touchscreen Left, Right & Drag buttons"
    )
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

data class Quaternion(
    val w: Float = 1f,
    val x: Float = 0f,
    val y: Float = 0f,
    val z: Float = 0f
)

data class TiltCalibrationData(
    val isCalibrated: Boolean = false,
    val neutralQuaternion: Quaternion = Quaternion()
)

data class GyroCalibrationData(
    val isCalibrated: Boolean = false,
    val biasX: Float = 0f,
    val biasY: Float = 0f,
    val biasZ: Float = 0f
)

data class AirMouseSettingsData(
    // General
    val airMouseEnabled: Boolean = true,
    val defaultMode: AirMouseMode = AirMouseMode.HYBRID,
    val autoRecenterOnStart: Boolean = true,
    val hapticEnabled: Boolean = true,

    // Sensitivity
    val overallSensitivity: Float = 1.0f,
    val horizontalSensitivity: Float = 1.0f,
    val verticalSensitivity: Float = 1.0f,
    val tiltSensitivity: Float = 1.15f,
    val gyroSensitivity: Float = 1.25f,
    val cursorAcceleration: Float = 0.35f,

    // Motion Filtering
    val deadZone: Float = 0.04f,
    val smoothingStrength: Float = 0.45f,
    val driftSuppression: Boolean = true,
    val motionResponse: Float = 1.0f,

    // Axis
    val invertX: Boolean = false,
    val invertY: Boolean = false,
    val reverseTiltDirection: Boolean = false,
    val reverseGyroDirection: Boolean = false,

    // Power
    val samplingRate: SamplingRatePreset = SamplingRatePreset.BALANCED,
    val batterySavingMode: Boolean = false,
    val autoStopOnDisconnect: Boolean = true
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
    val activeMode: AirMouseMode = AirMouseMode.HYBRID,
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
    val isStationary: Boolean = true
)
