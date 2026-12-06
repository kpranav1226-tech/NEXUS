package com.novapad.android.communication

import com.novapad.android.communication.protocol.NovaPadProtocol
import com.novapad.android.communication.protocol.PacketBuilder
import com.novapad.android.communication.protocol.PacketParser
import com.novapad.android.model.ControllerMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Manages session lifecycle — start, ack, and end.
 * A session is required before input streaming begins.
 */
class SessionManager(
    private val transport: WifiTransport,
    private val scope: CoroutineScope
) {
    sealed class SessionState {
        data object Idle : SessionState()
        data object Starting : SessionState()
        data class Active(
            val udpPort: Int,
            val serverTimestamp: Long,
            val maxInputRate: Int
        ) : SessionState()
        data object Ended : SessionState()
        data class Error(val reason: String) : SessionState()
    }

    private val _state = MutableStateFlow<SessionState>(SessionState.Idle)
    val state: StateFlow<SessionState> = _state.asStateFlow()

    private var sessionToken: ByteArray = ByteArray(0)

    /** First 4 bytes of the session token for quick input validation. */
    val sessionTokenHash: ByteArray
        get() = if (sessionToken.size >= 4) sessionToken.copyOfRange(0, 4) else ByteArray(4)

    /**
     * Start a session with the given token and controller mode.
     */
    suspend fun startSession(
        token: ByteArray,
        mode: ControllerMode,
        udpPortHint: Int = NovaPadProtocol.UDP_INPUT_PORT
    ) {
        sessionToken = token
        _state.value = SessionState.Starting
        val packet = PacketBuilder.buildSessionStart(token, mode.value, udpPortHint)
        transport.sendTcp(packet)
    }

    /**
     * Handle incoming session-related packets.
     */
    fun handlePacket(data: ByteArray) {
        val type = NovaPadProtocol.getPacketType(data)
        when (type) {
            NovaPadProtocol.SESSION_ACK -> {
                val ack = PacketParser.parseSessionAck(data)
                _state.value = SessionState.Active(
                    udpPort = ack.udpInputPort,
                    serverTimestamp = ack.serverTimestamp,
                    maxInputRate = ack.maxInputRate
                )
                // Initialize UDP with the server-specified port
                transport.initUdp(ack.udpInputPort)
            }
            NovaPadProtocol.SESSION_END -> {
                val end = PacketParser.parseSessionEnd(data)
                val reason = when (end.reason) {
                    0 -> "User ended session"
                    1 -> "Session timed out"
                    2 -> "Error"
                    else -> "Unknown"
                }
                _state.value = SessionState.Ended
            }
        }
    }

    /**
     * End the current session.
     */
    suspend fun endSession(reason: Byte = NovaPadProtocol.END_REASON_USER) {
        val packet = PacketBuilder.buildSessionEnd(reason)
        transport.sendTcp(packet)
        _state.value = SessionState.Ended
    }

    /** Reset to idle. */
    fun reset() {
        _state.value = SessionState.Idle
        sessionToken = ByteArray(0)
    }
}
