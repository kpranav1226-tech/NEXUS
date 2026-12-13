package com.novapad.bthid.features.airmouse.ui

import android.content.res.Configuration
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.RotateRight
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.novapad.bthid.bluetooth.BluetoothHidController
import com.novapad.bthid.bluetooth.HidConnectionState
import com.novapad.bthid.bluetooth.HidKeycodes
import com.novapad.bthid.features.airmouse.data.*
import com.novapad.bthid.features.airmouse.domain.AirMouseEngine
import com.novapad.bthid.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun AirMouseScreen(
    engine: AirMouseEngine,
    hidController: BluetoothHidController,
    onBack: () -> Unit,
    onOpenTouchMouse: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenCalibration: () -> Unit,
    onOpenDiagnostics: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val runState by engine.runState.collectAsState()
    val activeMode by engine.activeMode.collectAsState()
    val settings by engine.settings.collectAsState()
    val diag by engine.diagnostics.collectAsState()
    val companionStatus by engine.companionStatus.collectAsState()
    val recenterStatus by engine.recenterStatus.collectAsState()
    val connState by hidController.connectionState.collectAsState()
    val connectedDevice by hidController.connectedDevice.collectAsState()
    val hidSupported by hidController.hidSupported.collectAsState()
    val precisionActive by engine.precisionActive.collectAsState()
    val dragLockActive by engine.dragLockActive.collectAsState()
    val dragLockRemSec by engine.dragLockRemainingSec.collectAsState()
    val connectionLost by engine.connectionLost.collectAsState()

    val isLocked = settings.screenLockEnabled
    var statusBanner by remember { mutableStateOf<String?>(null) }

    fun updateSettings(block: (AirMouseSettingsData) -> AirMouseSettingsData) {
        scope.launch { engine.settingsRepo.updateSettings(block) }
    }

    // Haptic + visual confirmation on confirmed Tilt-Click events
    LaunchedEffect(engine) {
        engine.tiltClickEvents.collect { action ->
            if (settings.tiltClickHaptic && settings.hapticEnabled) {
                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            }
            statusBanner = "Tilt Click: ${action.label}"
        }
    }

    LaunchedEffect(engine) {
        engine.volumeClickEvents.collect { btnIdx ->
            if (settings.volumeHapticFeedback && settings.hapticEnabled) {
                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_PRESS)
            }
            val label = when (btnIdx) {
                1 -> "Right Click"
                2 -> "Middle Click"
                else -> "Left Click"
            }
            statusBanner = "Volume Click: $label"
        }
    }

    LaunchedEffect(statusBanner) {
        if (statusBanner != null) {
            delay(1800L)
            statusBanner = null
        }
    }

    LaunchedEffect(settings.companionHost, settings.companionPort, settings.companionToken) {
        engine.refreshCompanionStatus()
    }

    LaunchedEffect(recenterStatus) {
        val msg = recenterStatus
        if (msg != null) {
            statusBanner = msg
        }
    }

    LaunchedEffect(isLandscape, view.display?.rotation) {
        view.display?.rotation?.let { engine.updateDisplayRotation(it) }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                engine.stop()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            engine.stop()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NexusBackground)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // ── A. Connection Header ──────────────────────────────────────────
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (!isLandscape) {
                    IconButton(
                        onClick = { if (!isLocked) onBack() else statusBanner = "Unlock Screen Lock to exit" },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = NexusTextPrimary)
                    }
                }
                Column {
                    Text("NEXUS", color = NexusTextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.5.sp)
                    Text("Gyroscope Air Mouse", color = NexusTextSecondary, fontSize = 11.sp)
                }
            }

            // Connection Status Pill
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(NexusSurface)
                    .border(
                        1.dp,
                        if (connState == HidConnectionState.CONNECTED) NexusPrimary.copy(alpha = 0.55f) else NexusBorder,
                        RoundedCornerShape(20.dp)
                    )
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = if (connState == HidConnectionState.CONNECTED) Icons.Outlined.BluetoothConnected else Icons.Outlined.Bluetooth,
                        contentDescription = null,
                        tint = if (connState == HidConnectionState.CONNECTED) NexusPrimary else NexusTextSecondary,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = when {
                            !hidSupported -> "HID unavailable"
                            connState == HidConnectionState.CONNECTED -> connectedDevice?.name ?: "Connected"
                            connState == HidConnectionState.CONNECTING -> "Connecting..."
                            else -> "Disconnected"
                        },
                        color = if (connState == HidConnectionState.CONNECTED) NexusTextPrimary else NexusTextSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "HID",
                    color = if (connState == HidConnectionState.CONNECTED) NexusBackground else NexusTextSecondary,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (connState == HidConnectionState.CONNECTED) NexusPrimary else NexusCard)
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                )
            }

            if (connState != HidConnectionState.CONNECTED && (connectionLost || hidController.bondedDevices.collectAsState().value.isNotEmpty())) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(NexusPrimary.copy(alpha = 0.2f))
                        .border(1.dp, NexusPrimary, RoundedCornerShape(8.dp))
                        .clickable {
                            if (engine.reconnectLastDevice()) statusBanner = "Reconnecting..."
                        }
                        .padding(horizontal = 7.dp, vertical = 4.dp)
                ) {
                    Text("Reconnect", color = NexusPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { if (!isLocked) onOpenCalibration() else statusBanner = "Unlock Screen Lock first" },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.Outlined.Tune, "Calibration & Test", tint = NexusTextSecondary, modifier = Modifier.size(18.dp))
                }
                IconButton(
                    onClick = { if (!isLocked) onOpenSettings() else statusBanner = "Unlock Screen Lock first" },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.Outlined.Settings, "Air Mouse Settings", tint = NexusPrimary, modifier = Modifier.size(19.dp))
                }
            }
        }

        // Air Mouse Profile Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .alpha(if (isLocked) 0.5f else 1f)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AirMouseProfileId.entries.forEach { prof ->
                val selected = settings.activeProfile == prof
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) NexusPrimary.copy(alpha = 0.2f) else NexusSurface)
                        .border(1.dp, if (selected) NexusPrimary else NexusBorder, RoundedCornerShape(8.dp))
                        .clickable(enabled = !isLocked) { engine.applyProfile(prof) }
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                ) {
                    Text(prof.title, color = if (selected) NexusPrimary else NexusTextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Transient status / Touch Guard banner
        if (statusBanner != null || isLocked) {
            TouchGuardBanner(
                isLocked = isLocked,
                statusText = statusBanner,
                isRunning = runState != AirMouseRunState.STOPPED,
                onEmergencyStop = { engine.stop() },
                onUnlockConfirmed = {
                    updateSettings { it.copy(screenLockEnabled = false) }
                    statusBanner = "Screen Unlocked"
                    if (settings.hapticEnabled) view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                }
            )
        }

        if (isLandscape) {
            // ── Responsive Landscape Layout ───────────────────────────────
            Row(
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Left: Status + Live Phone Indicator
                Column(
                    modifier = Modifier.weight(0.34f).fillMaxHeight().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MotionStatusAndOrientationPanel(
                        runState = runState,
                        dpi = settings.dpi,
                        sensitivity = settings.overallSensitivity,
                        gyroCalibrated = diag.gyroCalibrated || diag.tiltCalibrated,
                        rollDeg = diag.rollDeg,
                        pitchDeg = diag.pitchDeg,
                        screenLockEnabled = isLocked,
                        volumeMappingActive = settings.volumeButtonsEnabled && !settings.restoreNormalVolume,
                        volumeUpLabel = settings.volumeUpAction.label,
                        volumeDownLabel = settings.volumeDownAction.label,
                        onToggleLock = {
                            if (!isLocked) updateSettings { it.copy(screenLockEnabled = true) }
                        },
                        onToggleVolumeMapping = {
                            if (!isLocked) updateSettings { it.copy(restoreNormalVolume = !it.restoreNormalVolume) }
                        }
                    )
                }

                // Centre: Action Row + Manual Clicks
                Column(
                    modifier = Modifier.weight(0.36f).fillMaxHeight(),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    MainActionRow(
                        runState = runState,
                        sensorAvailable = diag.availability.anyMotionSensor,
                        isLocked = isLocked,
                        companionConnected = companionStatus is CompanionStatus.Connected,
                        onRecenterCursor = { scope.launch { engine.recenterComputerCursor() } },
                        onRecalibratePhone = {
                            engine.recalibratePhonePosition()
                            statusBanner = "Phone neutral position recalibrated (cursor unchanged)"
                        },
                        onStart = { engine.start() },
                        onStop = { engine.stop() }
                    )

                    ManualClickRow(
                        enabled = !isLocked,
                        hapticEnabled = settings.hapticEnabled,
                        onButtonChange = { idx, pressed -> engine.setMouseButton(idx, pressed) }
                    )
                }

                // Right: DPI + Tilt-Click Indicators
                Column(
                    modifier = Modifier.weight(0.30f).fillMaxHeight().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DpiControlCard(
                        dpi = settings.dpi,
                        enabled = !isLocked,
                        onDpiChange = { newDpi -> updateSettings { it.copy(dpi = newDpi) } }
                    )
                    VolumeMappingStrip(
                        enabled = settings.volumeButtonsEnabled && !settings.restoreNormalVolume,
                        holdToDrag = settings.volumeHoldToDrag,
                        volUpLabel = settings.volumeUpAction.label,
                        volDownLabel = settings.volumeDownAction.label
                    )
                    ProQuickControlsBar(
                        isLocked = isLocked,
                        precisionActive = precisionActive,
                        dragLockActive = dragLockActive,
                        dragLockRemSec = dragLockRemSec,
                        presentationEnabled = settings.presentationModeEnabled,
                        onTogglePrecision = { engine.togglePrecision() },
                        onToggleDragLock = { engine.toggleDragLock() },
                        onScrollStep = { engine.sendScroll(it) },
                        onTogglePresentation = { updateSettings { it.copy(presentationModeEnabled = !it.presentationModeEnabled) } }
                    )
                    if (settings.presentationModeEnabled) {
                        PresentationControlBar(
                            enabled = !isLocked,
                            onSendKey = { code, mod -> engine.sendPresentationKey(code, mod) }
                        )
                    }
                }
            }
        } else {
            // ── Responsive Portrait Layout ────────────────────────────────
            Column(
                modifier = Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MotionStatusAndOrientationPanel(
                    runState = runState,
                    dpi = settings.dpi,
                    sensitivity = settings.overallSensitivity,
                    gyroCalibrated = diag.gyroCalibrated || diag.tiltCalibrated,
                    rollDeg = diag.rollDeg,
                    pitchDeg = diag.pitchDeg,
                    screenLockEnabled = isLocked,
                    volumeMappingActive = settings.volumeButtonsEnabled && !settings.restoreNormalVolume,
                    volumeUpLabel = settings.volumeUpAction.label,
                    volumeDownLabel = settings.volumeDownAction.label,
                    onToggleLock = {
                        if (!isLocked) updateSettings { it.copy(screenLockEnabled = true) }
                    },
                    onToggleVolumeMapping = {
                        if (!isLocked) updateSettings { it.copy(restoreNormalVolume = !it.restoreNormalVolume) }
                    }
                )

                MainActionRow(
                    runState = runState,
                    sensorAvailable = diag.availability.anyMotionSensor,
                    isLocked = isLocked,
                    companionConnected = companionStatus is CompanionStatus.Connected,
                    onRecenterCursor = { scope.launch { engine.recenterComputerCursor() } },
                    onRecalibratePhone = {
                        engine.recalibratePhonePosition()
                        statusBanner = "Phone neutral position recalibrated (cursor unchanged)"
                    },
                    onStart = { engine.start() },
                    onStop = { engine.stop() }
                )

                ProQuickControlsBar(
                    isLocked = isLocked,
                    precisionActive = precisionActive,
                    dragLockActive = dragLockActive,
                    dragLockRemSec = dragLockRemSec,
                    presentationEnabled = settings.presentationModeEnabled,
                    onTogglePrecision = { engine.togglePrecision() },
                    onToggleDragLock = { engine.toggleDragLock() },
                    onScrollStep = { engine.sendScroll(it) },
                    onTogglePresentation = { updateSettings { it.copy(presentationModeEnabled = !it.presentationModeEnabled) } }
                )

                if (settings.presentationModeEnabled) {
                    PresentationControlBar(
                        enabled = !isLocked,
                        onSendKey = { code, mod -> engine.sendPresentationKey(code, mod) }
                    )
                }

                DpiControlCard(
                    dpi = settings.dpi,
                    enabled = !isLocked,
                    onDpiChange = { newDpi -> updateSettings { it.copy(dpi = newDpi) } }
                )

                VolumeMappingStrip(
                    enabled = settings.volumeButtonsEnabled && !settings.restoreNormalVolume,
                    holdToDrag = settings.volumeHoldToDrag,
                    volUpLabel = settings.volumeUpAction.label,
                    volDownLabel = settings.volumeDownAction.label
                )
            }

            // Bottom: 3 Large Well-Spaced Manual Click Buttons
            ManualClickRow(
                enabled = !isLocked,
                hapticEnabled = settings.hapticEnabled,
                onButtonChange = { idx, pressed -> engine.setMouseButton(idx, pressed) }
            )
        }
    }
}

