package com.novapad.bthid.core.connections

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pDevice
import android.net.wifi.p2p.WifiP2pInfo
import android.net.wifi.p2p.WifiP2pManager
import android.net.wifi.WpsInfo
import android.os.Build
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class WifiDirectPeerItem(
    val deviceName: String,
    val deviceAddress: String,
    val status: Int,
    val isGroupOwner: Boolean
) {
    val statusLabel: String
        get() = when (status) {
            WifiP2pDevice.CONNECTED -> "Connected"
            WifiP2pDevice.INVITED -> "Invited"
            WifiP2pDevice.AVAILABLE -> "Available"
            WifiP2pDevice.FAILED -> "Failed"
            WifiP2pDevice.UNAVAILABLE -> "Unavailable"
            else -> "Unknown"
        }
}

/**
 * Manages Android WifiP2pManager discovery, peer connection negotiation, group owner
 * resolution, and disconnection. Never fakes a connection: only reports CONNECTED once
 * a Wi-Fi P2P group is formed AND groupOwnerAddress is known.
 */
class WifiDirectConnectionManager(
    private val context: Context,
    private val onGroupEndpointReady: (groupOwnerHost: String, isThisDeviceGo: Boolean) -> Unit = { _, _ -> },
    private val onGroupDisconnected: () -> Unit = {}
) {
    private val p2pManager = context.getSystemService(Context.WIFI_P2P_SERVICE) as? WifiP2pManager
    private var channel: WifiP2pManager.Channel? = null
    private var receiverRegistered = false

    private val _status = MutableStateFlow(
        TransportStatus(
            transport = TransportType.WIFI_DIRECT,
            supported = p2pManager != null && context.packageManager.hasSystemFeature(PackageManager.FEATURE_WIFI_DIRECT),
            state = if (p2pManager == null) ConnectionTransportState.UNAVAILABLE else ConnectionTransportState.DISCONNECTED,
            detail = if (p2pManager == null) "Wi-Fi Direct hardware not present" else "Idle"
        )
    )
    val status: StateFlow<TransportStatus> = _status.asStateFlow()

    private val _peers = MutableStateFlow<List<WifiDirectPeerItem>>(emptyList())
    val peers: StateFlow<List<WifiDirectPeerItem>> = _peers.asStateFlow()

    private val receiver = object : BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        override fun onReceive(ctx: Context, intent: Intent) {
            when (intent.action) {
                WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION -> {
                    val state = intent.getIntExtra(WifiP2pManager.EXTRA_WIFI_STATE, -1)
                    if (state != WifiP2pManager.WIFI_P2P_STATE_ENABLED) {
                        _status.value = _status.value.copy(
                            state = ConnectionTransportState.UNAVAILABLE,
                            detail = "Wi-Fi Direct disabled (turn on Wi-Fi)",
                            errorReason = "Wi-Fi radio is off"
                        )
                    } else if (_status.value.state == ConnectionTransportState.UNAVAILABLE) {
                        _status.value = _status.value.copy(
                            state = ConnectionTransportState.DISCONNECTED,
                            detail = "Wi-Fi Direct ready",
                            errorReason = null
                        )
                    }
                }

                WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION -> {
                    if (hasRequiredPermission()) {
                        channel?.let { ch ->
                            p2pManager?.requestPeers(ch) { peerList ->
                                val list = peerList.deviceList.map { dev ->
                                    WifiDirectPeerItem(
                                        deviceName = dev.deviceName.ifBlank { dev.deviceAddress },
                                        deviceAddress = dev.deviceAddress,
                                        status = dev.status,
                                        isGroupOwner = dev.isGroupOwner
                                    )
                                }
                                _peers.value = list
                                if (_status.value.state == ConnectionTransportState.DISCOVERING && list.isNotEmpty()) {
                                    _status.value = _status.value.copy(
                                        state = ConnectionTransportState.DEVICE_FOUND,
                                        detail = "Found ${list.size} Wi-Fi Direct peer(s)"
                                    )
                                }
                            }
                        }
                    }
                }

                WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION -> {
                    channel?.let { ch ->
                        p2pManager?.requestConnectionInfo(ch) { info: WifiP2pInfo? ->
                            if (info != null && info.groupFormed) {
                                val goHost = info.groupOwnerAddress?.hostAddress
                                _status.value = _status.value.copy(
                                    state = ConnectionTransportState.CONNECTING,
                                    endpoint = goHost,
                                    detail = if (goHost != null) {
                                        "P2P group formed (GO: $goHost) — authenticating companion..."
                                    } else {
                                        "P2P group formed — resolving host address..."
                                    },
                                    errorReason = null
                                )
                                if (!goHost.isNullOrBlank()) {
                                    onGroupEndpointReady(goHost, info.isGroupOwner)
                                }
                            } else {
                                _status.value = _status.value.copy(
                                    state = ConnectionTransportState.DISCONNECTED,
                                    endpoint = null,
                                    authenticated = false,
                                    encrypted = false,
                                    detail = "Wi-Fi Direct disconnected"
                                )
                                onGroupDisconnected()
                            }
                        }
                    }
                }
            }
        }
    }

    fun hasRequiredPermission(): Boolean {
        val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.NEARBY_WIFI_DEVICES
        } else {
            Manifest.permission.ACCESS_FINE_LOCATION
        }
        return ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
    }

    fun requiredPermissionName(): String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.NEARBY_WIFI_DEVICES
        } else {
            Manifest.permission.ACCESS_FINE_LOCATION
        }

    fun initialize() {
        val mgr = p2pManager ?: return
        if (channel == null) {
            channel = mgr.initialize(context, Looper.getMainLooper(), null)
        }
        if (!receiverRegistered) {
            val filter = IntentFilter().apply {
                addAction(WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION)
                addAction(WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION)
                addAction(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION)
            }
            ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            receiverRegistered = true
        }
    }

    @SuppressLint("MissingPermission")
    fun discoverPeers() {
        initialize()
        val mgr = p2pManager
        val ch = channel
        if (mgr == null || ch == null || !_status.value.supported) {
            _status.value = _status.value.copy(
                state = ConnectionTransportState.UNAVAILABLE,
                detail = "Wi-Fi Direct is not supported on this device"
            )
            return
        }
        if (!hasRequiredPermission()) {
            _status.value = _status.value.copy(
                state = ConnectionTransportState.CONNECTION_FAILED,
                detail = "Nearby Wi-Fi / Location permission required for Wi-Fi Direct",
                errorReason = "Missing ${requiredPermissionName()}"
            )
            return
        }
        _status.value = _status.value.copy(
            state = ConnectionTransportState.DISCOVERING,
            detail = "Scanning for Wi-Fi Direct peers...",
            errorReason = null
        )
        mgr.discoverPeers(ch, object : WifiP2pManager.ActionListener {
            override fun onSuccess() {}
            override fun onFailure(reason: Int) {
                val msg = when (reason) {
                    WifiP2pManager.P2P_UNSUPPORTED -> "Wi-Fi Direct unsupported"
                    WifiP2pManager.BUSY -> "Wi-Fi Direct busy (try again)"
                    else -> "Discovery failed (code $reason)"
                }
                _status.value = _status.value.copy(
                    state = ConnectionTransportState.CONNECTION_FAILED,
                    detail = msg,
                    errorReason = msg
                )
            }
        })
    }

    @SuppressLint("MissingPermission")
    fun connectToPeer(peer: WifiDirectPeerItem) {
        val mgr = p2pManager ?: return
        val ch = channel ?: return
        if (!hasRequiredPermission()) return
        val config = WifiP2pConfig().apply {
            deviceAddress = peer.deviceAddress
            wps.setup = WpsInfo.PBC
        }
        _status.value = _status.value.copy(
            state = ConnectionTransportState.CONNECTING,
            deviceName = peer.deviceName,
            detail = "Negotiating Wi-Fi Direct with ${peer.deviceName}...",
            errorReason = null
        )
        mgr.connect(ch, config, object : WifiP2pManager.ActionListener {
            override fun onSuccess() {}
            override fun onFailure(reason: Int) {
                _status.value = _status.value.copy(
                    state = ConnectionTransportState.CONNECTION_FAILED,
                    detail = "Wi-Fi Direct connect failed (code $reason)",
                    errorReason = "P2P connect error $reason"
                )
            }
        })
    }

    fun markCompanionAuthenticated(hostname: String, endpoint: String) {
        _status.value = _status.value.copy(
            state = ConnectionTransportState.CONNECTED,
            deviceName = hostname,
            endpoint = endpoint,
            authenticated = true,
            encrypted = true,
            lastConnectedMs = System.currentTimeMillis(),
            detail = "Wi-Fi Direct TLS active ($endpoint)",
            errorReason = null
        )
    }

    fun markCompanionFailed(reason: String) {
        _status.value = _status.value.copy(
            state = ConnectionTransportState.CONNECTION_FAILED,
            authenticated = false,
            encrypted = false,
            detail = reason,
            errorReason = reason
        )
    }

    fun disconnect() {
        val mgr = p2pManager
        val ch = channel
        if (mgr != null && ch != null) {
            runCatching { mgr.removeGroup(ch, null) }
            runCatching { mgr.cancelConnect(ch, null) }
        }
        _status.value = _status.value.copy(
            state = ConnectionTransportState.DISCONNECTED,
            endpoint = null,
            authenticated = false,
            encrypted = false,
            detail = "Wi-Fi Direct disconnected"
        )
    }

    fun cleanup() {
        if (receiverRegistered) {
            runCatching { context.unregisterReceiver(receiver) }
            receiverRegistered = false
        }
    }
}
