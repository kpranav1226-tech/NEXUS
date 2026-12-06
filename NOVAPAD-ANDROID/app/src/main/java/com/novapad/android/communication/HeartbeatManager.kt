package com.novapad.android.communication

import com.novapad.android.communication.protocol.NovaPadProtocol
import com.novapad.android.communication.protocol.PacketBuilder
import com.novapad.android.communication.protocol.PacketParser
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicInteger

/**
 * Sends heartbeats every 500ms and monitors for missed responses.
 * If 3 consecutive heartbeats are missed (1500ms), signals connection loss.
 */
class HeartbeatManager(
    private val transport: WifiTransport,
    private val scope: CoroutineScope
) {
    private val _isAlive = MutableStateFlow(true)
    val isAlive: StateFlow<Boolean> = _isAlive.asStateFlow()

    private val _latencyMs = MutableStateFlow(0f)
    val latencyMs: StateFlow<Float> = _latencyMs.asStateFlow()

    private val sequenceCounter = AtomicInteger(0)
    private var lastAckTime = System.currentTimeMillis()
    private var heartbeatJob: Job? = null

    /** Callback when connection is considered lost. */
    var onConnectionLost: (() -> Unit)? = null

    /**
     * Start sending heartbeats.
     */
    fun start() {
        lastAckTime = System.currentTimeMillis()
        _isAlive.value = true

        heartbeatJob = scope.launch(Dispatchers.IO) {
            while (isActive) {
                val now = System.currentTimeMillis()
                val seq = sequenceCounter.incrementAndGet()
                val packet = PacketBuilder.buildHeartbeat(now, seq)
                transport.sendTcp(packet)

                // Check for timeout
                if (now - lastAckTime > NovaPadProtocol.HEARTBEAT_TIMEOUT_MS) {
                    _isAlive.value = false
                    onConnectionLost?.invoke()
                    break
                }

                delay(NovaPadProtocol.HEARTBEAT_INTERVAL_MS)
            }
        }
    }

    /**
     * Handle incoming heartbeat ACK.
     */
    fun handlePacket(data: ByteArray) {
        val type = NovaPadProtocol.getPacketType(data)
        if (type == NovaPadProtocol.HEARTBEAT_ACK) {
            val hb = PacketParser.parseHeartbeat(data)
            val now = System.currentTimeMillis()
            lastAckTime = now
            _latencyMs.value = (now - hb.timestamp).toFloat() / 2f
            _isAlive.value = true
        } else if (type == NovaPadProtocol.HEARTBEAT) {
            // Respond to incoming heartbeat from PC
            val hb = PacketParser.parseHeartbeat(data)
            scope.launch(Dispatchers.IO) {
                val ack = PacketBuilder.buildHeartbeatAck(hb.timestamp, hb.sequence)
                transport.sendTcp(ack)
            }
        }
    }

    /** Stop heartbeat monitoring. */
    fun stop() {
        heartbeatJob?.cancel()
        heartbeatJob = null
    }
}
