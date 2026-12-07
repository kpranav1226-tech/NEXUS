package com.novapad.bthid.core.connections

import android.content.Context
import com.novapad.bthid.features.pcmonitor.DiscoveryScanState
import com.novapad.bthid.features.pcmonitor.DiscoveredPc
import com.novapad.bthid.features.pcmonitor.PairedPcProfile
import com.novapad.bthid.features.pcmonitor.PcMonitorDiscovery
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Manages Same-Wi-Fi automatic discovery (_nexus-pc._tcp. mDNS + LAN UDP)
 * and tracks the Same-Wi-Fi transport status independently.
 */
class LanConnectionManager(context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val discovery = PcMonitorDiscovery(context.applicationContext)

    private val _status = MutableStateFlow(
        TransportStatus(
            transport = TransportType.SAME_WIFI,
            supported = true,
            state = ConnectionTransportState.DISCONNECTED,
            detail = "Tap Scan to discover NEXUS Companion on Wi-Fi"
        )
    )
    val status: StateFlow<TransportStatus> = _status.asStateFlow()

    val discoveredPcs: StateFlow<List<DiscoveredPc>> = MutableStateFlow(emptyList())
    private val _discoveredList = discoveredPcs as MutableStateFlow<List<DiscoveredPc>>

    private var activeConnected = false

    init {
        scope.launch {
            discovery.state.collect { dState ->
                _discoveredList.value = dState.discoveredPcs
                if (!activeConnected) {
                    val mapped = when (dState.scanState) {
                        DiscoveryScanState.IDLE -> ConnectionTransportState.DISCONNECTED
                        DiscoveryScanState.SEARCHING -> ConnectionTransportState.DISCOVERING
                        DiscoveryScanState.FOUND -> ConnectionTransportState.DEVICE_FOUND
                        DiscoveryScanState.NO_DEVICES -> ConnectionTransportState.DISCONNECTED
                        DiscoveryScanState.NETWORK_UNAVAILABLE -> ConnectionTransportState.UNAVAILABLE
                        DiscoveryScanState.BLOCKED_OR_ERROR -> ConnectionTransportState.CONNECTION_FAILED
                    }
                    _status.value = _status.value.copy(
                        state = mapped,
                        detail = dState.statusMessage,
                        errorReason = if (mapped == ConnectionTransportState.CONNECTION_FAILED ||
                            mapped == ConnectionTransportState.UNAVAILABLE
                        ) {
                            dState.statusMessage
                        } else {
                            null
                        }
                    )
                }
            }
        }
    }

    fun startDiscovery(pairedPcs: List<PairedPcProfile>) {
        discovery.startScan(pairedPcs)
    }

    fun stopDiscovery() {
        discovery.stopScan()
    }

    fun markConnected(hostname: String, endpoint: String) {
        activeConnected = true
        _status.value = _status.value.copy(
            state = ConnectionTransportState.CONNECTED,
            deviceName = hostname,
            endpoint = endpoint,
            authenticated = true,
            encrypted = true,
            lastConnectedMs = System.currentTimeMillis(),
            detail = "Same-Wi-Fi TLS active ($endpoint)",
            errorReason = null
        )
    }

    fun markDisconnected(reason: String? = null) {
        activeConnected = false
        _status.value = _status.value.copy(
            state = if (reason != null) ConnectionTransportState.CONNECTION_FAILED else ConnectionTransportState.DISCONNECTED,
            authenticated = false,
            encrypted = false,
            detail = reason ?: "Same-Wi-Fi telemetry disconnected",
            errorReason = reason
        )
    }

    fun isOnLocalNetwork(): Boolean = discovery.isOnLocalNetwork()
}
