package com.novapad.bthid.ecosystem

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.util.UUID

enum class TransportModePreference(val label: String) {
    AUTOMATIC("Automatic"),
    WIFI("Wi-Fi"),
    BLUETOOTH("Bluetooth")
}

enum class ActivePeerTransport(val label: String) {
    WIFI("Wi-Fi"),
    BLUETOOTH_RFCOMM("Bluetooth RFCOMM"),
    NONE("Disconnected")
}

data class BondedBtPeer(
    val name: String,
    val address: String
)

data class DualTransportMetrics(
    val preference: TransportModePreference = TransportModePreference.AUTOMATIC,
    val activeTransport: ActivePeerTransport = ActivePeerTransport.NONE,
    val wifiAvailable: Boolean = false,
    val bluetoothSupported: Boolean = false,
    val bluetoothEnabled: Boolean = false,
    val bluetoothPermissionGranted: Boolean = false,
    val latencyMs: Long? = null,
    val throughputKbps: Long? = null,
    val stabilityLabel: String = "Standby",
    val rfcommServerRunning: Boolean = false,
    val statusDetail: String = "Ready",
    val bondedBtPeers: List<BondedBtPeer> = emptyList()
) {
    val bluetoothAvailable: Boolean
        get() = bluetoothSupported && bluetoothEnabled && bluetoothPermissionGranted
}

/**
 * Transport-independent Dual Transport Engine supporting:
 * - Wi-Fi (authenticated TCP/streaming)
 * - Bluetooth Classic RFCOMM (authenticated application-to-application channel)
 * Never silently overrides a user-selected transport.
 */
