package com.novapad.android.input

import com.novapad.android.communication.WifiTransport
import com.novapad.android.communication.protocol.PacketBuilder
import kotlinx.coroutines.*
import java.util.concurrent.atomic.AtomicBoolean

class InputSender(
    private val transport: WifiTransport,
    private val processor: InputProcessor,
    private val scope: CoroutineScope
) {
    private val isRunning = AtomicBoolean(false)
    private var sendJob: Job? = null
    var targetHz: Int = 100 // 100 updates per second (10ms interval)

    fun start(sessionTokenHash: ByteArray) {
        if (isRunning.getAndSet(true)) return

        sendJob = scope.launch(Dispatchers.IO) {
            val tokenHash = if (sessionTokenHash.size >= 4) sessionTokenHash.copyOfRange(0, 4) else ByteArray(4)
            while (isActive && isRunning.get()) {
                val input = processor.snapshotNext()
                val packet = PacketBuilder.buildInputState(
                    sequence = input.sequence,
                    timestamp = input.timestampUs,
                    sessionTokenHash = tokenHash,
                    controllerMode = input.controllerMode.value,
                    buttonLow = input.buttonBitfieldLow,
                    buttonHigh = input.buttonBitfieldHigh,
                    leftStickX = input.leftStickX,
                    leftStickY = input.leftStickY,
                    rightStickX = input.rightStickX,
                    rightStickY = input.rightStickY,
                    leftTrigger = input.leftTrigger.toByte(),
                    rightTrigger = input.rightTrigger.toByte(),
                    gyroX = input.gyroX,
                    gyroY = input.gyroY,
                    gyroZ = input.gyroZ,
                    mouseDeltaX = input.mouseDeltaX,
                    mouseDeltaY = input.mouseDeltaY,
                    mouseButtons = input.mouseButtonByte,
                    scrollDelta = input.scrollDelta
                )
                transport.sendUdp(packet)

                val delayMs = (1000L / targetHz.coerceIn(30, 120))
                delay(delayMs)
            }
        }
    }

    fun stop() {
        isRunning.set(false)
        sendJob?.cancel()
        sendJob = null
    }
}
