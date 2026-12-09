package com.novapad.bthid.features.pcmonitor

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean

data class DiscoveryUiState(
    val scanState: DiscoveryScanState = DiscoveryScanState.IDLE,
    val statusMessage: String = "Ready to scan local Wi-Fi",
    val discoveredPcs: List<DiscoveredPc> = emptyList()
)

class PcMonitorDiscovery(private val context: Context) {
    companion object {
        const val SERVICE_TYPE = "_nexus-pc._tcp."
        const val UDP_DISCOVERY_PORT = 47724
        private const val SCAN_WINDOW_MS = 6500L
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val nsdManager = context.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    private val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val _state = MutableStateFlow(DiscoveryUiState())
    val state: StateFlow<DiscoveryUiState> = _state.asStateFlow()

    private var scanJob: Job? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private val foundMap = LinkedHashMap<String, DiscoveredPc>()
    private val resolveQueue = ConcurrentLinkedQueue<NsdServiceInfo>()
    private val resolving = AtomicBoolean(false)

    fun isOnLocalNetwork(): Boolean {
        val cm = connectivityManager ?: return true
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    fun startScan(pairedPcs: List<PairedPcProfile>) {
        stopScan()
        if (!isOnLocalNetwork()) {
            _state.value = DiscoveryUiState(
                scanState = DiscoveryScanState.NETWORK_UNAVAILABLE,
                statusMessage = "Phone is not on Wi-Fi or local Ethernet. Connect both your phone and Windows PC to the same Wi-Fi network.",
                discoveredPcs = emptyList()
            )
            return
        }

        synchronized(foundMap) {
            foundMap.clear()
        }
        _state.value = DiscoveryUiState(
            scanState = DiscoveryScanState.SEARCHING,
            statusMessage = "Searching local network for NEXUS Companion (_nexus-pc._tcp)...",
            discoveredPcs = emptyList()
        )

        scanJob = scope.launch {
            acquireMulticastLock()
            startNsdDiscovery(pairedPcs)
            launch { runUdpProbe(pairedPcs) }

            delay(SCAN_WINDOW_MS)
            stopNsdOnly()
            releaseMulticastLock()

            val finalList = synchronized(foundMap) { foundMap.values.toList() }
            if (finalList.isEmpty() && _state.value.scanState == DiscoveryScanState.SEARCHING) {
                _state.value = DiscoveryUiState(
                    scanState = DiscoveryScanState.NO_DEVICES,
                    statusMessage = "No NEXUS Companion found. Ensure nexus_pc_monitor.py is running, both devices are on the same Wi-Fi (not guest/AP-isolated), and Windows Firewall allows UDP 5353/47724 and TCP 47725.",
                    discoveredPcs = emptyList()
                )
            } else if (finalList.isNotEmpty()) {
                _state.value = DiscoveryUiState(
                    scanState = DiscoveryScanState.FOUND,
                    statusMessage = "Found ${finalList.size} Windows companion(s) on local network",
                    discoveredPcs = finalList
                )
            }
        }
    }

    fun stopScan() {
        scanJob?.cancel()
        scanJob = null
        stopNsdOnly()
        releaseMulticastLock()
    }

    private fun startNsdDiscovery(pairedPcs: List<PairedPcProfile>) {
        val mgr = nsdManager ?: return
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) {}
            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                if (serviceInfo.serviceType.contains("_nexus-pc")) {
                    resolveQueue.add(serviceInfo)
                    drainResolveQueue(pairedPcs)
                }
            }
            override fun onServiceLost(serviceInfo: NsdServiceInfo) {}
            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                if (synchronized(foundMap) { foundMap.isEmpty() }) {
                    _state.value = _state.value.copy(
                        scanState = DiscoveryScanState.BLOCKED_OR_ERROR,
                        statusMessage = "mDNS discovery blocked or failed (code $errorCode). Check Wi-Fi multicast or use QR / Manual IP."
                    )
                }
            }
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
        }
        discoveryListener = listener
        runCatching {
            mgr.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
        }.onFailure {
            _state.value = _state.value.copy(
                scanState = DiscoveryScanState.BLOCKED_OR_ERROR,
                statusMessage = "Unable to start mDNS discovery: ${it.message}"
            )
        }
    }

    @Suppress("DEPRECATION")
    private fun drainResolveQueue(pairedPcs: List<PairedPcProfile>) {
        if (!resolving.compareAndSet(false, true)) return
        val mgr = nsdManager ?: run {
            resolving.set(false)
            return
        }
        val next = resolveQueue.poll() ?: run {
            resolving.set(false)
            return
        }
        runCatching {
            mgr.resolveService(next, object : NsdManager.ResolveListener {
                override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                    resolving.set(false)
                    drainResolveQueue(pairedPcs)
                }

                override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                    val hostAddr = serviceInfo.host?.hostAddress ?: ""
                    val port = serviceInfo.port
                    val attrs = serviceInfo.attributes
                    fun attr(key: String): String = attrs[key]?.toString(Charsets.UTF_8)?.trim() ?: ""

                    if (hostAddr.isNotBlank() && port in 1..65535) {
                        val compId = attr("id")
                        val hostname = attr("host").ifBlank { serviceInfo.serviceName }
                        val osName = attr("os").ifBlank { "Windows" }
                        val fpHint = attr("fp")
                        recordDiscovered(
                            DiscoveredPc(
                                companionId = compId,
                                serviceName = serviceInfo.serviceName,
                                hostname = hostname,
                                os = osName,
                                host = hostAddr,
                                port = port,
                                certFingerprintHint = fpHint,
                                discoverySource = "mDNS"
                            ),
                            pairedPcs = pairedPcs
                        )
                    }
                    resolving.set(false)
                    drainResolveQueue(pairedPcs)
                }
            })
        }.onFailure {
            resolving.set(false)
        }
    }

    private suspend fun runUdpProbe(pairedPcs: List<PairedPcProfile>) {
        var sock: DatagramSocket? = null
        try {
            sock = DatagramSocket().apply {
                broadcast = true
                soTimeout = 900
            }
            val payload = "NEXUS_DISCOVER_V1".toByteArray(Charsets.UTF_8)
            val targets = buildList {
                add(InetAddress.getByName("255.255.255.255"))
                computeSubnetBroadcast()?.let { add(it) }
                pairedPcs.forEach { pc ->
                    if (pc.host.isNotBlank()) {
                        runCatching { InetAddress.getByName(pc.host) }.getOrNull()?.let { add(it) }
                    }
                }
            }.distinct()
            repeat(2) {
                if (!scope.isActive) return
                for (target in targets) {
                    runCatching {
                        sock.send(DatagramPacket(payload, payload.size, target, UDP_DISCOVERY_PORT))
                    }
                }
                val deadline = System.currentTimeMillis() + 1800L
                val buf = ByteArray(2048)
                while (System.currentTimeMillis() < deadline && scope.isActive) {
                    val pkt = DatagramPacket(buf, buf.size)
                    try {
                        sock.receive(pkt)
                        val raw = String(pkt.data, 0, pkt.length, Charsets.UTF_8)
                        val obj = JSONObject(raw)
                        if (obj.optString("service") == "NEXUS_PC_MONITOR") {
                            val host = obj.optString("host", pkt.address.hostAddress ?: "")
                            val port = obj.optInt("port", 47725)
                            val compId = obj.optString("companionId", "")
                            val hostname = obj.optString("hostname", host)
                            val osName = obj.optString("os", "Windows")
                            val certFull = obj.optString("certSha256", "").uppercase()
                            if (host.isNotBlank() && port in 1..65535) {
                                recordDiscovered(
                                    DiscoveredPc(
                                        companionId = compId,
                                        serviceName = hostname,
                                        hostname = hostname,
                                        os = osName,
                                        host = host,
                                        port = port,
                                        certFingerprintHint = certFull.take(16),
                                        certSha256Full = certFull,
                                        discoverySource = "LAN Broadcast"
                                    ),
                                    pairedPcs = pairedPcs
                                )
                            }
                        }
                    } catch (_: SocketTimeoutException) {
                        break
                    } catch (_: Exception) {
                    }
                }
            }
        } catch (_: Exception) {
        } finally {
            runCatching { sock?.close() }
        }
    }

    private fun recordDiscovered(pc: DiscoveredPc, pairedPcs: List<PairedPcProfile>) {
        val isPaired = pairedPcs.any {
            (pc.companionId.isNotBlank() && it.companionId == pc.companionId) ||
                (it.host == pc.host && it.port == pc.port)
        }
        val key = pc.companionId.ifBlank { "${pc.host}:${pc.port}" }
        val updated = synchronized(foundMap) {
            val existing = foundMap[key]
            val merged = pc.copy(
                isPaired = isPaired,
                certSha256Full = pc.certSha256Full.ifBlank { existing?.certSha256Full ?: "" }
            )
            foundMap[key] = merged
            foundMap.values.toList()
        }
        _state.value = DiscoveryUiState(
            scanState = DiscoveryScanState.FOUND,
            statusMessage = "Found ${updated.size} Windows companion(s) on local network",
            discoveredPcs = updated
        )
    }

    @Suppress("DEPRECATION")
    private fun computeSubnetBroadcast(): InetAddress? {
        return try {
            val dhcp = wifiManager?.dhcpInfo ?: return null
            if (dhcp.ipAddress == 0 || dhcp.netmask == 0) return null
            val broadcast = (dhcp.ipAddress and dhcp.netmask) or dhcp.netmask.inv()
            val bytes = byteArrayOf(
                (broadcast and 0xff).toByte(),
                ((broadcast shr 8) and 0xff).toByte(),
                ((broadcast shr 16) and 0xff).toByte(),
                ((broadcast shr 24) and 0xff).toByte()
            )
            InetAddress.getByAddress(bytes)
        } catch (_: Exception) {
            null
        }
    }

    private fun stopNsdOnly() {
        val mgr = nsdManager ?: return
        val listener = discoveryListener ?: return
        discoveryListener = null
        runCatching { mgr.stopServiceDiscovery(listener) }
        resolveQueue.clear()
        resolving.set(false)
    }

    private fun acquireMulticastLock() {
        runCatching {
            if (multicastLock == null) {
                multicastLock = wifiManager?.createMulticastLock("nexus_pc_monitor_mdns")?.apply {
                    setReferenceCounted(false)
                }
            }
            if (multicastLock?.isHeld == false) {
                multicastLock?.acquire()
            }
        }
    }

    private fun releaseMulticastLock() {
        runCatching {
            if (multicastLock?.isHeld == true) {
                multicastLock?.release()
            }
        }
    }
}
