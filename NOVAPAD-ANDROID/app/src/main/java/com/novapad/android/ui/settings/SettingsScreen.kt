package com.novapad.android.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.novapad.android.communication.ConnectionManager
import com.novapad.android.ui.theme.*

@Composable
fun SettingsScreen(
    connectionManager: ConnectionManager,
    onNavigateBack: () -> Unit
) {
    val prefs = connectionManager.prefs
    val gyro = connectionManager.gyro

    var updateRate by remember { mutableIntStateOf(prefs.targetUpdateRate) }
    var gyroSens by remember { mutableFloatStateOf(prefs.gyroSensitivity) }
    var gyroDeadzone by remember { mutableFloatStateOf(prefs.gyroDeadzone) }
    var haptic by remember { mutableStateOf(prefs.hapticFeedbackEnabled) }
    var invertSteering by remember { mutableStateOf(gyro.invertSteering) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NovaDarkBackground)
            .padding(16.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                IconButton(
                    onClick = onNavigateBack,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(NovaSurfaceElevated)
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = NovaCyan
                    )
                }
                Text(
                    text = "SETTINGS & CALIBRATION",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            }

            // Polling Rate Card
            Card(
                colors = CardDefaults.cardColors(containerColor = NovaSurface),
                shape = RoundedCornerShape(12.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, NovaBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "INPUT TRANSMISSION RATE",
                        color = NovaCyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(60, 100, 120).forEach { rate ->
                            val isSelected = updateRate == rate
                            Button(
                                onClick = {
                                    updateRate = rate
                                    prefs.targetUpdateRate = rate
                                    connectionManager.inputSender.targetHz = rate
                                },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isSelected) NovaCyan else NovaSurfaceElevated
                                ),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = "$rate Hz",
                                    color = if (isSelected) NovaDarkBackground else Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // Gyroscope Settings Card
            Card(
                colors = CardDefaults.cardColors(containerColor = NovaSurface),
                shape = RoundedCornerShape(12.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, NovaBorder)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "GYROSCOPE STEERING SENSITIVITY: ${String.format("%.1f", gyroSens)}x",
                        color = NovaCyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Slider(
                        value = gyroSens,
                        onValueChange = {
                            gyroSens = it
                            prefs.gyroSensitivity = it
                            gyro.sensitivity = it
                        },
                        valueRange = 0.2f..3.0f,
                        colors = SliderDefaults.colors(
                            thumbColor = NovaCyan,
                            activeTrackColor = NovaCyan
                        )
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "STEERING DEADZONE: ${(gyroDeadzone * 100).toInt()}%",
                        color = NovaCyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Slider(
                        value = gyroDeadzone,
                        onValueChange = {
                            gyroDeadzone = it
                            prefs.gyroDeadzone = it
                            gyro.deadzone = it
                        },
                        valueRange = 0.0f..0.25f,
                        colors = SliderDefaults.colors(
                            thumbColor = NovaCyan,
                            activeTrackColor = NovaCyan
                        )
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Invert Steering Direction", color = Color.White)
                        Switch(
                            checked = invertSteering,
                            onCheckedChange = {
                                invertSteering = it
                                gyro.invertSteering = it
                            },
                            colors = SwitchDefaults.colors(checkedThumbColor = NovaCyan)
                        )
                    }
                }
            }

            // Haptic Feedback Card
            Card(
                colors = CardDefaults.cardColors(containerColor = NovaSurface),
                shape = RoundedCornerShape(12.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, NovaBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Haptic Vibration on Button Press", color = Color.White)
                    Switch(
                        checked = haptic,
                        onCheckedChange = {
                            haptic = it
                            prefs.hapticFeedbackEnabled = it
                        },
                        colors = SwitchDefaults.colors(checkedThumbColor = NovaCyan)
                    )
                }
            }
        }
    }
}
