package com.novapad.android.input

import com.novapad.android.model.ControllerMode
import com.novapad.android.model.InputState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicInteger

class InputProcessor {
    private val sequenceCounter = AtomicInteger(0)
    private val _currentState = MutableStateFlow(InputState())
    val currentState: StateFlow<InputState> = _currentState.asStateFlow()

    fun updateMode(mode: ControllerMode) {
        _currentState.value = _currentState.value.copy(controllerMode = mode)
    }

    fun setButton(button: String, pressed: Boolean) {
        val curr = _currentState.value
        _currentState.value = when (button) {
            "A" -> curr.copy(buttonA = pressed)
            "B" -> curr.copy(buttonB = pressed)
            "X" -> curr.copy(buttonX = pressed)
            "Y" -> curr.copy(buttonY = pressed)
            "L1" -> curr.copy(buttonL1 = pressed)
            "R1" -> curr.copy(buttonR1 = pressed)
            "Start" -> curr.copy(buttonStart = pressed)
            "Select" -> curr.copy(buttonSelect = pressed)
            "DUp" -> curr.copy(dpadUp = pressed)
            "DDown" -> curr.copy(dpadDown = pressed)
            "DLeft" -> curr.copy(dpadLeft = pressed)
            "DRight" -> curr.copy(dpadRight = pressed)
            "L3" -> curr.copy(buttonL3 = pressed)
            "R3" -> curr.copy(buttonR3 = pressed)
            "MouseLeft" -> curr.copy(mouseLeft = pressed)
            "MouseRight" -> curr.copy(mouseRight = pressed)
            "MouseMiddle" -> curr.copy(mouseMiddle = pressed)
            else -> curr
        }
    }

    fun setLeftStick(x: Float, y: Float) {
        val shortX = (x.coerceIn(-1f, 1f) * 32767).toInt().toShort()
        val shortY = (y.coerceIn(-1f, 1f) * 32767).toInt().toShort()
        _currentState.value = _currentState.value.copy(leftStickX = shortX, leftStickY = shortY)
    }

    fun setRightStick(x: Float, y: Float) {
        val shortX = (x.coerceIn(-1f, 1f) * 32767).toInt().toShort()
        val shortY = (y.coerceIn(-1f, 1f) * 32767).toInt().toShort()
        _currentState.value = _currentState.value.copy(rightStickX = shortX, rightStickY = shortY)
    }

    fun setLeftTrigger(value: Float) {
        val byteVal = (value.coerceIn(0f, 1f) * 255).toInt()
        _currentState.value = _currentState.value.copy(leftTrigger = byteVal)
    }

    fun setRightTrigger(value: Float) {
        val byteVal = (value.coerceIn(0f, 1f) * 255).toInt()
        _currentState.value = _currentState.value.copy(rightTrigger = byteVal)
    }

    fun setGyroSteering(steer: Float, tilt: Float) {
        val gyroX = (steer.coerceIn(-1f, 1f) * 32767).toInt().toShort()
        val gyroY = (tilt.coerceIn(-1f, 1f) * 32767).toInt().toShort()
        _currentState.value = _currentState.value.copy(gyroX = gyroX, gyroY = gyroY)
    }

    fun addMouseDelta(dx: Float, dy: Float) {
        val curr = _currentState.value
        val newDx = (curr.mouseDeltaX + dx.toInt()).coerceIn(-32767, 32767).toShort()
        val newDy = (curr.mouseDeltaY + dy.toInt()).coerceIn(-32767, 32767).toShort()
        _currentState.value = curr.copy(mouseDeltaX = newDx, mouseDeltaY = newDy)
    }

    fun resetMouseDelta() {
        val curr = _currentState.value
        if (curr.mouseDeltaX != 0.toShort() || curr.mouseDeltaY != 0.toShort()) {
            _currentState.value = curr.copy(mouseDeltaX = 0, mouseDeltaY = 0)
        }
    }

    fun snapshotNext(): InputState {
        val seq = sequenceCounter.incrementAndGet()
        val timeUs = System.nanoTime() / 1000L
        val snapshot = _currentState.value.copy(sequence = seq, timestampUs = timeUs)
        resetMouseDelta()
        return snapshot
    }

    fun resetAll() {
        _currentState.value = InputState(controllerMode = _currentState.value.controllerMode)
    }
}
