package com.novapad.bthid.core.connections

import com.novapad.bthid.bluetooth.BluetoothHidController
import com.novapad.bthid.bluetooth.HidConnectionState
import com.novapad.bthid.bluetooth.HidProfileMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Exposes the existing BluetoothHidController through the unified TransportStatus model
 * without modifying or replacing the working Bluetooth HID mouse/keyboard/gamepad stack.
 */
class BluetoothHidConnectionManager(
    private val hidController: BluetoothHidController
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _status = MutableStateFlow(TransportStatus(TransportType.BLUETOOTH_HID))
    val status: StateFlow<TransportStatus> = _status.asStateFlow()

    init {
        scope.launch {
            combine(
                hidController.connectionState,
                hidController.connectedDevice,
                hidController.profileMode,
                hidController.hidSupported,
                hidController.statusMessage
            ) { state, device, mode, supported, msg ->
                val mappedState = when (state) {
                    HidConnectionState.CONNECTED -> ConnectionTransportState.CONNECTED
                    HidConnectionState.CONNECTING -> ConnectionTransportState.CONNECTING
                    HidConnectionState.READY,
                    HidConnectionState.REGISTERING,
                    HidConnectionState.UNINITIALIZED -> ConnectionTransportState.DISCONNECTED
                }
                val deviceLabel = runCatching { device?.name }.getOrNull()
                val address = runCatching { device?.address }.getOrNull()
                TransportStatus(
                    transport = TransportType.BLUETOOTH_HID,
                    state = if (!supported) ConnectionTransportState.UNAVAILABLE else mappedState,
                    supported = supported,
                    deviceName = deviceLabel,
                    endpoint = address,
                    detail = if (mappedState == ConnectionTransportState.CONNECTED) {
                        "${mode.label} active"
                    } else {
                        msg
                    },
                    authenticated = mappedState == ConnectionTransportState.CONNECTED,
                    encrypted = mappedState == ConnectionTransportState.CONNECTED
                )
            }.collect { _status.value = it }
        }
    }

    fun disconnectSafely() {
        hidController.emergencyReleaseAll()
        hidController.disconnect()
    }

    fun isMouseKeyboardReady(): Boolean =
        hidController.connectionState.value == HidConnectionState.CONNECTED &&
            hidController.profileMode.value == HidProfileMode.COMBO

    fun isGamepadReady(): Boolean =
        hidController.connectionState.value == HidConnectionState.CONNECTED &&
            hidController.profileMode.value == HidProfileMode.GAMEPAD
}
