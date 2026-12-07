package com.novapad.bthid.core.connections

enum class TransportType(val label: String) {
    BLUETOOTH_HID("Bluetooth HID"),
    WIFI_DIRECT("Wi-Fi Direct"),
    SAME_WIFI("Same Wi-Fi"),
    USB("USB")
}

enum class ConnectionTransportState(val label: String) {
    DISCONNECTED("Disconnected"),
    DISCOVERING("Discovering"),
    DEVICE_FOUND("Device Found"),
    PAIRING_REQUIRED("Pairing Required"),
    PAIRING("Pairing"),
    CONNECTING("Connecting"),
    CONNECTED("Connected"),
    RECONNECTING("Reconnecting"),
    CONNECTION_FAILED("Connection Failed"),
    UNAVAILABLE("Unavailable")
}

data class TransportStatus(
    val transport: TransportType,
    val state: ConnectionTransportState = ConnectionTransportState.DISCONNECTED,
    val supported: Boolean = true,
    val deviceName: String? = null,
    val endpoint: String? = null,
    val detail: String = "Idle",
    val errorReason: String? = null,
    val lastConnectedMs: Long? = null,
    val authenticated: Boolean = false,
    val encrypted: Boolean = false
) {
    val isConnected: Boolean
        get() = state == ConnectionTransportState.CONNECTED
}

data class SavedComputerProfile(
    val id: String,
    val companionId: String = "",
    val hostname: String,
    val os: String = "Windows",
    val bluetoothAddress: String? = null,
    val lastLanHost: String? = null,
    val lastWifiDirectHost: String? = null,
    val lastUsbHost: String? = null,
    val port: Int = 47725,
    val certSha256: String = "",
    val preferredTransport: TransportType = TransportType.SAME_WIFI,
    val trusted: Boolean = true,
    val lastConnectedMs: Long? = null,
    val availableTransports: Set<TransportType> = emptySet()
)

data class ConnectionPreferences(
    val preferredTelemetryTransport: TransportType = TransportType.SAME_WIFI,
    val autoReconnectTrusted: Boolean = true,
    val autoFailover: Boolean = true
)

data class UniversalConnectionSnapshot(
    val bluetoothHid: TransportStatus = TransportStatus(TransportType.BLUETOOTH_HID),
    val wifiDirect: TransportStatus = TransportStatus(TransportType.WIFI_DIRECT),
    val sameWifi: TransportStatus = TransportStatus(TransportType.SAME_WIFI),
    val usb: TransportStatus = TransportStatus(TransportType.USB),
    val activeTelemetryTransport: TransportType? = null,
    val preferredTelemetryTransport: TransportType = TransportType.SAME_WIFI,
    val telemetryStale: Boolean = false
) {
    fun statusFor(type: TransportType): TransportStatus = when (type) {
        TransportType.BLUETOOTH_HID -> bluetoothHid
        TransportType.WIFI_DIRECT -> wifiDirect
        TransportType.SAME_WIFI -> sameWifi
        TransportType.USB -> usb
    }
}
