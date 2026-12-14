package com.novapad.bthid.ecosystem

import android.content.Context
import android.net.Uri
import android.os.Build
import com.novapad.bthid.bluetooth.BluetoothHidController
import com.novapad.bthid.core.connections.TransportType
import com.novapad.bthid.core.connections.UniversalConnectionManager
import com.novapad.bthid.ecosystem.mobile.LaunchableAppInfo
import com.novapad.bthid.ecosystem.mobile.MediaAndAppLauncherEngine
import com.novapad.bthid.ecosystem.mobile.MediaPlaybackSnapshot
import com.novapad.bthid.features.pcmonitor.MonitorConnectionState
import com.novapad.bthid.features.pcmonitor.PairedPcProfile
import com.novapad.bthid.features.pcmonitor.PcMonitorClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.UUID

data class DiscoveredPeer(
    val deviceId: String,
    val displayName: String,
    val deviceType: NexusDeviceType,
    val osVersion: String,
    val host: String,
    val port: Int,
    val lastSeenMs: Long = System.currentTimeMillis()
)

data class EcosystemUiState(
    val localDeviceId: String = "",
    val selectedCategory: TargetDeviceType? = null,
    val workspaceConfiguration: WorkspaceConfiguration? = null,
    val activeTarget: NexusDeviceRecord? = null,
    val activeSession: NexusSession? = null,
    val activeManifest: CapabilityManifest? = null,
    val resolvedCapabilities: List<ResolvedCapability> = emptyList(),
    val connectionState: EcosystemConnectionState = EcosystemConnectionState.DISCONNECTED,
    val trustedDevices: List<NexusDeviceRecord> = emptyList(),
    val discoveredPeers: List<DiscoveredPeer> = emptyList(),
    val isScanningPeers: Boolean = false,
    val peerTelemetry: AndroidDeviceTelemetry? = null,
    val peerMediaSnapshot: MediaPlaybackSnapshot? = null,
    val peerAccessibilityEnabled: Boolean = false,
    val peerApps: List<LaunchableAppInfo> = emptyList(),
    val remoteScreenFrameBase64: String? = null,
    val remoteScreenSharing: Boolean = false,
    val screenShareConsentGranted: Boolean = false,
    val screenShareActive: Boolean = false,
    val screenShareStatus: String = "Stopped (requires explicit consent)",
    val lastInputError: String? = null,
    val statusMessage: String = "Select a Windows PC or Android Peer to begin"
) {
    val activeTargetType: NexusDeviceType
        get() = activeTarget?.deviceType ?: NexusDeviceType.UNKNOWN

    fun capabilityState(id: NexusCapabilityId): ResolvedCapability? =
        resolvedCapabilities.firstOrNull { it.capability == id }
}

/**
 * Central orchestrator for NEXUS Universal Device Ecosystem.
 * Coordinates Windows PC targets, Android-to-Android peers, capability resolution,
 * safe device switching, file transfer, clipboard, notifications, and emergency stop.
 */
