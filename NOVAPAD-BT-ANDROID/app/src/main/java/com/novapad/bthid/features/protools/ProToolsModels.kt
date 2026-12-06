package com.novapad.bthid.features.protools

import com.novapad.bthid.bluetooth.HidKeycodes
import java.util.UUID

enum class StudioDeviceType(val label: String) {
    MOUSE("Mouse"),
    KEYBOARD("Keyboard"),
    GAMEPAD("Gamepad")
}

data class LayoutControlItem(
    val id: String,
    val label: String,
    val deviceType: StudioDeviceType,
    val normX: Float,       // 0.0..1.0
    val normY: Float,       // 0.0..1.0
    val widthDp: Float,
    val heightDp: Float,
    val scale: Float = 1.0f,
    val opacity: Float = 1.0f,
    val cornerRadiusDp: Float = 12f,
    val showLabel: Boolean = true,
    val visible: Boolean = true,
    val locked: Boolean = false
)

enum class ResponseCurveType(val label: String) {
    LINEAR("Linear"),
    EXPONENTIAL("Exponential"),
    PRECISION("Precision")
}

data class CalibrationProfile(
    val id: String,
    val name: String,
    val leftInnerDeadzone: Float = 0.08f,
    val leftOuterDeadzone: Float = 0.02f,
    val rightInnerDeadzone: Float = 0.08f,
    val rightOuterDeadzone: Float = 0.02f,
    val leftSensitivity: Float = 1.0f,
    val rightSensitivity: Float = 1.0f,
    val curveType: ResponseCurveType = ResponseCurveType.LINEAR,
    val invertRightY: Boolean = false
)

enum class MacroCategory(val label: String) {
    WINDOWS("Windows Shortcuts"),
    PRODUCTIVITY("Productivity"),
    GAMING("Gaming"),
    CUSTOM("Custom")
}

sealed class MacroStep(val id: String) {
    abstract val title: String
    abstract val subtitle: String

    data class KeyPress(
        val stepId: String = UUID.randomUUID().toString(),
        val keyLabel: String,
        val keyCode: Byte,
        val modifier: Byte = HidKeycodes.MOD_NONE,
        val holdMs: Long = 35L
    ) : MacroStep(stepId) {
        override val title: String = "Key: $keyLabel"
        override val subtitle: String = "Hold ${holdMs}ms"
    }

    data class MouseClick(
        val stepId: String = UUID.randomUUID().toString(),
        val buttonIndex: Int, // 0=Left, 1=Right, 2=Middle
        val clickCount: Int = 1
    ) : MacroStep(stepId) {
        override val title: String = when (buttonIndex) {
            1 -> "Mouse: Right Click"
            2 -> "Mouse: Middle Click"
            else -> "Mouse: Left Click"
        }
        override val subtitle: String = "${clickCount}x"
    }

    data class GamepadButton(
        val stepId: String = UUID.randomUUID().toString(),
        val buttonName: String,
        val buttonIndex: Int,
        val holdMs: Long = 60L
    ) : MacroStep(stepId) {
        override val title: String = "Pad: $buttonName"
        override val subtitle: String = "Hold ${holdMs}ms"
    }

    data class DelayStep(
        val stepId: String = UUID.randomUUID().toString(),
        val delayMs: Long = 100L
    ) : MacroStep(stepId) {
        override val title: String = "Delay"
        override val subtitle: String = "${delayMs} ms"
    }
}

data class MacroSequence(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val description: String,
    val category: MacroCategory,
    val deviceType: StudioDeviceType,
    val steps: List<MacroStep>,
    val repeatCount: Int = 1
)

enum class DiagnosticStatus {
    WORKING,
    WARNING,
    ERROR,
    NOT_TESTED
}

data class DiagnosticCheckItem(
    val title: String,
    val detail: String,
    val status: DiagnosticStatus,
    val fixSuggestion: String? = null
)

data class NexusProfilePreset(
    val id: String,
    val name: String,
    val description: String,
    val pointerSpeed: Float,
    val deadzone: Float,
    val sensitivity: Float,
    val exponential: Boolean
)

data class GamingKeyAssignment(
    val label: String,
    val keyCode: Byte,
    val isModifier: Boolean = false,
    val macroId: String? = null
)

data class GamingShortcutKey(
    val id: String = UUID.randomUUID().toString(),
    val label: String,
    val keyCode: Byte,
    val isModifier: Boolean = false,
    val macroId: String? = null
)

data class GamingKeyboardProfile(
    val id: String,
    val name: String,
    val description: String,
    val keyScale: Float = 1.0f,
    val keySpacingDp: Float = 5f,
    val keyOpacity: Float = 1.0f,
    val accentColorHex: Long = 0xFF39FF14L,
    val showNumberRow: Boolean = false,
    val showFunctionRow: Boolean = false,
    val hapticEnabled: Boolean = true,
    val orientationPreference: String = "LANDSCAPE",
    val hiddenKeyIds: Set<String> = emptySet(),
    val keyAssignments: Map<String, GamingKeyAssignment> = emptyMap(),
    val customShortcuts: List<GamingShortcutKey> = emptyList(),
    val keyPositions: Map<String, Pair<Float, Float>> = emptyMap()
)