class DualTransportEngine(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val btAdapter: BluetoothAdapter? = btManager?.adapter

    private val _metrics = MutableStateFlow(DualTransportMetrics())
    val metrics: StateFlow<DualTransportMetrics> = _metrics.asStateFlow()

    private var rfcommServerSocket: BluetoothServerSocket? = null

    init {
        refreshCapabilities()
    }

    @SuppressLint("MissingPermission")
    fun refreshCapabilities() {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val netCaps = cm?.getNetworkCapabilities(cm.activeNetwork)
        val wifiOk = netCaps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true

        val btSupported = btAdapter != null
        val btEnabled = btAdapter?.isEnabled == true
        val btPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

        val bonded = if (btSupported && btEnabled && btPerm) {
            runCatching {
                btAdapter?.bondedDevices?.map { d ->
                    BondedBtPeer(name = d.name ?: d.address, address = d.address)
                }?.sortedBy { it.name.lowercase() }.orEmpty()
            }.getOrDefault(emptyList())
        } else {
            emptyList()
        }

        val cur = _metrics.value
        val resolvedActive = resolveActiveTransport(cur.preference, wifiOk, btSupported && btEnabled && btPerm)

        _metrics.value = cur.copy(
            wifiAvailable = wifiOk,
            bluetoothSupported = btSupported,
            bluetoothEnabled = btEnabled,
            bluetoothPermissionGranted = btPerm,
            bondedBtPeers = bonded,
            activeTransport = resolvedActive,
            statusDetail = buildStatusDetail(cur.preference, wifiOk, btSupported && btEnabled && btPerm)
        )
    }

    fun setTransportPreference(pref: TransportModePreference) {
        val cur = _metrics.value
        val resolved = resolveActiveTransport(pref, cur.wifiAvailable, cur.bluetoothAvailable)
        _metrics.value = cur.copy(
            preference = pref,
            activeTransport = resolved,
            statusDetail = buildStatusDetail(pref, cur.wifiAvailable, cur.bluetoothAvailable)
        )
    }

    private fun resolveActiveTransport(
        pref: TransportModePreference,
        wifiOk: Boolean,
        btOk: Boolean
    ): ActivePeerTransport = when (pref) {
        TransportModePreference.AUTOMATIC -> when {
            wifiOk -> ActivePeerTransport.WIFI
            btOk -> ActivePeerTransport.BLUETOOTH_RFCOMM
            else -> ActivePeerTransport.NONE
        }
        TransportModePreference.WIFI -> if (wifiOk) ActivePeerTransport.WIFI else ActivePeerTransport.NONE
        TransportModePreference.BLUETOOTH -> if (btOk) ActivePeerTransport.BLUETOOTH_RFCOMM else ActivePeerTransport.NONE
    }

    private fun buildStatusDetail(
        pref: TransportModePreference,
        wifiOk: Boolean,
        btOk: Boolean
    ): String = when (pref) {
        TransportModePreference.AUTOMATIC -> when {
            wifiOk -> "Automatic -> Using Wi-Fi (high throughput)"
            btOk -> "Automatic -> Fallback to Bluetooth RFCOMM"
            else -> "No Wi-Fi or Bluetooth transport available"
        }
        TransportModePreference.WIFI ->
            if (wifiOk) "Wi-Fi selected and available" else "Wi-Fi selected, but Wi-Fi is disconnected"
        TransportModePreference.BLUETOOTH ->
            if (btOk) "Bluetooth RFCOMM selected and available" else "Bluetooth unavailable (enable BT & grant permission)"
    }

    @SuppressLint("MissingPermission")
    fun startRfcommServer(onIncomingMessage: suspend (rawLine: String, remoteAddress: String) -> String) {
        refreshCapabilities()
        val m = _metrics.value
        if (!m.bluetoothAvailable || m.rfcommServerRunning) return

        scope.launch {
            try {
                val srv = btAdapter?.listenUsingRfcommWithServiceRecord("NEXUS_PEER_RFCOMM", NEXUS_RFCOMM_UUID)
                    ?: return@launch
                rfcommServerSocket = srv
                _metrics.value = _metrics.value.copy(rfcommServerRunning = true)

                while (_metrics.value.rfcommServerRunning) {
                    val sock: BluetoothSocket = srv.accept() ?: break
                    scope.launch {
                        sock.use { s ->
                            val remoteAddr = s.remoteDevice?.address ?: "bt-peer"
                            val reader = BufferedReader(InputStreamReader(s.inputStream, Charsets.UTF_8))
                            val writer = BufferedWriter(OutputStreamWriter(s.outputStream, Charsets.UTF_8))
                            while (_metrics.value.rfcommServerRunning) {
                                val line = reader.readLine() ?: break
                                if (line.isBlank()) continue
                                val resp = onIncomingMessage(line, remoteAddr)
                                writer.write(resp)
                                writer.newLine()
                                writer.flush()
                            }
                        }
                    }
                }
            } catch (_: Exception) {
                _metrics.value = _metrics.value.copy(rfcommServerRunning = false)
            }
        }
    }

    fun stopRfcommServer() {
        _metrics.value = _metrics.value.copy(rfcommServerRunning = false)
        runCatching { rfcommServerSocket?.close() }
        rfcommServerSocket = null
    }

    @SuppressLint("MissingPermission")
    fun sendOverRfcomm(
        btAddress: String,
        envelope: NexusProtocol.Envelope
    ): Pair<JSONObject?, String?> {
        val m = _metrics.value
        if (!m.bluetoothAvailable) {
            return null to "Bluetooth RFCOMM unavailable (check Bluetooth power & permissions)"
        }
        val device: BluetoothDevice = runCatching { btAdapter?.getRemoteDevice(btAddress) }.getOrNull()
            ?: return null to "Invalid Bluetooth address: $btAddress"

        val startMs = System.currentTimeMillis()
        return try {
            device.createRfcommSocketToServiceRecord(NEXUS_RFCOMM_UUID).use { sock ->
                sock.connect()
                val writer = BufferedWriter(OutputStreamWriter(sock.outputStream, Charsets.UTF_8))
                val reader = BufferedReader(InputStreamReader(sock.inputStream, Charsets.UTF_8))
                writer.write(envelope.toWireString())
                writer.newLine()
                writer.flush()
                val resp = reader.readLine() ?: return null to "Bluetooth peer closed connection"
                val rtt = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
                recordLatency(rtt, ActivePeerTransport.BLUETOOTH_RFCOMM)
                JSONObject(resp) to null
            }
        } catch (e: Exception) {
            null to "Bluetooth RFCOMM error: ${e.message ?: e.javaClass.simpleName}"
        }
    }

    fun recordLatency(rttMs: Long, transport: ActivePeerTransport) {
        val stability = when {
            rttMs < 40L -> "Excellent"
            rttMs < 120L -> "Good"
            else -> "Fair (${rttMs}ms)"
        }
        _metrics.value = _metrics.value.copy(
            activeTransport = transport,
            latencyMs = rttMs,
            stabilityLabel = stability
        )
    }

    companion object {
        val NEXUS_RFCOMM_UUID: UUID = UUID.fromString("8a4f9d20-4c7e-4b3e-9a1c-7e2d5f8b1047")
    }
}