class NexusEcosystemCoordinator(
    private val context: Context,
    private val hidController: BluetoothHidController,
    private val pcMonitorClient: PcMonitorClient,
    private val universalConnectionManager: UniversalConnectionManager
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val security = NexusSecurityEngine(context.applicationContext)
    val intelligence = DeviceIntelligenceEngine(context.applicationContext)
    val transferEngine = FileTransferEngine(context.applicationContext)
    val clipboardManager = UniversalClipboardManager(context.applicationContext)
    val peerServer = NexusPeerServer(
        context = context.applicationContext,
        security = security,
        intelligence = intelligence,
        transferEngine = transferEngine,
        clipboardManager = clipboardManager
    )
    val dualTransport: DualTransportEngine
        get() = peerServer.dualTransport

    private val _uiState = MutableStateFlow(
        EcosystemUiState(localDeviceId = security.localDeviceId)
    )
    val uiState: StateFlow<EcosystemUiState> = _uiState.asStateFlow()

    private var peerPollingJob: Job? = null
    private var onStopExternalStreams: (() -> Unit)? = null

    init {
        scope.launch {
            combine(
                security.trustedDevices,
                pcMonitorClient.uiState,
                universalConnectionManager.snapshot
            ) { trusted, pcMon, connSnap ->
                Triple(trusted, pcMon, connSnap)
            }.collect { (trusted, pcMon, connSnap) ->
                val cur = _uiState.value
                val active = cur.activeTarget

                // Keep Windows PC state synchronized if a PC is active or connected
                val pcConnected = pcMon.connectionState == MonitorConnectionState.CONNECTED
                val hidConnected = connSnap.bluetoothHid.isConnected

                val nextTarget = if (active == null && (pcConnected || hidConnected)) {
                    val hostName = pcMon.snapshot?.hardware?.hostname
                        ?: connSnap.bluetoothHid.deviceName
                        ?: "Windows PC"
                    NexusDeviceRecord(
                        deviceId = "windows-active",
                        displayName = hostName,
                        deviceType = NexusDeviceType.WINDOWS_PC,
                        platform = "windows",
                        trusted = true
                    )
                } else {
                    active
                }

                val nextState = when {
                    nextTarget == null -> EcosystemConnectionState.DISCONNECTED
                    nextTarget.deviceType == NexusDeviceType.WINDOWS_PC -> when {
                        pcConnected && hidConnected -> EcosystemConnectionState.CONNECTED
                        pcConnected || hidConnected -> EcosystemConnectionState.PARTIALLY_AUTHORIZED
                        pcMon.connectionState == MonitorConnectionState.CONNECTING -> EcosystemConnectionState.AUTHENTICATING
                        else -> cur.connectionState
                    }
                    else -> cur.connectionState
                }

                val nextManifest = when (nextTarget?.deviceType) {
                    NexusDeviceType.WINDOWS_PC -> intelligence.buildDefaultWindowsManifest(
                        deviceId = nextTarget.deviceId,
                        hostname = nextTarget.displayName,
                        hasBluetoothHid = true,
                        hasTelemetryChannel = pcConnected
                    )
                    else -> cur.activeManifest ?: nextTarget?.manifest
                }

                val resolved = intelligence.resolveCapabilities(
                    manifest = nextManifest,
                    connectionState = nextState,
                    activeTransport = connSnap.activeTelemetryTransport ?: if (hidConnected) TransportType.BLUETOOTH_HID else null,
                    hidConnected = hidConnected
                )

                val wsConfig = cur.selectedCategory?.let { cat ->
                    AdaptiveWorkspaceManager.buildWorkspace(
                        selectedCategory = cat,
                        manifest = nextManifest,
                        session = cur.activeSession,
                        resolvedCapabilities = resolved,
                        connectionState = nextState
                    )
                }

                _uiState.value = cur.copy(
                    trustedDevices = trusted,
                    activeTarget = nextTarget,
                    activeManifest = nextManifest,
                    resolvedCapabilities = resolved,
                    workspaceConfiguration = wsConfig,
                    connectionState = nextState
                )
            }
        }
    }

    fun registerExternalStreamStopper(stopper: () -> Unit) {
        onStopExternalStreams = stopper
    }

    fun selectTargetCategory(category: TargetDeviceType) {
        val cur = _uiState.value
        val activeMismatch = cur.activeTarget != null && (
            (category == TargetDeviceType.MOBILE_PHONE && cur.activeTarget.deviceType != NexusDeviceType.ANDROID_PHONE) ||
                (category == TargetDeviceType.LAPTOP_PC && cur.activeTarget.deviceType != NexusDeviceType.WINDOWS_PC)
            )
        if (activeMismatch) {
            releaseInputsAndStopStreams()
        }
        val nextTarget = if (activeMismatch) null else cur.activeTarget
        val nextManifest = if (activeMismatch) null else cur.activeManifest
        val nextSession = if (activeMismatch) null else cur.activeSession
        val nextState = if (activeMismatch) EcosystemConnectionState.DISCONNECTED else cur.connectionState
        val nextResolved = if (activeMismatch) emptyList() else cur.resolvedCapabilities

        val ws = AdaptiveWorkspaceManager.buildWorkspace(
            selectedCategory = category,
            manifest = nextManifest,
            session = nextSession,
            resolvedCapabilities = nextResolved,
            connectionState = nextState
        )
        _uiState.value = cur.copy(
            selectedCategory = category,
            workspaceConfiguration = ws,
            activeTarget = nextTarget,
            activeManifest = nextManifest,
            activeSession = nextSession,
            resolvedCapabilities = nextResolved,
            connectionState = nextState,
            statusMessage = when (category) {
                TargetDeviceType.MOBILE_PHONE -> "Discovering compatible Android smartphones..."
                TargetDeviceType.LAPTOP_PC -> "Discovering compatible Windows PCs..."
            }
        )
        when (category) {
            TargetDeviceType.MOBILE_PHONE -> {
                if (!peerServer.state.value.isRunning) {
                    peerServer.start()
                }
                if (peerServer.state.value.activePairingCode == null) {
                    peerServer.generatePairingSession()
                }
                scanForAndroidPeers()
            }
            TargetDeviceType.LAPTOP_PC -> universalConnectionManager.scanAllTransports()
        }
    }

    fun clearTargetCategorySelection() {
        _uiState.value = _uiState.value.copy(
            selectedCategory = null,
            workspaceConfiguration = null
        )
    }

    /**
     * Safe device switching:
     * 1. Release all active input controls.
     * 2. Stop target-specific streams.
     * 3. Close previous session safely.
     * 4. Connect to the new target and load its capability manifest.
     */
    fun switchTargetDevice(target: NexusDeviceRecord) {
        scope.launch {
            releaseInputsAndStopStreams()
            val prev = _uiState.value.activeTarget
            if (prev != null && prev.deviceId != target.deviceId) {
                if (prev.deviceType == NexusDeviceType.WINDOWS_PC) {
                    pcMonitorClient.disconnect()
                }
                security.recordAudit(security.localDeviceId, prev.deviceId, "SESSION_CLOSED_FOR_SWITCH", "OK", prev.displayName)
            }

            _uiState.value = _uiState.value.copy(
                activeTarget = target,
                connectionState = EcosystemConnectionState.AUTHENTICATING,
                peerTelemetry = null,
                statusMessage = "Switching to ${target.displayName}..."
            )

            if (target.deviceType == NexusDeviceType.WINDOWS_PC) {
                if (target.host.isNotBlank() && target.authToken.isNotBlank()) {
                    pcMonitorClient.connect(
                        PairedPcProfile(
                            id = target.deviceId,
                            companionId = target.deviceId,
                            hostname = target.displayName,
                            os = target.osVersion.ifBlank { "Windows" },
                            host = target.host,
                            port = target.port,
                            token = target.authToken,
                            certSha256 = target.certSha256
                        )
                    )
                }
                val manifest = intelligence.buildDefaultWindowsManifest(
                    deviceId = target.deviceId,
                    hostname = target.displayName,
                    hasBluetoothHid = true,
                    hasTelemetryChannel = target.host.isNotBlank()
                )
                _uiState.value = _uiState.value.copy(
                    activeManifest = manifest,
                    activeSession = NexusSession(
                        sessionId = UUID.randomUUID().toString(),
                        controllerId = security.localDeviceId,
                        targetDeviceId = target.deviceId,
                        transport = TransportType.SAME_WIFI,
                        state = EcosystemConnectionState.CONNECTED
                    ),
                    connectionState = EcosystemConnectionState.CONNECTED,
                    statusMessage = "Active workspace: ${target.displayName} (Windows PC)"
                )
            } else {
                connectToAndroidPeer(target)
            }
        }
    }

    fun scanForAndroidPeers() {
        if (_uiState.value.isScanningPeers) return
        _uiState.value = _uiState.value.copy(isScanningPeers = true, statusMessage = "Scanning LAN for NEXUS peers...")
        scope.launch {
            val found = withContext(Dispatchers.IO) {
                val results = mutableListOf<DiscoveredPeer>()
                runCatching {
                    DatagramSocket().use { sock ->
                        sock.broadcast = true
                        sock.soTimeout = 1500
                        val req = "NEXUS_PEER_DISCOVER".toByteArray(Charsets.UTF_8)
                        val targets = buildSet {
                            add(InetAddress.getByName("255.255.255.255"))
                            runCatching {
                                java.net.NetworkInterface.getNetworkInterfaces().toList()
                                    .filter { !it.isLoopback && it.isUp }
                                    .flatMap { it.interfaceAddresses }
                                    .mapNotNull { it.broadcast }
                                    .forEach { add(it) }
                            }
                        }
                        targets.forEach { addr ->
                            runCatching {
                                sock.send(DatagramPacket(req, req.size, addr, NexusProtocol.DISCOVERY_UDP_PORT))
                            }
                        }
                        val buf = ByteArray(2048)
                        val deadline = System.currentTimeMillis() + 1800L
                        while (System.currentTimeMillis() < deadline) {
                            val pkt = DatagramPacket(buf, buf.size)
                            try {
                                sock.receive(pkt)
                            } catch (_: Exception) {
                                break
                            }
                            val raw = String(pkt.data, 0, pkt.length, Charsets.UTF_8)
                            val json = runCatching { JSONObject(raw) }.getOrNull() ?: continue
                            val devId = json.optString("deviceId")
                            if (devId.isBlank() || devId == security.localDeviceId) continue
                            if (json.optString("service") != "NEXUS_ANDROID_PEER") continue
                            results.add(
                                DiscoveredPeer(
                                    deviceId = devId,
                                    displayName = json.optString("hostname", "Android Peer"),
                                    deviceType = NexusDeviceType.ANDROID_PHONE,
                                    osVersion = json.optString("os", "Android"),
                                    host = pkt.address.hostAddress ?: "",
                                    port = json.optInt("port", NexusPeerServer.DEFAULT_PEER_PORT)
                                )
                            )
                        }
                    }
                }
                results.distinctBy { it.deviceId }
            }
            _uiState.value = _uiState.value.copy(
                discoveredPeers = found,
                isScanningPeers = false,
                statusMessage = if (found.isEmpty()) "No Android peers found on LAN" else "Found ${found.size} Android peer(s)"
            )
        }
    }

    fun pairWithAndroidPeer(host: String, port: Int, code: String, oneSessionOnly: Boolean = false) {
        scope.launch {
            _uiState.value = _uiState.value.copy(
                connectionState = EcosystemConnectionState.PAIRING,
                statusMessage = "Requesting pairing approval on $host:$port..."
            )
            val (result, errDetail) = withContext(Dispatchers.IO) {
                val env = NexusProtocol.Envelope(
                    type = NexusProtocol.MessageType.PAIR_CODE_REQUEST,
                    payload = JSONObject().apply {
                        put("deviceId", security.localDeviceId)
                        put("deviceName", "${Build.MANUFACTURER} ${Build.MODEL}".trim())
                        put("model", Build.MODEL)
                        put("code", code.trim())
                    }
                )
                sendPeerEnvelopeDetailed(host, port, env, readTimeoutMs = 65_000)
            }
            if (result != null && result.optBoolean("ok", false)) {
                val peerId = result.optString("deviceId")
                val peerName = result.optString("displayName", "Android Peer")
                val token = result.optString("token")
                val record = NexusDeviceRecord(
                    deviceId = peerId,
                    displayName = peerName,
                    deviceType = NexusDeviceType.ANDROID_PHONE,
                    platform = "android",
                    host = host,
                    port = port,
                    authToken = token,
                    trusted = !oneSessionOnly,
                    oneSessionOnly = oneSessionOnly,
                    lastConnectedMs = System.currentTimeMillis()
                )
                if (!oneSessionOnly) {
                    security.registerOrUpdateDevice(record)
                }
                switchTargetDevice(record)
            } else {
                val err = result?.optString("error") ?: errDetail ?: "Unable to reach $host:$port"
                _uiState.value = _uiState.value.copy(
                    connectionState = EcosystemConnectionState.FAILED,
                    statusMessage = "Peer pairing failed: $err"
                )
            }
        }
    }

    private suspend fun connectToAndroidPeer(target: NexusDeviceRecord) {
        val manifestResp = withContext(Dispatchers.IO) {
            sendPeerEnvelope(
                target.host,
                target.port,
                NexusProtocol.Envelope(
                    type = NexusProtocol.MessageType.CAPABILITY_MANIFEST,
                    payload = JSONObject().apply {
                        put("deviceId", security.localDeviceId)
                        put("deviceName", "${Build.MANUFACTURER} ${Build.MODEL}".trim())
                        put("token", target.authToken)
                    }
                )
            )
        }
        val manifestObj = manifestResp?.optJSONObject("manifest")
        if (manifestResp?.optBoolean("ok", false) == true && manifestObj != null) {
            val manifest = CapabilityManifest.fromJson(manifestObj)
            val cat = _uiState.value.selectedCategory
            if (cat != null) {
                val (valid, reason) = AdaptiveWorkspaceManager.validateTargetMatchesCategory(cat, manifest)
                if (!valid) {
                    _uiState.value = _uiState.value.copy(
                        connectionState = EcosystemConnectionState.FAILED,
                        statusMessage = reason
                    )
                    security.recordAudit(security.localDeviceId, target.deviceId, "CATEGORY_MISMATCH_REJECTED", "REJECTED", reason)
                    return
                }
            }
            val updated = target.copy(manifest = manifest, lastConnectedMs = System.currentTimeMillis())
            if (updated.trusted) security.registerOrUpdateDevice(updated)
            _uiState.value = _uiState.value.copy(
                activeTarget = updated,
                activeManifest = manifest,
                activeSession = NexusSession(
                    sessionId = UUID.randomUUID().toString(),
                    controllerId = security.localDeviceId,
                    targetDeviceId = updated.deviceId,
                    transport = TransportType.SAME_WIFI,
                    state = EcosystemConnectionState.CONNECTED
                ),
                connectionState = EcosystemConnectionState.CONNECTED,
                statusMessage = "Connected to ${updated.displayName}"
            )
            startPeerTelemetryPolling(updated)
        } else {
            _uiState.value = _uiState.value.copy(
                connectionState = EcosystemConnectionState.FAILED,
                statusMessage = "Peer auth failed: ${manifestResp?.optString("error") ?: "Offline"}"
            )
        }
    }

    private fun startPeerTelemetryPolling(target: NexusDeviceRecord) {
        peerPollingJob?.cancel()
        peerPollingJob = scope.launch {
            while (isActive && _uiState.value.activeTarget?.deviceId == target.deviceId) {
                val resp = withContext(Dispatchers.IO) {
                    sendPeerEnvelope(
                        target.host,
                        target.port,
                        NexusProtocol.Envelope(
                            type = NexusProtocol.MessageType.DEVICE_INFO,
                            payload = JSONObject().apply {
                                put("deviceId", security.localDeviceId)
                                put("deviceName", "${Build.MANUFACTURER} ${Build.MODEL}".trim())
                                put("token", target.authToken)
                            }
                        )
                    )
                }
                val telObj = resp?.optJSONObject("androidTelemetry")
                val mediaObj = resp?.optJSONObject("mediaSnapshot")
                if (telObj != null || mediaObj != null) {
                    _uiState.value = _uiState.value.copy(
                        peerTelemetry = telObj?.let { AndroidDeviceTelemetry.fromJson(it) } ?: _uiState.value.peerTelemetry,
                        peerMediaSnapshot = mediaObj?.let { MediaPlaybackSnapshot.fromJson(it) } ?: _uiState.value.peerMediaSnapshot,
                        peerAccessibilityEnabled = resp.optBoolean("accessibilityEnabled", _uiState.value.peerAccessibilityEnabled)
                    )
                }
                delay(3000L)
            }
        }
    }

    fun sendFilesToActiveTarget(uris: List<Uri>) {
        val target = _uiState.value.activeTarget ?: return
        if (target.deviceType != NexusDeviceType.ANDROID_PHONE || target.host.isBlank()) return
        transferEngine.enqueueSendUris(uris, security.localDeviceId, target.deviceId) { env ->
            withContext(Dispatchers.IO) {
                val augmented = env.payload.apply {
                    put("deviceId", security.localDeviceId)
                    put("deviceName", "${Build.MANUFACTURER} ${Build.MODEL}".trim())
                    put("token", target.authToken)
                }
                val resp = sendPeerEnvelope(target.host, target.port, env.copy(payload = augmented))
                resp?.optBoolean("ok", false) == true
            }
        }
    }

    fun pushClipboardToActiveTarget() {
        val text = clipboardManager.readForegroundClipboardText() ?: run {
            _uiState.value = _uiState.value.copy(statusMessage = "Clipboard is empty or sync disabled")
            return
        }
        val target = _uiState.value.activeTarget ?: run {
            _uiState.value = _uiState.value.copy(statusMessage = "No active target device")
            return
        }
        if (target.deviceType == NexusDeviceType.ANDROID_PHONE && target.host.isNotBlank()) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    val env = NexusProtocol.Envelope(
                        type = NexusProtocol.MessageType.CLIPBOARD_PUSH,
                        payload = JSONObject().apply {
                            put("deviceId", security.localDeviceId)
                            put("deviceName", "${Build.MANUFACTURER} ${Build.MODEL}".trim())
                            put("token", target.authToken)
                            put("text", text)
                        }
                    )
                    sendPeerEnvelope(target.host, target.port, env)?.optBoolean("ok", false) == true
                }
                if (ok) {
                    clipboardManager.recordSent(text, target.displayName)
                    _uiState.value = _uiState.value.copy(statusMessage = "Clipboard sent to ${target.displayName}")
                }
            }
        } else {
            clipboardManager.recordSent(text, target.displayName)
            _uiState.value = _uiState.value.copy(statusMessage = "Clipboard queued (${text.length} chars)")
        }
    }

    fun sendMediaActionToPeer(action: String) {
        val target = _uiState.value.activeTarget ?: return
        if (target.deviceType != NexusDeviceType.ANDROID_PHONE || target.host.isBlank()) return
        scope.launch {
            val resp = withContext(Dispatchers.IO) {
                sendAuthenticatedPeerCommand(
                    target = target,
                    type = NexusProtocol.MessageType.MEDIA_COMMAND,
                    extra = JSONObject().put("action", action)
                )
            }
            resp?.optJSONObject("mediaSnapshot")?.let { snap ->
                _uiState.value = _uiState.value.copy(peerMediaSnapshot = MediaPlaybackSnapshot.fromJson(snap))
            }
        }
    }

    fun sendPeerNavAction(action: String, onError: (String) -> Unit = {}) {
        val target = _uiState.value.activeTarget ?: return
        if (target.deviceType != NexusDeviceType.ANDROID_PHONE || target.host.isBlank()) return
        scope.launch {
            val resp = withContext(Dispatchers.IO) {
                sendAuthenticatedPeerCommand(
                    target = target,
                    type = NexusProtocol.MessageType.NAVIGATION_ACTION,
                    extra = JSONObject().put("action", action)
                )
            }
            if (resp?.optBoolean("ok", false) != true) {
                val err = resp?.optString("error") ?: "Peer unreachable"
                _uiState.value = _uiState.value.copy(statusMessage = "Nav error: $err")
                onError(err)
            }
        }
    }

    @Volatile private var lastPeerMoveSentMs = 0L
    @Volatile private var pendingPeerDx = 0f
    @Volatile private var pendingPeerDy = 0f

    fun sendPeerPointerMove(dxNorm: Float, dyNorm: Float) {
        val target = _uiState.value.activeTarget ?: return
        if (target.deviceType != NexusDeviceType.ANDROID_PHONE || target.host.isBlank()) return
        pendingPeerDx += dxNorm
        pendingPeerDy += dyNorm
        val now = System.currentTimeMillis()
        if (now - lastPeerMoveSentMs < 90L) return
        lastPeerMoveSentMs = now
        val sendDx = pendingPeerDx.coerceIn(-1f, 1f)
        val sendDy = pendingPeerDy.coerceIn(-1f, 1f)
        pendingPeerDx = 0f
        pendingPeerDy = 0f
        scope.launch(Dispatchers.IO) {
            val resp = sendAuthenticatedPeerCommand(
                target = target,
                type = NexusProtocol.MessageType.POINTER_MOVE,
                extra = JSONObject().put("dxNorm", sendDx.toDouble()).put("dyNorm", sendDy.toDouble())
            )
            if (resp?.optBoolean("ok", false) != true) {
                val err = resp?.optString("error") ?: "Peer pointer failed"
                _uiState.value = _uiState.value.copy(lastInputError = err)
            } else if (_uiState.value.lastInputError != null) {
                _uiState.value = _uiState.value.copy(lastInputError = null)
            }
        }
    }

    fun sendPeerPointerClick(nx: Float = 0.5f, ny: Float = 0.5f) {
        val target = _uiState.value.activeTarget ?: return
        if (target.deviceType != NexusDeviceType.ANDROID_PHONE || target.host.isBlank()) return
        scope.launch(Dispatchers.IO) {
            sendAuthenticatedPeerCommand(
                target = target,
                type = NexusProtocol.MessageType.POINTER_CLICK,
                extra = JSONObject().put("nx", nx.toDouble()).put("ny", ny.toDouble())
            )
        }
    }

    fun sendPeerKeyboardInput(text: String, specialKey: String = "", onResult: (Boolean, String?) -> Unit = { _, _ -> }) {
        val target = _uiState.value.activeTarget ?: return
        if (target.deviceType != NexusDeviceType.ANDROID_PHONE || target.host.isBlank()) return
        scope.launch {
            val resp = withContext(Dispatchers.IO) {
                sendAuthenticatedPeerCommand(
                    target = target,
                    type = NexusProtocol.MessageType.KEYBOARD_INPUT,
                    extra = JSONObject().put("text", text).put("specialKey", specialKey)
                )
            }
            val ok = resp?.optBoolean("ok", false) == true
            val err = if (ok) null else resp?.optString("error") ?: "Peer unreachable"
            onResult(ok, err)
        }
    }

    fun sendPeerGamepadInput(buttonsMask: Int, lx: Float, ly: Float, rx: Float, ry: Float) {
        val target = _uiState.value.activeTarget ?: return
        if (target.deviceType != NexusDeviceType.ANDROID_PHONE || target.host.isBlank()) return
        scope.launch(Dispatchers.IO) {
            sendAuthenticatedPeerCommand(
                target = target,
                type = NexusProtocol.MessageType.GAMEPAD_INPUT,
                extra = JSONObject()
                    .put("buttons", buttonsMask)
                    .put("lx", lx.toDouble())
                    .put("ly", ly.toDouble())
                    .put("rx", rx.toDouble())
                    .put("ry", ry.toDouble())
            )
        }
    }

    fun fetchPeerApps() {
        val target = _uiState.value.activeTarget ?: return
        if (target.deviceType != NexusDeviceType.ANDROID_PHONE || target.host.isBlank()) return
        scope.launch {
            val resp = withContext(Dispatchers.IO) {
                sendAuthenticatedPeerCommand(target, NexusProtocol.MessageType.APP_LIST_REQUEST)
            }
            val arr = resp?.optJSONArray("apps")
            if (arr != null) {
                _uiState.value = _uiState.value.copy(peerApps = MediaAndAppLauncherEngine.appsFromJson(arr))
            }
        }
    }

    fun launchPeerApp(packageName: String) {
        val target = _uiState.value.activeTarget ?: return
        if (target.deviceType != NexusDeviceType.ANDROID_PHONE || target.host.isBlank()) return
        scope.launch {
            val resp = withContext(Dispatchers.IO) {
                sendAuthenticatedPeerCommand(
                    target = target,
                    type = NexusProtocol.MessageType.APP_LAUNCH_REQUEST,
                    extra = JSONObject().put("packageName", packageName)
                )
            }
            val msg = if (resp?.optBoolean("ok", false) == true) {
                resp.optString("message", "Launched $packageName")
            } else {
                "Launch failed: ${resp?.optString("error") ?: "Denied"}"
            }
            _uiState.value = _uiState.value.copy(statusMessage = msg)
        }
    }

    fun pullPeerScreenFrame() {
        val target = _uiState.value.activeTarget ?: return
        if (target.deviceType != NexusDeviceType.ANDROID_PHONE || target.host.isBlank()) return
        scope.launch {
            val resp = withContext(Dispatchers.IO) {
                sendAuthenticatedPeerCommand(target, NexusProtocol.MessageType.SCREEN_FRAME_PULL)
            }
            if (resp?.optBoolean("ok", false) == true) {
                val frame = resp.optString("frameBase64", "").ifBlank { null }
                _uiState.value = _uiState.value.copy(
                    remoteScreenSharing = resp.optBoolean("isSharing", false),
                    remoteScreenFrameBase64 = frame ?: _uiState.value.remoteScreenFrameBase64
                )
            }
        }
    }

    fun migrateTransport(pref: TransportModePreference) {
        hidController.emergencyReleaseAll()
        dualTransport.refreshCapabilities()
        dualTransport.setTransportPreference(pref)
        val m = dualTransport.metrics.value
        security.recordAudit(
            actorDeviceId = security.localDeviceId,
            targetDeviceId = _uiState.value.activeTarget?.deviceId ?: "TRANSPORT",
            action = "TRANSPORT_MIGRATED",
            result = m.activeTransport.label,
            detail = m.statusDetail
        )
        _uiState.value = _uiState.value.copy(statusMessage = m.statusDetail)
    }

    private fun sendAuthenticatedPeerCommand(
        target: NexusDeviceRecord,
        type: String,
        extra: JSONObject = JSONObject()
    ): JSONObject? {
        extra.put("deviceId", security.localDeviceId)
        extra.put("deviceName", "${Build.MANUFACTURER} ${Build.MODEL}".trim())
        extra.put("token", target.authToken)
        val env = NexusProtocol.Envelope(
            senderDeviceId = security.localDeviceId,
            targetDeviceId = target.deviceId,
            type = type,
            payload = extra
        )
        val metrics = dualTransport.metrics.value
        val useBt = when (metrics.preference) {
            TransportModePreference.BLUETOOTH -> true
            TransportModePreference.WIFI -> false
            TransportModePreference.AUTOMATIC -> !metrics.wifiAvailable && !target.bluetoothAddress.isNullOrBlank()
        }
        val (resp, err) = if (useBt) {
            val btAddr = target.bluetoothAddress
            if (btAddr.isNullOrBlank()) {
                null to "No Bluetooth MAC paired for ${target.displayName}"
            } else {
                dualTransport.sendOverRfcomm(btAddr, env)
            }
        } else {
            val start = System.currentTimeMillis()
            sendPeerEnvelopeDetailed(target.host, target.port, env).also { (r, _) ->
                if (r != null) {
                    dualTransport.recordLatency((System.currentTimeMillis() - start).coerceAtLeast(1L), ActivePeerTransport.WIFI)
                }
            }
        }
        if (resp?.optBoolean("ok", true) == false && resp.optString("error").startsWith("PERMISSION_REVOKED")) {
            _uiState.value = _uiState.value.copy(statusMessage = "Target revoked permission: ${resp.optString("error")}")
            scope.launch { connectToAndroidPeer(target) }
        } else if (err != null) {
            _uiState.value = _uiState.value.copy(statusMessage = err)
        }
        return resp
    }

    fun updateScreenShareConsent(granted: Boolean, active: Boolean) {
        _uiState.value = _uiState.value.copy(
            screenShareConsentGranted = granted,
            screenShareActive = active,
            screenShareStatus = when {
                active -> "Active (MediaProjection consent granted)"
                granted -> "Consent granted (Paused/Ready)"
                else -> "Stopped (requires explicit consent)"
            }
        )
    }

    fun emergencyStopAllConnections() {
        releaseInputsAndStopStreams()
        pcMonitorClient.disconnect()
        peerServer.stop()
        universalConnectionManager.disconnectTelemetryOnly()
        security.recordAudit(
            actorDeviceId = security.localDeviceId,
            targetDeviceId = _uiState.value.activeTarget?.deviceId ?: "ALL",
            action = "EMERGENCY_STOP_ALL",
            result = "OK",
            detail = "Released inputs and closed all active sessions"
        )
        _uiState.value = _uiState.value.copy(
            activeTarget = null,
            activeSession = null,
            activeManifest = null,
            peerTelemetry = null,
            connectionState = EcosystemConnectionState.DISCONNECTED,
            screenShareActive = false,
            screenShareStatus = "Stopped by Emergency Stop",
            statusMessage = "Emergency Stop: all inputs released & sessions closed"
        )
    }

    private fun releaseInputsAndStopStreams() {
        hidController.emergencyReleaseAll()
        peerPollingJob?.cancel()
        peerPollingJob = null
        onStopExternalStreams?.invoke()
        updateScreenShareConsent(_uiState.value.screenShareConsentGranted, active = false)
    }

    private fun sendPeerEnvelope(
        host: String,
        port: Int,
        env: NexusProtocol.Envelope,
        readTimeoutMs: Int = 10_000
    ): JSONObject? = sendPeerEnvelopeDetailed(host, port, env, readTimeoutMs).first

    private fun sendPeerEnvelopeDetailed(
        host: String,
        port: Int,
        env: NexusProtocol.Envelope,
        readTimeoutMs: Int = 10_000
    ): Pair<JSONObject?, String?> {
        return try {
            Socket().use { sock ->
                sock.connect(InetSocketAddress(host, port), 5000)
                sock.soTimeout = readTimeoutMs
                val writer = BufferedWriter(OutputStreamWriter(sock.getOutputStream(), Charsets.UTF_8))
                val reader = BufferedReader(InputStreamReader(sock.getInputStream(), Charsets.UTF_8))
                writer.write(env.toWireString())
                writer.newLine()
                writer.flush()
                val resp = reader.readLine() ?: return null to "Target closed connection without response"
                JSONObject(resp) to null
            }
        } catch (e: Exception) {
            val hint = when (e) {
                is java.net.ConnectException -> "Connection refused on $host:$port (keep 'Show My QR Code' open on target phone)"
                is java.net.NoRouteToHostException -> "No route to $host:$port (same Wi-Fi required; router AP/Client Isolation may block peer-to-peer traffic)"
                is java.net.SocketTimeoutException -> "Timed out reaching $host:$port (check Wi-Fi or router Client Isolation)"
                else -> "${e.javaClass.simpleName}: ${e.message ?: "Unable to reach $host:$port"}"
            }
            null to hint
        }
    }
}