@Composable
private fun TouchGuardBanner(
    isLocked: Boolean,
    statusText: String?,
    isRunning: Boolean,
    onEmergencyStop: () -> Unit,
    onUnlockConfirmed: () -> Unit
) {
    var holdProgress by remember { mutableFloatStateOf(0f) }
    var isHolding by remember { mutableStateOf(false) }

    LaunchedEffect(isHolding) {
        if (!isHolding) {
            holdProgress = 0f
            return@LaunchedEffect
        }
        val start = System.currentTimeMillis()
        val durationMs = 1200L
        while (isHolding) {
            val elapsed = System.currentTimeMillis() - start
            holdProgress = (elapsed.toFloat() / durationMs).coerceIn(0f, 1f)
            if (elapsed >= durationMs) {
                isHolding = false
                holdProgress = 0f
                onUnlockConfirmed()
                break
            }
            delay(16L)
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (isLocked) NexusWarning.copy(alpha = 0.14f) else NexusPrimary.copy(alpha = 0.14f))
            .border(1.dp, if (isLocked) NexusWarning else NexusPrimary, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isLocked) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            isHolding = true
                            waitForUpOrCancellation()
                            isHolding = false
                        }
                    }
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Outlined.Lock, null, tint = NexusWarning, modifier = Modifier.size(15.dp))
                        Text(
                            text = if (isHolding) "Keep holding to unlock (${(holdProgress * 100).toInt()}%)..." else "Screen Lock ON · Hold here 1.2s to unlock",
                            color = NexusWarning,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (isHolding) {
                        LinearProgressIndicator(
                            progress = { holdProgress },
                            modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                            color = NexusWarning,
                            trackColor = NexusSurface
                        )
                    }
                }
            }

            if (isRunning) {
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(NexusError.copy(alpha = 0.22f))
                        .border(1.dp, NexusError, RoundedCornerShape(8.dp))
                        .clickable { onEmergencyStop() }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text("STOP", color = NexusError, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
        } else if (statusText != null) {
            Text(statusText, color = NexusPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun MotionStatusAndOrientationPanel(
    runState: AirMouseRunState,
    dpi: Int,
    sensitivity: Float,
    gyroCalibrated: Boolean,
    rollDeg: Float,
    pitchDeg: Float,
    screenLockEnabled: Boolean,
    volumeMappingActive: Boolean,
    volumeUpLabel: String,
    volumeDownLabel: String,
    onToggleLock: () -> Unit,
    onToggleVolumeMapping: () -> Unit
) {
    val isRunning = runState == AirMouseRunState.RUNNING
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(NexusSurface)
            .border(1.dp, NexusBorder, RoundedCornerShape(14.dp))
            .padding(10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left: Real status telemetry
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = "Gyro: ${if (isRunning) "Active" else runState.name.lowercase().replaceFirstChar { it.uppercase() }}",
                color = if (isRunning) NexusPrimary else NexusTextSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
            Text("Mode: Gyroscope", color = NexusTextPrimary, fontSize = 11.sp)
            Text("DPI: $dpi (${String.format("%.1f", sensitivity)}x)", color = NexusTextPrimary, fontSize = 11.sp)
            Text(
                text = "Cal: ${if (gyroCalibrated) "Calibrated" else "Default"}",
                color = if (gyroCalibrated) NexusPrimary else NexusWarning,
                fontSize = 10.sp
            )
        }

        // Center: Live Phone Orientation Indicator reflecting actual roll/pitch
        Box(
            modifier = Modifier.size(64.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                drawCircle(
                    color = if (isRunning) NexusPrimary.copy(alpha = 0.25f) else NexusBorder,
                    radius = size.minDimension * 0.45f,
                    style = Stroke(width = 1.5.dp.toPx())
                )
                rotate(degrees = rollDeg.coerceIn(-85f, 85f), pivot = Offset(cx, cy)) {
                    val w = size.width * 0.34f
                    val h = size.height * 0.56f
                    val offsetY = (pitchDeg.coerceIn(-45f, 45f) / 45f) * 6.dp.toPx()
                    drawRoundRect(
                        color = if (isRunning) NexusPrimary else NexusTextSecondary,
                        topLeft = Offset(cx - w / 2f, cy - h / 2f + offsetY),
                        size = Size(w, h),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                        style = Stroke(width = 2.dp.toPx())
                    )
                }
            }
        }

        // Right: Screen Lock & Volume Mapping quick switches
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.End) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (screenLockEnabled) NexusWarning.copy(alpha = 0.2f) else NexusCard)
                    .border(1.dp, if (screenLockEnabled) NexusWarning else NexusBorder, RoundedCornerShape(10.dp))
                    .clickable(enabled = !screenLockEnabled) { onToggleLock() }
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = if (screenLockEnabled) Icons.Outlined.Lock else Icons.Outlined.LockOpen,
                    contentDescription = null,
                    tint = if (screenLockEnabled) NexusWarning else NexusTextSecondary,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = if (screenLockEnabled) "Lock ON" else "Lock OFF",
                    color = if (screenLockEnabled) NexusWarning else NexusTextPrimary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (volumeMappingActive) NexusPrimary.copy(alpha = 0.16f) else NexusCard)
                    .border(1.dp, if (volumeMappingActive) NexusPrimary else NexusBorder, RoundedCornerShape(10.dp))
                    .clickable(enabled = !screenLockEnabled) { onToggleVolumeMapping() }
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(Icons.Outlined.VolumeUp, null, tint = if (volumeMappingActive) NexusPrimary else NexusTextSecondary, modifier = Modifier.size(13.dp))
                Text(
                    text = if (volumeMappingActive) "Vol Click ON" else "Normal Vol",
                    color = if (volumeMappingActive) NexusPrimary else NexusTextSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun ProQuickControlsBar(
    isLocked: Boolean,
    precisionActive: Boolean,
    dragLockActive: Boolean,
    dragLockRemSec: Int,
    presentationEnabled: Boolean,
    onTogglePrecision: () -> Unit,
    onToggleDragLock: () -> Unit,
    onScrollStep: (Int) -> Unit,
    onTogglePresentation: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().alpha(if (isLocked) 0.5f else 1f),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Precision Mode Toggle
        ProPill(
            label = if (precisionActive) "Precision ON" else "Precision",
            active = precisionActive,
            enabled = !isLocked,
            modifier = Modifier.weight(1f),
            onClick = onTogglePrecision
        )
        // Drag Lock Toggle with countdown
        ProPill(
            label = if (dragLockActive) "Drag ${dragLockRemSec}s" else "Drag Lock",
            active = dragLockActive,
            accent = NexusWarning,
            enabled = !isLocked,
            modifier = Modifier.weight(1f),
            onClick = onToggleDragLock
        )
        // Scroll Up / Down quick buttons
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(NexusCard)
                .border(1.dp, NexusBorder, RoundedCornerShape(10.dp)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "▲",
                color = NexusPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable(enabled = !isLocked) { onScrollStep(-2) }.padding(horizontal = 9.dp, vertical = 6.dp)
            )
            Text("Scr", color = NexusTextSecondary, fontSize = 9.sp)
            Text(
                text = "▼",
                color = NexusPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable(enabled = !isLocked) { onScrollStep(2) }.padding(horizontal = 9.dp, vertical = 6.dp)
            )
        }
        // Presentation Mode Toggle
        ProPill(
            label = "Present",
            active = presentationEnabled,
            enabled = !isLocked,
            modifier = Modifier.weight(0.85f),
            onClick = onTogglePresentation
        )
    }
}

