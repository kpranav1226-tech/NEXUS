package com.novapad.bthid.features.airmouse.domain

import android.bluetooth.BluetoothDevice
import android.content.Context
import android.view.Surface
import com.novapad.bthid.bluetooth.BluetoothHidController
import com.novapad.bthid.bluetooth.HidConnectionState
import com.novapad.bthid.bluetooth.HidKeycodes
import com.novapad.bthid.bluetooth.HidProfileMode
import com.novapad.bthid.bluetooth.MouseInputSource
import com.novapad.bthid.features.airmouse.data.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * Core Air Mouse processing engine.
 * Coordinates sensors, calibration, filtering, cursor mapping, and shared Bluetooth HID mouse reports.
 */
class AirMouseEngine(
    context: Context,
    private val hidController: BluetoothHidController,
    val settingsRepo: AirMouseSettingsRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val sensorManager = MotionSensorManager(context.applicationContext)
    private val mapper = CursorMovementMapper()
    private val tiltDetector = TiltClickGestureDetector()
    private val volumeController = VolumeButtonMouseController()
    private val companionClient = HostCompanionClient()
    val calibrationManager = MotionCalibrationManager(settingsRepo)

    private val _companionStatus = MutableStateFlow<CompanionStatus>(CompanionStatus.Unconfigured)
    val companionStatus: StateFlow<CompanionStatus> = _companionStatus.asStateFlow()

    private val _recenterStatus = MutableStateFlow<String?>(null)
    val recenterStatus: StateFlow<String?> = _recenterStatus.asStateFlow()

    private val _precisionActive = MutableStateFlow(false)
    val precisionActive: StateFlow<Boolean> = _precisionActive.asStateFlow()

    private val _dragLockActive = MutableStateFlow(false)
    val dragLockActive: StateFlow<Boolean> = _dragLockActive.asStateFlow()

    private val _dragLockRemainingSec = MutableStateFlow(0)
    val dragLockRemainingSec: StateFlow<Int> = _dragLockRemainingSec.asStateFlow()

    private val _lastConnectedDevice = MutableStateFlow<BluetoothDevice?>(null)
    val lastConnectedDevice: StateFlow<BluetoothDevice?> = _lastConnectedDevice.asStateFlow()

    private val _connectionLost = MutableStateFlow(false)
    val connectionLost: StateFlow<Boolean> = _connectionLost.asStateFlow()

    private var dragLockJob: Job? = null

    private val _tiltClickEvents = MutableSharedFlow<TiltClickAction>(extraBufferCapacity = 8)
    val tiltClickEvents: SharedFlow<TiltClickAction> = _tiltClickEvents.asSharedFlow()

    private val _settings = MutableStateFlow(AirMouseSettingsData())
    val settings: StateFlow<AirMouseSettingsData> = _settings.asStateFlow()

    private val _tiltCal = MutableStateFlow(TiltCalibrationData())
    val tiltCalibration: StateFlow<TiltCalibrationData> = _tiltCal.asStateFlow()

    private val _gyroCal = MutableStateFlow(GyroCalibrationData())
    val gyroCalibration: StateFlow<GyroCalibrationData> = _gyroCal.asStateFlow()

    private val _runState = MutableStateFlow(AirMouseRunState.STOPPED)
    val runState: StateFlow<AirMouseRunState> = _runState.asStateFlow()

    private val _activeMode = MutableStateFlow(AirMouseMode.GYRO)
    val activeMode: StateFlow<AirMouseMode> = _activeMode.asStateFlow()

    private val _diagnostics = MutableStateFlow(
        AirMouseDiagnosticSnapshot(availability = sensorManager.availability)
    )
    val diagnostics: StateFlow<AirMouseDiagnosticSnapshot> = _diagnostics.asStateFlow()

    @Volatile private var displayRotation: Int = Surface.ROTATION_0
    @Volatile private var sessionNeutralQuat: Quaternion? = null
    @Volatile private var latestQuat: Quaternion? = null
    @Volatile private var latestGyro: Triple<Float, Float, Float>? = null

    private var smoothX = 0f
    private var smoothY = 0f
    private var lastGyroTsNs = 0L
    private var lastTiltTsNs = 0L
    private var dynamicGyroBiasX = 0f
    private var dynamicGyroBiasY = 0f
    private var dynamicGyroBiasZ = 0f
    private var isCalibratingMode = false
    @Volatile private var suppressCursorForTilt = false
    @Volatile private var lastMovementTimeMs = 0L

    init {
        scope.launch {
            settingsRepo.settingsFlow.collect { s ->
                _settings.value = s
                if (_runState.value == AirMouseRunState.STOPPED) {
                    _activeMode.value = s.defaultMode
                }
            }
        }
        scope.launch {
            settingsRepo.tiltCalibrationFlow.collect { tc ->
                _tiltCal.value = tc
                updateDiag { it.copy(tiltCalibrated = tc.isCalibrated) }
            }
        }
        scope.launch {
            settingsRepo.gyroCalibrationFlow.collect { gc ->
                _gyroCal.value = gc
                dynamicGyroBiasX = gc.biasX
                dynamicGyroBiasY = gc.biasY
                dynamicGyroBiasZ = gc.biasZ
                updateDiag { it.copy(gyroCalibrated = gc.isCalibrated) }
            }
        }
        scope.launch {
            hidController.connectedDevice.collect { dev ->
                if (dev != null) {
                    _lastConnectedDevice.value = dev
                    _connectionLost.value = false
                }
            }
        }
        scope.launch {
            hidController.connectionState.collect { connState ->
                if (connState != HidConnectionState.CONNECTED) {
                    if (_lastConnectedDevice.value != null && connState == HidConnectionState.READY) {
                        _connectionLost.value = true
                    }
                    releaseDragLock()
                    if (_settings.value.autoStopOnDisconnect && _runState.value != AirMouseRunState.STOPPED) {
                        stop()
                    }
                } else {
                    _connectionLost.value = false
                }
            }
        }
    }

    fun updateDisplayRotation(rotation: Int) {
        displayRotation = rotation
    }

    fun setMode(mode: AirMouseMode) {
        _activeMode.value = mode
        mapper.reset()
        smoothX = 0f
        smoothY = 0f
        lastGyroTsNs = 0L
        lastTiltTsNs = 0L
        updateDiag { it.copy(activeMode = mode) }
    }

    fun start() {
        val cfg = _settings.value
        if (!cfg.airMouseEnabled || !sensorManager.availability.anyMotionSensor) return

        hidController.setProfileMode(HidProfileMode.COMBO)
        hidController.acquireMouseSource(MouseInputSource.AIR_MOUSE)

        mapper.reset()
        tiltDetector.reset()
        suppressCursorForTilt = false
        lastMovementTimeMs = System.currentTimeMillis()
        smoothX = 0f
        smoothY = 0f
        lastGyroTsNs = 0L
        lastTiltTsNs = 0L

        if (cfg.autoRecenterOnStart) {
            sessionNeutralQuat = latestQuat
        }

        val delayUs = if (cfg.batterySavingMode) {
            SamplingRatePreset.BATTERY_SAVER.delayUs
        } else {
            cfg.samplingRate.delayUs
        }

        _runState.value = AirMouseRunState.RUNNING
        registerSensors(delayUs)
        updateDiag { it.copy(runState = AirMouseRunState.RUNNING) }
    }

    fun pause() {
        if (_runState.value != AirMouseRunState.RUNNING) return
        _runState.value = AirMouseRunState.PAUSED
        mapper.reset()
        smoothX = 0f
        smoothY = 0f
        hidController.releaseMouseButtons()
        updateDiag { it.copy(runState = AirMouseRunState.PAUSED, lastReportDx = 0, lastReportDy = 0) }
    }

    fun resume() {
        if (_runState.value != AirMouseRunState.PAUSED) return
        mapper.reset()
        lastGyroTsNs = 0L
        lastTiltTsNs = 0L
        _runState.value = AirMouseRunState.RUNNING
        updateDiag { it.copy(runState = AirMouseRunState.RUNNING) }
    }

    fun stop() {
        sensorManager.stop()
        mapper.reset()
        tiltDetector.reset()
        releaseVolumeButtons()
        releaseDragLock()
        suppressCursorForTilt = false
        smoothX = 0f
        smoothY = 0f
        lastGyroTsNs = 0L
        lastTiltTsNs = 0L
        _runState.value = AirMouseRunState.STOPPED
        hidController.releaseMouseSource(MouseInputSource.AIR_MOUSE)
        updateDiag {
            it.copy(
                runState = AirMouseRunState.STOPPED,
                filteredDeltaX = 0f,
                filteredDeltaY = 0f,
                lastReportDx = 0,
                lastReportDy = 0,
                isStationary = true,
                tiltGestureState = TiltGestureState.NEUTRAL
            )
        }
    }

    fun recalibratePhonePosition() {
        sessionNeutralQuat = latestQuat
        mapper.reset()
        tiltDetector.reset()
        suppressCursorForTilt = false
        smoothX = 0f
        smoothY = 0f
    }

    fun recenter() = recalibratePhonePosition()

    fun refreshCompanionStatus() {
        val cfg = _settings.value
        scope.launch {
            _companionStatus.value = companionClient.checkStatus(
                cfg.companionHost,
                cfg.companionPort,
                cfg.companionToken
            )
        }
    }

    /**
     * Moves the connected computer's actual cursor to display center via the authenticated
     * NEXUS Host Companion, pausing motion & clearing pending deltas to prevent cursor jumps.
     */
    suspend fun recenterComputerCursor(): RecenterResult {
        val cfg = _settings.value
        val wasRunning = _runState.value == AirMouseRunState.RUNNING
        if (wasRunning) {
            pause()
        } else {
            mapper.reset()
            smoothX = 0f
            smoothY = 0f
            hidController.releaseMouseButtons()
        }

        val result = companionClient.recenterCursor(
            cfg.companionHost,
            cfg.companionPort,
            cfg.companionToken
        )

        when (result) {
            is RecenterResult.Success -> {
                _companionStatus.value = CompanionStatus.Connected(result.host, result.width, result.height)
                _recenterStatus.value = "Cursor centered at (${result.x}, ${result.y}) on ${result.host}"
            }
            is RecenterResult.Failure -> {
                if (cfg.companionHost.isBlank()) {
                    _companionStatus.value = CompanionStatus.Unconfigured
                } else {
                    _companionStatus.value = CompanionStatus.Unavailable(result.reason)
                }
                _recenterStatus.value = result.reason
            }
        }

        mapper.reset()
        smoothX = 0f
        smoothY = 0f
        lastGyroTsNs = 0L
        lastTiltTsNs = 0L

        if (wasRunning) {
            resume()
        }
        return result
    }

    fun testTiltClickAction(action: TiltClickAction) {
        triggerClickAction(action)
    }

    fun resetCalibration() {
        sessionNeutralQuat = null
        scope.launch {
            settingsRepo.saveTiltCalibration(TiltCalibrationData())
            settingsRepo.saveGyroCalibration(GyroCalibrationData())
        }
    }

    private fun triggerClickAction(action: TiltClickAction) {
        val btn = action.mouseButtonIndex ?: return
        hidController.setProfileMode(HidProfileMode.COMBO)
        hidController.acquireMouseSource(MouseInputSource.AIR_MOUSE)
        scope.launch {
            hidController.setMouseButton(btn, true)
            delay(45L)
            hidController.setMouseButton(btn, false)
        }
        _tiltClickEvents.tryEmit(action)
        updateDiag { it.copy(lastTiltClickLabel = action.label) }
    }

    fun setMouseButton(buttonIndex: Int, pressed: Boolean) {
        hidController.setProfileMode(HidProfileMode.COMBO)
        hidController.acquireMouseSource(MouseInputSource.AIR_MOUSE)
        hidController.setMouseButton(buttonIndex, pressed)
    }

    fun setPrecisionActive(active: Boolean) {
        _precisionActive.value = active
    }

    fun togglePrecision() {
        _precisionActive.value = !_precisionActive.value
    }

    fun toggleDragLock() {
        if (_dragLockActive.value) {
            releaseDragLock()
        } else {
            hidController.setProfileMode(HidProfileMode.COMBO)
            hidController.acquireMouseSource(MouseInputSource.AIR_MOUSE)
            hidController.setMouseButton(0, true)
            _dragLockActive.value = true
            val timeoutSec = _settings.value.dragLockTimeoutSec.coerceIn(5, 60)
            _dragLockRemainingSec.value = timeoutSec
            dragLockJob?.cancel()
            dragLockJob = scope.launch {
                for (sec in timeoutSec downTo 1) {
                    _dragLockRemainingSec.value = sec
                    delay(1000L)
                }
                releaseDragLock()
            }
        }
    }

    fun releaseDragLock() {
        dragLockJob?.cancel()
        dragLockJob = null
        if (_dragLockActive.value) {
            _dragLockActive.value = false
            _dragLockRemainingSec.value = 0
            hidController.setMouseButton(0, false)
        }
    }

    fun sendScroll(rawSteps: Int) {
        if (rawSteps == 0) return
        val cfg = _settings.value
        val dir = if (cfg.naturalScrolling) 1 else -1
        val scaled = (rawSteps * dir * cfg.scrollSensitivity).toInt().let {
            if (it == 0) (if (rawSteps * dir > 0) 1 else -1) else it
        }
        hidController.setProfileMode(HidProfileMode.COMBO)
        hidController.acquireMouseSource(MouseInputSource.AIR_MOUSE)
        hidController.moveMouse(0, 0, scaled.coerceIn(-20, 20))
    }

    fun sendPresentationKey(keyCode: Byte, modifier: Byte = HidKeycodes.MOD_NONE) {
        hidController.setProfileMode(HidProfileMode.COMBO)
        hidController.sendKeyTap(keyCode, modifier)
    }

    fun reconnectLastDevice(): Boolean {
        val dev = _lastConnectedDevice.value ?: hidController.bondedDevices.value.firstOrNull()?.device
        hidController.initialize()
        if (dev != null) {
            hidController.connect(dev)
            return true
        }
        return false
    }

    fun applyProfile(profile: AirMouseProfileId) {
        scope.launch {
            settingsRepo.updateSettings { cur ->
                when (profile) {
                    AirMouseProfileId.PRODUCTIVITY -> cur.copy(
                        activeProfile = profile,
                        dpi = 1200,
                        smoothingStrength = 0.45f,
                        motionStabilization = 0.35f,
                        smartAccelerationEnabled = true,
                        cursorAcceleration = 0.35f,
                        samplingRate = SamplingRatePreset.BALANCED,
                        presentationModeEnabled = false
                    )
                    AirMouseProfileId.PRECISION -> cur.copy(
                        activeProfile = profile,
                        dpi = 750,
                        smoothingStrength = 0.55f,
                        motionStabilization = 0.60f,
                        smartAccelerationEnabled = false,
                        cursorAcceleration = 0.15f,
                        samplingRate = SamplingRatePreset.BALANCED,
                        presentationModeEnabled = false
                    )
                    AirMouseProfileId.GAMING -> cur.copy(
                        activeProfile = profile,
                        dpi = 2000,
                        smoothingStrength = 0.20f,
                        motionStabilization = 0.15f,
                        smartAccelerationEnabled = true,
                        cursorAcceleration = 0.55f,
                        samplingRate = SamplingRatePreset.GAMING,
                        presentationModeEnabled = false
                    )
                    AirMouseProfileId.PRESENTATION -> cur.copy(
                        activeProfile = profile,
                        dpi = 1000,
                        smoothingStrength = 0.50f,
                        motionStabilization = 0.45f,
                        smartAccelerationEnabled = true,
                        presentationModeEnabled = true,
                        volumeButtonsEnabled = true,
                        restoreNormalVolume = false,
                        volumeUpAction = VolumeButtonAction.NEXT_SLIDE,
                        volumeDownAction = VolumeButtonAction.PREV_SLIDE
                    )
                    AirMouseProfileId.CUSTOM -> cur.copy(activeProfile = profile)
                }
            }
        }
    }

    fun releaseVolumeButtons() {
        val outs = volumeController.releaseAll()
        if (outs.isNotEmpty()) {
            hidController.releaseMouseButtons()
        }
    }

    fun handleVolumeKeyEvent(
        isVolumeUp: Boolean,
        isActionDown: Boolean,
        repeatCount: Int,
        isCanceled: Boolean,
        isAirMouseScreenOpen: Boolean
    ): Boolean {
        val key = if (isVolumeUp) {
            VolumeButtonMouseController.PhysicalKey.VOLUME_UP
        } else {
            VolumeButtonMouseController.PhysicalKey.VOLUME_DOWN
        }
        val act = if (isActionDown) {
            VolumeButtonMouseController.KeyActionType.DOWN
        } else {
            VolumeButtonMouseController.KeyActionType.UP
        }
        val (consumed, outputs) = volumeController.handleKeyEvent(
            key = key,
            action = act,
            repeatCount = repeatCount,
            isCanceled = isCanceled,
            isAirMouseActive = isAirMouseScreenOpen,
            settings = _settings.value
        )
        outputs.forEach { out ->
            when (out) {
                is VolumeButtonMouseController.Output.MouseButton -> {
                    hidController.setProfileMode(HidProfileMode.COMBO)
                    hidController.acquireMouseSource(MouseInputSource.AIR_MOUSE)
                    hidController.setMouseButton(out.buttonIndex, out.pressed)
                }
                is VolumeButtonMouseController.Output.ClickTap -> {
                    hidController.setProfileMode(HidProfileMode.COMBO)
                    hidController.acquireMouseSource(MouseInputSource.AIR_MOUSE)
                    scope.launch {
                        hidController.setMouseButton(out.buttonIndex, true)
                        delay(35L)
                        hidController.setMouseButton(out.buttonIndex, false)
                    }
                    _volumeClickEvents.tryEmit(out.buttonIndex)
                }
                is VolumeButtonMouseController.Output.SpecialAction -> {
                    when (out.action) {
                        VolumeButtonAction.SCROLL_UP -> sendScroll(-2)
                        VolumeButtonAction.SCROLL_DOWN -> sendScroll(2)
                        VolumeButtonAction.NEXT_SLIDE -> sendPresentationKey(HidKeycodes.KEY_RIGHT)
                        VolumeButtonAction.PREV_SLIDE -> sendPresentationKey(HidKeycodes.KEY_LEFT)
                        else -> Unit
                    }
                }
            }
        }
        return consumed
    }

    private val _volumeClickEvents = MutableSharedFlow<Int>(extraBufferCapacity = 8)
    val volumeClickEvents: SharedFlow<Int> = _volumeClickEvents.asSharedFlow()

    fun releaseAllButtons() {
        hidController.releaseMouseButtons()
    }

    fun startCalibrationSession(forTilt: Boolean = true, forGyro: Boolean = true) {
        isCalibratingMode = true
        calibrationManager.beginCalibration(forTilt, forGyro)
        if (_runState.value == AirMouseRunState.STOPPED) {
            registerSensors(SamplingRatePreset.BALANCED.delayUs)
        }
    }

    fun stopCalibrationSession() {
        isCalibratingMode = false
        calibrationManager.cancel()
        if (_runState.value == AirMouseRunState.STOPPED) {
            sensorManager.stop()
        }
    }

    private fun registerSensors(delayUs: Int) {
        sensorManager.start(delayUs, object : MotionSensorManager.Listener {
            override fun onRotationQuaternion(q: Quaternion, timestampNs: Long, accuracy: Int) {
                latestQuat = q
                if (isCalibratingMode) {
                    handleCalibrationSample(q, latestGyro)
                }
                val activeNeutral = sessionNeutralQuat ?: _tiltCal.value.neutralQuaternion
                val qRel = MotionFilter.relativeRotation(q, activeNeutral)
                val (rollDeg, pitchDeg) = MotionFilter.extractRollPitchDegrees(qRel)

                if (_runState.value == AirMouseRunState.RUNNING) {
                    val cfg = _settings.value
                    val gestureRes = tiltDetector.update(
                        rollDeg = rollDeg,
                        nowMs = System.currentTimeMillis(),
                        enabled = cfg.tiltClickEnabled,
                        leftThresholdDeg = cfg.leftTiltThresholdDeg,
                        rightThresholdDeg = cfg.rightTiltThresholdDeg,
                        neutralRearmDeg = cfg.neutralRearmDeg,
                        holdDurationMs = cfg.tiltHoldDurationMs
                    )
                    suppressCursorForTilt = gestureRes.suppressCursor
                    if (gestureRes.triggeredSide == TiltClickGestureDetector.TiltSide.LEFT) {
                        triggerClickAction(cfg.leftTiltAction)
                    } else if (gestureRes.triggeredSide == TiltClickGestureDetector.TiltSide.RIGHT) {
                        triggerClickAction(cfg.rightTiltAction)
                    }
                    updateDiag {
                        it.copy(
                            rollDeg = rollDeg,
                            pitchDeg = pitchDeg,
                            tiltGestureState = gestureRes.state
                        )
                    }
                } else {
                    updateDiag { it.copy(rollDeg = rollDeg, pitchDeg = pitchDeg) }
                }

                if (_runState.value != AirMouseRunState.RUNNING) return
                if (!sensorManager.availability.hasGyroscope) {
                    processTiltQuaternion(q, timestampNs, accuracy)
                }
            }

            override fun onGyroscope(wx: Float, wy: Float, wz: Float, timestampNs: Long, accuracy: Int) {
                latestGyro = Triple(wx, wy, wz)
                if (isCalibratingMode) {
                    handleCalibrationSample(latestQuat, latestGyro)
                }
                if (_runState.value != AirMouseRunState.RUNNING) return
                processGyroscope(wx, wy, wz, timestampNs, accuracy)
            }

            override fun onGravityOrAccel(gx: Float, gy: Float, gz: Float, timestampNs: Long, accuracy: Int) {
                // Fallback for devices lacking rotation vector
                val pitch = atan2(gy, hypot(gx, gz))
                val roll = atan2(-gx, gz)
                val fallbackQuat = MotionFilter.normalizeQuaternion(
                    Quaternion(1f, pitch * 0.5f, roll * 0.5f, 0f)
                )
                onRotationQuaternion(fallbackQuat, timestampNs, accuracy)
            }

            override fun onAccuracyUpdated(accuracy: Int) {
                updateDiag { it.copy(sensorAccuracy = accuracy) }
            }
        })
    }

    private fun handleCalibrationSample(quat: Quaternion?, gyro: Triple<Float, Float, Float>?) {
        val result = calibrationManager.onSample(quat, gyro) ?: return
        isCalibratingMode = false
        val (tiltCal, gyroCal) = result
        if (tiltCal != null) sessionNeutralQuat = tiltCal.neutralQuaternion
        scope.launch {
            calibrationManager.persistCalibration(tiltCal, gyroCal)
            if (_runState.value == AirMouseRunState.STOPPED) {
                sensorManager.stop()
            }
        }
    }

    private fun processTiltQuaternion(q: Quaternion, timestampNs: Long, accuracy: Int) {
        val neutral = sessionNeutralQuat ?: _tiltCal.value.neutralQuaternion.also {
            if (!_tiltCal.value.isCalibrated && sessionNeutralQuat == null) {
                sessionNeutralQuat = q
            }
        }
        val activeNeutral = sessionNeutralQuat ?: neutral
        val dt = if (lastTiltTsNs == 0L) 0.016f else ((timestampNs - lastTiltTsNs) * 1e-9f).coerceIn(0.004f, 0.05f)
        lastTiltTsNs = timestampNs

        val qRel = MotionFilter.relativeRotation(q, activeNeutral)
        val (rawHoriz, rawVert) = MotionFilter.extractRelativeTilt(qRel)
        val (rotX, rotY) = MotionFilter.remapForDisplayRotation(rawHoriz, rawVert, displayRotation)

        val cfg = _settings.value
        val (dzX, dzY) = MotionFilter.applyDeadZone(rotX, rotY, cfg.deadZone * 1.4f)

        val dirTilt = if (cfg.reverseTiltDirection) -1f else 1f
        val dirX = if (cfg.invertX) -1f else 1f
        val dirY = if (cfg.invertY) -1f else 1f

        val dpiScale = MotionFilter.dpiMultiplier(cfg.dpi)
        val precScale = if (_precisionActive.value) cfg.precisionModeScale else 1.0f
        val accel = if (cfg.smartAccelerationEnabled) cfg.cursorAcceleration else 0f
        val baseScale = 68f * dpiScale * precScale * cfg.overallSensitivity * cfg.tiltSensitivity * cfg.motionResponse * dt * 60f
        val targetX = if (suppressCursorForTilt) 0f else MotionFilter.applySensitivityAndAcceleration(dzX * dirTilt * dirX, baseScale * cfg.horizontalSensitivity, accel)
        val targetY = MotionFilter.applySensitivityAndAcceleration(dzY * dirTilt * dirY, baseScale * cfg.verticalSensitivity, accel)

        val lpX = MotionFilter.lowPass(smoothX, targetX, cfg.smoothingStrength)
        val lpY = MotionFilter.lowPass(smoothY, targetY, cfg.smoothingStrength)
        smoothX = MotionFilter.stabilizeMotion(smoothX, lpX, cfg.motionStabilization)
        smoothY = MotionFilter.stabilizeMotion(smoothY, lpY, cfg.motionStabilization)

        emitCursorReports(
            rawTriple = Triple(rawHoriz, rawVert, 0f),
            timestampNs = timestampNs,
            accuracy = accuracy,
            stationary = (dzX == 0f && dzY == 0f)
        )
    }

    private fun processGyroscope(wx: Float, wy: Float, wz: Float, timestampNs: Long, accuracy: Int) {
        val dt = if (lastGyroTsNs == 0L) {
            lastGyroTsNs = timestampNs
            return
        } else {
            ((timestampNs - lastGyroTsNs) * 1e-9f).coerceIn(0.001f, 0.05f)
        }
        lastGyroTsNs = timestampNs

        val cfg = _settings.value
        var cx = wx - dynamicGyroBiasX
        var cy = wy - dynamicGyroBiasY
        var cz = wz - dynamicGyroBiasZ

        // Drift suppression: gently adapt bias when phone is stationary
        val mag = hypot(hypot(cx, cy), cz)
        if (cfg.driftSuppression && mag < 0.045f) {
            dynamicGyroBiasX = dynamicGyroBiasX * 0.96f + wx * 0.04f
            dynamicGyroBiasY = dynamicGyroBiasY * 0.96f + wy * 0.04f
            dynamicGyroBiasZ = dynamicGyroBiasZ * 0.96f + wz * 0.04f
            cx = 0f; cy = 0f; cz = 0f
        }

        // Standard handheld air-mouse mapping:
        // Rotate left/right (yaw around Z/Y) -> X, Rotate up/down (pitch around X) -> Y
        val rawHoriz = -cz
        val rawVert = -cx
        val (rotX, rotY) = MotionFilter.remapForDisplayRotation(rawHoriz, rawVert, displayRotation)
        val (dzX, dzY) = MotionFilter.applyDeadZone(rotX, rotY, cfg.deadZone * 0.65f)

        val dirGyro = if (cfg.reverseGyroDirection) -1f else 1f
        val dirX = if (cfg.invertX) -1f else 1f
        val dirY = if (cfg.invertY) -1f else 1f

        val dpiScale = MotionFilter.dpiMultiplier(cfg.dpi)
        val precScale = if (_precisionActive.value) cfg.precisionModeScale else 1.0f
        val accel = if (cfg.smartAccelerationEnabled) cfg.cursorAcceleration else 0f
        val baseScale = 520f * dpiScale * precScale * cfg.overallSensitivity * cfg.gyroSensitivity * cfg.motionResponse * dt
        val targetX = if (suppressCursorForTilt) 0f else MotionFilter.applySensitivityAndAcceleration(dzX * dirGyro * dirX, baseScale * cfg.horizontalSensitivity, accel)
        val targetY = MotionFilter.applySensitivityAndAcceleration(dzY * dirGyro * dirY, baseScale * cfg.verticalSensitivity, accel)

        val lpX = MotionFilter.lowPass(smoothX, targetX, cfg.smoothingStrength * 0.75f)
        val lpY = MotionFilter.lowPass(smoothY, targetY, cfg.smoothingStrength * 0.75f)
        smoothX = MotionFilter.stabilizeMotion(smoothX, lpX, cfg.motionStabilization)
        smoothY = MotionFilter.stabilizeMotion(smoothY, lpY, cfg.motionStabilization)

        emitCursorReports(
            rawTriple = Triple(wx, wy, wz),
            timestampNs = timestampNs,
            accuracy = accuracy,
            stationary = (dzX == 0f && dzY == 0f)
        )
    }

    private fun emitCursorReports(
        rawTriple: Triple<Float, Float, Float>,
        timestampNs: Long,
        accuracy: Int,
        stationary: Boolean
    ) {
        if (stationary) {
            val timeoutSec = _settings.value.autoStopInactivitySec
            if (timeoutSec > 0 && lastMovementTimeMs > 0L && (System.currentTimeMillis() - lastMovementTimeMs) >= timeoutSec * 1000L) {
                scope.launch { stop() }
                return
            }
        } else {
            lastMovementTimeMs = System.currentTimeMillis()
        }

        val reports = if (stationary) {
            smoothX = 0f
            smoothY = 0f
            mapper.reset()
            emptyList()
        } else {
            mapper.mapToReports(smoothX, smoothY)
        }

        var lastDx = 0
        var lastDy = 0
        for ((dx, dy) in reports) {
            if (dx != 0 || dy != 0) {
                hidController.moveMouse(dx, dy, 0)
                lastDx = dx
                lastDy = dy
            }
        }

        updateDiag {
            it.copy(
                sensorAccuracy = accuracy,
                sensorEventReceived = true,
                motionProcessed = true,
                rawOrientationOrVelocity = rawTriple,
                filteredDeltaX = smoothX,
                filteredDeltaY = smoothY,
                lastReportDx = lastDx,
                lastReportDy = lastDy,
                eventTimestampNs = timestampNs,
                isStationary = stationary
            )
        }
    }

    private inline fun updateDiag(transform: (AirMouseDiagnosticSnapshot) -> AirMouseDiagnosticSnapshot) {
        _diagnostics.value = transform(_diagnostics.value)
    }

    fun cleanup() {
        stop()
        scope.cancel()
    }
}
