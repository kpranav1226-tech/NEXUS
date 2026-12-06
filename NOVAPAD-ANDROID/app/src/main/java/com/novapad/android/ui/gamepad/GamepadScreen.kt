package com.novapad.android.ui.gamepad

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novapad.android.communication.ConnectionManager
import com.novapad.android.ui.components.VirtualButton
import com.novapad.android.ui.components.VirtualJoystick
import com.novapad.android.ui.components.VirtualRectButton
import com.novapad.android.ui.theme.*

@Composable
fun GamepadScreen(
    connectionManager: ConnectionManager,
    onNavigateBack: () -> Unit
) {
    val inputProcessor = connectionManager.inputProcessor
    val latencyMs by connectionManager.heartbeat.latencyMs.collectAsState()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NovaDarkBackground)
            .padding(12.dp)
    ) {
        // Top Center HUD Bar
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth(0.95f),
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

            // Shoulder Triggers Bar (L2, L1, R1, R2)
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VirtualRectButton(
                        text = "L2",
                        width = 64.dp,
                        height = 36.dp,
                        accentColor = NovaCyan
                    ) { pressed ->
                        inputProcessor.setLeftTrigger(if (pressed) 1.0f else 0.0f)
                    }
                    VirtualRectButton(
                        text = "L1",
                        width = 64.dp,
                        height = 36.dp,
                        accentColor = NovaCyan
                    ) { pressed ->
                        inputProcessor.setButton("L1", pressed)
                    }
                }

                // Center Select / Start
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    VirtualRectButton(
                        text = "SELECT",
                        width = 68.dp,
                        height = 30.dp,
                        accentColor = NovaTextSecondary
                    ) { pressed ->
                        inputProcessor.setButton("Select", pressed)
                    }
                    VirtualRectButton(
                        text = "START",
                        width = 68.dp,
                        height = 30.dp,
                        accentColor = NovaCyan
                    ) { pressed ->
                        inputProcessor.setButton("Start", pressed)
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VirtualRectButton(
                        text = "R1",
                        width = 64.dp,
                        height = 36.dp,
                        accentColor = NovaCyan
                    ) { pressed ->
                        inputProcessor.setButton("R1", pressed)
                    }
                    VirtualRectButton(
                        text = "R2",
                        width = 64.dp,
                        height = 36.dp,
                        accentColor = NovaCyan
                    ) { pressed ->
                        inputProcessor.setRightTrigger(if (pressed) 1.0f else 0.0f)
                    }
                }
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

        // Main Controller Area: Split Left & Right
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 48.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            // LEFT SIDE: D-Pad & Left Stick
            Row(
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // D-Pad Cross
                Box(
                    modifier = Modifier.size(130.dp),
                    contentAlignment = Alignment.Center
                ) {
                    // Up
                    VirtualButton(
                        text = "▲",
                        size = 40.dp,
                        modifier = Modifier.align(Alignment.TopCenter),
                        accentColor = NovaCyan,
                        fontSize = 14.sp
                    ) { pressed -> inputProcessor.setButton("DUp", pressed) }

                    // Down
                    VirtualButton(
                        text = "▼",
                        size = 40.dp,
                        modifier = Modifier.align(Alignment.BottomCenter),
                        accentColor = NovaCyan,
                        fontSize = 14.sp
                    ) { pressed -> inputProcessor.setButton("DDown", pressed) }

                    // Left
                    VirtualButton(
                        text = "◀",
                        size = 40.dp,
                        modifier = Modifier.align(Alignment.CenterStart),
                        accentColor = NovaCyan,
                        fontSize = 14.sp
                    ) { pressed -> inputProcessor.setButton("DLeft", pressed) }

                    // Right
                    VirtualButton(
                        text = "▶",
                        size = 40.dp,
                        modifier = Modifier.align(Alignment.CenterEnd),
                        accentColor = NovaCyan,
                        fontSize = 14.sp
                    ) { pressed -> inputProcessor.setButton("DRight", pressed) }
                }

                // Left Analog Joystick (L3 clickable)
                VirtualJoystick(
                    size = 140.dp,
                    onMove = { x, y ->
                        inputProcessor.setLeftStick(x, y)
                    },
                    onRelease = {
                        inputProcessor.setLeftStick(0f, 0f)
                    }
                )
            }

            // RIGHT SIDE: Right Stick & A/B/X/Y Buttons
            Row(
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Right Analog Joystick (R3 clickable)
                VirtualJoystick(
                    size = 140.dp,
                    onMove = { x, y ->
                        inputProcessor.setRightStick(x, y)
                    },
                    onRelease = {
                        inputProcessor.setRightStick(0f, 0f)
                    }
                )

                // Diamond A/B/X/Y Face Buttons
                Box(
                    modifier = Modifier.size(130.dp),
                    contentAlignment = Alignment.Center
                ) {
                    // Y (Top)
                    VirtualButton(
                        text = "Y",
                        size = 42.dp,
                        modifier = Modifier.align(Alignment.TopCenter),
                        accentColor = NovaYellow,
                        fontSize = 16.sp
                    ) { pressed -> inputProcessor.setButton("Y", pressed) }

                    // A (Bottom)
                    VirtualButton(
                        text = "A",
                        size = 42.dp,
                        modifier = Modifier.align(Alignment.BottomCenter),
                        accentColor = NovaGreen,
                        fontSize = 16.sp
                    ) { pressed -> inputProcessor.setButton("A", pressed) }

                    // X (Left)
                    VirtualButton(
                        text = "X",
                        size = 42.dp,
                        modifier = Modifier.align(Alignment.CenterStart),
                        accentColor = NovaCyan,
                        fontSize = 16.sp
                    ) { pressed -> inputProcessor.setButton("X", pressed) }

                    // B (Right)
                    VirtualButton(
                        text = "B",
                        size = 42.dp,
                        modifier = Modifier.align(Alignment.CenterEnd),
                        accentColor = NovaMagenta,
                        fontSize = 16.sp
                    ) { pressed -> inputProcessor.setButton("B", pressed) }
                }
            }
        }
    }
}
