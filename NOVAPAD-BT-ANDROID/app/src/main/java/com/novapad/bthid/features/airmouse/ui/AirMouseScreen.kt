package com.novapad.bthid.features.airmouse.ui

import android.content.res.Configuration
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.novapad.bthid.bluetooth.BluetoothHidController
import com.novapad.bthid.bluetooth.HidConnectionState
import com.novapad.bthid.features.airmouse.data.AirMouseMode
import com.novapad.bthid.features.airmouse.data.AirMouseRunState
import com.novapad.bthid.features.airmouse.domain.AirMouseEngine
import com.novapad.bthid.ui.theme.*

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
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val runState by engine.runState.collectAsState()
    val activeMode by engine.activeMode.collectAsState()
    val settings by engine.settings.collectAsState()
    val diagnostics by engine.diagnostics.collectAsState()
    val connState by hidController.connectionState.collectAsState()
    val connectedDevice by hidController.connectedDevice.collectAsState()
    val isConnected = connState == HidConnectionState.CONNECTED

    // Update display rotation for accurate axis mapping
    LaunchedEffect(isLandscape, view.display?.rotation) {
        view.display?.rotation?.let { engine.updateDisplayRotation(it) }
    }

    // Lifecycle safety: stop motion & release buttons on pause/stop/exit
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
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // ── Top Bar ───────────────────────────────────────────────────────
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (!isLandscape) {
                    IconButton(onClick = onBack, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = NexusTextPrimary)
                    }
                }
                Column {
                    Text("Air Mouse", color = NexusTextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(if (isConnected) NexusPrimary else NexusError)
                        )
                        Text(
                            text = if (isConnected) (connectedDevice?.name ?: "Connected") else "Not Connected",
                            color = if (isConnected) NexusPrimary else NexusTextSecondary,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onOpenTouchMouse, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Outlined.TouchApp, "Touch Mouse", tint = NexusTextSecondary, modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = onOpenDiagnostics, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Outlined.MonitorHeart, "Diagnostics", tint = NexusTextSecondary, modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = onOpenSettings, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Outlined.Settings, "Air Mouse Settings", tint = NexusPrimary, modifier = Modifier.size(20.dp))
                }
            }
        }

        if (isLandscape) {
            // ── Adaptive Landscape Layout: Status Left | Controls Centre | Clicks Right ──
            Row(
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(
                    modifier = Modifier.weight(0.32f).fillMaxHeight().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MotionStatusCard(runState, settings.overallSensitivity, diagnostics.availability.anyMotionSensor, diagnostics.tiltCalibrated, diagnostics.gyroCalibrated, diagnostics.isStationary)
                    AirMouseModeSelector(activeMode = activeMode, compact = true, onSelect = { engine.setMode(it) })
                }

                Column(
                    modifier = Modifier.weight(0.38f).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)
                ) {
                    PrimaryMotionControls(
                        runState = runState,
                        sensorAvailable = diagnostics.availability.anyMotionSensor,
                        onStart = { engine.start() },
                        onStop = { engine.stop() },
                        onPauseToggle = { if (runState == AirMouseRunState.PAUSED) engine.resume() else engine.pause() },
                        onRecenter = { engine.recenter() },
                        onCalibrate = onOpenCalibration,
                        onOpenTouchMouse = onOpenTouchMouse
                    )
                }

                Column(
                    modifier = Modifier.weight(0.30f).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("CLICK & DRAG", color = NexusTextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    AirMouseClickTile("Left Click", NexusPrimary, settings.hapticEnabled, Modifier.weight(1f).fillMaxWidth()) {
                        engine.setMouseButton(0, it)
                    }
                    Row(modifier = Modifier.weight(0.8f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AirMouseClickTile("Middle", NexusTextSecondary, settings.hapticEnabled, Modifier.weight(1f).fillMaxHeight()) {
                            engine.setMouseButton(2, it)
                        }
                        AirMouseClickTile("Right Click", NexusPrimary, settings.hapticEnabled, Modifier.weight(1f).fillMaxHeight()) {
                            engine.setMouseButton(1, it)
                        }
                    }
                }
            }
        } else {
            // ── Adaptive Portrait Layout ──────────────────────────────────
            Column(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AirMouseModeSelector(activeMode = activeMode, compact = false, onSelect = { engine.setMode(it) })

                MotionStatusCard(
                    runState = runState,
                    sensitivity = settings.overallSensitivity,
                    sensorAvailable = diagnostics.availability.anyMotionSensor,
                    tiltCalibrated = diagnostics.tiltCalibrated,
                    gyroCalibrated = diagnostics.gyroCalibrated,
                    isStationary = diagnostics.isStationary
                )

                PrimaryMotionControls(
                    runState = runState,
                    sensorAvailable = diagnostics.availability.anyMotionSensor,
                    onStart = { engine.start() },
                    onStop = { engine.stop() },
                    onPauseToggle = { if (runState == AirMouseRunState.PAUSED) engine.resume() else engine.pause() },
                    onRecenter = { engine.recenter() },
                    onCalibrate = onOpenCalibration,
                    onOpenTouchMouse = onOpenTouchMouse
                )

                Spacer(Modifier.weight(1f))

                // Bottom Click Controls
                Row(
                    modifier = Modifier.fillMaxWidth().height(72.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AirMouseClickTile("Left Click (Hold Drag)", NexusPrimary, settings.hapticEnabled, Modifier.weight(1.3f).fillMaxHeight()) {
                        engine.setMouseButton(0, it)
                    }
                    AirMouseClickTile("Mid", NexusTextSecondary, settings.hapticEnabled, Modifier.weight(0.6f).fillMaxHeight()) {
                        engine.setMouseButton(2, it)
                    }
                    AirMouseClickTile("Right Click", NexusPrimary, settings.hapticEnabled, Modifier.weight(1f).fillMaxHeight()) {
                        engine.setMouseButton(1, it)
                    }
                }
            }
        }
    }
}

