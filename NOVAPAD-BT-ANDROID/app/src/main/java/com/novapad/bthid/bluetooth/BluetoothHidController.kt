package com.novapad.bthid.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothHidDeviceAppQosSettings
import android.bluetooth.BluetoothHidDeviceAppSdpSettings
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.util.Log
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.Executors

enum class HidConnectionState {
    UNINITIALIZED,
    REGISTERING,
    READY,
    CONNECTING,
    CONNECTED
}

enum class HidProfileMode(val label: String) {
    COMBO("Mouse & Keyboard"),
    GAMEPAD("PS5 Gamepad")
}

enum class MouseInputSource {
    NONE,
    TOUCH_MOUSE,
    AIR_MOUSE
}

data class BondedDeviceItem(
    val name: String,
    val address: String,
    val device: BluetoothDevice
)

/**
 * Manages the Android BluetoothHidDevice profile so the phone acts as either:
 * - Mouse & Keyboard (SUBCLASS1_COMBO)
 * - PS5-style Console Gamepad (GAMEPAD_PS5_DESCRIPTOR)
 */
@SuppressLint("MissingPermission")
class BluetoothHidController(private val context: Context) {

    companion object {
        private const val TAG = "NovaPadBT"
        private const val AXIS_CENTER: Byte = 0x80.toByte() // 128
    }

    private val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val bluetoothAdapter: BluetoothAdapter? = bluetoothManager?.adapter
    private val executor = Executors.newSingleThreadExecutor()
    private val tapScheduler = Executors.newSingleThreadScheduledExecutor()

    private var hidDevice: BluetoothHidDevice? = null

    private val _connectionState = MutableStateFlow(HidConnectionState.UNINITIALIZED)
    val connectionState: StateFlow<HidConnectionState> = _connectionState.asStateFlow()

    private val _profileMode = MutableStateFlow(HidProfileMode.COMBO)
    val profileMode: StateFlow<HidProfileMode> = _profileMode.asStateFlow()

    private val _connectedDevice = MutableStateFlow<BluetoothDevice?>(null)
    val connectedDevice: StateFlow<BluetoothDevice?> = _connectedDevice.asStateFlow()

    private val _bondedDevices = MutableStateFlow<List<BondedDeviceItem>>(emptyList())
    val bondedDevices: StateFlow<List<BondedDeviceItem>> = _bondedDevices.asStateFlow()

    private val _sentCount = MutableStateFlow(0L)
    val sentCount: StateFlow<Long> = _sentCount.asStateFlow()

    private val _errorCount = MutableStateFlow(0L)
    val errorCount: StateFlow<Long> = _errorCount.asStateFlow()

    private val _lastEventText = MutableStateFlow("Idle")
    val lastEventText: StateFlow<String> = _lastEventText.asStateFlow()

    private val _connectedAtMs = MutableStateFlow<Long?>(null)
    val connectedAtMs: StateFlow<Long?> = _connectedAtMs.asStateFlow()

    private val _hidSupported = MutableStateFlow(true)
    val hidSupported: StateFlow<Boolean> = _hidSupported.asStateFlow()

    private val _statusMessage = MutableStateFlow("Grant Bluetooth permissions to begin")
    val statusMessage: StateFlow<String> = _statusMessage.asStateFlow()

    private var activeProtocol: Byte = BluetoothHidDevice.PROTOCOL_REPORT_MODE
    private var pendingReconnectDevice: BluetoothDevice? = null
    private var pendingRegisterAfterUnregister: Boolean = false
    private var connectTimeoutRunnable: Runnable? = null
    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val mouseLock = Any()
    private var mouseButtons: Int = 0
    private val _activeMouseSource = MutableStateFlow(MouseInputSource.NONE)
    val activeMouseSource: StateFlow<MouseInputSource> = _activeMouseSource.asStateFlow()
    private val activeKeys = mutableSetOf<Byte>()
    private var activeModifiers: Byte = 0

