package com.novapad.android.communication

import com.novapad.android.communication.protocol.NovaPadProtocol
import com.novapad.android.communication.protocol.PacketBuilder
import com.novapad.android.communication.protocol.PacketParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

/**
 * Manages the PIN-based pairing flow:
 * 1. Send PAIR_REQUEST → receive PAIR_CHALLENGE
 * 2. User enters PIN → send PAIR_RESPONSE with HMAC
 * 3. Receive PAIR_ACK (success) or PAIR_REJECT (failure)
 */
class PairingManager(
    private val transport: WifiTransport,
    private val scope: CoroutineScope
) {
    /** Pairing state. */
    sealed class PairingState {
        data object Idle : PairingState()
        data object RequestSent : PairingState()
        data class WaitingForPin(val nonce: ByteArray, val pinHint: Int) : PairingState() {
            override fun equals(other: Any?) = other is WaitingForPin && nonce.contentEquals(other.nonce)
            override fun hashCode() = nonce.contentHashCode()
        }
        data object ResponseSent : PairingState()
        data class Success(val sessionToken: ByteArray, val tokenExpiry: Long) : PairingState() {
            override fun equals(other: Any?) = other is Success && sessionToken.contentEquals(other.sessionToken)
            override fun hashCode() = sessionToken.contentHashCode()
        }
        data class Failed(val reason: String) : PairingState()
    }

    private val _state = MutableStateFlow<PairingState>(PairingState.Idle)
    val state: StateFlow<PairingState> = _state.asStateFlow()

    private val deviceId: UUID = UUID.randomUUID()
    private var currentNonce: ByteArray? = null

    /**
     * Initiate pairing by sending PAIR_REQUEST.
     */
    suspend fun startPairing(deviceName: String) {
        _state.value = PairingState.RequestSent
        val packet = PacketBuilder.buildPairRequest(
            deviceId = deviceId,
            deviceName = deviceName,
            appMajor = 1,
            appMinor = 0
        )
        transport.sendTcp(packet)
    }

    /**
     * Handle an incoming TCP packet during pairing.
     */
    fun handlePacket(data: ByteArray) {
        val type = NovaPadProtocol.getPacketType(data)
        when (type) {
            NovaPadProtocol.PAIR_CHALLENGE -> {
                val challenge = PacketParser.parsePairChallenge(data)
                currentNonce = challenge.nonce
                _state.value = PairingState.WaitingForPin(
                    nonce = challenge.nonce,
                    pinHint = challenge.pinDisplayHint
                )
            }
            NovaPadProtocol.PAIR_ACK -> {
                val ack = PacketParser.parsePairAck(data)
                _state.value = PairingState.Success(
                    sessionToken = ack.sessionToken,
                    tokenExpiry = ack.tokenExpiry
                )
            }
            NovaPadProtocol.PAIR_REJECT -> {
                val reject = PacketParser.parsePairReject(data)
                val reason = when (reject.reasonCode) {
                    0 -> "Wrong PIN"
                    1 -> "Already paired"
                    2 -> "Rejected by user"
                    else -> "Unknown reason"
                }
                _state.value = PairingState.Failed(reason)
            }
        }
    }

    /**
     * Submit the user-entered PIN to complete pairing.
     */
    suspend fun submitPin(pin: String) {
        val nonce = currentNonce ?: return
        _state.value = PairingState.ResponseSent
        val packet = PacketBuilder.buildPairResponse(nonce, pin)
        transport.sendTcp(packet)
    }

    /** Reset to idle. */
    fun reset() {
        _state.value = PairingState.Idle
        currentNonce = null
    }
}
