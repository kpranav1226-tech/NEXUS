package com.novapad.android.communication

import com.novapad.android.communication.protocol.NovaPadProtocol
import com.novapad.android.communication.protocol.PacketBuilder
import com.novapad.android.communication.protocol.PacketParser
import com.novapad.android.model.DiscoveredPc
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import android.os.Build

/**
 * Discovers NovaPad Windows companions on the local network.
 * Broadcasts DISCOVERY_PING on UDP 19752 and listens for DISCOVERY_PONG responses.
 */
class DiscoveryManager(
    private val scope: CoroutineScope
) {
    private val _discoveredPcs = MutableStateFlow<List<DiscoveredPc>>(emptyList())
    val discoveredPcs: StateFlow<List<DiscoveredPc>> = _discoveredPcs.asStateFlow()

    private val _isDiscovering = MutableStateFlow(false)
    val isDiscovering: StateFlow<Boolean> = _isDiscovering.asStateFlow()

    private var discoveryJob: Job? = null
    private var listenJob: Job? = null

    private val deviceName: String = Build.MODEL

    /**
     * Start broadcasting discovery pings and listening for pongs.
     * Runs until [stopDiscovery] is called.
     */
    fun startDiscovery() {
        if (_isDiscovering.value) return
        _isDiscovering.value = true
        _discoveredPcs.value = emptyList()

        // Listen for responses
        listenJob = scope.launch(Dispatchers.IO) {
            try {
                DatagramSocket(NovaPadProtocol.UDP_DISCOVERY_PORT).use { socket ->
                    socket.soTimeout = 2000
                    val buffer = ByteArray(256)
                    while (isActive) {
                        try {
                            val packet = DatagramPacket(buffer, buffer.size)
                            socket.receive(packet)
                            val data = packet.data.copyOf(packet.length)
                            if (NovaPadProtocol.validateHeader(data) &&
                                NovaPadProtocol.getPacketType(data) == NovaPadProtocol.DISCOVERY_PONG
                            ) {
                                val pong = PacketParser.parseDiscoveryPong(data)
                                val pc = DiscoveredPc(
                                    name = pong.pcName,
                                    ipAddress = packet.address.hostAddress ?: "unknown",
                                    tcpPort = pong.tcpPort,
                                    sessionAvailable = pong.sessionAvailable
                                )
                                addOrUpdatePc(pc)
                            }
                        } catch (_: java.net.SocketTimeoutException) {
                            // Expected — keep listening
                        }
                    }
                }
            } catch (e: Exception) {
                if (isActive) {
                    // Log discovery listen error
                }
            }
        }

        // Broadcast pings periodically
        discoveryJob = scope.launch(Dispatchers.IO) {
            try {
                DatagramSocket().use { socket ->
                    socket.broadcast = true
                    while (isActive) {
                        val pingData = PacketBuilder.buildDiscoveryPing(
                            deviceName,
                            Build.VERSION.SDK_INT
                        )
                        val broadcastAddress = InetAddress.getByName("255.255.255.255")
                        val packet = DatagramPacket(
                            pingData,
                            pingData.size,
                            broadcastAddress,
                            NovaPadProtocol.UDP_DISCOVERY_PORT
                        )
                        socket.send(packet)
                        delay(1000) // Ping every second
                    }
                }
            } catch (e: Exception) {
                if (isActive) {
                    // Log discovery send error
                }
            }
        }
    }

    /** Stop discovery. */
    fun stopDiscovery() {
        discoveryJob?.cancel()
        listenJob?.cancel()
        discoveryJob = null
        listenJob = null
        _isDiscovering.value = false
    }

    /** Clear discovered PCs list. */
    fun clearDiscovered() {
        _discoveredPcs.value = emptyList()
    }

    private fun addOrUpdatePc(pc: DiscoveredPc) {
        val current = _discoveredPcs.value.toMutableList()
        val existingIndex = current.indexOfFirst { it.ipAddress == pc.ipAddress }
        if (existingIndex >= 0) {
            current[existingIndex] = pc
        } else {
            current.add(pc)
        }
        _discoveredPcs.value = current
    }
}
