package com.novapad.bthid.features.protools

import com.novapad.bthid.bluetooth.BluetoothHidController
import com.novapad.bthid.bluetooth.HidConnectionState
import com.novapad.bthid.bluetooth.HidProfileMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeout

/**
 * Executes validated MacroSequence objects over BluetoothHidController.
 * Guarantees safe release of all held keys/buttons on completion, error, or cancellation.
 */
class MacroEngine(private val hidController: BluetoothHidController) {

    sealed class ExecutionState {
        data object Idle : ExecutionState()
        data class Running(val macroName: String, val stepIndex: Int, val totalSteps: Int) : ExecutionState()
        data class Completed(val macroName: String) : ExecutionState()
        data class Failed(val reason: String) : ExecutionState()
    }

    private val _state = MutableStateFlow<ExecutionState>(ExecutionState.Idle)
    val state: StateFlow<ExecutionState> = _state.asStateFlow()

    suspend fun execute(macro: MacroSequence) {
        if (macro.steps.isEmpty()) {
            _state.value = ExecutionState.Failed("Macro has no actions")
            return
        }
        if (hidController.connectionState.value != HidConnectionState.CONNECTED) {
            _state.value = ExecutionState.Failed("No Bluetooth HID device connected")
            return
        }

        val requiredMode = if (macro.deviceType == StudioDeviceType.GAMEPAD) {
            HidProfileMode.GAMEPAD
        } else {
            HidProfileMode.COMBO
        }
        if (hidController.profileMode.value != requiredMode) {
            _state.value = ExecutionState.Failed("Switch HID profile to ${requiredMode.label} first")
            return
        }

        val safeRepeat = macro.repeatCount.coerceIn(1, 10)
        try {
            withTimeout(15_000L) {
                repeat(safeRepeat) {
                    macro.steps.forEachIndexed { idx, step ->
                        if (hidController.connectionState.value != HidConnectionState.CONNECTED) {
                            throw IllegalStateException("Connection lost during macro")
                        }
                        _state.value = ExecutionState.Running(macro.name, idx + 1, macro.steps.size)
                        runStep(step)
                    }
                }
            }
            _state.value = ExecutionState.Completed(macro.name)
        } catch (ce: CancellationException) {
            hidController.emergencyReleaseAll()
            _state.value = ExecutionState.Idle
            throw ce
        } catch (e: Exception) {
            hidController.emergencyReleaseAll()
            _state.value = ExecutionState.Failed(e.message ?: "Execution failed")
        } finally {
            hidController.emergencyReleaseAll()
        }
    }

    private suspend fun runStep(step: MacroStep) {
        when (step) {
            is MacroStep.KeyPress -> {
                if (step.modifier != 0.toByte()) {
                    hidController.setModifier(step.modifier, true)
                }
                hidController.setKey(step.keyCode, true)
                delay(step.holdMs.coerceIn(15L, 2000L))
                hidController.setKey(step.keyCode, false)
                if (step.modifier != 0.toByte()) {
                    hidController.setModifier(step.modifier, false)
                }
            }
            is MacroStep.MouseClick -> {
                repeat(step.clickCount.coerceIn(1, 3)) {
                    hidController.setMouseButton(step.buttonIndex, true)
                    delay(30L)
                    hidController.setMouseButton(step.buttonIndex, false)
                    delay(40L)
                }
            }
            is MacroStep.GamepadButton -> {
                hidController.setGamepadButton(step.buttonIndex, true)
                delay(step.holdMs.coerceIn(20L, 2000L))
                hidController.setGamepadButton(step.buttonIndex, false)
            }
            is MacroStep.DelayStep -> {
                delay(step.delayMs.coerceIn(10L, 5000L))
            }
        }
    }

    fun resetStatus() {
        _state.value = ExecutionState.Idle
    }
}
