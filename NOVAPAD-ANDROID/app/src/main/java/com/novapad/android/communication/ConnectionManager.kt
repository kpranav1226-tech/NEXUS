package com.novapad.android.communication

import android.content.Context
import com.novapad.android.communication.protocol.NovaPadProtocol
import com.novapad.android.communication.protocol.PacketBuilder
import com.novapad.android.input.InputProcessor
import com.novapad.android.input.InputSender
import com.novapad.android.model.ConnectionState
import com.novapad.android.model.ControllerMode
import com.novapad.android.model.DiscoveredPc
import com.novapad.android.sensors.GyroscopeEngine
import com.novapad.android.storage.PreferencesManager
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class ConnectionManager(
    context: Context,
    private val scope: CoroutineScope
) {
    val prefs = PreferencesManager(context)
    val transport = WifiTransport(scope)
    val discovery = DiscoveryManager(scope)
    val pairing = PairingManager(transport, scope)
    val session = SessionManager(transport, scope)
    val heartbeat = HeartbeatManager(transport, scope)
    val gyro = GyroscopeEngine(context)
    val inputProcessor = InputProcessor()
    val inputSender = InputSender(transport, inputProcessor, scope)

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _currentMode = MutableStateFlow(ControllerMode.GAMEPAD)
    val currentMode: StateFlow<ControllerMode> = _currentMode.asStateFlow()

    private var activePcName: String = ""
    private var activePcIp: String = ""

    init {
        // Wire packet dispatch from TCP
        transport.onTcpPacketReceived = { data ->
            val type = NovaPadProtocol.getPacketType(data)
            when (type) {
                NovaPadProtocol.PAIR_CHALLENGE,
                NovaPadProtocol.PAIR_ACK,
                NovaPadProtocol.PAIR_REJECT -> {
                    pairing.handlePacket(data)
                }
                NovaPadProtocol.SESSION_ACK,
                NovaPadProtocol.SESSION_END -> {
                    session.handlePacket(data)
                }
                NovaPadProtocol.HEARTBEAT,
                NovaPadProtocol.HEARTBEAT_ACK -> {
                    heartbeat.handlePacket(data)
                }
            }
        }

        // Heartbeat failure callback
        heartbeat.onConnectionLost = {
            scope.launch(Dispatchers.Main) {
                disconnect("Heartbeat timeout (connection lost)")
            }
        }

        // Observe pairing state changes
        scope.launch {
            pairing.state.collect { state ->
                when (state) {
                    is PairingManager.PairingState.Success -> {
                        _connectionState.value = ConnectionState.Paired(activePcName, activePcIp)
                        // Auto-start session once paired
                        startSession(state.sessionToken)
                    }
                    is PairingManager.PairingState.Failed -> {
                        _connectionState.value = ConnectionState.Error("Pairing failed: ${state.reason}")
                    }
                    is PairingManager.PairingState.WaitingForPin -> {
                        _connectionState.value = ConnectionState.Pairing(activePcName, activePcIp)
                    }
                    else -> {}
                }
            }
        }

        // Observe session state changes
        scope.launch {
            session.state.collect { state ->
                when (state) {
                    is SessionManager.SessionState.Active -> {
                        _connectionState.value = ConnectionState.SessionActive(
                            pcName = activePcName,
                            pcAddress = activePcIp,
                            latencyMs = heartbeat.latencyMs.value
                        )
                        // Start heartbeat & input streaming
                        heartbeat.start()
                        inputSender.start(session.sessionTokenHash)
                        if (_currentMode.value == ControllerMode.RACING) {
                            gyro.start()
                        }
                    }
                    is SessionManager.SessionState.Ended -> {
                        disconnect("Session ended")
                    }
                    else -> {}
                }
            }
        }

        // Forward gyroscope to input processor in racing mode
        scope.launch {
            gyro.steeringAxis.collect { steer ->
                if (_currentMode.value == ControllerMode.RACING) {
                    inputProcessor.setGyroSteering(steer, gyro.tiltPitch.value)
                }
            }
        }
    }

    fun startDiscovery() {
        _connectionState.value = ConnectionState.Discovering
        discovery.startDiscovery()
    }

    fun stopDiscovery() {
        discovery.stopDiscovery()
        if (_connectionState.value is ConnectionState.Discovering) {
            _connectionState.value = ConnectionState.Disconnected
        }
    }

    suspend fun connectToPc(pc: DiscoveredPc) {
        connectToHost(pc.ipAddress, pc.tcpPort, pc.name)
    }

    suspend fun connectToHost(ip: String, port: Int = NovaPadProtocol.TCP_PORT, name: String = "PC") {
        activePcIp = ip
        activePcName = name
        prefs.lastConnectedIp = ip
        prefs.lastConnectedPcName = name

        stopDiscovery()
        _connectionState.value = ConnectionState.Pairing(name, ip)

        val connected = transport.connectTcp(ip, port)
        if (connected) {
            pairing.startPairing(android.os.Build.MODEL)
        } else {
            _connectionState.value = ConnectionState.Error("Could not connect to $ip:$port")
        }
    }

    suspend fun submitPin(pin: String) {
        pairing.submitPin(pin)
    }

    private suspend fun startSession(token: ByteArray) {
        session.startSession(token, _currentMode.value)
    }

    suspend fun setControllerMode(mode: ControllerMode) {
        _currentMode.value = mode
        inputProcessor.updateMode(mode)
        if (mode == ControllerMode.RACING) {
            gyro.start()
        } else {
            gyro.stop()
        }
        if (_connectionState.value is ConnectionState.SessionActive) {
            val packet = PacketBuilder.buildModeChange(mode.value)
            transport.sendTcp(packet)
        }
    }

    fun disconnect(reason: String = "Disconnected") {
        gyro.stop()
        inputSender.stop()
        heartbeat.stop()
        inputProcessor.resetAll()
        scope.launch(Dispatchers.IO) {
            session.endSession()
            transport.disconnect()
        }
        pairing.reset()
        session.reset()
        _connectionState.value = ConnectionState.Disconnected
    }
}
