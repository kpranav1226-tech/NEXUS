package com.novapad.bthid.features.airmouse.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novapad.bthid.features.airmouse.data.CalibrationState
import com.novapad.bthid.features.airmouse.domain.AirMouseEngine
import com.novapad.bthid.ui.theme.*

@Composable
fun AirMouseCalibrationScreen(
    engine: AirMouseEngine,
    onBack: () -> Unit
) {
    val progress by engine.calibrationManager.progress.collectAsState()
    val tiltCal by engine.tiltCalibration.collectAsState()
    val gyroCal by engine.gyroCalibration.collectAsState()

    DisposableEffect(Unit) {
        onDispose {
            engine.stopCalibrationSession()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NexusBackground)
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            IconButton(onClick = onBack, modifier = Modifier.size(34.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = NexusTextPrimary)
            }
            Text("Motion Calibration", color = NexusTextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }

        // Guidance Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(NexusCard)
                .border(1.dp, NexusBorder, RoundedCornerShape(16.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(
                    imageVector = when (progress.state) {
                        CalibrationState.SUCCESS -> Icons.Outlined.CheckCircle
                        CalibrationState.UNSTABLE, CalibrationState.FAILED -> Icons.Outlined.WarningAmber
                        else -> Icons.Outlined.Tune
                    },
                    contentDescription = null,
                    tint = when (progress.state) {
                        CalibrationState.SUCCESS -> NexusPrimary
                        CalibrationState.UNSTABLE, CalibrationState.FAILED -> NexusWarning
                        else -> NexusPrimary
                    }
                )
                Text(
                    text = when (progress.state) {
                        CalibrationState.IDLE -> "Ready to Calibrate"
                        CalibrationState.COLLECTING -> "Collecting Neutral Samples..."
                        CalibrationState.UNSTABLE -> "Movement Detected"
                        CalibrationState.SUCCESS -> "Calibration Saved"
                        CalibrationState.FAILED -> "Calibration Failed"
                    },
                    color = NexusTextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Text(progress.message, color = NexusTextSecondary, fontSize = 12.sp)

            LinearProgressIndicator(
                progress = { progress.progress },
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                color = if (progress.state == CalibrationState.UNSTABLE) NexusWarning else NexusPrimary,
                trackColor = NexusSurface
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Stability: ${(progress.stabilityScore * 100).toInt()}%", color = NexusTextSecondary, fontSize = 11.sp)
                Text("Progress: ${(progress.progress * 100).toInt()}%", color = NexusPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }

        // Stored Reference Status (Separate for Tilt and Gyro)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(NexusSurface)
                .border(1.dp, NexusBorder, RoundedCornerShape(16.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("STORED REFERENCES", color = NexusTextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Text(
                text = if (tiltCal.isCalibrated) {
                    val q = tiltCal.neutralQuaternion
                    "Tilt Neutral: Saved (w=${String.format("%.2f", q.w)}, x=${String.format("%.2f", q.x)}, y=${String.format("%.2f", q.y)}, z=${String.format("%.2f", q.z)})"
                } else {
                    "Tilt Neutral: Not calibrated yet"
                },
                color = if (tiltCal.isCalibrated) NexusPrimary else NexusTextSecondary,
                fontSize = 12.sp
            )
            Text(
                text = if (gyroCal.isCalibrated) {
                    "Gyro Bias: Saved (${String.format("%.4f", gyroCal.biasX)}, ${String.format("%.4f", gyroCal.biasY)}, ${String.format("%.4f", gyroCal.biasZ)} rad/s)"
                } else {
                    "Gyro Bias: Not calibrated yet"
                },
                color = if (gyroCal.isCalibrated) NexusPrimary else NexusTextSecondary,
                fontSize = 12.sp
            )
        }

        // Calibration Actions
        Button(
            onClick = { engine.startCalibrationSession(forTilt = true, forGyro = true) },
            modifier = Modifier.fillMaxWidth().height(48.dp),
            colors = ButtonDefaults.buttonColors(containerColor = NexusPrimary),
            shape = RoundedCornerShape(14.dp)
        ) {
            Text("Calibrate Both (Tilt + Gyro)", color = NexusBackground, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { engine.startCalibrationSession(forTilt = true, forGyro = false) },
                modifier = Modifier.weight(1f).height(44.dp),
                border = BorderStroke(1.dp, NexusBorder),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Tilt Only", color = NexusTextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            OutlinedButton(
                onClick = { engine.startCalibrationSession(forTilt = false, forGyro = true) },
                modifier = Modifier.weight(1f).height(44.dp),
                border = BorderStroke(1.dp, NexusBorder),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Gyro Only", color = NexusTextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
