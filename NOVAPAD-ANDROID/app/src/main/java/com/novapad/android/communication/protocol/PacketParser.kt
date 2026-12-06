package com.novapad.android.communication.protocol

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Parses raw byte arrays into typed packet data classes.
 */
object PacketParser {

    /** Parsed common header. */
    data class Header(val magic: Byte, val version: Byte, val type: Byte, val flags: Byte)

    /** Parse the 4-byte header from raw data. */
    fun parseHeader(data: ByteArray): Header {
        require(data.size >= 4) { "Data too short for header" }
        return Header(data[0], data[1], data[2], data[3])
    }

    // ── Discovery ──────────────────────────────────────────────────────

    data class DiscoveryPong(
        val pcName: String,
        val tcpPort: Int,
        val sessionAvailable: Boolean
    )

    fun parseDiscoveryPong(data: ByteArray): DiscoveryPong {
        val buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        buf.position(4) // skip header
        val nameLen = buf.get().toInt() and 0xFF
        val nameBytes = ByteArray(nameLen)
        buf.get(nameBytes)
        val tcpPort = buf.short.toInt() and 0xFFFF
        val sessionAvailable = buf.get().toInt() != 0
        return DiscoveryPong(String(nameBytes, Charsets.UTF_8), tcpPort, sessionAvailable)
    }

    // ── Pairing ────────────────────────────────────────────────────────

    data class PairChallenge(
        val nonce: ByteArray,
        val pinDisplayHint: Int,
        val pin: String? // non-null only if hint == 0 (PC displays PIN)
    ) {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is PairChallenge) return false
            return nonce.contentEquals(other.nonce) && pinDisplayHint == other.pinDisplayHint && pin == other.pin
        }
        override fun hashCode() = nonce.contentHashCode()
    }

    fun parsePairChallenge(data: ByteArray): PairChallenge {
        val buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        buf.position(4)
        val nonce = ByteArray(16)
        buf.get(nonce)
        val hint = buf.get().toInt() and 0xFF
        val pin = if (hint == 0 && buf.remaining() >= 6) {
            val pinBytes = ByteArray(6)
            buf.get(pinBytes)
            String(pinBytes, Charsets.US_ASCII)
        } else {
            null
        }
        return PairChallenge(nonce, hint, pin)
    }

    data class PairAck(
        val sessionToken: ByteArray,
        val tokenExpiry: Long
    ) {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is PairAck) return false
            return sessionToken.contentEquals(other.sessionToken) && tokenExpiry == other.tokenExpiry
        }
        override fun hashCode() = sessionToken.contentHashCode()
    }

    fun parsePairAck(data: ByteArray): PairAck {
        val buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        buf.position(4)
        val token = ByteArray(32)
        buf.get(token)
        val expiry = buf.long
        return PairAck(token, expiry)
    }

    data class PairReject(val reasonCode: Int)

    fun parsePairReject(data: ByteArray): PairReject {
        return PairReject(data[4].toInt() and 0xFF)
    }

    // ── Session ────────────────────────────────────────────────────────

    data class SessionAck(
        val udpInputPort: Int,
        val serverTimestamp: Long,
        val maxInputRate: Int
    )

    fun parseSessionAck(data: ByteArray): SessionAck {
        val buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        buf.position(4)
        val port = buf.short.toInt() and 0xFFFF
        val timestamp = buf.long
        val rate = buf.get().toInt() and 0xFF
        return SessionAck(port, timestamp, rate)
    }

    data class SessionEnd(val reason: Int)

    fun parseSessionEnd(data: ByteArray): SessionEnd {
        return SessionEnd(data[4].toInt() and 0xFF)
    }

    // ── Heartbeat ──────────────────────────────────────────────────────

    data class Heartbeat(val timestamp: Long, val sequence: Int)

    fun parseHeartbeat(data: ByteArray): Heartbeat {
        val buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        buf.position(4)
        return Heartbeat(buf.long, buf.int)
    }

    // ── Input ACK ──────────────────────────────────────────────────────

    data class InputAck(val lastReceivedSequence: Int, val serverTimestamp: Long)

    fun parseInputAck(data: ByteArray): InputAck {
        val buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        buf.position(4)
        return InputAck(buf.int, buf.long)
    }

    // ── Mode ACK ───────────────────────────────────────────────────────

    fun parseModeAck(data: ByteArray): Byte {
        // MODE_ACK is just a header; type confirms the ack
        return parseHeader(data).type
    }
}
