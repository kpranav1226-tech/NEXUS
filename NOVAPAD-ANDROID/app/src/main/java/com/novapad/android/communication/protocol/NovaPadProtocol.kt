package com.novapad.android.communication.protocol

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * NovaPad binary protocol constants and packet types.
 * All packets share a common 4-byte header: Magic (0x4E), Version (0x01), Type, Flags.
 * Multi-byte values are little-endian.
 */
object NovaPadProtocol {
    const val MAGIC: Byte = 0x4E // 'N'
    const val VERSION: Byte = 0x01

    // Ports
    const val TCP_PORT = 19750
    const val UDP_INPUT_PORT = 19751
    const val UDP_DISCOVERY_PORT = 19752

    // Packet types
    const val DISCOVERY_PING: Byte = 0x01
    const val DISCOVERY_PONG: Byte = 0x02
    const val PAIR_REQUEST: Byte = 0x10
    const val PAIR_CHALLENGE: Byte = 0x11
    const val PAIR_RESPONSE: Byte = 0x12
    const val PAIR_ACK: Byte = 0x13
    const val PAIR_REJECT: Byte = 0x14
    const val SESSION_START: Byte = 0x20
    const val SESSION_ACK: Byte = 0x21
    const val SESSION_END: Byte = 0x22
    const val HEARTBEAT: Byte = 0x30
    const val HEARTBEAT_ACK: Byte = 0x31
    const val CONFIG_SYNC: Byte = 0x40
    const val CONFIG_ACK: Byte = 0x41
    const val INPUT_STATE: Byte = 0x50
    const val INPUT_ACK: Byte = 0x51
    const val MODE_CHANGE: Byte = 0x60
    const val MODE_ACK: Byte = 0x61

    // Flags
    const val FLAG_REQUIRES_ACK: Byte = 0x01
    const val FLAG_ENCRYPTED: Byte = 0x02
    const val FLAG_COMPRESSED: Byte = 0x04

    // Controller modes
    const val MODE_GAMEPAD: Byte = 0x00
    const val MODE_RACING: Byte = 0x01
    const val MODE_KEYBOARD_MOUSE: Byte = 0x02
    const val MODE_CUSTOM: Byte = 0x03

    // Session end reasons
    const val END_REASON_USER: Byte = 0x00
    const val END_REASON_TIMEOUT: Byte = 0x01
    const val END_REASON_ERROR: Byte = 0x02

    // Pair reject reasons
    const val REJECT_WRONG_PIN: Byte = 0x00
    const val REJECT_ALREADY_PAIRED: Byte = 0x01
    const val REJECT_BY_USER: Byte = 0x02

    // Timing
    const val HEARTBEAT_INTERVAL_MS = 500L
    const val HEARTBEAT_TIMEOUT_MS = 1500L // 3 missed heartbeats
    const val INPUT_PACKET_SIZE = 48

    /** Create a standard 4-byte header. */
    fun createHeader(type: Byte, flags: Byte = 0): ByteArray {
        return byteArrayOf(MAGIC, VERSION, type, flags)
    }

    /** Allocate a little-endian ByteBuffer with the header pre-written. */
    fun allocatePacket(type: Byte, totalSize: Int, flags: Byte = 0): ByteBuffer {
        val buffer = ByteBuffer.allocate(totalSize).order(ByteOrder.LITTLE_ENDIAN)
        buffer.put(MAGIC)
        buffer.put(VERSION)
        buffer.put(type)
        buffer.put(flags)
        return buffer
    }

    /** Validate that a buffer starts with a valid NovaPad header. */
    fun validateHeader(data: ByteArray): Boolean {
        if (data.size < 4) return false
        return data[0] == MAGIC && data[1] == VERSION
    }

    /** Extract the packet type from raw data. */
    fun getPacketType(data: ByteArray): Byte {
        require(data.size >= 4) { "Data too short for header" }
        return data[2]
    }
}
