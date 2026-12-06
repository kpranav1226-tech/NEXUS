package com.novapad.android.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs

class GyroscopeEngine(context: Context) : SensorEventListener {
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val rotationVectorSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val gyroSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)

    val calibration = CalibrationEngine()

    var sensitivity: Float = 1.0f
    var deadzone: Float = 0.05f
    var invertSteering: Boolean = false
    var smoothingAlpha: Float = 0.25f // Low-pass filter weight

    private var rawRoll: Float = 0f
    private var rawPitch: Float = 0f
    private var rawYaw: Float = 0f

    private var smoothedSteering: Float = 0f

    private val _steeringAxis = MutableStateFlow(0f) // -1.0f (left) to 1.0f (right)
    val steeringAxis: StateFlow<Float> = _steeringAxis.asStateFlow()

    private val _tiltPitch = MutableStateFlow(0f) // -1.0f to 1.0f
    val tiltPitch: StateFlow<Float> = _tiltPitch.asStateFlow()

    private var isListening = false

    fun start() {
        if (isListening || sensorManager == null) return
        val sensor = rotationVectorSensor ?: gyroSensor
        sensor?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
            isListening = true
        }
    }

    fun stop() {
        if (!isListening || sensorManager == null) return
        sensorManager.unregisterListener(this)
        isListening = false
    }

    fun calibrateNeutral() {
        calibration.calibrate(rawRoll, rawPitch, rawYaw)
    }

    override fun onSensorChanged(event: SensorEvent?) {
        event ?: return
        if (event.sensor.type == Sensor.TYPE_ROTATION_VECTOR) {
            val rotationMatrix = FloatArray(9)
            SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
            val orientationAngles = FloatArray(3)
            SensorManager.getOrientation(rotationMatrix, orientationAngles)

            // In landscape mode:
            // orientationAngles[1] corresponds to pitch/steering tilt
            // orientationAngles[2] corresponds to roll
            val currentRoll = orientationAngles[2]
            val currentPitch = orientationAngles[1]
            val currentYaw = orientationAngles[0]

            rawRoll = currentRoll
            rawPitch = currentPitch
            rawYaw = currentYaw

            val (adjRoll, adjPitch, _) = calibration.apply(currentRoll, currentPitch, currentYaw)

            // Steering value: in landscape, tilting phone left/right maps to pitch or roll depending on sensor
            // Standard normalized steering: ~45 degrees (pi/4 radians) is max steer
            val maxSteerAngle = 0.785f // 45 degrees
            var steerVal = (adjPitch / maxSteerAngle) * sensitivity
            if (invertSteering) steerVal = -steerVal

            // Deadzone
            if (abs(steerVal) < deadzone) {
                steerVal = 0f
            } else {
                steerVal = (steerVal - (if (steerVal > 0) deadzone else -deadzone)) / (1.0f - deadzone)
            }
            steerVal = steerVal.coerceIn(-1.0f, 1.0f)

            // Low-pass filter smoothing
            smoothedSteering = smoothedSteering + smoothingAlpha * (steerVal - smoothedSteering)
            _steeringAxis.value = smoothedSteering
            _tiltPitch.value = (adjRoll / maxSteerAngle).coerceIn(-1.0f, 1.0f)
        } else if (event.sensor.type == Sensor.TYPE_GYROSCOPE) {
            val gyroZ = event.values[2]
            var steerVal = (gyroZ * 0.2f * sensitivity).coerceIn(-1.0f, 1.0f)
            if (abs(steerVal) < deadzone) steerVal = 0f
            if (invertSteering) steerVal = -steerVal
            smoothedSteering = smoothedSteering + smoothingAlpha * (steerVal - smoothedSteering)
            _steeringAxis.value = smoothedSteering
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}
