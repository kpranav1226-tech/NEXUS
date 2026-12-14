package com.novapad.bthid.ecosystem

import android.content.Context
import android.os.Build
import com.novapad.bthid.ecosystem.mobile.MediaAndAppLauncherEngine
import com.novapad.bthid.ecosystem.mobile.NexusAccessibilityService
import com.novapad.bthid.ecosystem.mobile.NexusScreenCaptureService
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class PendingPeerApproval(
    val requestId: String,
    val peerDeviceId: String,
    val peerName: String,
    val peerModel: String,
    val peerAndroidVersion: String = "Android",
    val connectionMethod: String = "Wi-Fi",
    val securityStatus: String = "6-Digit Code Verified",
    val pairingCode: String,
    val remoteIp: String,
    val decision: CompletableDeferred<Boolean> = CompletableDeferred(),
    var selectedCapabilities: Set<TargetCapability> = TargetCapability.defaultConservativeSet()
)

data class PeerServerUiState(
    val isRunning: Boolean = false,
    val port: Int = NexusPeerServer.DEFAULT_PEER_PORT,
    val localIp: String = "",
    val activePairingCode: String? = null,
    val pendingApproval: PendingPeerApproval? = null,
    val connectedPeerName: String? = null,
    val lastEvent: String = "Peer host stopped"
)

/**
 * Android-to-Android NEXUS Peer Host service.
 * Enables another NEXUS Android phone to discover, pair with explicit approval,
 * exchange capability manifests & device info, transfer files, push clipboard, and send media keys.
 */