    // PS5 Gamepad state (9-byte report)
    private var gpButtons: Int = 0 // 14 bits: 0..13
    private var gpHat: Int = 8     // 0..7 = directions, 8 = centered
    private var gpLx: Byte = AXIS_CENTER
    private var gpLy: Byte = AXIS_CENTER
    private var gpRx: Byte = AXIS_CENTER
    private var gpRy: Byte = AXIS_CENTER
    private var gpLt: Byte = 0
    private var gpRt: Byte = 0

    val isBluetoothEnabled: Boolean
        get() = bluetoothAdapter?.isEnabled == true

    private val hidCallback = object : BluetoothHidDevice.Callback() {
        override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, registered: Boolean) {
            Log.d(TAG, "onAppStatusChanged: registered=$registered, plugged=${pluggedDevice?.name}")
            if (registered) {
                _connectionState.value = if (pluggedDevice != null) {
                    _connectedDevice.value = pluggedDevice
                    _statusMessage.value = "Connected to ${pluggedDevice.name ?: pluggedDevice.address}"
                    HidConnectionState.CONNECTED
                } else {
                    _statusMessage.value = "HID Ready (${_profileMode.value.label}) — Pair or connect"
                    HidConnectionState.READY
                }
                refreshBondedDevices()
                val reconnect = pendingReconnectDevice
                if (reconnect != null && pluggedDevice == null) {
                    pendingReconnectDevice = null
                    connect(reconnect)
                }
            } else {
                cancelConnectTimeout()
                _connectedDevice.value = null
                _connectionState.value = HidConnectionState.UNINITIALIZED
                _statusMessage.value = "HID profile unregistered"
                if (pendingRegisterAfterUnregister) {
                    pendingRegisterAfterUnregister = false
                    registerHidApp()
                }
            }
        }

        override fun onConnectionStateChanged(device: BluetoothDevice?, state: Int) {
            Log.d(TAG, "onConnectionStateChanged: device=${device?.name}, state=$state")
            when (state) {
                BluetoothProfile.STATE_CONNECTED -> {
                    cancelConnectTimeout()
                    activeProtocol = BluetoothHidDevice.PROTOCOL_REPORT_MODE
                    _connectedDevice.value = device
                    _connectedAtMs.value = System.currentTimeMillis()
                    _connectionState.value = HidConnectionState.CONNECTED
                    _statusMessage.value = "Connected to ${device?.name ?: device?.address ?: "Host"}"
                    if (_profileMode.value == HidProfileMode.GAMEPAD) {
                        sendGamepadReportInternal()
                    } else {
                        sendMouseReportInternal(0, 0, 0)
                    }
                }
                BluetoothProfile.STATE_CONNECTING -> {
                    _connectionState.value = HidConnectionState.CONNECTING
                    _statusMessage.value = "Connecting to ${device?.name ?: device?.address ?: "Host"}..."
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    cancelConnectTimeout()
                    if (_connectedDevice.value?.address == device?.address || _connectionState.value == HidConnectionState.CONNECTING) {
                        _connectedDevice.value = null
                        _connectedAtMs.value = null
                        synchronized(mouseLock) { mouseButtons = 0 }
                        activeKeys.clear()
                        activeModifiers = 0
                        resetGamepadState(send = false)
                        _connectionState.value = HidConnectionState.READY
                        _statusMessage.value = "Disconnected — Ready to connect"
                    }
                }
            }
            refreshBondedDevices()
        }

        override fun onGetReport(device: BluetoothDevice?, type: Byte, id: Byte, bufferSize: Int) {
            val reply = when {
                _profileMode.value == HidProfileMode.GAMEPAD -> buildGamepadReportBytes()
                id == HidDescriptors.MOUSE_REPORT_ID.toByte() || id == 0.toByte() -> {
                    byteArrayOf(mouseButtons.toByte(), 0x00, 0x00, 0x00)
                }
                id == HidDescriptors.KEYBOARD_REPORT_ID.toByte() -> {
                    val kb = ByteArray(8)
                    kb[0] = activeModifiers
                    activeKeys.take(6).forEachIndexed { idx, k -> kb[2 + idx] = k }
                    kb
                }
                else -> byteArrayOf(0x00, 0x00, 0x00, 0x00)
            }
            hidDevice?.replyReport(device, type, id, reply)
        }