@Composable
private fun AirMouseModeSelector(
    activeMode: AirMouseMode,
    compact: Boolean,
    onSelect: (AirMouseMode) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("OPERATING MODE", color = NexusTextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        if (compact) {
            AirMouseMode.entries.forEach { mode ->
                ModeCardItem(mode, activeMode == mode, compact = true) { onSelect(mode) }
            }
        } else {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AirMouseMode.entries.forEach { mode ->
                    ModeCardItem(mode, activeMode == mode, compact = false, modifier = Modifier.weight(1f)) { onSelect(mode) }
                }
            }
        }
    }
}

@Composable
private fun ModeCardItem(
    mode: AirMouseMode,
    selected: Boolean,
    compact: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val icon: ImageVector = when (mode) {
        AirMouseMode.TILT -> Icons.Outlined.ScreenRotation
        AirMouseMode.GYRO -> Icons.Outlined.RotateRight
        AirMouseMode.HYBRID -> Icons.Outlined.TouchApp
    }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) NexusPrimary.copy(alpha = 0.14f) else NexusCard)
            .border(1.dp, if (selected) NexusPrimary else NexusBorder, RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .padding(if (compact) 10.dp else 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(icon, null, tint = if (selected) NexusPrimary else NexusTextSecondary, modifier = Modifier.size(16.dp))
            Text(
                text = mode.title.replace(" Control", ""),
                color = if (selected) NexusPrimary else NexusTextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
        if (!compact) {
            Text(
                text = mode.description,
                color = NexusTextSecondary,
                fontSize = 10.sp,
                lineHeight = 13.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun MotionStatusCard(
    runState: AirMouseRunState,
    sensitivity: Float,
    sensorAvailable: Boolean,
    tiltCalibrated: Boolean,
    gyroCalibrated: Boolean,
    isStationary: Boolean
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(NexusSurface)
            .border(1.dp, NexusBorder, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("MOTION STATUS", color = NexusTextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Text(
                text = when (runState) {
                    AirMouseRunState.RUNNING -> if (isStationary) "ACTIVE · STATIONARY" else "ACTIVE · MOVING"
                    AirMouseRunState.PAUSED -> "PAUSED"
                    AirMouseRunState.STOPPED -> "STOPPED"
                },
                color = when (runState) {
                    AirMouseRunState.RUNNING -> NexusPrimary
                    AirMouseRunState.PAUSED -> NexusWarning
                    AirMouseRunState.STOPPED -> NexusTextSecondary
                },
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Sensors: ${if (sensorAvailable) "Ready" else "Unavailable"}", color = NexusTextPrimary, fontSize = 11.sp)
            Text("Sens: ${String.format("%.2f", sensitivity)}x", color = NexusTextPrimary, fontSize = 11.sp)
            Text(
                "Cal: ${if (tiltCalibrated || gyroCalibrated) "Saved" else "Default"}",
                color = if (tiltCalibrated || gyroCalibrated) NexusPrimary else NexusWarning,
                fontSize = 11.sp
            )
        }
    }
}

@Composable
private fun PrimaryMotionControls(
    runState: AirMouseRunState,
    sensorAvailable: Boolean,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onPauseToggle: () -> Unit,
    onRecenter: () -> Unit,
    onCalibrate: () -> Unit,
    onOpenTouchMouse: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val isRunningOrPaused = runState != AirMouseRunState.STOPPED
            Button(
                onClick = if (isRunningOrPaused) onStop else onStart,
                enabled = sensorAvailable || isRunningOrPaused,
                modifier = Modifier.weight(1.4f).height(48.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isRunningOrPaused) NexusError.copy(alpha = 0.2f) else NexusPrimary
                ),
                border = if (isRunningOrPaused) BorderStroke(1.dp, NexusError) else null,
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(
                    imageVector = if (isRunningOrPaused) Icons.Outlined.Stop else Icons.Outlined.PlayArrow,
                    contentDescription = null,
                    tint = if (isRunningOrPaused) NexusError else NexusBackground
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (isRunningOrPaused) "Stop Motion" else "Start Motion",
                    color = if (isRunningOrPaused) NexusError else NexusBackground,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            }

            if (isRunningOrPaused) {
                OutlinedButton(
                    onClick = onPauseToggle,
                    modifier = Modifier.weight(1f).height(48.dp),
                    border = BorderStroke(1.dp, NexusWarning),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(
                        text = if (runState == AirMouseRunState.PAUSED) "Resume" else "Pause",
                        color = NexusWarning,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = onRecenter,
                modifier = Modifier.weight(1f).height(40.dp),
                border = BorderStroke(1.dp, NexusBorder),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Outlined.CenterFocusStrong, null, tint = NexusPrimary, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Recenter", color = NexusTextPrimary, fontSize = 12.sp)
            }

            OutlinedButton(
                onClick = onCalibrate,
                modifier = Modifier.weight(1f).height(40.dp),
                border = BorderStroke(1.dp, NexusBorder),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Outlined.Tune, null, tint = NexusPrimary, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Calibrate", color = NexusTextPrimary, fontSize = 12.sp)
            }

            OutlinedButton(
                onClick = onOpenTouchMouse,
                modifier = Modifier.weight(1f).height(40.dp),
                border = BorderStroke(1.dp, NexusBorder),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Touchpad", color = NexusTextSecondary, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun AirMouseClickTile(
    label: String,
    accent: Color,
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
            .pointerInput(hapticEnabled) {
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
