package com.novapad.bthid.core.bluetooth

/**
 * Explicit Bluetooth HID connection state machine.
 * Never reports CONNECTED unless BluetoothHidDevice.Callback confirms STATE_CONNECTED.
 */
sealed class ConnectionMachineState(val label: String) {
    data object Disconnected : ConnectionMachineState("Disconnected")
    data object BluetoothCheck : ConnectionMachineState("Checking Bluetooth...")
    data object PermissionCheck : ConnectionMachineState("Permission Required")
    data object HidRegistration : ConnectionMachineState("Registering HID Profile...")
    data object ReadyForPairing : ConnectionMachineState("Ready — Pair or Connect")
    data object Connecting : ConnectionMachineState("Connecting...")
    data class Connected(val deviceName: String, val connectedAtMs: Long) : ConnectionMachineState("Connected to $deviceName")
    data class Error(val message: String, val recoveryHint: String) : ConnectionMachineState("Error: $message")
}

/**
 * Explicit compatibility layer per Part 7 of NEXUS specification.
 */
enum class GamepadCompatibilityMode(val title: String, val description: String) {
    GENERIC_HID(
        "Generic Bluetooth Gamepad",
        "Standard USB/BT HID gamepad report for compatible PCs and Android hosts."
    ),
    PC_CONTROLLER(
        "PC Controller (Validated)",
        "Generic gamepad mapping validated for Windows, Steam Input, and PC games."
    ),
    PS5_EXPERIMENTAL(
        "PS5 Compatibility (Unverified)",
        "Warning: Generic Android BT HID is not a Sony-authenticated DualSense. Requires physical PS5 hardware verification."
    )
}
