package com.novapad.bthid.features.airmouse.ui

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
import com.novapad.bthid.features.airmouse.data.AirMouseMode
import com.novapad.bthid.features.airmouse.data.AirMouseSettingsData
import com.novapad.bthid.features.airmouse.data.SamplingRatePreset
import com.novapad.bthid.features.airmouse.domain.AirMouseEngine
import com.novapad.bthid.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun AirMouseSettingsScreen(
    engine: AirMouseEngine,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val settings by engine.settings.collectAsState()

    fun update(block: (AirMouseSettingsData) -> AirMouseSettingsData) {
        scope.launch { engine.settingsRepo.updateSettings(block) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NexusBackground)
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            IconButton(onClick = onBack, modifier = Modifier.size(34.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = NexusTextPrimary)
            }
            Text("Air Mouse Settings", color = NexusTextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }

        SectionLabel("GENERAL")
        AirToggleRow("Enable Air Mouse", settings.airMouseEnabled) { v -> update { it.copy(airMouseEnabled = v) } }
        AirToggleRow("Auto-Recenter on Start", settings.autoRecenterOnStart) { v -> update { it.copy(autoRecenterOnStart = v) } }
        AirToggleRow("Haptic Click Feedback", settings.hapticEnabled) { v -> update { it.copy(hapticEnabled = v) } }

        Text("Default Operating Mode", color = NexusTextSecondary, fontSize = 12.sp)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AirMouseMode.entries.forEach { m ->
                val selected = settings.defaultMode == m
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) NexusPrimary.copy(alpha = 0.2f) else NexusCard)
                        .border(1.dp, if (selected) NexusPrimary else NexusBorder, RoundedCornerShape(10.dp))
                        .clickable { update { it.copy(defaultMode = m) } }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(m.title.replace(" Control", ""), color = if (selected) NexusPrimary else NexusTextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        SectionLabel("SENSITIVITY & ACCELERATION")
        AirSliderRow("Overall Sensitivity", "${String.format("%.2f", settings.overallSensitivity)}x", settings.overallSensitivity, 0.3f..2.5f) { v ->
            update { it.copy(overallSensitivity = v) }
        }
        AirSliderRow("Horizontal Sensitivity", "${String.format("%.2f", settings.horizontalSensitivity)}x", settings.horizontalSensitivity, 0.3f..2.5f) { v ->
            update { it.copy(horizontalSensitivity = v) }
        }
        AirSliderRow("Vertical Sensitivity", "${String.format("%.2f", settings.verticalSensitivity)}x", settings.verticalSensitivity, 0.3f..2.5f) { v ->
            update { it.copy(verticalSensitivity = v) }
        }
        AirSliderRow("Tilt Sensitivity", "${String.format("%.2f", settings.tiltSensitivity)}x", settings.tiltSensitivity, 0.3f..2.5f) { v ->
            update { it.copy(tiltSensitivity = v) }
        }
        AirSliderRow("Gyroscope Sensitivity", "${String.format("%.2f", settings.gyroSensitivity)}x", settings.gyroSensitivity, 0.3f..2.5f) { v ->
            update { it.copy(gyroSensitivity = v) }
        }
        AirSliderRow("Cursor Acceleration", "${(settings.cursorAcceleration * 100).toInt()}%", settings.cursorAcceleration, 0f..1.2f) { v ->
            update { it.copy(cursorAcceleration = v) }
        }

        SectionLabel("MOTION FILTERING")
        AirSliderRow("Dead-Zone Size", String.format("%.3f", settings.deadZone), settings.deadZone, 0.005f..0.15f) { v ->
            update { it.copy(deadZone = v) }
        }
        AirSliderRow("Smoothing Strength", "${(settings.smoothingStrength * 100).toInt()}%", settings.smoothingStrength, 0f..0.85f) { v ->
            update { it.copy(smoothingStrength = v) }
        }
        AirSliderRow("Motion Response", "${String.format("%.2f", settings.motionResponse)}x", settings.motionResponse, 0.5f..2.0f) { v ->
            update { it.copy(motionResponse = v) }
        }
        AirToggleRow("Gyro Drift Suppression", settings.driftSuppression) { v -> update { it.copy(driftSuppression = v) } }

        SectionLabel("AXIS & DIRECTION")
        AirToggleRow("Invert X Axis", settings.invertX) { v -> update { it.copy(invertX = v) } }
        AirToggleRow("Invert Y Axis", settings.invertY) { v -> update { it.copy(invertY = v) } }
        AirToggleRow("Reverse Tilt Direction", settings.reverseTiltDirection) { v -> update { it.copy(reverseTiltDirection = v) } }
        AirToggleRow("Reverse Gyroscope Direction", settings.reverseGyroDirection) { v -> update { it.copy(reverseGyroDirection = v) } }

        SectionLabel("POWER & RELIABILITY")
        Text("Sensor Sampling Rate", color = NexusTextSecondary, fontSize = 12.sp)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SamplingRatePreset.entries.forEach { preset ->
                val selected = settings.samplingRate == preset
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) NexusPrimary.copy(alpha = 0.16f) else NexusCard)
                        .border(1.dp, if (selected) NexusPrimary else NexusBorder, RoundedCornerShape(10.dp))
                        .clickable { update { it.copy(samplingRate = preset) } }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Text(preset.label, color = if (selected) NexusPrimary else NexusTextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        AirToggleRow("Battery-Saving Mode", settings.batterySavingMode) { v -> update { it.copy(batterySavingMode = v) } }
        AirToggleRow("Auto-Stop on Bluetooth Disconnect", settings.autoStopOnDisconnect) { v -> update { it.copy(autoStopOnDisconnect = v) } }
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
            .padding(horizontal = 12.dp, vertical = 8.dp),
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
            .padding(horizontal = 12.dp, vertical = 8.dp)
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