        override fun onSetProtocol(device: BluetoothDevice?, protocol: Byte) {
            activeProtocol = protocol
        }
    }

    private val profileListener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile?) {
            if (profile == BluetoothProfile.HID_DEVICE) {
                hidDevice = proxy as? BluetoothHidDevice
                registerHidApp()
            }
        }

        override fun onServiceDisconnected(profile: Int) {
            if (profile == BluetoothProfile.HID_DEVICE) {
                hidDevice = null
                _connectedDevice.value = null
                _connectionState.value = HidConnectionState.UNINITIALIZED
                _statusMessage.value = "Bluetooth HID service disconnected"
            }
        }
    }

    fun initialize() {
        val adapter = bluetoothAdapter
        if (adapter == null) {
            _statusMessage.value = "Bluetooth not supported on this device"
            return
        }
        if (!adapter.isEnabled) {
            _statusMessage.value = "Please turn on Bluetooth"
            return
        }
        if (_connectionState.value == HidConnectionState.REGISTERING ||
            _connectionState.value == HidConnectionState.READY ||
            _connectionState.value == HidConnectionState.CONNECTED
        ) {
            refreshBondedDevices()
            return
        }

        _connectionState.value = HidConnectionState.REGISTERING
        _statusMessage.value = "Registering Bluetooth HID profile..."
        adapter.getProfileProxy(context, profileListener, BluetoothProfile.HID_DEVICE)
    }

    fun setProfileMode(mode: HidProfileMode) {
        if (_profileMode.value == mode) return
        _profileMode.value = mode
        val hid = hidDevice ?: return
        pendingReconnectDevice = _connectedDevice.value
        _connectionState.value = HidConnectionState.REGISTERING
        _statusMessage.value = "Switching to ${mode.label}..."
        pendingRegisterAfterUnregister = true
        try {
            if (_connectedDevice.value != null) {
                disconnect()
            }
            val unregistered = hid.unregisterApp()
            if (!unregistered) {
                pendingRegisterAfterUnregister = false
                registerHidApp()
            }
        } catch (_: Exception) {
            pendingRegisterAfterUnregister = false
            registerHidApp()
        }
    }

    private fun registerHidApp() {
        val device = hidDevice ?: return
        val mode = _profileMode.value

        val sdp = when (mode) {
            HidProfileMode.COMBO -> BluetoothHidDeviceAppSdpSettings(
                "NEXUS Wireless Hub",
                "Bluetooth Mouse & Keyboard",
                "NEXUS",
                BluetoothHidDevice.SUBCLASS1_COMBO,
                HidDescriptors.MOUSE_AND_KEYBOARD_DESCRIPTOR
            )
            HidProfileMode.GAMEPAD -> BluetoothHidDeviceAppSdpSettings(
                "NEXUS Wireless Gamepad",
                "Generic Bluetooth HID Gamepad",
                "NEXUS",
                BluetoothHidDevice.SUBCLASS1_NONE,
                HidDescriptors.GAMEPAD_PS5_DESCRIPTOR
            )
        }

        val qosOut = BluetoothHidDeviceAppQosSettings(
            BluetoothHidDeviceAppQosSettings.SERVICE_BEST_EFFORT,
            800,
            9,
            0,
            11250,
            BluetoothHidDeviceAppQosSettings.MAX
        )
        val ok = device.registerApp(sdp, null, qosOut, executor, hidCallback)
        Log.d(TAG, "registerApp(mode=$mode) -> $ok")
        if (!ok) {
            _connectionState.value = HidConnectionState.UNINITIALIZED
            _statusMessage.value = "Failed to register HID app"
        }
    }

    fun refreshBondedDevices() {
        val adapter = bluetoothAdapter ?: return
        try {
            val list = adapter.bondedDevices
                ?.map { BondedDeviceItem(it.name ?: "Unknown Device", it.address, it) }
                ?.sortedBy { it.name.lowercase() }
                ?: emptyList()
            _bondedDevices.value = list
        } catch (_: SecurityException) {
            _bondedDevices.value = emptyList()
        }
    }

    fun connect(device: BluetoothDevice) {
        val hid = hidDevice ?: return
        cancelConnectTimeout()
        _connectionState.value = HidConnectionState.CONNECTING
        _statusMessage.value = "Connecting to ${device.name ?: device.address}..."
        val initiated = hid.connect(device)
        if (!initiated) {
            _connectionState.value = HidConnectionState.READY
            _statusMessage.value = "Unable to connect — ensure host is paired & in range"
            return
        }
        val timeout = Runnable {
            if (_connectionState.value == HidConnectionState.CONNECTING) {
                _connectionState.value = HidConnectionState.READY
                _statusMessage.value = "Connection timed out — tap device on PC or retry"
            }
        }
        connectTimeoutRunnable = timeout
        mainHandler.postDelayed(timeout, 10_000L)
    }

    private fun cancelConnectTimeout() {
        connectTimeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        connectTimeoutRunnable = null
    }

    fun disconnect() {
        val hid = hidDevice ?: return
        val dev = _connectedDevice.value ?: return
        releaseAllKeys()
        mouseButtons = 0
        if (_profileMode.value == HidProfileMode.GAMEPAD) {
            resetGamepadState(send = true)
        } else {
            sendMouseReportInternal(0, 0, 0)
        }
        hid.disconnect(dev)
    }

    // ── Mouse Reports & Shared Input Ownership ────────────────────────────

    fun acquireMouseSource(source: MouseInputSource) {
        if (_activeMouseSource.value == source) return
        releaseMouseButtons()
        _activeMouseSource.value = source
    }

    fun releaseMouseSource(source: MouseInputSource) {
        if (_activeMouseSource.value == source) {
            releaseMouseButtons()
            _activeMouseSource.value = MouseInputSource.NONE
        }
    }

    fun releaseMouseButtons() {
        val hadButtons = synchronized(mouseLock) {
            val prev = mouseButtons
            mouseButtons = 0
            prev != 0
        }
        if (hadButtons) {
            sendMouseReportInternal(0, 0, 0)
        }
    }

    fun moveMouse(dx: Int, dy: Int, wheel: Int = 0) {
        sendMouseReportInternal(dx, dy, wheel)
    }

    fun setMouseButton(buttonIndex: Int, pressed: Boolean) {
        val bit = 1 shl buttonIndex
        val changed = synchronized(mouseLock) {
            val prev = mouseButtons
            mouseButtons = if (pressed) {
                mouseButtons or bit
            } else {
                mouseButtons and bit.inv()
            }
            mouseButtons != prev
        }
        if (changed) {
            sendMouseReportInternal(0, 0, 0)
        }
    }

    /**
     * Reliably sends a physical press-and-release pulse for a mouse button
     * without blocking the main HID executor thread.
     */
    fun tapMouseButton(buttonIndex: Int, holdMs: Long = 35L) {
        if (_profileMode.value != HidProfileMode.COMBO) return
        val dev = _connectedDevice.value ?: return
        val hid = hidDevice ?: return
        val bit = 1 shl buttonIndex
        val reportId = if (activeProtocol == BluetoothHidDevice.PROTOCOL_BOOT_MODE) 0 else HidDescriptors.MOUSE_REPORT_ID

        executor.execute {
            val downByte = synchronized(mouseLock) {
                mouseButtons = mouseButtons or bit
                mouseButtons.toByte()
            }
            val okDown = hid.sendReport(dev, reportId, byteArrayOf(downByte, 0, 0, 0))
            if (okDown) _sentCount.value += 1 else _errorCount.value += 1
        }
        tapScheduler.schedule({
            executor.execute {
                val upByte = synchronized(mouseLock) {
                    mouseButtons = mouseButtons and bit.inv()
                    mouseButtons.toByte()
                }
                val okUp = hid.sendReport(dev, reportId, byteArrayOf(upByte, 0, 0, 0))
                if (okUp) _sentCount.value += 1 else _errorCount.value += 1
                _lastEventText.value = "Mouse tap btn=$buttonIndex (${if (okUp) "OK" else "ERR"})"
            }
        }, holdMs, java.util.concurrent.TimeUnit.MILLISECONDS)
    }

    fun doubleTapMouseButton(buttonIndex: Int) {
        tapMouseButton(buttonIndex, holdMs = 30L)
        tapScheduler.schedule({
            tapMouseButton(buttonIndex, holdMs = 30L)
        }, 75L, java.util.concurrent.TimeUnit.MILLISECONDS)
    }

    private fun sendMouseReportInternal(dx: Int, dy: Int, wheel: Int) {
        if (_profileMode.value != HidProfileMode.COMBO) return
        val dev = _connectedDevice.value ?: return
        val hid = hidDevice ?: return

        val chunks = splitMouseDeltas(dx, dy, wheel)
        val btnByte = synchronized(mouseLock) { mouseButtons.toByte() }
        val reportId = if (activeProtocol == BluetoothHidDevice.PROTOCOL_BOOT_MODE) 0 else HidDescriptors.MOUSE_REPORT_ID

        executor.execute {
            var allOk = true
            for (chunk in chunks) {
                val report = byteArrayOf(
                    btnByte,
                    chunk.dx.toByte(),
                    chunk.dy.toByte(),
                    chunk.wheel.toByte()
                )
                val ok = hid.sendReport(dev, reportId, report)
                if (ok) _sentCount.value += 1 else {
                    _errorCount.value += 1
                    allOk = false
                }
            }
            _lastEventText.value = "Mouse btn=${btnByte.toInt() and 0xFF} dx=$dx dy=$dy wh=$wheel (${if (allOk) "OK" else "ERR"})"
        }
    }

    data class MouseDeltaChunk(val dx: Int, val dy: Int, val wheel: Int)

    internal fun splitMouseDeltas(dx: Int, dy: Int, wheel: Int): List<MouseDeltaChunk> {
        if (dx in -127..127 && dy in -127..127 && wheel in -127..127) {
            return listOf(MouseDeltaChunk(dx, dy, wheel))
        }
        val out = mutableListOf<MouseDeltaChunk>()
        var rx = dx
        var ry = dy
        var rw = wheel
        while (rx != 0 || ry != 0 || rw != 0) {
            val stepX = rx.coerceIn(-127, 127)
            val stepY = ry.coerceIn(-127, 127)
            val stepW = rw.coerceIn(-127, 127)
            out.add(MouseDeltaChunk(stepX, stepY, stepW))
            rx -= stepX
            ry -= stepY
            rw -= stepW
        }
        return out
    }

    // ── PS5 Gamepad Reports ───────────────────────────────────────────────

    fun setGamepadButton(buttonIndex: Int, pressed: Boolean) {
        if (buttonIndex !in 0..13) return
        val bit = 1 shl buttonIndex
        gpButtons = if (pressed) gpButtons or bit else gpButtons and bit.inv()
        sendGamepadReportInternal()
    }

    fun setGamepadDpad(up: Boolean, down: Boolean, left: Boolean, right: Boolean) {
        gpHat = when {
            up && right -> 1
            right && down -> 3
            down && left -> 5
            left && up -> 7
            up -> 0
            right -> 2
            down -> 4
            left -> 6
            else -> 8 // centered
        }
        sendGamepadReportInternal()
    }

    private fun floatToAxisByte(value: Float): Byte {
        // Maps -1.0..1.0 to 0..255 with 0.0 -> 128
        val mapped = ((value.coerceIn(-1f, 1f) + 1f) * 127.5f).toInt().coerceIn(0, 255)
        return mapped.toByte()
    }

    fun setGamepadLeftStick(x: Float, y: Float) {
        gpLx = floatToAxisByte(x)
        gpLy = floatToAxisByte(-y)
        sendGamepadReportInternal()
    }

    fun setGamepadRightStick(x: Float, y: Float) {
        gpRx = floatToAxisByte(x)
        gpRy = floatToAxisByte(-y)
        sendGamepadReportInternal()
    }

    fun setGamepadLeftTrigger(value: Float) {
        val clamped = value.coerceIn(0f, 1f)
        gpLt = (clamped * 255f).toInt().coerceIn(0, 255).toByte()
        val bit = 1 shl 6 // L2 button bit
        gpButtons = if (clamped > 0.25f) gpButtons or bit else gpButtons and bit.inv()
        sendGamepadReportInternal()
    }

    fun setGamepadRightTrigger(value: Float) {
        val clamped = value.coerceIn(0f, 1f)
        gpRt = (clamped * 255f).toInt().coerceIn(0, 255).toByte()
        val bit = 1 shl 7 // R2 button bit
        gpButtons = if (clamped > 0.25f) gpButtons or bit else gpButtons and bit.inv()
        sendGamepadReportInternal()
    }

    fun resetGamepadState(send: Boolean = true) {
        gpButtons = 0
        gpHat = 8
        gpLx = AXIS_CENTER
        gpLy = AXIS_CENTER
        gpRx = AXIS_CENTER
        gpRy = AXIS_CENTER
        gpLt = 0
        gpRt = 0
        if (send) sendGamepadReportInternal()
    }

    private fun buildGamepadReportBytes(): ByteArray {
        val byte0 = (gpButtons and 0xFF).toByte()
        val byte1 = ((gpButtons ushr 8) and 0x3F).toByte()
        val byte2 = (gpHat and 0x0F).toByte()
        return byteArrayOf(byte0, byte1, byte2, gpLx, gpLy, gpRx, gpRy, gpLt, gpRt)
    }

    private fun sendGamepadReportInternal() {
        if (_profileMode.value != HidProfileMode.GAMEPAD) return
        val dev = _connectedDevice.value ?: return
        val hid = hidDevice ?: return
        val ok = hid.sendReport(dev, HidDescriptors.GAMEPAD_REPORT_ID, buildGamepadReportBytes())
        if (ok) _sentCount.value += 1 else _errorCount.value += 1
        _lastEventText.value = "Gamepad btn=0x${gpButtons.toString(16)} hat=$gpHat L=(${gpLx.toInt() and 0xFF},${gpLy.toInt() and 0xFF}) (${if (ok) "OK" else "ERR"})"
    }

    fun emergencyReleaseAll() {
        mouseButtons = 0
        activeKeys.clear()
        activeModifiers = 0
        resetGamepadState(send = _profileMode.value == HidProfileMode.GAMEPAD)
        if (_profileMode.value == HidProfileMode.COMBO) {
            sendMouseReportInternal(0, 0, 0)
            sendKeyboardState()
        }
        _lastEventText.value = "Emergency Release All"
    }

    // ── Keyboard Reports (Combo Mode) ─────────────────────────────────────

    private val keyboardLock = Any()

    fun setModifier(modifierBit: Byte, pressed: Boolean) {
        val changed = synchronized(keyboardLock) {
            val next = if (pressed) {
                (activeModifiers.toInt() or modifierBit.toInt()).toByte()
            } else {
                (activeModifiers.toInt() and modifierBit.toInt().inv()).toByte()
            }
            if (next == activeModifiers) {
                false
            } else {
                activeModifiers = next
                true
            }
        }
        if (changed) sendKeyboardState()
    }

    fun setKey(keyCode: Byte, pressed: Boolean) {
        val changed = synchronized(keyboardLock) {
            if (pressed) {
                if (activeKeys.contains(keyCode) || activeKeys.size >= 6) {
                    false
                } else {
                    activeKeys.add(keyCode)
                    true
                }
            } else {
                activeKeys.remove(keyCode)
            }
        }
        if (changed) sendKeyboardState()
    }

    /**
     * Atomically applies a full keyboard snapshot (modifier bitmask + up to 6 active keycodes)
     * and dispatches the 8-byte HID report on the background Bluetooth executor.
     */
    fun sendKeyboardSnapshot(modifiers: Byte, keys: List<Byte>) {
        synchronized(keyboardLock) {
            activeModifiers = modifiers
            activeKeys.clear()
            keys.take(6).forEach { activeKeys.add(it) }
        }
        sendKeyboardState()
    }

    fun sendKeyTap(keyCode: Byte, modifier: Byte = HidKeycodes.MOD_NONE) {
        if (_profileMode.value != HidProfileMode.COMBO) return
        val dev = _connectedDevice.value ?: return
        val hid = hidDevice ?: return

        val baseMod = synchronized(keyboardLock) { activeModifiers }
        val combinedMod = (baseMod.toInt() or modifier.toInt()).toByte()
        val downReport = byteArrayOf(combinedMod, 0x00, keyCode, 0x00, 0x00, 0x00, 0x00, 0x00)
        val upReport = byteArrayOf(baseMod, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00)

        executor.execute {
            val okDown = hid.sendReport(dev, HidDescriptors.KEYBOARD_REPORT_ID, downReport)
            val okUp = hid.sendReport(dev, HidDescriptors.KEYBOARD_REPORT_ID, upReport)
            if (okDown && okUp) _sentCount.value += 2 else _errorCount.value += 1
            _lastEventText.value = "KeyTap 0x${(keyCode.toInt() and 0xFF).toString(16)} mod=0x${(combinedMod.toInt() and 0xFF).toString(16)}"
        }
    }

    suspend fun typeText(text: String) {
        for (ch in text) {
            val mapping = HidKeycodes.charToHid(ch) ?: continue
            sendKeyTap(mapping.second, mapping.first)
            delay(18L)
        }
    }

    fun releaseAllKeys() {
        synchronized(keyboardLock) {
            activeKeys.clear()
            activeModifiers = 0
        }
        sendKeyboardState()
    }

    private fun sendKeyboardState() {
        if (_profileMode.value != HidProfileMode.COMBO) return
        val dev = _connectedDevice.value ?: return
        val hid = hidDevice ?: return

        val report = ByteArray(8)
        val snapshotKeys: List<Byte>
        val modSnapshot: Byte
        synchronized(keyboardLock) {
            modSnapshot = activeModifiers
            snapshotKeys = activeKeys.take(6)
        }
        report[0] = modSnapshot
        report[1] = 0x00
        snapshotKeys.forEachIndexed { index, code ->
            report[2 + index] = code
        }

        executor.execute {
            val ok = hid.sendReport(dev, HidDescriptors.KEYBOARD_REPORT_ID, report)
            if (ok) _sentCount.value += 1 else _errorCount.value += 1
            _lastEventText.value = "KB mod=0x${(modSnapshot.toInt() and 0xFF).toString(16)} keys=${snapshotKeys.size} (${if (ok) "OK" else "ERR"})"
        }
    }

    fun cleanup() {
        try {
            cancelConnectTimeout()
            tapScheduler.shutdownNow()
            releaseAllKeys()
            resetGamepadState(send = false)
            hidDevice?.unregisterApp()
            bluetoothAdapter?.closeProfileProxy(BluetoothProfile.HID_DEVICE, hidDevice)
        } catch (_: Exception) {
        }
    }
}
