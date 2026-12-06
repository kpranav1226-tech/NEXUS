package com.novapad.android.sensors

class CalibrationEngine {
    private var offsetX: Float = 0f
    private var offsetY: Float = 0f
    private var offsetZ: Float = 0f
    var isCalibrated: Boolean = false
        private set

    fun calibrate(currentX: Float, currentY: Float, currentZ: Float) {
        offsetX = currentX
        offsetY = currentY
        offsetZ = currentZ
        isCalibrated = true
    }

    fun reset() {
        offsetX = 0f
        offsetY = 0f
        offsetZ = 0f
        isCalibrated = false
    }

    fun apply(x: Float, y: Float, z: Float): Triple<Float, Float, Float> {
        return Triple(x - offsetX, y - offsetY, z - offsetZ)
    }
}
