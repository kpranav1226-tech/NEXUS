package com.novapad.bthid.core.connections

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UniversalConnectionTest {

    @Test
    fun `each transport tracks state independently without breaking bluetooth hid`() {
        val snapshot = UniversalConnectionSnapshot(
            bluetoothHid = TransportStatus(
                transport = TransportType.BLUETOOTH_HID,
                state = ConnectionTransportState.CONNECTED,
                deviceName = "HP-Victus",
                authenticated = true,
                encrypted = true
            ),
            wifiDirect = TransportStatus(
                transport = TransportType.WIFI_DIRECT,
                state = ConnectionTransportState.CONNECTION_FAILED,
                errorReason = "Group dropped"
            ),
            sameWifi = TransportStatus(
                transport = TransportType.SAME_WIFI,
                state = ConnectionTransportState.DISCONNECTED
            ),
            usb = TransportStatus(
                transport = TransportType.USB,
                state = ConnectionTransportState.DEVICE_FOUND,
                endpoint = "192.168.42.129:47725"
            ),
            activeTelemetryTransport = null,
            telemetryStale = true
        )

        assertTrue(snapshot.bluetoothHid.isConnected)
        assertFalse(snapshot.wifiDirect.isConnected)
        assertEquals(ConnectionTransportState.CONNECTION_FAILED, snapshot.statusFor(TransportType.WIFI_DIRECT).state)
        assertEquals(ConnectionTransportState.DEVICE_FOUND, snapshot.statusFor(TransportType.USB).state)
        assertTrue(snapshot.telemetryStale)
    }
}