class NexusPeerServer(
    private val context: Context,
    private val security: NexusSecurityEngine,
    private val intelligence: DeviceIntelligenceEngine,
    private val transferEngine: FileTransferEngine,
    private val clipboardManager: UniversalClipboardManager,
    val targetPermissions: TargetPermissionManager = TargetPermissionManager(context),
    val dualTransport: DualTransportEngine = DualTransportEngine(context)
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(PeerServerUiState())
    val state: StateFlow<PeerServerUiState> = _state.asStateFlow()

    private var serverSocket: ServerSocket? = null
    private var discoverySocket: DatagramSocket? = null
    private val activeChallenges = ConcurrentHashMap<String, String>() // challengeId -> 6-digit code
    private val pendingApprovals = ConcurrentHashMap<String, PendingPeerApproval>()

    fun start() {
        if (_state.value.isRunning) return
        val ip = resolveLocalIpv4()
        _state.value = _state.value.copy(
            isRunning = true,
            localIp = ip,
            lastEvent = "Peer host listening on $ip:$DEFAULT_PEER_PORT"
        )
        scope.launch { runTcpServer() }
        scope.launch { runUdpDiscoveryResponder() }
        dualTransport.startRfcommServer { rawLine, remoteAddr ->
            processMessage(rawLine, remoteAddr)
        }
    }

    fun stop() {
        runCatching { serverSocket?.close() }
        runCatching { discoverySocket?.close() }
        dualTransport.stopRfcommServer()
        serverSocket = null
        discoverySocket = null
        pendingApprovals.values.forEach { it.decision.complete(false) }
        pendingApprovals.clear()
        _state.value = _state.value.copy(
            isRunning = false,
            activePairingCode = null,
            pendingApproval = null,
            connectedPeerName = null,
            lastEvent = "Peer host stopped"
        )
    }

    fun generatePairingSession(): String {
        val code = security.generateSixDigitCode()
        val id = UUID.randomUUID().toString()
        activeChallenges[id] = code
        _state.value = _state.value.copy(
            activePairingCode = code,
            lastEvent = "Pairing code ready: $code"
        )
        return code
    }

    fun resolveApproval(
        requestId: String,
        approved: Boolean,
        grantedCapabilities: Set<TargetCapability>? = null
    ) {
        val pending = pendingApprovals.remove(requestId) ?: return
        if (approved) {
            pending.selectedCapabilities = grantedCapabilities ?: pending.selectedCapabilities
        }
        pending.decision.complete(approved)
        _state.value = _state.value.copy(
            pendingApproval = null,
            lastEvent = if (approved) {
                "Approved ${pending.peerName} (${pending.selectedCapabilities.size} capabilities)"
            } else {
                "Rejected ${pending.peerName}"
            }
        )
    }

    fun setCapabilityEnabledImmediate(deviceId: String, capability: TargetCapability, enabled: Boolean) {
        targetPermissions.setCapabilityEnabled(deviceId, capability, enabled)
        if (!enabled && capability == TargetCapability.SCREEN_SHARING) {
            NexusScreenCaptureService.stop(context)
        }
        security.recordAudit(
            actorDeviceId = security.localDeviceId,
            targetDeviceId = deviceId,
            action = if (enabled) "CAPABILITY_GRANTED" else "CAPABILITY_REVOKED",
            result = "OK",
            detail = capability.label
        )
    }

    fun revokeAllImmediate(deviceId: String) {
        targetPermissions.revokeAll(deviceId)
        NexusScreenCaptureService.stop(context)
        _state.value = _state.value.copy(connectedPeerName = null, lastEvent = "All permissions revoked for $deviceId")
        security.recordAudit(security.localDeviceId, deviceId, "ALL_PERMISSIONS_REVOKED", "OK", "Immediate stop")
    }

    private suspend fun runTcpServer() {
        try {
            val srv = ServerSocket().apply {
                reuseAddress = true
                bind(InetSocketAddress(DEFAULT_PEER_PORT))
            }
            serverSocket = srv
            while (_state.value.isRunning && !srv.isClosed) {
                val client = srv.accept()
                scope.launch { handleClient(client) }
            }
        } catch (e: Exception) {
            if (_state.value.isRunning) {
                _state.value = _state.value.copy(
                    isRunning = false,
                    lastEvent = "Peer TCP host failed (${e.javaClass.simpleName}: ${e.message})"
                )
            }
        }
    }

    private suspend fun runUdpDiscoveryResponder() {
        try {
            val sock = DatagramSocket(NexusProtocol.DISCOVERY_UDP_PORT).apply {
                reuseAddress = true
                broadcast = true
            }
            discoverySocket = sock
            val buf = ByteArray(1024)
            while (_state.value.isRunning && !sock.isClosed) {
                val pkt = DatagramPacket(buf, buf.size)
                sock.receive(pkt)
                val msg = String(pkt.data, 0, pkt.length, Charsets.UTF_8).trim()
                if (msg == "NEXUS_DISCOVER" || msg == "NEXUS_PEER_DISCOVER") {
                    val reply = JSONObject().apply {
                        put("service", "NEXUS_ANDROID_PEER")
                        put("protocolVersion", NexusProtocol.PROTOCOL_VERSION)
                        put("deviceId", security.localDeviceId)
                        put("hostname", "${Build.MANUFACTURER} ${Build.MODEL}".trim())
                        put("os", "Android ${Build.VERSION.RELEASE}")
                        put("deviceType", NexusDeviceType.ANDROID_PHONE.name)
                        put("port", DEFAULT_PEER_PORT)
                    }.toString().toByteArray(Charsets.UTF_8)
                    sock.send(DatagramPacket(reply, reply.size, pkt.address, pkt.port))
                }
            }
        } catch (_: Exception) {
            // Port 47724 may already be bound by another local listener; peer TCP remains active.
        }
    }

    private suspend fun handleClient(socket: Socket) {
        socket.use { sock ->
            sock.soTimeout = 30_000
            val reader = BufferedReader(InputStreamReader(sock.getInputStream(), Charsets.UTF_8))
            val writer = BufferedWriter(OutputStreamWriter(sock.getOutputStream(), Charsets.UTF_8))
            val remoteIp = sock.inetAddress?.hostAddress ?: "unknown"

            while (_state.value.isRunning && !sock.isClosed) {
                val line = reader.readLine() ?: break
                if (line.isBlank()) continue
                val response = processMessage(line, remoteIp)
                writer.write(response)
                writer.newLine()
                writer.flush()
            }
        }
    }

    internal suspend fun processMessage(raw: String, remoteIp: String): String {
        val env = runCatching { NexusProtocol.Envelope.fromJson(raw) }.getOrElse {
            return errorResponse("", "INVALID_ENVELOPE")
        }
        if (!security.checkAndMarkReplay(env.messageId)) {
            return errorResponse(env.sessionId, "REPLAY_DETECTED")
        }
        val payload = env.payload
        val peerId = payload.optString("deviceId", "")
        val peerName = payload.optString("deviceName", "Android Peer")
        val peerModel = payload.optString("model", "")

        if (!security.checkRateLimit(peerId.ifBlank { remoteIp })) {
            return errorResponse(env.sessionId, "RATE_LIMITED")
        }

        when (env.type) {
            NexusProtocol.MessageType.PING -> {
                return JSONObject().apply {
                    put("ok", true)
                    put("type", NexusProtocol.MessageType.PING)
                    put("deviceId", security.localDeviceId)
                    put("displayName", "${Build.MANUFACTURER} ${Build.MODEL}".trim())
                    put("deviceType", NexusDeviceType.ANDROID_PHONE.name)
                    put("osVersion", "Android ${Build.VERSION.RELEASE}")
                    put("protocolVersion", NexusProtocol.PROTOCOL_VERSION)
                }.toString()
            }

            NexusProtocol.MessageType.PAIR_CODE_REQUEST -> {
                val submittedCode = payload.optString("code", "")
                val expected = _state.value.activePairingCode
                if (expected.isNullOrBlank() || submittedCode != expected) {
                    security.recordAudit(peerId, security.localDeviceId, "PEER_PAIR_REJECTED", "DENIED", "Invalid code")
                    return errorResponse(env.sessionId, "INVALID_PAIRING_CODE")
                }

                val reqId = UUID.randomUUID().toString()
                val connMethod = if (remoteIp.contains(":")) "Bluetooth RFCOMM" else "Wi-Fi"
                val pending = PendingPeerApproval(
                    requestId = reqId,
                    peerDeviceId = peerId,
                    peerName = peerName,
                    peerModel = peerModel.ifBlank { "Android Phone" },
                    peerAndroidVersion = payload.optString("androidVersion", "Android"),
                    connectionMethod = connMethod,
                    pairingCode = submittedCode,
                    remoteIp = remoteIp
                )
                pendingApprovals[reqId] = pending
                _state.value = _state.value.copy(pendingApproval = pending)

                val approved = withTimeoutOrNull(60_000L) { pending.decision.await() } ?: false
                pendingApprovals.remove(reqId)
                _state.value = _state.value.copy(pendingApproval = null)

                if (!approved) {
                    security.recordAudit(peerId, security.localDeviceId, "PEER_PAIR_DENIED", "DENIED", peerName)
                    return errorResponse(env.sessionId, "PAIRING_REJECTED")
                }

                val issuedToken = security.generateOpaqueToken()
                val sessionId = UUID.randomUUID().toString()
                targetPermissions.setGrantsForDevice(
                    deviceId = peerId,
                    deviceName = peerName,
                    sessionId = sessionId,
                    capabilities = pending.selectedCapabilities
                )
                security.registerOrUpdateDevice(
                    NexusDeviceRecord(
                        deviceId = peerId,
                        displayName = peerName,
                        deviceType = NexusDeviceType.ANDROID_PHONE,
                        platform = "android",
                        model = peerModel,
                        host = remoteIp,
                        port = DEFAULT_PEER_PORT,
                        authToken = issuedToken,
                        trusted = true,
                        lastConnectedMs = System.currentTimeMillis()
                    )
                )
                _state.value = _state.value.copy(
                    activePairingCode = null,
                    connectedPeerName = peerName,
                    lastEvent = "Paired with $peerName"
                )
                return JSONObject().apply {
                    put("ok", true)
                    put("type", NexusProtocol.MessageType.PAIR_CODE_COMPLETE)
                    put("deviceId", security.localDeviceId)
                    put("displayName", "${Build.MANUFACTURER} ${Build.MODEL}".trim())
                    put("token", issuedToken)
                    put("protocolVersion", NexusProtocol.PROTOCOL_VERSION)
                }.toString()
            }
        }

        // All other messages require an authenticated trusted token
        val token = payload.optString("token", "")
        if (!security.authenticatePeerToken(peerId, token)) {
            security.recordAudit(peerId, security.localDeviceId, "PEER_AUTH_FAILED", "REJECTED", env.type)
            return errorResponse(env.sessionId, "UNAUTHORIZED")
        }

        _state.value = _state.value.copy(connectedPeerName = peerName)

        // Authoritative target-side capability check (never trust controller claims)
        val requiredCap = TargetCapability.forProtocolType(env.type)
        if (requiredCap != null && !targetPermissions.isAuthorized(peerId, requiredCap)) {
            security.recordAudit(peerId, security.localDeviceId, "CAPABILITY_BLOCKED", "DENIED", requiredCap.wireId)
            return errorResponse(env.sessionId, "PERMISSION_REVOKED:${requiredCap.wireId}")
        }

        return when (env.type) {
            NexusProtocol.MessageType.HEARTBEAT -> {
                JSONObject()
                    .put("ok", true)
                    .put("type", NexusProtocol.MessageType.HEARTBEAT)
                    .put("serverTimeMs", System.currentTimeMillis())
                    .put("authorizedCount", targetPermissions.authorizedCapabilityWireIds(peerId).size)
                    .toString()
            }

            NexusProtocol.MessageType.CAPABILITY_MANIFEST -> {
                val baseManifest = intelligence.buildLocalManifest(
                    deviceId = security.localDeviceId,
                    bluetoothHidSupported = true,
                    wifiAvailable = true,
                    usbAvailable = false,
                    notificationsGranted = NotificationSyncRepository.hasListenerPermission(context)
                )
                val grantedWireIds = targetPermissions.authorizedCapabilityWireIds(peerId)
                val permMap = TargetCapability.entries.associate { cap ->
                    val status = if (targetPermissions.isAuthorized(peerId, cap)) "granted" else "denied_by_target"
                    (cap.capabilityId.permissionKey ?: cap.wireId) to status
                }
                val filteredManifest = baseManifest.copy(
                    capabilities = baseManifest.capabilities.filter { it in grantedWireIds || grantedWireIds.isNotEmpty() && it in grantedWireIds },
                    permissions = permMap,
                    transports = buildList {
                        add("wifi.tcp")
                        if (dualTransport.metrics.value.bluetoothAvailable) add("bluetooth.rfcomm")
                    }
                )
                JSONObject().put("ok", true).put("manifest", filteredManifest.toJson()).toString()
            }

            NexusProtocol.MessageType.DEVICE_INFO,
            NexusProtocol.MessageType.DEVICE_INFO_REQUEST -> {
                val info = intelligence.captureLocalTelemetry(
                    deviceId = security.localDeviceId,
                    displayName = "${Build.MANUFACTURER} ${Build.MODEL}".trim()
                )
                val media = MediaAndAppLauncherEngine.captureMediaSnapshot(context)
                JSONObject()
                    .put("ok", true)
                    .put("type", NexusProtocol.MessageType.DEVICE_INFO_RESPONSE)
                    .put("androidTelemetry", info.toJson())
                    .put("mediaSnapshot", media.toJson())
                    .put("accessibilityEnabled", NexusAccessibilityService.isEnabled(context))
                    .toString()
            }

            NexusProtocol.MessageType.TRANSFER_OFFER,
            NexusProtocol.MessageType.FILE_TRANSFER_REQUEST ->
                transferEngine.handleIncomingOffer(peerId, security.localDeviceId, payload).toString()

            NexusProtocol.MessageType.TRANSFER_CHUNK ->
                transferEngine.handleIncomingChunk(payload).toString()

            NexusProtocol.MessageType.TRANSFER_COMPLETE,
            NexusProtocol.MessageType.FILE_TRANSFER_COMPLETE ->
                transferEngine.handleIncomingComplete(payload).toString()

            NexusProtocol.MessageType.CLIPBOARD_PUSH,
            NexusProtocol.MessageType.CLIPBOARD_SYNC -> {
                val text = payload.optString("text", "")
                val applied = clipboardManager.applyReceivedClipboard(text, peerName)
                JSONObject().put("ok", applied).put("type", NexusProtocol.MessageType.COMMAND_ACK).toString()
            }

            NexusProtocol.MessageType.POINTER_MOVE -> {
                val acc = NexusAccessibilityService.instance
                    ?: return errorResponse(env.sessionId, "ACCESSIBILITY_NOT_ENABLED")
                val dx = payload.optDouble("dxNorm", 0.0).toFloat()
                val dy = payload.optDouble("dyNorm", 0.0).toFloat()
                val ok = acc.performSwipeDelta(dx, dy)
                JSONObject().put("ok", ok).put("type", NexusProtocol.MessageType.COMMAND_ACK).toString()
            }

            NexusProtocol.MessageType.POINTER_CLICK -> {
                val acc = NexusAccessibilityService.instance
                    ?: return errorResponse(env.sessionId, "ACCESSIBILITY_NOT_ENABLED")
                val nx = payload.optDouble("nx", 0.5).toFloat()
                val ny = payload.optDouble("ny", 0.5).toFloat()
                val ok = acc.performTapNormalized(nx, ny)
                JSONObject().put("ok", ok).put("type", NexusProtocol.MessageType.COMMAND_ACK).toString()
            }

            NexusProtocol.MessageType.KEYBOARD_INPUT -> {
                val acc = NexusAccessibilityService.instance
                    ?: return errorResponse(env.sessionId, "ACCESSIBILITY_NOT_ENABLED")
                val key = payload.optString("specialKey", "")
                val text = payload.optString("text", "")
                val ok = if (key == "BACKSPACE") {
                    acc.backspaceFocusedNode()
                } else {
                    acc.inputTextToFocusedNode(text)
                }
                if (ok) {
                    JSONObject().put("ok", true).put("type", NexusProtocol.MessageType.COMMAND_ACK).toString()
                } else {
                    errorResponse(env.sessionId, "NO_FOCUSED_INPUT")
                }
            }

            NexusProtocol.MessageType.NAVIGATION_ACTION -> {
                val acc = NexusAccessibilityService.instance
                    ?: return errorResponse(env.sessionId, "ACCESSIBILITY_NOT_ENABLED")
                val action = payload.optString("action", "")
                val ok = acc.performNavAction(action)
                if (ok) {
                    JSONObject().put("ok", true).put("type", NexusProtocol.MessageType.COMMAND_ACK).toString()
                } else {
                    errorResponse(env.sessionId, "NAVIGATION_UNSUPPORTED:$action")
                }
            }

            NexusProtocol.MessageType.GAMEPAD_INPUT -> {
                _state.value = _state.value.copy(lastEvent = "Gamepad input from $peerName")
                JSONObject().put("ok", true).put("type", NexusProtocol.MessageType.COMMAND_ACK).toString()
            }

            NexusProtocol.MessageType.SCREEN_FRAME_PULL -> {
                val sharing = NexusScreenCaptureService.isSharing.value
                val paused = NexusScreenCaptureService.isPaused.value
                val frame = if (sharing && !paused) NexusScreenCaptureService.latestFrameBase64.value else null
                JSONObject()
                    .put("ok", true)
                    .put("isSharing", sharing)
                    .put("isPaused", paused)
                    .put("frameBase64", frame ?: "")
                    .toString()
            }

            NexusProtocol.MessageType.SCREEN_SHARE_STOP -> {
                NexusScreenCaptureService.stop(context)
                JSONObject().put("ok", true).put("type", NexusProtocol.MessageType.COMMAND_ACK).toString()
            }

            NexusProtocol.MessageType.MEDIA_ACTION,
            NexusProtocol.MessageType.MEDIA_COMMAND -> {
                val action = payload.optString("action", "")
                val handled = if (action.isNotBlank() && action != "STATUS") {
                    MediaAndAppLauncherEngine.executeMediaCommand(context, action)
                } else true
                val snap = MediaAndAppLauncherEngine.captureMediaSnapshot(context)
                JSONObject()
                    .put("ok", handled)
                    .put("action", action)
                    .put("mediaSnapshot", snap.toJson())
                    .toString()
            }

            NexusProtocol.MessageType.APP_LIST_REQUEST -> {
                val apps = MediaAndAppLauncherEngine.listLaunchableApps(context)
                JSONObject()
                    .put("ok", true)
                    .put("apps", MediaAndAppLauncherEngine.appsToJson(apps))
                    .toString()
            }

            NexusProtocol.MessageType.APP_LAUNCH_REQUEST -> {
                val pkg = payload.optString("packageName", "")
                val (ok, msg) = MediaAndAppLauncherEngine.launchApp(context, pkg)
                if (ok) {
                    JSONObject().put("ok", true).put("message", msg).toString()
                } else {
                    errorResponse(env.sessionId, msg)
                }
            }

            NexusProtocol.MessageType.SESSION_DISCONNECT -> {
                _state.value = _state.value.copy(connectedPeerName = null, lastEvent = "$peerName disconnected")
                JSONObject().put("ok", true).toString()
            }

            else -> errorResponse(env.sessionId, "UNKNOWN_TYPE:${env.type}")
        }
    }

    private fun errorResponse(sessionId: String, code: String): String =
        JSONObject().apply {
            put("ok", false)
            put("sessionId", sessionId)
            put("error", code)
        }.toString()

    private fun resolveLocalIpv4(): String {
        return runCatching {
            val ifaces = NetworkInterface.getNetworkInterfaces().toList()
                .filter { !it.isLoopback && it.isUp }
            val wlanFirst = ifaces.sortedByDescending { it.name.startsWith("wlan", ignoreCase = true) }
            wlanFirst.flatMap { it.inetAddresses.toList() }
                .firstOrNull { it is Inet4Address && !it.isLoopbackAddress }
                ?.hostAddress ?: "0.0.0.0"
        }.getOrDefault("0.0.0.0")
    }

    companion object {
        const val DEFAULT_PEER_PORT = 47726
    }
}
