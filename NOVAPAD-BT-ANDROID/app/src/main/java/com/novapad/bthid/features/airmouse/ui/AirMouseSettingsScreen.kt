package com.novapad.bthid.features.airmouse.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novapad.bthid.features.airmouse.data.*
import com.novapad.bthid.features.airmouse.domain.AirMouseEngine
import com.novapad.bthid.ui.theme.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AirMouseSettingsScreen(
    engine: AirMouseEngine,
    onOpenCalibration: () -> Unit = {},
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val settings by engine.settings.collectAsState()
    val tiltCal by engine.tiltCalibration.collectAsState()
    val gyroCal by engine.gyroCalibration.collectAsState()
    val diag by engine.diagnostics.collectAsState()
    val companionStatus by engine.companionStatus.collectAsState()
    val sensorsAvailable = diag.availability.anyMotionSensor

    fun update(block: (AirMouseSettingsData) -> AirMouseSettingsData) {
        scope.launch { engine.settingsRepo.updateSettings(block) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NexusBackground)
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            IconButton(onClick = onBack, modifier = Modifier.size(34.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = NexusTextPrimary)
            }
            Text("Air Mouse Settings", color = NexusTextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }

        if (!sensorsAvailable) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(NexusError.copy(alpha = 0.14f))
                    .border(1.dp, NexusError, RoundedCornerShape(12.dp))
                    .padding(10.dp)
            ) {
                Text(
                    "Motion sensors unavailable on this device. Tilt & Gyroscope controls are disabled.",
                    color = NexusError,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        // ── Cursor & Motion ───────────────────────────────────────────────
        SectionLabel("CURSOR & MOTION")
        AirSliderRow("Effective DPI (Cursor Speed)", "${settings.dpi} DPI", settings.dpi.toFloat(), 400f..3200f) { v ->
            update { it.copy(dpi = (v / 50f).toInt() * 50) }
        }
        AirSliderRow("Horizontal Sensitivity", "${String.format("%.2f", settings.horizontalSensitivity)}x", settings.horizontalSensitivity, 0.3f..2.5f) { v ->
            update { it.copy(horizontalSensitivity = v) }
        }
        AirSliderRow("Vertical Sensitivity", "${String.format("%.2f", settings.verticalSensitivity)}x", settings.verticalSensitivity, 0.3f..2.5f) { v ->
            update { it.copy(verticalSensitivity = v) }
        }
        AirSliderRow("Smoothing", "${(settings.smoothingStrength * 100).toInt()}%", settings.smoothingStrength, 0f..0.85f) { v ->
            update { it.copy(smoothingStrength = v, activeProfile = AirMouseProfileId.CUSTOM) }
        }
        AirSliderRow("Motion Stabilization", "${(settings.motionStabilization * 100).toInt()}%", settings.motionStabilization, 0f..0.8f) { v ->
            update { it.copy(motionStabilization = v, activeProfile = AirMouseProfileId.CUSTOM) }
        }
        AirSliderRow("Dead Zone", String.format("%.3f", settings.deadZone), settings.deadZone, 0.005f..0.15f) { v ->
            update { it.copy(deadZone = v, activeProfile = AirMouseProfileId.CUSTOM) }
        }
        AirToggleRow("Smart Acceleration", settings.smartAccelerationEnabled) { v ->
            update { it.copy(smartAccelerationEnabled = v, activeProfile = AirMouseProfileId.CUSTOM) }
        }
        AirSliderRow("Cursor Acceleration", "${(settings.cursorAcceleration * 100).toInt()}%", settings.cursorAcceleration, 0f..1.2f) { v ->
            update { it.copy(cursorAcceleration = v, activeProfile = AirMouseProfileId.CUSTOM) }
        }
        AirSliderRow("Precision Mode Speed", "${(settings.precisionModeScale * 100).toInt()}%", settings.precisionModeScale, 0.15f..0.75f) { v ->
            update { it.copy(precisionModeScale = v) }
        }
        AirSliderRow("Drag Lock Timeout", "${settings.dragLockTimeoutSec}s", settings.dragLockTimeoutSec.toFloat(), 5f..60f) { v ->
            update { it.copy(dragLockTimeoutSec = v.toInt()) }
        }
        AirSliderRow("Scroll Sensitivity", "${String.format("%.2f", settings.scrollSensitivity)}x", settings.scrollSensitivity, 0.4f..2.5f) { v ->
            update { it.copy(scrollSensitivity = v) }
        }
        AirToggleRow("Natural Scrolling", settings.naturalScrolling) { v -> update { it.copy(naturalScrolling = v) } }
        AirToggleRow("Presentation Mode", settings.presentationModeEnabled) { v -> update { it.copy(presentationModeEnabled = v) } }
        AirToggleRow("Battery-Saving Mode (33Hz)", settings.batterySavingMode) { v -> update { it.copy(batterySavingMode = v) } }
        AirToggleRow("Invert X Axis", settings.invertX) { v -> update { it.copy(invertX = v) } }
        AirToggleRow("Invert Y Axis", settings.invertY) { v -> update { it.copy(invertY = v) } }

        // ── Volume Button Controls ────────────────────────────────────────
        SectionLabel("VOLUME BUTTON CONTROLS")
        AirToggleRow("Enable Volume Button Mouse Controls", settings.volumeButtonsEnabled) { v -> update { it.copy(volumeButtonsEnabled = v) } }
        AirToggleRow("Restore Normal Volume Behaviour", settings.restoreNormalVolume) { v -> update { it.copy(restoreNormalVolume = v) } }
        AirToggleRow("Press-and-Hold Drag Mode", settings.volumeHoldToDrag) { v -> update { it.copy(volumeHoldToDrag = v) } }
        AirToggleRow("Volume Button Haptic Feedback", settings.volumeHapticFeedback) { v -> update { it.copy(volumeHapticFeedback = v) } }
        VolumeActionSelector("Volume Up Action", settings.volumeUpAction) { act -> update { it.copy(volumeUpAction = act) } }
        VolumeActionSelector("Volume Down Action", settings.volumeDownAction) { act -> update { it.copy(volumeDownAction = act) } }
        OutlinedButton(
            onClick = {
                update {
                    it.copy(
                        volumeButtonsEnabled = true,
                        volumeUpAction = VolumeButtonAction.LEFT_CLICK,
                        volumeDownAction = VolumeButtonAction.RIGHT_CLICK,
                        restoreNormalVolume = false,
                        volumeHoldToDrag = false,
                        volumeHapticFeedback = true
                    )
                }
            },
            modifier = Modifier.fillMaxWidth(),
            border = BorderStroke(1.dp, NexusBorder),
            shape = RoundedCornerShape(10.dp)
        ) {
            Text("Reset Volume Mapping", color = NexusWarning, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }

        // ── Tilt Click ────────────────────────────────────────────────────
        SectionLabel("TILT CLICK (GESTURE CLICK)")
        AirToggleRow("Enable Tilt-to-Click", settings.tiltClickEnabled) { v -> update { it.copy(tiltClickEnabled = v) } }
        AirSliderRow("Left Tilt Threshold", "${settings.leftTiltThresholdDeg.toInt()}°", settings.leftTiltThresholdDeg, 45f..85f) { v ->
            update { it.copy(leftTiltThresholdDeg = v) }
        }
        AirSliderRow("Right Tilt Threshold", "${settings.rightTiltThresholdDeg.toInt()}°", settings.rightTiltThresholdDeg, 45f..85f) { v ->
            update { it.copy(rightTiltThresholdDeg = v) }
        }
        AirSliderRow("Hold Duration", "${settings.tiltHoldDurationMs} ms", settings.tiltHoldDurationMs.toFloat(), 150f..450f) { v ->
            update { it.copy(tiltHoldDurationMs = v.toLong()) }
        }
        TiltActionSelector("Left Tilt Action", settings.leftTiltAction) { act -> update { it.copy(leftTiltAction = act) } }
        TiltActionSelector("Right Tilt Action", settings.rightTiltAction) { act -> update { it.copy(rightTiltAction = act) } }
        AirToggleRow("Tilt Click Haptic Feedback", settings.tiltClickHaptic) { v -> update { it.copy(tiltClickHaptic = v) } }

        // ── Screen & Safety ───────────────────────────────────────────────
        SectionLabel("SCREEN & SAFETY")
        AirToggleRow("Screen Lock (Touch Guard)", settings.screenLockEnabled) { v -> update { it.copy(screenLockEnabled = v) } }
        AirToggleRow("Stop on Bluetooth Disconnect", settings.autoStopOnDisconnect) { v -> update { it.copy(autoStopOnDisconnect = v) } }
        InactivitySelector(settings.autoStopInactivitySec) { sec -> update { it.copy(autoStopInactivitySec = sec) } }
        OutlinedButton(
            onClick = { engine.stop() },
            modifier = Modifier.fillMaxWidth(),
            border = BorderStroke(1.dp, NexusError),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text("Emergency Stop Motion & Release Buttons", color = NexusError, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }

        // ── Host Companion (True Cursor Recenter) ─────────────────────────
        SectionLabel("HOST COMPANION (TRUE CURSOR RECENTER)")
        var hostIpInput by remember(settings.companionHost) { mutableStateOf(settings.companionHost) }
        var portInput by remember(settings.companionPort) { mutableStateOf(settings.companionPort.toString()) }
        var tokenInput by remember(settings.companionToken) { mutableStateOf(settings.companionToken) }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(NexusCard)
                .border(1.dp, NexusBorder, RoundedCornerShape(12.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Run NEXUS-COMPANION/nexus_companion.py on your PC so Cursor Recenter moves the actual system cursor to screen center.",
                color = NexusTextSecondary,
                fontSize = 11.sp
            )
            OutlinedTextField(
                value = hostIpInput,
                onValueChange = { hostIpInput = it },
                label = { Text("PC IP Address (e.g. 192.168.1.10)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = portInput,
                    onValueChange = { portInput = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Port") },
                    singleLine = true,
                    modifier = Modifier.weight(0.4f)
                )
                OutlinedTextField(
                    value = tokenInput,
                    onValueChange = { tokenInput = it },
                    label = { Text("Auth Token") },
                    singleLine = true,
                    modifier = Modifier.weight(0.6f)
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        val parsedPort = portInput.toIntOrNull()?.coerceIn(1024, 65535) ?: 51724
                        update {
                            it.copy(
                                companionHost = hostIpInput.trim(),
                                companionPort = parsedPort,
                                companionToken = tokenInput.trim()
                            )
                        }
                        engine.refreshCompanionStatus()
                    },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = NexusPrimary),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Save & Test", color = NexusBackground, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
            val compText = when (val cs = companionStatus) {
                is CompanionStatus.Unconfigured -> "Status: Not configured"
                is CompanionStatus.Connected -> "Status: Connected (${cs.hostName} · ${cs.width}x${cs.height})"
                is CompanionStatus.Unavailable -> "Status: ${cs.reason}"
            }
            Text(
                text = compText,
                color = if (companionStatus is CompanionStatus.Connected) NexusPrimary else NexusTextSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        // ── Calibration ───────────────────────────────────────────────────
        SectionLabel("CALIBRATION")
        val lastCalMs = maxOf(tiltCal.lastCalibratedAtMs, gyroCal.lastCalibratedAtMs)
        val lastCalText = if (lastCalMs > 0L) {
            SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(lastCalMs))
        } else "Never"

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(NexusCard)
                .border(1.dp, NexusBorder, RoundedCornerShape(12.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "Status: ${if (tiltCal.isCalibrated || gyroCal.isCalibrated) "Calibrated" else "Not Calibrated"}",
                color = if (tiltCal.isCalibrated || gyroCal.isCalibrated) NexusPrimary else NexusWarning,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
            Text("Last Calibration: $lastCalText", color = NexusTextSecondary, fontSize = 11.sp)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onOpenCalibration,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = NexusPrimary),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Calibrate", color = NexusBackground, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = { engine.resetCalibration() },
                    modifier = Modifier.weight(1f),
                    border = BorderStroke(1.dp, NexusBorder),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Reset", color = NexusTextPrimary, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun VolumeActionSelector(title: String, selected: VolumeButtonAction, onSelect: (VolumeButtonAction) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(NexusCard)
            .border(1.dp, NexusBorder, RoundedCornerShape(12.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(title, color = NexusTextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        VolumeButtonAction.entries.chunked(4).forEach { row ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { act ->
                    val isSel = act == selected
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isSel) NexusPrimary.copy(alpha = 0.2f) else NexusSurface)
                            .border(1.dp, if (isSel) NexusPrimary else NexusBorder, RoundedCornerShape(8.dp))
                            .clickable { onSelect(act) }
                            .padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = act.label.replace(" Click", ""),
                            color = if (isSel) NexusPrimary else NexusTextSecondary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TiltActionSelector(title: String, selected: TiltClickAction, onSelect: (TiltClickAction) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(NexusCard)
            .border(1.dp, NexusBorder, RoundedCornerShape(12.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(title, color = NexusTextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TiltClickAction.entries.forEach { act ->
                val isSel = act == selected
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isSel) NexusPrimary.copy(alpha = 0.2f) else NexusSurface)
                        .border(1.dp, if (isSel) NexusPrimary else NexusBorder, RoundedCornerShape(8.dp))
                        .clickable { onSelect(act) }
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = act.label.replace(" Click", ""),
                        color = if (isSel) NexusPrimary else NexusTextSecondary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun InactivitySelector(selectedSec: Int, onSelect: (Int) -> Unit) {
    val options = listOf(0 to "Off", 30 to "30s", 60 to "60s", 120 to "2m")
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(NexusCard)
            .border(1.dp, NexusBorder, RoundedCornerShape(12.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text("Auto-Stop After Inactivity", color = NexusTextPrimary, fontSize = 12.sp)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            options.forEach { (sec, label) ->
                val isSel = selectedSec == sec
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isSel) NexusPrimary.copy(alpha = 0.2f) else NexusSurface)
                        .border(1.dp, if (isSel) NexusPrimary else NexusBorder, RoundedCornerShape(8.dp))
                        .clickable { onSelect(sec) }
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(label, color = if (isSel) NexusPrimary else NexusTextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text, color = NexusPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
}

@Composable
private fun AirToggleRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(NexusCard)
            .border(1.dp, NexusBorder, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, color = NexusTextPrimary, fontSize = 13.sp)
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedThumbColor = NexusBackground, checkedTrackColor = NexusPrimary)
        )
    }
}

@Composable
private fun AirSliderRow(title: String, valueLabel: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(NexusCard)
            .border(1.dp, NexusBorder, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(title, color = NexusTextPrimary, fontSize = 13.sp)
            Text(valueLabel, color = NexusPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = NexusPrimary, activeTrackColor = NexusPrimary)
        )
    }
}
