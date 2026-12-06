package com.novapad.bthid.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novapad.bthid.bluetooth.BluetoothHidController
import com.novapad.bthid.bluetooth.HidConnectionState
import com.novapad.bthid.bluetooth.HidKeycodes
import com.novapad.bthid.bluetooth.HidProfileMode
import com.novapad.bthid.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun OnboardingScreen(
    hasPermissions: Boolean,
    onRequestPermissions: () -> Unit,
    onFinish: () -> Unit
) {
    var page by remember { mutableIntStateOf(0) }

    val titles = listOf(
        "Welcome to NEXUS",
        "One App. Three Controls.",
        "Bluetooth HID & Compatibility",
        "Ready to Connect"
    )
    val descriptions = listOf(
        "Turn your Android smartphone into a low-latency wireless Mouse, Mechanical Keyboard, and Console Gamepad.",
        "Switch seamlessly between a multi-touch Trackpad, 4-mode QWERTY Keyboard, and DualSense-inspired Gamepad in Portrait or Landscape.",
        "NEXUS uses standard Bluetooth HID Device profiles. Windows, macOS, Linux, and Android hosts recognize it natively. Note: PS5 consoles require Sony-authenticated hardware and are marked Experimental.",
        "Grant Bluetooth permissions so NEXUS can register as a wireless input peripheral and pair with your computer."
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NexusBackground)
            .padding(24.dp),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onFinish) {
                Text("Skip", color = NexusTextSecondary)
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.padding(horizontal = 8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(NexusPrimary.copy(alpha = 0.14f))
                    .border(1.5.dp, NexusPrimary, RoundedCornerShape(20.dp)),
                contentAlignment = Alignment.Center
            ) {
                when (page) {
                    0 -> NexusLogoMark(Modifier.size(40.dp))
                    1 -> Icon(Icons.Outlined.SportsEsports, null, tint = NexusPrimary, modifier = Modifier.size(36.dp))
                    2 -> Icon(Icons.Outlined.Bluetooth, null, tint = NexusPrimary, modifier = Modifier.size(36.dp))
                    else -> Icon(Icons.Outlined.CheckCircle, null, tint = NexusPrimary, modifier = Modifier.size(36.dp))
                }
            }

            Text(
                text = titles[page],
                color = NexusTextPrimary,
                fontSize = 24.sp,
                fontWeight = FontWeight.Black,
                textAlign = TextAlign.Center
            )
            Text(
                text = descriptions[page],
                color = NexusTextSecondary,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                textAlign = TextAlign.Center
            )

            if (page == 3 && !hasPermissions) {
                OutlinedButton(
                    onClick = onRequestPermissions,
                    border = BorderStroke(1.dp, NexusPrimary),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Grant Bluetooth Permissions", color = NexusPrimary, fontWeight = FontWeight.Bold)
                }
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(4) { idx ->
                    Box(
                        modifier = Modifier
                            .size(if (idx == page) 10.dp else 8.dp)
                            .clip(CircleShape)
                            .background(if (idx == page) NexusPrimary else NexusBorder)
                    )
                }
            }

            Button(
                onClick = {
                    if (page < 3) page++ else onFinish()
                },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = NexusPrimary),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(
                    text = if (page < 3) "Continue" else "Enter NEXUS",
                    color = NexusBackground,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            }
        }
    }
}

@Composable
fun DiagnosticsScreen(
    hidController: BluetoothHidController,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val connState by hidController.connectionState.collectAsState()
    val profileMode by hidController.profileMode.collectAsState()
    val connectedDevice by hidController.connectedDevice.collectAsState()
    val sentCount by hidController.sentCount.collectAsState()
    val errorCount by hidController.errorCount.collectAsState()
    val lastEvent by hidController.lastEventText.collectAsState()
    val connectedAt by hidController.connectedAtMs.collectAsState()

    var durationSec by remember { mutableLongStateOf(0L) }
    LaunchedEffect(connectedAt, connState) {
        while (connState == HidConnectionState.CONNECTED && connectedAt != null) {
            durationSec = (System.currentTimeMillis() - (connectedAt ?: System.currentTimeMillis())) / 1000L
            delay(1000L)
        }
        if (connState != HidConnectionState.CONNECTED) durationSec = 0L
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NexusBackground)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = NexusTextPrimary)
            }
            Text("Input Diagnostics", color = NexusTextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }

        DiagRow("Bluetooth Radio", if (hidController.isBluetoothEnabled) "Enabled" else "Disabled")
        DiagRow("HID Profile Mode", profileMode.label)
        DiagRow("Connection State", connState.name)
        DiagRow("Target Host", connectedDevice?.let { "${it.name} (${it.address})" } ?: "None")
        DiagRow("Session Duration", "${durationSec}s")
        DiagRow("Reports Sent", sentCount.toString())
        DiagRow("Transmission Errors", errorCount.toString(), highlightError = errorCount > 0)
        DiagRow("Last Event", lastEvent)

        Spacer(Modifier.height(4.dp))
        Text("Hardware Signal Tests", color = NexusPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    hidController.setProfileMode(HidProfileMode.COMBO)
                    scope.launch {
                        repeat(8) {
                            hidController.moveMouse(12, 0)
                            delay(20L)
                        }
                    }
                },
                modifier = Modifier.weight(1f),
                border = BorderStroke(1.dp, NexusPrimary),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("Test Mouse", color = NexusPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = {
                    hidController.setProfileMode(HidProfileMode.COMBO)
                    hidController.sendKeyTap(HidKeycodes.KEY_A, HidKeycodes.MOD_LEFT_SHIFT)
                },
                modifier = Modifier.weight(1f),
                border = BorderStroke(1.dp, NexusPrimary),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("Test Key 'A'", color = NexusPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = {
                    hidController.setProfileMode(HidProfileMode.GAMEPAD)
                    scope.launch {
                        hidController.setGamepadButton(1, true)
                        delay(120L)
                        hidController.setGamepadButton(1, false)
                    }
                },
                modifier = Modifier.weight(1f),
                border = BorderStroke(1.dp, NexusPrimary),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("Test Pad", color = NexusPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }

        Button(
            onClick = { hidController.emergencyReleaseAll() },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = NexusError.copy(alpha = 0.2f)),
            border = BorderStroke(1.dp, NexusError),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text("Emergency Release All Inputs", color = NexusError, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun DiagRow(label: String, value: String, highlightError: Boolean = false) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(NexusCard)
            .border(1.dp, NexusBorder, RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = NexusTextSecondary, fontSize = 12.sp)
        Text(
            text = value,
            color = if (highlightError) NexusError else NexusTextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
    }
}
