package com.novapad.bthid.core.connections

import android.content.Context
import com.novapad.bthid.bluetooth.BluetoothHidController
import com.novapad.bthid.features.pcmonitor.MonitorConnectionState
import com.novapad.bthid.features.pcmonitor.PairedPcProfile
import com.novapad.bthid.features.pcmonitor.PcMonitorClient
import com.novapad.bthid.features.pcmonitor.PcMonitorPreferences
import com.novapad.bthid.features.pcmonitor.PcMonitorRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Unified orchestrator for all NEXUS transports:
 * - Bluetooth HID (mouse/keyboard/gamepad — completely independent)
 * - Wi-Fi Direct (direct P2P telemetry)
 * - Same Wi-Fi (mDNS/UDP discovery + TLS telemetry)
 * - USB (wired RNDIS/NCM telemetry)
 *
 * Never merges transport states into a single boolean and never interrupts Bluetooth HID
 * when a telemetry transport drops.
 */
class UniversalConnectionManager(
    context: Context,
    val hidController: BluetoothHidController,
    val monitorRepo: PcMonitorRepository,
    val monitorClient: PcMonitorClient
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val stateRepository = ConnectionStateRepository(context.applicationContext)
    val bluetoothManager = BluetoothHidConnectionManager(hidController)
    val lanManager = LanConnectionManager(context.applicationContext)
    val usbManager = UsbConnectionManager(context.applicationContext)
    val pairingManager = DevicePairingManager(monitorClient, stateRepository, monitorRepo)

    val wifiDirectManager: WifiDirectConnectionManager = WifiDirectConnectionManager(
        context = context.applicationContext,
        onGroupEndpointReady = { groupOwnerHost, _ ->
            scope.launch {
                connectTelemetryUsingSavedOrProbe(
                    host = groupOwnerHost,
                    port = 47725,
                    transport = TransportType.WIFI_DIRECT
                )
            }
        },
        onGroupDisconnected = {
            if (_activeTelemetryTransport.value == TransportType.WIFI_DIRECT) {
                monitorClient.disconnect()
                _activeTelemetryTransport.value = null
            }
        }
    )

    private val _activeTelemetryTransport = MutableStateFlow<TransportType?>(null)
    val activeTelemetryTransport: StateFlow<TransportType?> = _activeTelemetryTransport.asStateFlow()

    private val _snapshot = MutableStateFlow(UniversalConnectionSnapshot())
    val snapshot: StateFlow<UniversalConnectionSnapshot> = _snapshot.asStateFlow()

    val savedComputers = stateRepository.savedComputersFlow
    val connectionPreferences = stateRepository.preferencesFlow

    init {
        wifiDirectManager.initialize()
        usbManager.initialize()

        scope.launch {
            combine(
                bluetoothManager.status,
                wifiDirectManager.status,
                lanManager.status,
                usbManager.status,
                _activeTelemetryTransport,
                stateRepository.preferencesFlow,
                monitorClient.uiState
            ) { values ->
                val bt = values[0] as TransportStatus
                val p2p = values[1] as TransportStatus
                val lan = values[2] as TransportStatus
                val usb = values[3] as TransportStatus
                val activeT = values[4] as TransportType?
                val prefs = values[5] as ConnectionPreferences
                val monState = values[6] as com.novapad.bthid.features.pcmonitor.PcMonitorUiState

                val stale = activeT == null && monState.snapshot != null
                UniversalConnectionSnapshot(
                    bluetoothHid = bt,
                    wifiDirect = p2p,
                    sameWifi = lan,
                    usb = usb,
                    activeTelemetryTransport = activeT,
                    preferredTelemetryTransport = prefs.preferredTelemetryTransport,
                    telemetryStale = stale
                )
            }.collect { _snapshot.value = it }
        }

        // Sync PcMonitorClient connection transitions to the active telemetry transport
        scope.launch {
            monitorClient.uiState.collect { mon ->
                val active = _activeTelemetryTransport.value ?: return@collect
                when (mon.connectionState) {
                    MonitorConnectionState.CONNECTED -> {
                        val hostLabel = mon.snapshot?.hardware?.hostname ?: "Windows PC"
                        when (active) {
                            TransportType.SAME_WIFI -> lanManager.markConnected(hostLabel, mon.statusDetail)
                            TransportType.WIFI_DIRECT -> wifiDirectManager.markCompanionAuthenticated(hostLabel, mon.statusDetail)
                            TransportType.USB -> usbManager.markConnected(hostLabel, mon.statusDetail)
                            TransportType.BLUETOOTH_HID -> Unit
                        }
                    }
                    MonitorConnectionState.AUTH_FAILED,
                    MonitorConnectionState.TLS_ERROR,
                    MonitorConnectionState.ERROR -> {
                        when (active) {
                            TransportType.SAME_WIFI -> lanManager.markDisconnected(mon.statusDetail)
                            TransportType.WIFI_DIRECT -> wifiDirectManager.markCompanionFailed(mon.statusDetail)
                            TransportType.USB -> usbManager.markDisconnected()
                            TransportType.BLUETOOTH_HID -> Unit
                        }
                    }
                    else -> Unit
                }
            }
        }
    }

    fun scanAllTransports() {
        scope.launch {
            val monPrefs = monitorRepo.preferencesFlow.first()
            lanManager.startDiscovery(monPrefs.pairedPcs)
            usbManager.scanUsbLink()
            if (wifiDirectManager.hasRequiredPermission()) {
                wifiDirectManager.discoverPeers()
            }
        }
    }

    suspend fun connectTelemetry(
        profile: PairedPcProfile,
        transport: TransportType
    ) {
        val monPrefs = monitorRepo.preferencesFlow.first()
        _activeTelemetryTransport.value = transport
        monitorClient.updateSettings(monPrefs)
        monitorClient.connect(profile)
    }

    fun disconnectTelemetryOnly() {
        val prev = _activeTelemetryTransport.value
        monitorClient.disconnect()
        _activeTelemetryTransport.value = null
        when (prev) {
            TransportType.SAME_WIFI -> lanManager.markDisconnected()
            TransportType.WIFI_DIRECT -> wifiDirectManager.disconnect()
            TransportType.USB -> usbManager.markDisconnected()
            else -> Unit
        }
    }

    private suspend fun connectTelemetryUsingSavedOrProbe(
        host: String,
        port: Int,
        transport: TransportType
    ) {
        val savedList = stateRepository.savedComputersFlow.first()
        val monPrefs = monitorRepo.preferencesFlow.first()
        val trusted = monPrefs.pairedPcs.firstOrNull {
            savedList.any { s -> s.trusted && (s.companionId == it.companionId || s.hostname == it.hostname) }
        } ?: monPrefs.pairedPcs.firstOrNull()

        if (trusted != null) {
            val profile = trusted.copy(host = host, port = port)
            connectTelemetry(profile, transport)
        } else if (transport == TransportType.WIFI_DIRECT) {
            wifiDirectManager.markCompanionFailed("P2P link up ($host) — pair via 6-digit code or QR in Connections")
        }
    }

    fun cleanup() {
        wifiDirectManager.cleanup()
        usbManager.cleanup()
        lanManager.stopDiscovery()
    }
}
