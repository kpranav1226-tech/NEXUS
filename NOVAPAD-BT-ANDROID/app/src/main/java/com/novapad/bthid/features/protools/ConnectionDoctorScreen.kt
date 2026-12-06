package com.novapad.bthid.features.protools

import android.os.Build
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
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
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
fun ConnectionDoctorScreen(
    hidController: BluetoothHidController,
    repo: ProToolsRepository,
    hasPermissions: Boolean,
    onRequestPermissions: () -> Unit,
    onEnableBluetooth: () -> Unit,
    onMakeDiscoverable: () -> Unit,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current

    val connState by hidController.connectionState.collectAsState()
    val profileMode by hidController.profileMode.collectAsState()
    val connectedDevice by hidController.connectedDevice.collectAsState()
    val bondedDevices by hidController.bondedDevices.collectAsState()
    val sentCount by hidController.sentCount.collectAsState()
    val errorCount by hidController.errorCount.collectAsState()
    val lastEvent by hidController.lastEventText.collectAsState()

    var exportNote by remember { mutableStateOf<String?>(null) }

    val checks = listOf(
        DiagnosticCheckItem(
            title = "Bluetooth Radio",
            detail = if (hidController.isBluetoothEnabled) "Enabled" else "Disabled",
            status = if (hidController.isBluetoothEnabled) DiagnosticStatus.WORKING else DiagnosticStatus.ERROR,
            fixSuggestion = if (!hidController.isBluetoothEnabled) "Enable Bluetooth on this phone." else null
        ),
        DiagnosticCheckItem(
            title = "Bluetooth Runtime Permissions",
            detail = if (hasPermissions) "Granted" else "Denied",
            status = if (hasPermissions) DiagnosticStatus.WORKING else DiagnosticStatus.ERROR,
            fixSuggestion = if (!hasPermissions) "Grant BLUETOOTH_CONNECT & BLUETOOTH_ADVERTISE." else null
        ),
        DiagnosticCheckItem(
            title = "HID Profile Registration",
            detail = when (connState) {
                HidConnectionState.READY,
                HidConnectionState.CONNECTING,
                HidConnectionState.CONNECTED -> "Registered (${profileMode.label})"
                HidConnectionState.REGISTERING -> "Registering..."
                HidConnectionState.UNINITIALIZED -> "Not Registered"
            },
            status = when (connState) {
                HidConnectionState.READY,
                HidConnectionState.CONNECTING,
                HidConnectionState.CONNECTED -> DiagnosticStatus.WORKING
                HidConnectionState.REGISTERING -> DiagnosticStatus.WARNING
                HidConnectionState.UNINITIALIZED -> DiagnosticStatus.ERROR
            },
            fixSuggestion = if (connState == HidConnectionState.UNINITIALIZED) "Tap Re-Initialize HID." else null
        ),
        DiagnosticCheckItem(
            title = "Paired Devices",
            detail = "${bondedDevices.size} bonded host(s)",
            status = if (bondedDevices.isNotEmpty()) DiagnosticStatus.WORKING else DiagnosticStatus.WARNING,
            fixSuggestion = if (bondedDevices.isEmpty()) "Tap Make Discoverable and pair from your PC." else null
        ),
        DiagnosticCheckItem(
            title = "Active HID Connection",
            detail = if (connState == HidConnectionState.CONNECTED) {
                "Connected to ${connectedDevice?.name ?: "Host"}"
            } else {
                "Not connected (${connState.name})"
            },
            status = if (connState == HidConnectionState.CONNECTED) DiagnosticStatus.WORKING else DiagnosticStatus.WARNING,
            fixSuggestion = if (connState != HidConnectionState.CONNECTED) "Select a paired host in Devices to connect." else null
        ),
        DiagnosticCheckItem(
            title = "HID Report Transmission",
            detail = "Sent: $sentCount  •  Errors: $errorCount  •  Last: $lastEvent",
            status = when {
                errorCount > 0 -> DiagnosticStatus.ERROR
                sentCount > 0 -> DiagnosticStatus.WORKING
                else -> DiagnosticStatus.NOT_TESTED
            }
        )
    )

    val issueCount = checks.count { it.status == DiagnosticStatus.ERROR || it.status == DiagnosticStatus.WARNING }
    LaunchedEffect(issueCount, connState) {
        repo.saveDiagnosticSummary(
            if (issueCount == 0) "All checks healthy (${connectedDevice?.name ?: "Ready"})"
            else "$issueCount item(s) need attention"
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NexusBackground)
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                IconButton(onClick = onBack, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = NexusTextPrimary)
                }
                Text("Connection Doctor", color = NexusTextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
            TextButton(onClick = {
                val report = buildString {
                    appendLine("NEXUS Connection Doctor Report")
                    appendLine("Android SDK: ${Build.VERSION.SDK_INT} (${Build.MODEL})")
                    appendLine("NEXUS Version: 1.0.0")
                    checks.forEach { c ->
                        appendLine("[${c.status.name}] ${c.title}: ${c.detail}")
                        c.fixSuggestion?.let { appendLine("  Fix: $it") }
                    }
                }
                clipboard.setText(AnnotatedString(report))
                exportNote = "Diagnostic report copied to clipboard"
            }) {
                Text("Export", color = NexusPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        exportNote?.let {
            Text(it, color = NexusPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }

        // Checks List
        checks.forEach { check ->
            val dotColor = when (check.status) {
                DiagnosticStatus.WORKING -> NexusPrimary
                DiagnosticStatus.WARNING -> NexusWarning
                DiagnosticStatus.ERROR -> NexusError
                DiagnosticStatus.NOT_TESTED -> NexusTextSecondary
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(NexusCard)
                    .border(1.dp, NexusBorder, RoundedCornerShape(12.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(check.title, color = NexusTextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(dotColor))
                }
                Text(check.detail, color = NexusTextSecondary, fontSize = 12.sp)
                check.fixSuggestion?.let {
                    Text("Fix: $it", color = NexusWarning, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                }
            }
        }

        // Quick Recovery Actions
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!hidController.isBluetoothEnabled) {
                Button(onClick = onEnableBluetooth, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = NexusPrimary)) {
                    Text("Enable BT", color = NexusBackground, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            } else if (!hasPermissions) {
                Button(onClick = onRequestPermissions, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = NexusPrimary)) {
                    Text("Grant Perms", color = NexusBackground, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            } else {
                OutlinedButton(
                    onClick = { hidController.initialize() },
                    modifier = Modifier.weight(1f),
                    border = BorderStroke(1.dp, NexusPrimary)
                ) {
                    Text("Re-Init HID", color = NexusPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onMakeDiscoverable,
                    modifier = Modifier.weight(1f),
                    border = BorderStroke(1.dp, NexusBorder)
                ) {
                    Text("Discoverable", color = NexusTextPrimary, fontSize = 12.sp)
                }
            }
        }

        // Hardware Input Tests
        Text("Live HID Signal Verification", color = NexusPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    hidController.setProfileMode(HidProfileMode.COMBO)
                    scope.launch {
                        repeat(6) { hidController.moveMouse(10, 0); delay(20L) }
                    }
                },
                modifier = Modifier.weight(1f),
                border = BorderStroke(1.dp, NexusBorder)
            ) {
                Text("Mouse", color = NexusPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = {
                    hidController.setProfileMode(HidProfileMode.COMBO)
                    hidController.sendKeyTap(HidKeycodes.KEY_A)
                },
                modifier = Modifier.weight(1f),
                border = BorderStroke(1.dp, NexusBorder)
            ) {
                Text("Key 'a'", color = NexusPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = {
                    hidController.setProfileMode(HidProfileMode.GAMEPAD)
                    scope.launch {
                        hidController.setGamepadButton(1, true)
                        delay(100L)
                        hidController.setGamepadButton(1, false)
                    }
                },
                modifier = Modifier.weight(1f),
                border = BorderStroke(1.dp, NexusBorder)
            ) {
                Text("Gamepad", color = NexusPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
