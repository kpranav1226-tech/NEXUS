package com.novapad.bthid.features.airmouse.ui

import android.hardware.SensorManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novapad.bthid.features.airmouse.data.CalibrationState
import com.novapad.bthid.features.airmouse.domain.AirMouseEngine
import com.novapad.bthid.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class CalTestTab(val label: String) {
    CALIBRATION("Calibration"),
    MOTION_TEST("Motion Test"),
    SENSORS("Sensors")
}

@Composable
fun AirMouseCalibrationScreen(
    engine: AirMouseEngine,
    onBack: () -> Unit
) {
    var activeTab by remember { mutableStateOf(CalTestTab.CALIBRATION) }
    val progress by engine.calibrationManager.progress.collectAsState()
    val tiltCal by engine.tiltCalibration.collectAsState()
    val gyroCal by engine.gyroCalibration.collectAsState()
    val diag by engine.diagnostics.collectAsState()
    val settings by engine.settings.collectAsState()

    DisposableEffect(Unit) {
        onDispose {
            engine.stopCalibrationSession()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NexusBackground)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            IconButton(onClick = onBack, modifier = Modifier.size(34.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = NexusTextPrimary)
            }
            Text("Calibration & Test", color = NexusTextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }

        // 3 Tabs: Calibration / Motion Test / Sensors
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CalTestTab.entries.forEach { tab ->
                val selected = activeTab == tab
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) NexusPrimary.copy(alpha = 0.2f) else NexusCard)
                        .border(1.dp, if (selected) NexusPrimary else NexusBorder, RoundedCornerShape(10.dp))
                        .clickable { activeTab = tab }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(tab.label, color = if (selected) NexusPrimary else NexusTextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (activeTab) {
                CalTestTab.CALIBRATION -> {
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
                                tint = if (progress.state == CalibrationState.UNSTABLE) NexusWarning else NexusPrimary
                            )
                            Text("Gyroscope & Neutral Calibration", color = NexusTextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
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

                    Button(
                        onClick = { engine.startCalibrationSession(forTilt = true, forGyro = true) },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = NexusPrimary),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Calibrate Now", color = NexusBackground, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }

                    val lastCalMs = maxOf(tiltCal.lastCalibratedAtMs, gyroCal.lastCalibratedAtMs)
                    val lastCalStr = if (lastCalMs > 0L) {
                        SimpleDateFormat("MMM d, HH:mm:ss", Locale.getDefault()).format(Date(lastCalMs))
                    } else "Not calibrated"

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(NexusSurface)
                            .border(1.dp, NexusBorder, RoundedCornerShape(14.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        CalRow("Calibration Status", if (tiltCal.isCalibrated || gyroCal.isCalibrated) "Calibrated" else "Default", if (tiltCal.isCalibrated || gyroCal.isCalibrated) NexusPrimary else NexusWarning)
                        CalRow("Neutral Orientation", "Roll ${String.format("%.1f", diag.rollDeg)}° · Pitch ${String.format("%.1f", diag.pitchDeg)}°", NexusTextPrimary)
                        CalRow("Last Calibrated", lastCalStr, NexusTextSecondary)
                    }

                    OutlinedButton(
                        onClick = { engine.resetCalibration() },
                        modifier = Modifier.fillMaxWidth().height(42.dp),
                        border = BorderStroke(1.dp, NexusBorder),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Reset Calibration", color = NexusTextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                CalTestTab.MOTION_TEST -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(NexusCard)
                            .border(1.dp, NexusBorder, RoundedCornerShape(14.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("LIVE ORIENTATION & TILT-CLICK THRESHOLD", color = NexusPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        CalRow("Current Roll Angle", "${String.format("%.1f", diag.rollDeg)}°", NexusTextPrimary)
                        CalRow("Current Pitch Angle", "${String.format("%.1f", diag.pitchDeg)}°", NexusTextPrimary)
                        CalRow("Tilt Gesture State", diag.tiltGestureState.name, NexusPrimary)
                        CalRow("Last HID Click Submitted", diag.lastTiltClickLabel, NexusTextPrimary)

                        // Roll bar with Left / Right threshold markers
                        Canvas(modifier = Modifier.fillMaxWidth().height(22.dp)) {
                            val mid = size.width / 2f
                            drawLine(NexusBorder, Offset(0f, size.height / 2f), Offset(size.width, size.height / 2f), strokeWidth = 4.dp.toPx())
                            val leftX = mid - (settings.leftTiltThresholdDeg / 90f) * mid
                            val rightX = mid + (settings.rightTiltThresholdDeg / 90f) * mid
                            drawLine(NexusWarning, Offset(leftX, 2f), Offset(leftX, size.height - 2f), strokeWidth = 2.dp.toPx())
                            drawLine(NexusWarning, Offset(rightX, 2f), Offset(rightX, size.height - 2f), strokeWidth = 2.dp.toPx())
                            val rollX = (mid + (diag.rollDeg.coerceIn(-90f, 90f) / 90f) * mid).coerceIn(6f, size.width - 6f)
                            drawCircle(NexusPrimary, radius = 7.dp.toPx(), center = Offset(rollX, size.height / 2f))
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { engine.testTiltClickAction(settings.leftTiltAction) },
                                modifier = Modifier.weight(1f),
                                border = BorderStroke(1.dp, NexusPrimary)
                            ) {
                                Text("Test Left Click", color = NexusPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = { engine.testTiltClickAction(settings.rightTiltAction) },
                                modifier = Modifier.weight(1f),
                                border = BorderStroke(1.dp, NexusPrimary)
                            ) {
                                Text("Test Right Click", color = NexusPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                CalTestTab.SENSORS -> {
                    val avail = diag.availability
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(NexusCard)
                            .border(1.dp, NexusBorder, RoundedCornerShape(14.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("HARDWARE SENSORS", color = NexusPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        CalRow("Game Rotation Vector", if (avail.hasGameRotationVector) "Available" else "Missing", if (avail.hasGameRotationVector) NexusPrimary else NexusTextSecondary)
                        CalRow("Rotation Vector", if (avail.hasRotationVector) "Available" else "Missing", if (avail.hasRotationVector) NexusPrimary else NexusTextSecondary)
                        CalRow("Gyroscope", if (avail.hasGyroscope) "Available" else "Missing", if (avail.hasGyroscope) NexusPrimary else NexusError)
                        CalRow("Gravity / Accelerometer", if (avail.hasGravity || avail.hasAccelerometer) "Available" else "Missing", NexusPrimary)
                        CalRow(
                            "Sensor Accuracy",
                            when (diag.sensorAccuracy) {
                                SensorManager.SENSOR_STATUS_ACCURACY_HIGH -> "HIGH"
                                SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> "MEDIUM"
                                SensorManager.SENSOR_STATUS_ACCURACY_LOW -> "LOW"
                                else -> "WAITING"
                            },
                            NexusTextPrimary
                        )
                        CalRow("Filtered Output (X, Y)", "${String.format("%.2f", diag.filteredDeltaX)}, ${String.format("%.2f", diag.filteredDeltaY)}", NexusTextPrimary)
                    }
                }
            }
        }
    }
}

@Composable
private fun CalRow(label: String, value: String, color: Color) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = NexusTextSecondary, fontSize = 12.sp)
        Text(value, color = color, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}
