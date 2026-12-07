package com.novapad.bthid.features.airmouse.ui

import android.hardware.SensorManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novapad.bthid.bluetooth.BluetoothHidController
import com.novapad.bthid.bluetooth.HidConnectionState
import com.novapad.bthid.features.airmouse.domain.AirMouseEngine
import com.novapad.bthid.ui.theme.*

@Composable
fun AirMouseDiagnosticsScreen(
    engine: AirMouseEngine,
    hidController: BluetoothHidController,
    onBack: () -> Unit
) {
    val diag by engine.diagnostics.collectAsState()
    val connState by hidController.connectionState.collectAsState()
    val sentCount by hidController.sentCount.collectAsState()
    val errorCount by hidController.errorCount.collectAsState()
    val lastEvent by hidController.lastEventText.collectAsState()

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
            Text("Motion Test & Diagnostics", color = NexusTextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }

        // Pipeline Stage Verification
        DiagCard("SIGNAL PIPELINE") {
            DiagRow("1. Sensor Event Received", if (diag.sensorEventReceived) "YES" else "WAITING", if (diag.sensorEventReceived) NexusPrimary else NexusTextSecondary)
            DiagRow("2. Motion Processed", if (diag.motionProcessed) "YES" else "IDLE", if (diag.motionProcessed) NexusPrimary else NexusTextSecondary)
            DiagRow("3. Bluetooth HID Status", connState.name, if (connState == HidConnectionState.CONNECTED) NexusPrimary else NexusWarning)
            DiagRow("4. HID Reports Sent / Err", "$sentCount / $errorCount", NexusTextPrimary)
            Text("Last HID: $lastEvent", color = NexusTextSecondary, fontSize = 11.sp)
        }

        // Hardware Sensors
        val avail = diag.availability
        DiagCard("AVAILABLE SENSORS") {
            DiagRow("Game Rotation Vector", if (avail.hasGameRotationVector) "Available" else "Missing", if (avail.hasGameRotationVector) NexusPrimary else NexusTextSecondary)
            DiagRow("Rotation Vector", if (avail.hasRotationVector) "Available" else "Missing", if (avail.hasRotationVector) NexusPrimary else NexusTextSecondary)
            DiagRow("Gyroscope", if (avail.hasGyroscope) "Available" else "Missing", if (avail.hasGyroscope) NexusPrimary else NexusError)
            DiagRow("Gravity / Accelerometer", if (avail.hasGravity || avail.hasAccelerometer) "Available" else "Missing", NexusPrimary)
            DiagRow("Sensor Accuracy", accuracyLabel(diag.sensorAccuracy), NexusTextPrimary)
        }

        // Live Telemetry
        DiagCard("LIVE MOTION TELEMETRY") {
            DiagRow("Run State / Mode", "${diag.runState.name} · ${diag.activeMode.title}", NexusPrimary)
            DiagRow(
                "Raw Orientation / Vel",
                "${String.format("%.3f", diag.rawOrientationOrVelocity.first)}, ${String.format("%.3f", diag.rawOrientationOrVelocity.second)}, ${String.format("%.3f", diag.rawOrientationOrVelocity.third)}",
                NexusTextPrimary
            )
            DiagRow(
                "Filtered X / Y",
                "${String.format("%.2f", diag.filteredDeltaX)} , ${String.format("%.2f", diag.filteredDeltaY)}",
                NexusTextPrimary
            )
            DiagRow("Last Cursor Report (dx, dy)", "${diag.lastReportDx} , ${diag.lastReportDy}", NexusPrimary)
            DiagRow("Tilt / Gyro Calibrated", "${diag.tiltCalibrated} / ${diag.gyroCalibrated}", NexusTextPrimary)
            DiagRow("Event Timestamp (ns)", "${diag.eventTimestampNs}", NexusTextSecondary)
        }
    }
}

private fun accuracyLabel(acc: Int): String = when (acc) {
    SensorManager.SENSOR_STATUS_ACCURACY_HIGH -> "HIGH"
    SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> "MEDIUM"
    SensorManager.SENSOR_STATUS_ACCURACY_LOW -> "LOW"
    SensorManager.SENSOR_STATUS_UNRELIABLE -> "UNRELIABLE"
    else -> "NOT REPORTED"
}

@Composable
private fun DiagCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(NexusCard)
            .border(1.dp, NexusBorder, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(title, color = NexusPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        content()
    }
}

@Composable
private fun DiagRow(label: String, value: String, valueColor: Color) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = NexusTextSecondary, fontSize = 12.sp)
        Text(value, color = valueColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}
