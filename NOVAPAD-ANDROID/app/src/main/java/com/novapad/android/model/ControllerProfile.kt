package com.novapad.android.model

/**
 * Controller profile — a named configuration of button mappings and sensitivity.
 * Used for custom mode and per-game configurations.
 */
data class ControllerProfile(
    val id: Int = 0,
    val name: String = "Default",
    val mode: ControllerMode = ControllerMode.GAMEPAD,
    val stickDeadzone: Float = 0.1f,
    val stickSensitivity: Float = 1.0f,
    val triggerDeadzone: Float = 0.05f,
    val gyroEnabled: Boolean = false,
    val gyroSensitivity: Float = 1.0f,
    val vibrationEnabled: Boolean = true,
    val vibrationIntensity: Float = 0.8f
)
