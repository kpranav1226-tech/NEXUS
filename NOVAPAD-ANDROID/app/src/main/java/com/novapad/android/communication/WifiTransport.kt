package com.novapad.android.communication

import com.novapad.android.communication.protocol.NovaPadProtocol
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket

/**
 * Manages TCP and UDP network connections to the Windows companion.
 * - TCP on port 19750: pairing, session, heartbeat, config, mode changes
 * - UDP on port 19751: input state packets (high frequency)
 */
class WifiTransport(
    private val scope: CoroutineScope
) {
    private var tcpSocket: Socket? = null
    private var udpSocket: DatagramSocket? = null
    private var tcpInputStream: InputStream? = null
    private var tcpOutputStream: OutputStream? = null

    private val _isTcpConnected = MutableStateFlow(false)
    val isTcpConnected: StateFlow<Boolean> = _isTcpConnected.asStateFlow()

    private var targetAddress: InetAddress? = null
    private var targetUdpPort: Int = NovaPadProtocol.UDP_INPUT_PORT

    /** Callback for received TCP packets. */
    var onTcpPacketReceived: ((ByteArray) -> Unit)? = null

    /** Callback for received UDP packets. */
    var onUdpPacketReceived: ((ByteArray) -> Unit)? = null

    private var tcpListenJob: Job? = null
    private var udpListenJob: Job? = null

    /**
     * Connect TCP to the given host and port.
     */
    suspend fun connectTcp(host: String, port: Int = NovaPadProtocol.TCP_PORT): Boolean {
        return withContext(Dispatchers.IO) {
            try {
                val socket = Socket()
                socket.connect(InetSocketAddress(host, port), 5000)
                socket.tcpNoDelay = true
                socket.keepAlive = true
                tcpSocket = socket
                tcpInputStream = socket.getInputStream()
                tcpOutputStream = socket.getOutputStream()
                targetAddress = socket.inetAddress
                _isTcpConnected.value = true
                startTcpListener()
                true
            } catch (e: IOException) {
                _isTcpConnected.value = false
                false
            }
        }
    }

    /**
     * Send data over the TCP control channel.
     */
    suspend fun sendTcp(data: ByteArray): Boolean {
        return withContext(Dispatchers.IO) {
            try {
                tcpOutputStream?.let { out ->
                    out.write(data)
                    out.flush()
                    true
                } ?: false
            } catch (e: IOException) {
                handleTcpDisconnect()
                false
            }
        }
    }

    /**
     * Initialize the UDP socket for input streaming.
     */
    fun initUdp(remoteUdpPort: Int = NovaPadProtocol.UDP_INPUT_PORT) {
        targetUdpPort = remoteUdpPort
        if (udpSocket == null || udpSocket?.isClosed == true) {
            udpSocket = DatagramSocket()
            startUdpListener()
        }
    }

    /**
     * Send data over the UDP input channel. Non-blocking, fire-and-forget.
     */
    fun sendUdp(data: ByteArray) {
        val addr = targetAddress ?: return
        val socket = udpSocket ?: return
        try {
            val packet = DatagramPacket(data, data.size, addr, targetUdpPort)
            socket.send(packet)
        } catch (_: IOException) {
            // UDP is best-effort; drop silently
        }
    }

    /**
     * Disconnect everything.
     */
    fun disconnect() {
        tcpListenJob?.cancel()
        udpListenJob?.cancel()
        tcpListenJob = null
        udpListenJob = null
        try { tcpSocket?.close() } catch (_: Exception) {}
        try { udpSocket?.close() } catch (_: Exception) {}
        tcpSocket = null
        udpSocket = null
        tcpInputStream = null
        tcpOutputStream = null
        _isTcpConnected.value = false
    }

    private fun startTcpListener() {
        tcpListenJob = scope.launch(Dispatchers.IO) {
            val buffer = ByteArray(4096)
            try {
                while (isActive) {
                    val stream = tcpInputStream ?: break
                    val bytesRead = stream.read(buffer)
                    if (bytesRead <= 0) {
                        handleTcpDisconnect()
                        break
                    }
                    val data = buffer.copyOf(bytesRead)
                    if (NovaPadProtocol.validateHeader(data)) {
                        onTcpPacketReceived?.invoke(data)
                    }
                }
            } catch (e: IOException) {
                if (isActive) handleTcpDisconnect()
            }
        }
    }

    private fun startUdpListener() {
        udpListenJob = scope.launch(Dispatchers.IO) {
            val buffer = ByteArray(256)
            try {
                val socket = udpSocket ?: return@launch
                socket.soTimeout = 1000
                while (isActive) {
                    try {
                        val packet = DatagramPacket(buffer, buffer.size)
                        socket.receive(packet)
                        val data = packet.data.copyOf(packet.length)
                        if (NovaPadProtocol.validateHeader(data)) {
                            onUdpPacketReceived?.invoke(data)
                        }
                    } catch (_: java.net.SocketTimeoutException) {
                        // Keep listening
                    }
                }
            } catch (e: IOException) {
                // Socket closed
            }
        }
    }

    private fun handleTcpDisconnect() {
        _isTcpConnected.value = false
        try { tcpSocket?.close() } catch (_: Exception) {}
        tcpSocket = null
        tcpInputStream = null
        tcpOutputStream = null
    }
}
