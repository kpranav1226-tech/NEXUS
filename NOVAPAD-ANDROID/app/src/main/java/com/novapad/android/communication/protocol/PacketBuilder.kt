package com.novapad.android.communication.protocol

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Builds binary packets according to the NovaPad protocol spec.
 * All packets use little-endian byte order.
 */
object PacketBuilder {

    // ── Discovery ──────────────────────────────────────────────────────

    /** Build a DISCOVERY_PING packet. */
    fun buildDiscoveryPing(deviceName: String, apiLevel: Int): ByteArray {
        val nameBytes = deviceName.toByteArray(Charsets.UTF_8).take(64).toByteArray()
        val size = 4 + 1 + nameBytes.size + 1
        val buf = NovaPadProtocol.allocatePacket(NovaPadProtocol.DISCOVERY_PING, size)
        buf.put(nameBytes.size.toByte())
        buf.put(nameBytes)
        buf.put(apiLevel.coerceIn(0, 255).toByte())
        return buf.array()
    }

    // ── Pairing ────────────────────────────────────────────────────────

    /** Build a PAIR_REQUEST packet. */
    fun buildPairRequest(deviceId: UUID, deviceName: String, appMajor: Int, appMinor: Int): ByteArray {
        val nameBytes = deviceName.toByteArray(Charsets.UTF_8).take(64).toByteArray()
        val size = 4 + 16 + 1 + nameBytes.size + 2
        val buf = NovaPadProtocol.allocatePacket(NovaPadProtocol.PAIR_REQUEST, size)
        // UUID as 16 bytes (MSB first, then LSB)
        buf.putLong(deviceId.mostSignificantBits)
        buf.putLong(deviceId.leastSignificantBits)
        buf.put(nameBytes.size.toByte())
        buf.put(nameBytes)
        buf.put(appMajor.toByte())
        buf.put(appMinor.toByte())
        return buf.array()
    }

    /** Build a PAIR_RESPONSE packet with HMAC-SHA256. */
    fun buildPairResponse(nonce: ByteArray, pin: String): ByteArray {
        require(nonce.size == 16) { "Nonce must be 16 bytes" }
        val pinBytes = pin.toByteArray(Charsets.US_ASCII).take(6).toByteArray()
        require(pinBytes.size == 6) { "PIN must be exactly 6 ASCII digits" }

        // Compute HMAC-SHA256(nonce + pin) with derived key = SHA-256("NovaPad" + pin)
        val keyMaterial = "NovaPad".toByteArray(Charsets.UTF_8) + pinBytes
        val keyDigest = java.security.MessageDigest.getInstance("SHA-256").digest(keyMaterial)
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(keyDigest, "HmacSHA256"))
        val hmacInput = nonce + pinBytes
        val hmac = mac.doFinal(hmacInput)

        val size = 4 + 16 + 6 + 32
        val buf = NovaPadProtocol.allocatePacket(NovaPadProtocol.PAIR_RESPONSE, size)
        buf.put(nonce)
        buf.put(pinBytes)
        buf.put(hmac)
        return buf.array()
    }

    // ── Session ────────────────────────────────────────────────────────

    /** Build a SESSION_START packet. */
    fun buildSessionStart(sessionToken: ByteArray, controllerMode: Byte, udpPortHint: Int): ByteArray {
        require(sessionToken.size == 32) { "Session token must be 32 bytes" }
        val size = 4 + 32 + 1 + 2
        val buf = NovaPadProtocol.allocatePacket(NovaPadProtocol.SESSION_START, size)
        buf.put(sessionToken)
        buf.put(controllerMode)
        buf.putShort(udpPortHint.toShort())
        return buf.array()
    }

    /** Build a SESSION_END packet. */
    fun buildSessionEnd(reason: Byte): ByteArray {
        val size = 4 + 1
        val buf = NovaPadProtocol.allocatePacket(NovaPadProtocol.SESSION_END, size)
        buf.put(reason)
        return buf.array()
    }

    // ── Heartbeat ──────────────────────────────────────────────────────

    /** Build a HEARTBEAT packet. */
    fun buildHeartbeat(timestamp: Long, sequence: Int): ByteArray {
        val size = 4 + 8 + 4
        val buf = NovaPadProtocol.allocatePacket(NovaPadProtocol.HEARTBEAT, size)
        buf.putLong(timestamp)
        buf.putInt(sequence)
        return buf.array()
    }

    /** Build a HEARTBEAT_ACK packet. */
    fun buildHeartbeatAck(timestamp: Long, sequence: Int): ByteArray {
        val size = 4 + 8 + 4
        val buf = NovaPadProtocol.allocatePacket(NovaPadProtocol.HEARTBEAT_ACK, size)
        buf.putLong(timestamp)
        buf.putInt(sequence)
        return buf.array()
    }

    // ── Input ──────────────────────────────────────────────────────────

    /**
     * Build a 48-byte INPUT_STATE packet.
     * CRC-16 is computed over bytes 0–45 and stored at bytes 46–47.
     */
    fun buildInputState(
        sequence: Int,
        timestamp: Long,
        sessionTokenHash: ByteArray, // first 4 bytes of session token
        controllerMode: Byte,
        buttonLow: Byte,
        buttonHigh: Byte,
        leftStickX: Short,
        leftStickY: Short,
        rightStickX: Short,
        rightStickY: Short,
        leftTrigger: Byte,
        rightTrigger: Byte,
        gyroX: Short = 0,
        gyroY: Short = 0,
        gyroZ: Short = 0,
        mouseDeltaX: Short = 0,
        mouseDeltaY: Short = 0,
        mouseButtons: Byte = 0,
        scrollDelta: Byte = 0
    ): ByteArray {
        require(sessionTokenHash.size >= 4) { "Need at least 4 bytes of token hash" }

        val buf = NovaPadProtocol.allocatePacket(
            NovaPadProtocol.INPUT_STATE,
            NovaPadProtocol.INPUT_PACKET_SIZE
        )
        buf.putInt(sequence)           // offset 4
        buf.putLong(timestamp)         // offset 8
        buf.put(sessionTokenHash, 0, 4) // offset 16
        buf.put(controllerMode)        // offset 20
        buf.put(buttonLow)            // offset 21
        buf.put(buttonHigh)           // offset 22
        buf.put(0)                    // offset 23 reserved
        buf.putShort(leftStickX)      // offset 24
        buf.putShort(leftStickY)      // offset 26
        buf.putShort(rightStickX)     // offset 28
        buf.putShort(rightStickY)     // offset 30
        buf.put(leftTrigger)          // offset 32
        buf.put(rightTrigger)         // offset 33
        buf.putShort(gyroX)           // offset 34
        buf.putShort(gyroY)           // offset 36
        buf.putShort(gyroZ)           // offset 38
        buf.putShort(mouseDeltaX)     // offset 40
        buf.putShort(mouseDeltaY)     // offset 42
        buf.put(mouseButtons)         // offset 44
        buf.put(scrollDelta)          // offset 45

        // Compute CRC-16 over bytes 0-45
        val data = buf.array()
        val crc = Crc16.compute(data, 0, 46)
        buf.putShort(crc.toShort())   // offset 46

        return data
    }

    // ── Mode Change ────────────────────────────────────────────────────

    /** Build a MODE_CHANGE packet. */
    fun buildModeChange(newMode: Byte, profileId: Int = 0): ByteArray {
        val size = 4 + 1 + 4
        val buf = NovaPadProtocol.allocatePacket(NovaPadProtocol.MODE_CHANGE, size)
        buf.put(newMode)
        buf.putInt(profileId)
        return buf.array()
    }
}
