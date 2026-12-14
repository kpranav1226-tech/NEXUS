package com.novapad.bthid.ecosystem

import org.json.JSONObject
import java.time.Instant
import java.util.UUID

/**
 * Versioned NEXUS application-layer protocol envelope (v1.0).
 * Transport-independent: works over Wi-Fi TLS/TCP, Wi-Fi Direct, USB, or future WebSocket/BLE channels.
 */
object NexusProtocol {
    const val PROTOCOL_VERSION = "1.0"
    const val DEFAULT_PORT = 47725
    const val DISCOVERY_UDP_PORT = 47724
    const val MAX_MESSAGE_BYTES = 1024 * 1024 // 1 MiB safety cap

    object MessageType {
        const val PING = "ping"
        const val HEARTBEAT = "HEARTBEAT"
        const val PAIR_REQUEST = "PAIR_REQUEST"
        const val PAIR_APPROVAL = "PAIR_APPROVAL"
        const val AUTHENTICATION_RESULT = "AUTHENTICATION_RESULT"
        const val PAIR_QR_REQUEST = "pair.qr_request"
        const val PAIR_CODE_REQUEST = "pair.code_request"
        const val PAIR_CODE_COMPLETE = "pair.code_complete"
        const val CAPABILITY_MANIFEST = "capability.manifest"
        const val DEVICE_INFO_REQUEST = "DEVICE_INFO_REQUEST"
        const val DEVICE_INFO_RESPONSE = "DEVICE_INFO_RESPONSE"
        const val DEVICE_INFO = "device.info"
        const val TELEMETRY_SNAPSHOT = "telemetry.snapshot"
        const val FILE_TRANSFER_REQUEST = "FILE_TRANSFER_REQUEST"
        const val FILE_TRANSFER_PROGRESS = "FILE_TRANSFER_PROGRESS"
        const val FILE_TRANSFER_COMPLETE = "FILE_TRANSFER_COMPLETE"
        const val TRANSFER_OFFER = "transfer.offer"
        const val TRANSFER_CHUNK = "transfer.chunk"
        const val TRANSFER_COMPLETE = "transfer.complete"
        const val CLIPBOARD_SYNC = "CLIPBOARD_SYNC"
        const val CLIPBOARD_PUSH = "clipboard.push"
        const val POINTER_MOVE = "POINTER_MOVE"
        const val POINTER_CLICK = "POINTER_CLICK"
        const val KEYBOARD_INPUT = "KEYBOARD_INPUT"
        const val NAVIGATION_ACTION = "NAVIGATION_ACTION"
        const val GAMEPAD_INPUT = "GAMEPAD_INPUT"
        const val SCREEN_SHARE_START = "SCREEN_SHARE_START"
        const val SCREEN_SHARE_STOP = "SCREEN_SHARE_STOP"
        const val SCREEN_FRAME_PULL = "SCREEN_FRAME_PULL"
        const val MEDIA_COMMAND = "MEDIA_COMMAND"
        const val MEDIA_ACTION = "media.action"
        const val APP_LIST_REQUEST = "APP_LIST_REQUEST"
        const val APP_LAUNCH_REQUEST = "APP_LAUNCH_REQUEST"
        const val COMMAND_ACK = "COMMAND_ACK"
        const val COMMAND_ERROR = "COMMAND_ERROR"
        const val SESSION_DISCONNECT = "SESSION_DISCONNECT"
        const val SESSION_REVOKE = "session.revoke"
        const val ACK = "ack"
        const val ERROR = "error"
    }

    data class Envelope(
        val protocolVersion: String = PROTOCOL_VERSION,
        val messageId: String = UUID.randomUUID().toString(),
        val sessionId: String = "",
        val senderDeviceId: String = "",
        val targetDeviceId: String = "",
        val type: String,
        val timestamp: String = Instant.now().toString(),
        val sequenceNumber: Long = 0L,
        val payload: JSONObject = JSONObject()
    ) {
        fun toJson(): JSONObject = JSONObject().apply {
            put("protocolVersion", protocolVersion)
            put("messageId", messageId)
            put("sessionId", sessionId)
            put("senderDeviceId", senderDeviceId)
            put("targetDeviceId", targetDeviceId)
            put("type", type)
            put("timestamp", timestamp)
            put("sequenceNumber", sequenceNumber)
            put("payload", payload)
        }

        fun toWireString(): String = toJson().toString()

        companion object {
            fun fromJson(raw: String): Envelope {
                require(raw.length <= MAX_MESSAGE_BYTES) { "Message exceeds max size" }
                val root = JSONObject(raw)
                val type = root.optString("type").ifBlank {
                    root.optString("cmd").lowercase()
                }
                require(type.isNotBlank()) { "Missing protocol message type" }
                return Envelope(
                    protocolVersion = root.optString("protocolVersion", PROTOCOL_VERSION),
                    messageId = root.optString("messageId").ifBlank { UUID.randomUUID().toString() },
                    sessionId = root.optString("sessionId", ""),
                    senderDeviceId = root.optString("senderDeviceId", ""),
                    targetDeviceId = root.optString("targetDeviceId", ""),
                    type = type,
                    timestamp = root.optString("timestamp").ifBlank { Instant.now().toString() },
                    sequenceNumber = root.optLong("sequenceNumber", 0L),
                    payload = root.optJSONObject("payload") ?: JSONObject()
                )
            }
        }
    }
}
