package com.novapad.android.ui.racing

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novapad.android.communication.ConnectionManager
import com.novapad.android.ui.components.VirtualButton
import com.novapad.android.ui.components.VirtualRectButton
import com.novapad.android.ui.theme.*

@Composable
fun RacingScreen(
    connectionManager: ConnectionManager,
    onNavigateBack: () -> Unit
) {
    val inputProcessor = connectionManager.inputProcessor
    val gyro = connectionManager.gyro
    val steeringAxis by gyro.steeringAxis.collectAsState()
    val latencyMs by connectionManager.heartbeat.latencyMs.collectAsState()

    var sensitivity by remember { mutableStateOf(gyro.sensitivity) }
    var currentGear by remember { mutableIntStateOf(1) }

    val wheelRotation by animateFloatAsState(
        targetValue = steeringAxis * 90f, // -90 deg to +90 deg visual rotation
        label = "wheelRotation"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NovaDarkBackground)
            .padding(12.dp)
    ) {
        // Top HUD Bar
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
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

            // Center Calibration Button
            Button(
                onClick = { gyro.calibrateNeutral() },
                colors = ButtonDefaults.buttonColors(containerColor = NovaSurfaceElevated),
                border = androidx.compose.foundation.BorderStroke(1.dp, NovaCyan),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text("🎯 Calibrate Center", color = NovaCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }

            // Latency HUD
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(NovaSurfaceElevated)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "${String.format("%.1f", latencyMs)}ms",
                    color = NovaGreen,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Center Steering Wheel Visualizer
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .size(180.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.size(170.dp)) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val radius = size.width / 2f - 8.dp.toPx()

                rotate(wheelRotation, pivot = center) {
                    // Outer rim
                    drawCircle(
                        color = NovaBorder,
                        radius = radius,
                        center = center,
                        style = Stroke(width = 16.dp.toPx())
                    )
                    // Neon rim accent
                    drawCircle(
                        color = NovaCyan,
                        radius = radius,
                        center = center,
                        style = Stroke(width = 3.dp.toPx())
                    )
                    // Steering top marker
                    drawCircle(
                        color = NovaMagenta,
                        radius = 8.dp.toPx(),
                        center = Offset(center.x, center.y - radius)
                    )
                    // Center Hub
                    drawCircle(
                        color = NovaSurfaceElevated,
                        radius = 28.dp.toPx(),
                        center = center
                    )
                    // Spokes
                    drawLine(
                        color = NovaCyan.copy(alpha = 0.7f),
                        start = center,
                        end = Offset(center.x - radius, center.y),
                        strokeWidth = 6.dp.toPx()
                    )
                    drawLine(
                        color = NovaCyan.copy(alpha = 0.7f),
                        start = center,
                        end = Offset(center.x + radius, center.y),
                        strokeWidth = 6.dp.toPx()
                    )
                    drawLine(
                        color = NovaCyan.copy(alpha = 0.7f),
                        start = center,
                        end = Offset(center.x, center.y + radius),
                        strokeWidth = 6.dp.toPx()
                    )
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "GEAR",
                    color = NovaTextSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (currentGear == 0) "N" else if (currentGear < 0) "R" else "$currentGear",
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Black
                )
            }
        }

        // Bottom Pedals & Controls: Left (Brake & Handbrake), Right (Throttle & Boost)
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            // LEFT: BRAKE & HANDBRAKE & GEAR DOWN
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.Start
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VirtualRectButton(
                        text = "▼ SHIFT-",
                        width = 80.dp,
                        height = 42.dp,
                        accentColor = NovaTextSecondary
                    ) { pressed ->
                        if (pressed && currentGear > -1) currentGear--
                    }
                    VirtualRectButton(
                        text = "HANDBRAKE",
                        width = 100.dp,
                        height = 42.dp,
                        accentColor = NovaYellow
                    ) { pressed ->
                        inputProcessor.setButton("X", pressed)
                    }
                }

                // Big Foot Brake Pedal
                VirtualRectButton(
                    text = "🛑 BRAKE",
                    width = 188.dp,
                    height = 90.dp,
                    accentColor = NovaMagenta
                ) { pressed ->
                    inputProcessor.setLeftTrigger(if (pressed) 1.0f else 0.0f)
                }
            }

            // RIGHT: THROTTLE & BOOST & GEAR UP
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.End
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VirtualRectButton(
                        text = "NITRO / A",
                        width = 100.dp,
                        height = 42.dp,
                        accentColor = NovaCyan
                    ) { pressed ->
                        inputProcessor.setButton("A", pressed)
                    }
                    VirtualRectButton(
                        text = "▲ SHIFT+",
                        width = 80.dp,
                        height = 42.dp,
                        accentColor = NovaTextSecondary
                    ) { pressed ->
                        if (pressed && currentGear < 6) currentGear++
                    }
                }

                // Big Accelerator Pedal
                VirtualRectButton(
                    text = "⚡ THROTTLE",
                    width = 188.dp,
                    height = 90.dp,
                    accentColor = NovaGreen
                ) { pressed ->
                    inputProcessor.setRightTrigger(if (pressed) 1.0f else 0.0f)
                }
            }
        }
    }
}
