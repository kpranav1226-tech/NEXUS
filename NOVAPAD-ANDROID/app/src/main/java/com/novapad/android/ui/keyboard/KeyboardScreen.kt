package com.novapad.android.ui.keyboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novapad.android.communication.ConnectionManager
import com.novapad.android.ui.components.VirtualButton
import com.novapad.android.ui.components.VirtualRectButton
import com.novapad.android.ui.theme.*

@Composable
fun KeyboardScreen(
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
        // Top HUD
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

            Text(
                text = "KEYBOARD & MOUSE MODE",
                color = NovaCyan,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp
            )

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

        // Main Layout: Left Keyboard Cluster, Right Trackpad Cluster
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 44.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            // LEFT: KEYBOARD KEYS
            Column(
                modifier = Modifier.width(280.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Top utility keys: ESC, TAB, E, R
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    VirtualRectButton(text = "ESC", width = 58.dp, height = 36.dp, accentColor = NovaMagenta) {
                        inputProcessor.setButton("DLeft", it) // mapped to bitfield
                    }
                    VirtualRectButton(text = "TAB", width = 58.dp, height = 36.dp, accentColor = NovaTextSecondary) {
                        inputProcessor.setButton("DRight", it)
                    }
                    VirtualRectButton(text = "E (Use)", width = 64.dp, height = 36.dp, accentColor = NovaCyan) {
                        inputProcessor.setButton("Select", it)
                    }
                    VirtualRectButton(text = "R (Reload)", width = 68.dp, height = 36.dp, accentColor = NovaYellow) {
                        inputProcessor.setButton("DUp", it)
                    }
                }

                // WASD Diamond Cluster
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(130.dp),
                    contentAlignment = Alignment.Center
                ) {
                    VirtualButton(
                        text = "W",
                        size = 46.dp,
                        modifier = Modifier.align(Alignment.TopCenter),
                        accentColor = NovaCyan
                    ) { inputProcessor.setButton("A", it) }

                    VirtualButton(
                        text = "S",
                        size = 46.dp,
                        modifier = Modifier.align(Alignment.BottomCenter),
                        accentColor = NovaCyan
                    ) { inputProcessor.setButton("X", it) }

                    VirtualButton(
                        text = "A",
                        size = 46.dp,
                        modifier = Modifier.align(Alignment.CenterStart),
                        accentColor = NovaCyan
                    ) { inputProcessor.setButton("B", it) }

                    VirtualButton(
                        text = "D",
                        size = 46.dp,
                        modifier = Modifier.align(Alignment.CenterEnd),
                        accentColor = NovaCyan
                    ) { inputProcessor.setButton("Y", it) }
                }

                // Bottom modifiers: CTRL, SHIFT, SPACE
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VirtualRectButton(text = "SHIFT", width = 70.dp, height = 40.dp, accentColor = NovaTextSecondary) {
                        inputProcessor.setButton("R1", it)
                    }
                    VirtualRectButton(text = "CTRL", width = 64.dp, height = 40.dp, accentColor = NovaTextSecondary) {
                        inputProcessor.setButton("L1", it)
                    }
                    VirtualRectButton(text = "␣ SPACE", width = 110.dp, height = 40.dp, accentColor = NovaCyan) {
                        inputProcessor.setButton("Start", it)
                    }
                }
            }

            // RIGHT: TRACKPAD & MOUSE BUTTONS
            Column(
                modifier = Modifier
                    .width(320.dp)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.End
            ) {
                // Virtual Trackpad
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(NovaSurfaceElevated)
                        .border(1.5.dp, NovaCyan.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                        .pointerInput(Unit) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                val mouseSensitivity = 1.4f
                                inputProcessor.addMouseDelta(
                                    dragAmount.x * mouseSensitivity,
                                    dragAmount.y * mouseSensitivity
                                )
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "🖱️ TRACKPAD",
                            color = NovaCyan.copy(alpha = 0.5f),
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                        Text(
                            text = "Slide to move PC cursor",
                            color = NovaTextSecondary.copy(alpha = 0.4f),
                            fontSize = 11.sp
                        )
                    }
                }

                // Mouse Click Bar: Left Click, Scroll, Right Click
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VirtualRectButton(
                        text = "LEFT CLICK",
                        width = 150.dp,
                        height = 54.dp,
                        accentColor = NovaCyan
                    ) { inputProcessor.setButton("MouseLeft", it) }

                    VirtualRectButton(
                        text = "RIGHT CLICK",
                        width = 150.dp,
                        height = 54.dp,
                        accentColor = NovaMagenta
                    ) { inputProcessor.setButton("MouseRight", it) }
                }
            }
        }
    }
}
