package com.novapad.bthid.core.connections

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.provider.Settings
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.SocketTimeoutException

data class UsbPeerEndpoint(
    val interfaceName: String,
    val localIp: String,
    val companionHost: String,
    val port: Int,
    val hostname: String,
    val os: String,
    val companionId: String,
    val certSha256: String
)

/**
 * Manages wired USB connectivity over Android USB Tethering / RNDIS / NCM (`rndis*`, `usb*`, `ncm*`).
 * This uses the standard Windows inbox RNDIS driver without requiring ADB debugging in production.
 */
class UsbConnectionManager(private val context: Context) {
    companion object {
        private const val ACTION_USB_STATE = "android.hardware.usb.action.USB_STATE"
        private const val UDP_DISCOVERY_PORT = 47724
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var receiverRegistered = false

    private val _status = MutableStateFlow(
        TransportStatus(
            transport = TransportType.USB,
            supported = true,
            state = ConnectionTransportState.DISCONNECTED,
            detail = "Connect USB cable & enable USB Tethering for wired link"
        )
    )
    val status: StateFlow<TransportStatus> = _status.asStateFlow()

    private val _usbCableConnected = MutableStateFlow(false)
    val usbCableConnected: StateFlow<Boolean> = _usbCableConnected.asStateFlow()

    private val _discoveredPeer = MutableStateFlow<UsbPeerEndpoint?>(null)
    val discoveredPeer: StateFlow<UsbPeerEndpoint?> = _discoveredPeer.asStateFlow()

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) {
            if (intent.action == ACTION_USB_STATE) {
                val connected = intent.getBooleanExtra("connected", false)
                val rndis = intent.getBooleanExtra("rndis", false) || intent.getBooleanExtra("ncm", false)
                _usbCableConnected.value = connected
                if (!connected) {
                    _discoveredPeer.value = null
                    _status.value = _status.value.copy(
                        state = ConnectionTransportState.DISCONNECTED,
                        endpoint = null,
                        authenticated = false,
                        encrypted = false,
                        detail = "USB cable disconnected"
                    )
                } else if (!rndis && findUsbNetworkInterface() == null) {
                    _status.value = _status.value.copy(
                        state = ConnectionTransportState.UNAVAILABLE,
                        detail = "USB cable connected — enable USB Tethering to expose wired RNDIS network",
                        errorReason = "USB RNDIS/NCM interface not active"
                    )
                } else {
                    scanUsbLink()
                }
            }
        }
    }

    fun initialize() {
        if (!receiverRegistered) {
            ContextCompat.registerReceiver(
                context,
                usbReceiver,
                IntentFilter(ACTION_USB_STATE),
                ContextCompat.RECEIVER_EXPORTED
            )
            receiverRegistered = true
        }
        refreshUsbState()
    }

    fun refreshUsbState() {
        val usbNet = findUsbNetworkInterface()
        if (usbNet != null) {
            scanUsbLink()
        } else if (_usbCableConnected.value) {
            _status.value = _status.value.copy(
                state = ConnectionTransportState.UNAVAILABLE,
                detail = "USB cable connected — enable USB Tethering in Android Settings for wired telemetry",
                errorReason = "USB Tethering off"
            )
        } else {
            _status.value = _status.value.copy(
                state = ConnectionTransportState.DISCONNECTED,
                detail = "Connect USB cable to PC",
                errorReason = null
            )
        }
    }

    fun openUsbTetheringSettings() {
        val intent = Intent(Settings.ACTION_WIRELESS_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun scanUsbLink() {
        val usbNet = findUsbNetworkInterface()
        if (usbNet == null) {
            _discoveredPeer.value = null
            _status.value = _status.value.copy(
                state = if (_usbCableConnected.value) ConnectionTransportState.UNAVAILABLE else ConnectionTransportState.DISCONNECTED,
                detail = if (_usbCableConnected.value) {
                    "USB cable attached — enable USB Tethering to activate wired link"
                } else {
                    "No active USB network interface"
                }
            )
            return
        }

        _status.value = _status.value.copy(
            state = ConnectionTransportState.DISCOVERING,
            detail = "Probing NEXUS Companion over ${usbNet.first} (${usbNet.second})...",
            errorReason = null
        )

        scope.launch {
            var sock: DatagramSocket? = null
            try {
                val localAddr = InetAddress.getByName(usbNet.second)
                sock = DatagramSocket(0, localAddr).apply {
                    broadcast = true
                    soTimeout = 1500
                }
                val bytes = usbNet.second.split(".").map { it.toInt() }
                val bcast = InetAddress.getByName("${bytes[0]}.${bytes[1]}.${bytes[2]}.255")
                val probe = "NEXUS_DISCOVER_V1".toByteArray(Charsets.UTF_8)
                sock.send(DatagramPacket(probe, probe.size, bcast, UDP_DISCOVERY_PORT))

                val buf = ByteArray(2048)
                val pkt = DatagramPacket(buf, buf.size)
                sock.receive(pkt)
                val raw = String(pkt.data, 0, pkt.length, Charsets.UTF_8)
                val obj = JSONObject(raw)
                if (obj.optString("service") == "NEXUS_PC_MONITOR") {
                    val peerIp = pkt.address.hostAddress ?: obj.optString("host", "")
                    val peer = UsbPeerEndpoint(
                        interfaceName = usbNet.first,
                        localIp = usbNet.second,
                        companionHost = peerIp,
                        port = obj.optInt("port", 47725),
                        hostname = obj.optString("hostname", peerIp),
                        os = obj.optString("os", "Windows"),
                        companionId = obj.optString("companionId", ""),
                        certSha256 = obj.optString("certSha256", "").uppercase()
                    )
                    _discoveredPeer.value = peer
                    _status.value = _status.value.copy(
                        state = ConnectionTransportState.DEVICE_FOUND,
                        deviceName = peer.hostname,
                        endpoint = "${peer.companionHost}:${peer.port}",
                        detail = "USB Companion ready on ${peer.interfaceName}",
                        errorReason = null
                    )
                }
            } catch (_: SocketTimeoutException) {
                _discoveredPeer.value = null
                _status.value = _status.value.copy(
                    state = ConnectionTransportState.CONNECTION_FAILED,
                    detail = "USB network active (${usbNet.second}), but NEXUS Companion did not reply on port 47724/47725",
                    errorReason = "Companion not running or Windows Firewall blocking USB interface"
                )
            } catch (e: Exception) {
                _discoveredPeer.value = null
                _status.value = _status.value.copy(
                    state = ConnectionTransportState.CONNECTION_FAILED,
                    detail = "USB probe error: ${e.message}",
                    errorReason = e.message
                )
            } finally {
                runCatching { sock?.close() }
            }
        }
    }

    fun markConnected(hostname: String, endpoint: String) {
        _status.value = _status.value.copy(
            state = ConnectionTransportState.CONNECTED,
            deviceName = hostname,
            endpoint = endpoint,
            authenticated = true,
            encrypted = true,
            lastConnectedMs = System.currentTimeMillis(),
            detail = "USB TLS active ($endpoint)",
            errorReason = null
        )
    }

    fun markDisconnected() {
        _status.value = _status.value.copy(
            state = ConnectionTransportState.DISCONNECTED,
            authenticated = false,
            encrypted = false,
            detail = "USB telemetry disconnected"
        )
    }

    private fun findUsbNetworkInterface(): Pair<String, String>? {
        return runCatching {
            val ifaces = NetworkInterface.getNetworkInterfaces() ?: return null
            for (iface in ifaces) {
                if (!iface.isUp || iface.isLoopback) continue
                val name = iface.name.lowercase()
                if (name.startsWith("rndis") || name.startsWith("usb") || name.startsWith("ncm")) {
                    for (addr in iface.inetAddresses) {
                        if (addr is Inet4Address && !addr.isLoopbackAddress) {
                            return iface.name to (addr.hostAddress ?: continue)
                        }
                    }
                }
            }
            null
        }.getOrNull()
    }

    fun cleanup() {
        if (receiverRegistered) {
            runCatching { context.unregisterReceiver(usbReceiver) }
            receiverRegistered = false
        }
    }
}