@Composable
private fun ProPill(
    label: String,
    active: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    accent: Color = NexusPrimary,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) accent.copy(alpha = 0.2f) else NexusCard)
            .border(1.dp, if (active) accent else NexusBorder, RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (active) accent else NexusTextPrimary,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

@Composable
private fun PresentationControlBar(
    enabled: Boolean,
    onSendKey: (Byte, Byte) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.45f)
            .clip(RoundedCornerShape(12.dp))
            .background(NexusSurface)
            .border(1.dp, NexusPrimary.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
            .padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        listOf(
            Triple("◀ Prev", HidKeycodes.KEY_LEFT, HidKeycodes.MOD_NONE),
            Triple("Next ▶", HidKeycodes.KEY_RIGHT, HidKeycodes.MOD_NONE),
            Triple("Start F5", HidKeycodes.KEY_F5, HidKeycodes.MOD_NONE),
            Triple("Blank B", HidKeycodes.KEY_B, HidKeycodes.MOD_NONE),
            Triple("Laser", HidKeycodes.KEY_L, HidKeycodes.MOD_LEFT_CTRL),
            Triple("Esc", HidKeycodes.KEY_ESC, HidKeycodes.MOD_NONE)
        ).forEach { (label, code, mod) ->
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(NexusCard)
                    .border(1.dp, NexusBorder, RoundedCornerShape(8.dp))
                    .clickable(enabled = enabled) { onSendKey(code, mod) }
                    .padding(vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(label, color = NexusPrimary, fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
    }
}

@Composable
private fun VolumeMappingStrip(
    enabled: Boolean,
    holdToDrag: Boolean,
    volUpLabel: String,
    volDownLabel: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.55f)
            .clip(RoundedCornerShape(12.dp))
            .background(NexusSurface)
            .border(1.dp, if (enabled) NexusPrimary.copy(alpha = 0.4f) else NexusBorder, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = if (enabled) "Vol+ → $volUpLabel" else "Volume Mapping Disabled",
            color = if (enabled) NexusPrimary else NexusTextSecondary,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = if (enabled) (if (holdToDrag) "Hold Drag" else "Single Click") else "Normal Volume",
            color = NexusTextSecondary,
            fontSize = 10.sp
        )
        Text(
            text = if (enabled) "Vol− → $volDownLabel" else "",
            color = NexusPrimary,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun MainActionRow(
    runState: AirMouseRunState,
    sensorAvailable: Boolean,
    isLocked: Boolean,
    companionConnected: Boolean,
    onRecenterCursor: () -> Unit,
    onRecalibratePhone: () -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit
) {
    val isRunning = runState == AirMouseRunState.RUNNING
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = onRecenterCursor,
                enabled = !isLocked,
                border = BorderStroke(1.dp, if (companionConnected) NexusPrimary else NexusBorder),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = Modifier.weight(1f).height(48.dp)
            ) {
                Text(
                    text = "Cursor\nRecenter",
                    color = if (isLocked) NexusTextSecondary else if (companionConnected) NexusPrimary else NexusTextPrimary,
                    fontSize = 11.sp,
                    lineHeight = 13.sp,
                    textAlign = TextAlign.Center,
                    fontWeight = FontWeight.Bold
                )
            }

            // Prominent circular START button
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(if (isRunning) NexusPrimary.copy(alpha = 0.22f) else NexusPrimary)
                    .border(2.dp, NexusPrimary, CircleShape)
                    .clickable(enabled = !isLocked && sensorAvailable && !isRunning) { onStart() },
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Outlined.PlayArrow,
                        contentDescription = "Start",
                        tint = if (isRunning) NexusPrimary else NexusBackground,
                        modifier = Modifier.size(26.dp)
                    )
                    Text(
                        text = if (isRunning) "ACTIVE" else "START",
                        color = if (isRunning) NexusPrimary else NexusBackground,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            OutlinedButton(
                onClick = onStop,
                border = BorderStroke(1.dp, if (isRunning) NexusError else NexusBorder),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f).height(48.dp)
            ) {
                Text("Stop", color = if (isRunning) NexusError else NexusTextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        // Separate Phone Neutral Recalibration + Companion Status Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = onRecalibratePhone,
                enabled = !isLocked,
                border = BorderStroke(1.dp, NexusBorder),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                modifier = Modifier.weight(1f).height(34.dp)
            ) {
                Text("Recalibrate Phone Position", color = if (isLocked) NexusTextSecondary else NexusTextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(NexusSurface)
                    .border(1.dp, NexusBorder, RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 7.dp)
            ) {
                Text(
                    text = if (companionConnected) "Companion: On" else "Companion: Off",
                    color = if (companionConnected) NexusPrimary else NexusTextSecondary,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun DpiControlCard(
    dpi: Int,
    enabled: Boolean,
    onDpiChange: (Int) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.5f)
            .clip(RoundedCornerShape(14.dp))
            .background(NexusCard)
            .border(1.dp, NexusBorder, RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("DPI / Cursor speed", color = NexusTextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("$dpi DPI", color = NexusPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    text = "Reset",
                    color = NexusTextSecondary,
                    fontSize = 10.sp,
                    modifier = Modifier.clickable(enabled = enabled) { onDpiChange(1200) }
                )
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(NexusSurface)
                    .border(1.dp, NexusBorder, CircleShape)
                    .clickable(enabled = enabled) { onDpiChange((dpi - 100).coerceIn(400, 3200)) },
                contentAlignment = Alignment.Center
            ) {
                Text("−", color = NexusTextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }

            Slider(
                value = dpi.toFloat(),
                onValueChange = { onDpiChange((it / 50f).toInt() * 50) },
                enabled = enabled,
                valueRange = 400f..3200f,
                modifier = Modifier.weight(1f).height(26.dp),
                colors = SliderDefaults.colors(thumbColor = NexusPrimary, activeTrackColor = NexusPrimary)
            )

            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(NexusSurface)
                    .border(1.dp, NexusBorder, CircleShape)
                    .clickable(enabled = enabled) { onDpiChange((dpi + 100).coerceIn(400, 3200)) },
                contentAlignment = Alignment.Center
            ) {
                Text("+", color = NexusTextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            DpiPreset.entries.forEach { preset ->
                val selected = dpi == preset.dpi
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) NexusPrimary else NexusSurface)
                        .border(1.dp, if (selected) NexusPrimary else NexusBorder, RoundedCornerShape(8.dp))
                        .clickable(enabled = enabled) { onDpiChange(preset.dpi) }
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "${preset.dpi}",
                        color = if (selected) NexusBackground else NexusTextSecondary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun TiltClickStatusStrip(
    enabled: Boolean,
    leftThresholdDeg: Float,
    rightThresholdDeg: Float,
    rollDeg: Float,
    gestureState: TiltGestureState
) {
    val leftActive = enabled && (gestureState == TiltGestureState.LEFT_CANDIDATE || rollDeg <= -leftThresholdDeg)
    val rightActive = enabled && (gestureState == TiltGestureState.RIGHT_CANDIDATE || rollDeg >= rightThresholdDeg)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.45f)
            .clip(RoundedCornerShape(12.dp))
            .background(NexusSurface)
            .border(1.dp, NexusBorder, RoundedCornerShape(12.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TiltIndicatorChip("Left Tilt (≤-${leftThresholdDeg.toInt()}°)", "Left Click", leftActive, Modifier.weight(1f))
        TiltIndicatorChip("Neutral (${rollDeg.toInt()}°)", "Move Cursor", !leftActive && !rightActive, Modifier.weight(1f))
        TiltIndicatorChip("Right Tilt (≥+${rightThresholdDeg.toInt()}°)", "Right Click", rightActive, Modifier.weight(1f))
    }
}

@Composable
private fun TiltIndicatorChip(
    title: String,
    subtitle: String,
    active: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) NexusPrimary.copy(alpha = 0.16f) else NexusCard)
            .border(1.dp, if (active) NexusPrimary else NexusBorder, RoundedCornerShape(8.dp))
            .padding(vertical = 5.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(title, color = if (active) NexusPrimary else NexusTextPrimary, fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(subtitle, color = NexusTextSecondary, fontSize = 9.sp, maxLines = 1)
    }
}

@Composable
private fun ManualClickRow(
    enabled: Boolean,
    hapticEnabled: Boolean,
    onButtonChange: (Int, Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().height(56.dp).alpha(if (enabled) 1f else 0.45f),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AirMouseClickTile("Left Click", NexusPrimary, enabled, hapticEnabled, Modifier.weight(1.25f).fillMaxHeight()) {
            onButtonChange(0, it)
        }
        AirMouseClickTile("Middle", NexusTextSecondary, enabled, hapticEnabled, Modifier.weight(0.7f).fillMaxHeight()) {
            onButtonChange(2, it)
        }
        AirMouseClickTile("Right Click", NexusPrimary, enabled, hapticEnabled, Modifier.weight(1.25f).fillMaxHeight()) {
            onButtonChange(1, it)
        }
    }
}

@Composable
private fun AirMouseClickTile(
    label: String,
    accent: Color,
    enabled: Boolean,
    hapticEnabled: Boolean,
    modifier: Modifier = Modifier,
    onStateChange: (Boolean) -> Unit
) {
    val view = LocalView.current
    var pressed by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (pressed) accent.copy(alpha = 0.28f) else NexusCard)
            .border(1.dp, if (pressed) accent else NexusBorder, RoundedCornerShape(14.dp))
            .pointerInput(enabled, hapticEnabled) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    if (hapticEnabled) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_PRESS)
                    onStateChange(true)
                    waitForUpOrCancellation()
                    pressed = false
                    if (hapticEnabled) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_RELEASE)
                    onStateChange(false)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (pressed) accent else NexusTextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
    }
}
