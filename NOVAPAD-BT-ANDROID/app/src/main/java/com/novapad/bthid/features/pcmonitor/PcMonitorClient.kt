package com.novapad.bthid.features.pcmonitor

import android.os.Build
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
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetSocketAddress
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLException
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

data class PcMonitorUiState(
    val connectionState: MonitorConnectionState = MonitorConnectionState.DISCONNECTED,
    val statusDetail: String = "Not connected",
    val snapshot: PcTelemetrySnapshot? = null,
    val alerts: List<ActiveAlert> = emptyList(),
    val lastUpdatedMs: Long? = null,
    val latencyMs: Long? = null,
    val historyVersion: Int = 0
)

class PcMonitorClient(
    private val deviceId: String,
    private val onFingerprintDiscovered: (profileId: String, sha256: String) -> Unit = { _, _ -> }
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var pollingJob: Job? = null

    private val _uiState = MutableStateFlow(PcMonitorUiState())
    val uiState: StateFlow<PcMonitorUiState> = _uiState.asStateFlow()

    val history = TelemetryHistoryBuffer(maxSamples = 3600)

    private var activeProfile: PairedPcProfile? = null
    private var refreshInterval: RefreshIntervalOption = RefreshIntervalOption.TWO_SEC
    private var thresholds: AlertThresholds = AlertThresholds()
    private var autoReconnect: Boolean = true

    private var socket: SSLSocket? = null
    private var reader: BufferedReader? = null
    private var writer: BufferedWriter? = null
    private val ioLock = Any()

    fun updateSettings(prefs: PcMonitorPreferences) {
        val prevProfile = activeProfile
        refreshInterval = prefs.refreshInterval
        thresholds = prefs.thresholds
        autoReconnect = prefs.autoReconnect
        val nextProfile = prefs.activePc
        if (nextProfile == null) {
            disconnect()
        } else if (prevProfile != null && prevProfile.id != nextProfile.id) {
            connect(nextProfile)
        } else if (_uiState.value.snapshot != null) {
            val alerts = AlertEvaluator.evaluate(_uiState.value.snapshot!!, thresholds)
            _uiState.value = _uiState.value.copy(alerts = alerts)
        }
    }

    fun connect(profile: PairedPcProfile) {
        disconnect()
        activeProfile = profile
        history.clear()
        pollingJob = scope.launch {
            while (isActive) {
                if (socket == null || socket?.isClosed == true) {
                    val ok = openTlsSession(profile)
                    if (!ok) {
                        if (!autoReconnect) break
                        delay(3000L)
                        continue
                    }
                }
                val fetched = fetchTelemetryOnce(profile)
                if (!fetched) {
                    closeSocket()
                    if (!autoReconnect) break
                    delay(2500L)
                } else {
                    delay(refreshInterval.millis)
                }
            }
        }
    }

    fun disconnect() {
        pollingJob?.cancel()
        pollingJob = null
        activeProfile = null
        closeSocket()
        _uiState.value = _uiState.value.copy(
            connectionState = MonitorConnectionState.DISCONNECTED,
            statusDetail = "Disconnected",
            latencyMs = null
        )
    }

    suspend fun testConnection(profile: PairedPcProfile): Pair<Boolean, String> {
        return kotlinx.coroutines.withContext(Dispatchers.IO) {
            var testSock: SSLSocket? = null
            try {
                val (sock, discoveredFp) = dialPinnedTls(profile)
                testSock = sock
                val w = BufferedWriter(OutputStreamWriter(sock.outputStream, Charsets.UTF_8))
                val r = BufferedReader(InputStreamReader(sock.inputStream, Charsets.UTF_8))
                val req = JSONObject().apply {
                    put("cmd", "PAIR_VERIFY")
                    put("token", profile.token)
                    put("deviceId", deviceId)
                    put("deviceName", "${Build.MANUFACTURER} ${Build.MODEL}")
                }
                w.write(req.toString())
                w.newLine()
                w.flush()
                val line = r.readLine() ?: return@withContext false to "No response from companion"
                val resp = JSONObject(line)
                if (!resp.optBoolean("ok", false)) {
                    val err = resp.optString("error", "REJECTED")
                    return@withContext false to "Auth rejected: $err"
                }
                if (profile.certSha256.isBlank() && discoveredFp.isNotBlank()) {
                    onFingerprintDiscovered(profile.id, discoveredFp)
                }
                val hostName = resp.optString("hostname", profile.hostname)
                true to "Paired & TLS verified with $hostName"
            } catch (e: SSLException) {
                false to (e.message ?: "TLS error")
            } catch (e: Exception) {
                false to (e.message ?: "Connection failed")
            } finally {
                runCatching { testSock?.close() }
            }
        }
    }

    suspend fun pairWithQrUri(qr: QrPairingUriPayload): Result<PairedPcProfile> {
        return kotlinx.coroutines.withContext(Dispatchers.IO) {
            var s: SSLSocket? = null
            try {
                val candidateHosts = listOf(qr.host, "192.168.137.1", "127.0.0.1")
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .distinct()
                var chosenHost = qr.host
                var dialed: Pair<SSLSocket, String>? = null
                var lastErr: Exception? = null
                for (candidate in candidateHosts) {
                    val probe = PairedPcProfile(
                        hostname = qr.host,
                        host = candidate,
                        port = qr.port,
                        token = "",
                        certSha256 = ""
                    )
                    try {
                        dialed = dialPinnedTls(probe)
                        chosenHost = candidate
                        break
                    } catch (ex: Exception) {
                        lastErr = ex
                    }
                }
                val (sock, observedFp) = dialed ?: throw (lastErr ?: IllegalStateException("Unable to reach ${qr.host}:${qr.port}"))
                s = sock
                if (qr.certFingerprintPrefix.isNotBlank() &&
                    !observedFp.startsWith(qr.certFingerprintPrefix, ignoreCase = true)
                ) {
                    return@withContext Result.failure(SSLException("Certificate fingerprint mismatch (TLS_PIN_MISMATCH)"))
                }
                sock.soTimeout = 95_000
                val w = BufferedWriter(OutputStreamWriter(sock.outputStream, Charsets.UTF_8))
                val r = BufferedReader(InputStreamReader(sock.inputStream, Charsets.UTF_8))
                val req = JSONObject().apply {
                    put("cmd", "PAIR_QR_REQUEST")
                    put("sessionId", qr.sessionId)
                    put("token", qr.token)
                    put("deviceId", deviceId)
                    put("deviceName", "${Build.MANUFACTURER} ${Build.MODEL}")
                    put("platform", "Android ${Build.VERSION.RELEASE}")
                }
                w.write(req.toString())
                w.newLine()
                w.flush()
                val line = r.readLine() ?: return@withContext Result.failure(Exception("Windows Companion closed connection"))
                val resp = JSONObject(line)
                if (!resp.optBoolean("ok", false)) {
                    return@withContext Result.failure(Exception(resp.optString("error", "PAIRING_REJECTED")))
                }
                val token = resp.getString("token")
                val finalFp = resp.optString("certSha256", observedFp).uppercase()
                Result.success(
                    PairedPcProfile(
                        companionId = resp.optString("companionId", ""),
                        hostname = resp.optString("hostname", qr.host),
                        os = resp.optString("os", "Windows"),
                        host = chosenHost,
                        port = qr.port,
                        token = token,
                        certSha256 = finalFp
                    )
                )
            } catch (e: Exception) {
                Result.failure(e)
            } finally {
                runCatching { s?.close() }
            }
        }
    }

    suspend fun initiatePairing(host: String, port: Int, expectedCertSha256: String = ""): Result<PairingChallenge> {
        return kotlinx.coroutines.withContext(Dispatchers.IO) {
            var s: SSLSocket? = null
            try {
                val probeProfile = PairedPcProfile(
                    hostname = host,
                    host = host,
                    port = port,
                    token = "",
                    certSha256 = expectedCertSha256
                )
                val (sock, observedFp) = dialPinnedTls(probeProfile)
                s = sock
                val w = BufferedWriter(OutputStreamWriter(sock.outputStream, Charsets.UTF_8))
                val r = BufferedReader(InputStreamReader(sock.inputStream, Charsets.UTF_8))
                val req = JSONObject().apply {
                    put("cmd", "PAIR_REQUEST")
                    put("deviceId", deviceId)
                    put("deviceName", "${Build.MANUFACTURER} ${Build.MODEL}")
                }
                w.write(req.toString())
                w.newLine()
                w.flush()
                val line = r.readLine() ?: return@withContext Result.failure(Exception("No response from PC companion"))
                val resp = JSONObject(line)
                if (!resp.optBoolean("ok", false)) {
                    return@withContext Result.failure(Exception(resp.optString("error", "PAIR_REQUEST_FAILED")))
                }
                Result.success(
                    PairingChallenge(
                        challengeId = resp.getString("challengeId"),
                        companionId = resp.optString("companionId", ""),
                        hostname = resp.optString("hostname", host),
                        os = resp.optString("os", "Windows"),
                        host = host,
                        port = port,
                        certSha256 = observedFp.ifBlank { expectedCertSha256 },
                        expiresInSeconds = resp.optInt("expiresIn", 120)
                    )
                )
            } catch (e: Exception) {
                Result.failure(e)
            } finally {
                runCatching { s?.close() }
            }
        }
    }

    suspend fun completePairing(challenge: PairingChallenge, code: String): Result<PairedPcProfile> {
        return kotlinx.coroutines.withContext(Dispatchers.IO) {
            var s: SSLSocket? = null
            try {
                val probeProfile = PairedPcProfile(
                    hostname = challenge.hostname,
                    host = challenge.host,
                    port = challenge.port,
                    token = "",
                    certSha256 = challenge.certSha256
                )
                val (sock, observedFp) = dialPinnedTls(probeProfile)
                s = sock
                val w = BufferedWriter(OutputStreamWriter(sock.outputStream, Charsets.UTF_8))
                val r = BufferedReader(InputStreamReader(sock.inputStream, Charsets.UTF_8))
                val req = JSONObject().apply {
                    put("cmd", "PAIR_COMPLETE")
                    put("challengeId", challenge.challengeId)
                    put("code", code.trim())
                    put("deviceId", deviceId)
                    put("deviceName", "${Build.MANUFACTURER} ${Build.MODEL}")
                }
                w.write(req.toString())
                w.newLine()
                w.flush()
                val line = r.readLine() ?: return@withContext Result.failure(Exception("No response from PC companion"))
                val resp = JSONObject(line)
                if (!resp.optBoolean("ok", false)) {
                    return@withContext Result.failure(Exception(resp.optString("error", "INVALID_CODE")))
                }
                val token = resp.getString("token")
                val finalFp = resp.optString("certSha256", observedFp).uppercase()
                Result.success(
                    PairedPcProfile(
                        companionId = resp.optString("companionId", challenge.companionId),
                        hostname = resp.optString("hostname", challenge.hostname),
                        os = resp.optString("os", challenge.os),
                        host = challenge.host,
                        port = challenge.port,
                        token = token,
                        certSha256 = finalFp
                    )
                )
            } catch (e: Exception) {
                Result.failure(e)
            } finally {
                runCatching { s?.close() }
            }
        }
    }

    private fun openTlsSession(profile: PairedPcProfile): Boolean {
        _uiState.value = _uiState.value.copy(
            connectionState = MonitorConnectionState.CONNECTING,
            statusDetail = "Connecting TLS to ${profile.host}:${profile.port}..."
        )
        return try {
            val (sock, discoveredFp) = dialPinnedTls(profile)
            socket = sock
            writer = BufferedWriter(OutputStreamWriter(sock.outputStream, Charsets.UTF_8))
            reader = BufferedReader(InputStreamReader(sock.inputStream, Charsets.UTF_8))

            val verifyReq = JSONObject().apply {
                put("cmd", "PAIR_VERIFY")
                put("token", profile.token)
                put("deviceId", deviceId)
                put("deviceName", "${Build.MANUFACTURER} ${Build.MODEL}")
            }
            writer?.write(verifyReq.toString())
            writer?.newLine()
            writer?.flush()

            val line = reader?.readLine()
            if (line == null) {
                _uiState.value = _uiState.value.copy(
                    connectionState = MonitorConnectionState.ERROR,
                    statusDetail = "Companion closed connection"
                )
                closeSocket()
                return false
            }
            val resp = JSONObject(line)
            if (!resp.optBoolean("ok", false)) {
                val err = resp.optString("error", "UNAUTHORIZED")
                _uiState.value = _uiState.value.copy(
                    connectionState = MonitorConnectionState.AUTH_FAILED,
                    statusDetail = "Authentication failed: $err"
                )
                closeSocket()
                return false
            }
            if (profile.certSha256.isBlank() && discoveredFp.isNotBlank()) {
                onFingerprintDiscovered(profile.id, discoveredFp)
                activeProfile = profile.copy(certSha256 = discoveredFp)
            }
            true
        } catch (e: SSLException) {
            _uiState.value = _uiState.value.copy(
                connectionState = MonitorConnectionState.TLS_ERROR,
                statusDetail = e.message ?: "TLS verification failed"
            )
            closeSocket()
            false
        } catch (e: Exception) {
            _uiState.value = _uiState.value.copy(
                connectionState = MonitorConnectionState.ERROR,
                statusDetail = e.message ?: "Unable to reach ${profile.host}:${profile.port}"
            )
            closeSocket()
            false
        }
    }

    private fun fetchTelemetryOnce(profile: PairedPcProfile): Boolean {
        return try {
            val t0 = System.currentTimeMillis()
            val req = JSONObject().apply {
                put("cmd", "GET_TELEMETRY")
                put("token", profile.token)
                put("deviceId", deviceId)
            }
            val line = synchronized(ioLock) {
                val w = writer ?: return false
                val r = reader ?: return false
                w.write(req.toString())
                w.newLine()
                w.flush()
                r.readLine()
            } ?: return false
            val resp = JSONObject(line)
            if (!resp.optBoolean("ok", false)) {
                val err = resp.optString("error", "ERROR")
                _uiState.value = _uiState.value.copy(
                    connectionState = MonitorConnectionState.AUTH_FAILED,
                    statusDetail = "Rejected: $err"
                )
                return false
            }
            val telemetryJson = resp.optJSONObject("telemetry") ?: return false
            val snap = TelemetryJsonParser.parseTelemetry(telemetryJson)
            history.add(snap)
            val alerts = AlertEvaluator.evaluate(snap, thresholds)
            val latency = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
            _uiState.value = _uiState.value.copy(
                connectionState = MonitorConnectionState.CONNECTED,
                statusDetail = "TLS Verified • ${snap.hardware.hostname}",
                snapshot = snap,
                alerts = alerts,
                lastUpdatedMs = System.currentTimeMillis(),
                latencyMs = latency,
                historyVersion = _uiState.value.historyVersion + 1
            )
            true
        } catch (e: Exception) {
            _uiState.value = _uiState.value.copy(
                connectionState = MonitorConnectionState.ERROR,
                statusDetail = e.message ?: "Telemetry read error"
            )
            false
        }
    }

    private fun dialPinnedTls(profile: PairedPcProfile): Pair<SSLSocket, String> {
        var observedFp = ""
        val expectedFp = profile.certSha256.trim().uppercase()
        val trustManager = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                val leaf = chain?.firstOrNull()
                    ?: throw CertificateException("No server certificate presented")
                val digest = MessageDigest.getInstance("SHA-256").digest(leaf.encoded)
                observedFp = digest.joinToString("") { "%02X".format(it) }
                if (expectedFp.isNotEmpty() && !observedFp.equals(expectedFp, ignoreCase = true)) {
                    throw CertificateException("Certificate fingerprint mismatch")
                }
            }

            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }
        val sslContext = SSLContext.getInstance("TLS")
        sslContext.init(null, arrayOf<TrustManager>(trustManager), SecureRandom())
        val sslSocket = sslContext.socketFactory.createSocket() as SSLSocket
        sslSocket.soTimeout = 10000
        sslSocket.connect(InetSocketAddress(profile.host, profile.port), 5000)
        sslSocket.startHandshake()
        return sslSocket to observedFp
    }

    fun sendMouseMove(dx: Int, dy: Int) {
        if (dx == 0 && dy == 0) return
        val profile = activeProfile ?: return
        if (_uiState.value.connectionState != MonitorConnectionState.CONNECTED) return
        scope.launch {
            synchronized(ioLock) {
                runCatching {
                    val w = writer ?: return@synchronized
                    val r = reader ?: return@synchronized
                    val req = JSONObject().apply {
                        put("cmd", "MOUSE_MOVE")
                        put("token", profile.token)
                        put("deviceId", deviceId)
                        put("dx", dx)
                        put("dy", dy)
                    }
                    w.write(req.toString())
                    w.newLine()
                    w.flush()
                    r.readLine()
                }
            }
        }
    }

    fun sendMouseClick(button: String = "LEFT", doubleClick: Boolean = false) {
        val profile = activeProfile ?: return
        if (_uiState.value.connectionState != MonitorConnectionState.CONNECTED) return
        scope.launch {
            synchronized(ioLock) {
                runCatching {
                    val w = writer ?: return@synchronized
                    val r = reader ?: return@synchronized
                    val req = JSONObject().apply {
                        put("cmd", "MOUSE_CLICK")
                        put("token", profile.token)
                        put("deviceId", deviceId)
                        put("button", button)
                        put("doubleClick", doubleClick)
                    }
                    w.write(req.toString())
                    w.newLine()
                    w.flush()
                    r.readLine()
                }
            }
        }
    }

    fun sendMouseScroll(delta: Int) {
        if (delta == 0) return
        val profile = activeProfile ?: return
        if (_uiState.value.connectionState != MonitorConnectionState.CONNECTED) return
        scope.launch {
            synchronized(ioLock) {
                runCatching {
                    val w = writer ?: return@synchronized
                    val r = reader ?: return@synchronized
                    val req = JSONObject().apply {
                        put("cmd", "MOUSE_SCROLL")
                        put("token", profile.token)
                        put("deviceId", deviceId)
                        put("delta", delta)
                    }
                    w.write(req.toString())
                    w.newLine()
                    w.flush()
                    r.readLine()
                }
            }
        }
    }

    private fun closeSocket() {
        runCatching { writer?.close() }
        runCatching { reader?.close() }
        runCatching { socket?.close() }
        writer = null
        reader = null
        socket = null
    }
}
