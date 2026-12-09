package com.novapad.bthid.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Air
import androidx.compose.material.icons.outlined.CoPresent
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.Mouse
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.VolumeDown
import androidx.compose.material.icons.outlined.VolumeOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novapad.bthid.bluetooth.BluetoothHidController
import com.novapad.bthid.bluetooth.HidConnectionState
import com.novapad.bthid.bluetooth.HidProfileMode
import com.novapad.bthid.features.pcmonitor.MonitorConnectionState
import com.novapad.bthid.features.pcmonitor.PcMonitorClient
import com.novapad.bthid.ui.components.NexusPanel
import com.novapad.bthid.ui.components.NexusSecondaryButton
import com.novapad.bthid.ui.components.NexusStatusDot
import com.novapad.bthid.ui.components.NexusWaveMeshBackground
import com.novapad.bthid.ui.theme.NexusBackground
import com.novapad.bthid.ui.theme.NexusBorder
import com.novapad.bthid.ui.theme.NexusCard
import com.novapad.bthid.ui.theme.NexusError
import com.novapad.bthid.ui.theme.NexusPrimary
import com.novapad.bthid.ui.theme.NexusSurface
import com.novapad.bthid.ui.theme.NexusTextPrimary
import com.novapad.bthid.ui.theme.NexusTextSecondary

@Composable
fun ControlHubScreen(
    hidController: BluetoothHidController,
    monitorClient: PcMonitorClient,
    onOpenTouchpad: () -> Unit,
    onOpenKeyboard: () -> Unit,
    onOpenAirMouse: () -> Unit,
    onOpenGamepad: () -> Unit,
    onOpenMyPc: () -> Unit
) {
    val hidState by hidController.connectionState.collectAsState()
    val btDevice by hidController.connectedDevice.collectAsState()
    val monState by monitorClient.uiState.collectAsState()

    var showMediaSheet by remember { mutableStateOf(false) }
    var showPowerSheet by remember { mutableStateOf(false) }
    var showPresenterSheet by remember { mutableStateOf(false) }
    var pendingPowerConfirm by remember { mutableStateOf<String?>(null) }

    val btConnected = hidState == HidConnectionState.CONNECTED
    val monConnected = monState.connectionState == MonitorConnectionState.CONNECTED
    val pcTitle = monState.snapshot?.hardware?.hostname
        ?: runCatching { btDevice?.name }.getOrNull()
        ?: "No PC Connected"
    val statusText = when {
        btConnected && monConnected -> "BT HID + Wi-Fi Companion Connected"
        btConnected -> "Bluetooth HID Connected"
        monConnected -> "Wi-Fi Companion Connected (BT Disconnected)"
        else -> "Disconnected"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NexusBackground)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column {
            Text("Control", color = NexusTextPrimary, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Text("Control your PC wirelessly", color = NexusTextSecondary, fontSize = 13.sp)
        }

        // Connected PC Header Card -> My PC
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(NexusCard)
                .border(1.dp, NexusBorder, RoundedCornerShape(16.dp))
                .clickable(onClick = onOpenMyPc)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(Icons.Outlined.Computer, contentDescription = null, tint = NexusTextPrimary, modifier = Modifier.size(26.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(pcTitle, color = NexusTextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    NexusStatusDot(active = btConnected || monConnected, size = 7.dp)
                    Text(statusText, color = NexusTextSecondary, fontSize = 12.sp)
                }
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "My PC", tint = NexusTextSecondary)
        }

        // 2-Column 3-Row Control Grid
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ControlGridTile("Touchpad", Icons.Outlined.TouchApp, Modifier.weight(1f), onOpenTouchpad)
            ControlGridTile("Keyboard", Icons.Outlined.Keyboard, Modifier.weight(1f), onOpenKeyboard)
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ControlGridTile("Media", Icons.Outlined.PlayArrow, Modifier.weight(1f)) { showMediaSheet = true }
            ControlGridTile("Power", Icons.Outlined.PowerSettingsNew, Modifier.weight(1f)) { showPowerSheet = true }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ControlGridTile("Gamepad", Icons.Outlined.SportsEsports, Modifier.weight(1f), onOpenGamepad)
            ControlGridTile("Presenter", Icons.Outlined.CoPresent, Modifier.weight(1f)) { showPresenterSheet = true }
        }

        // Air Mouse Quick Row
        NexusPanel(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenAirMouse),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Outlined.Mouse, contentDescription = null, tint = NexusPrimary)
                    Column {
                        Text("Gyroscope Air Mouse", color = NexusTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text("Motion cursor & volume-button clicking", color = NexusTextSecondary, fontSize = 12.sp)
                    }
                }
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = NexusTextSecondary)
            }
        }
    }

    if (showMediaSheet) {
        AlertDialog(
            onDismissRequest = { showMediaSheet = false },
            containerColor = NexusSurface,
            title = { Text("Media & Volume (Bluetooth HID)", color = NexusTextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (btConnected) "Sending HID keyboard/media keys to $pcTitle" else "Connect Bluetooth HID first to control media.",
                        color = NexusTextSecondary,
                        fontSize = 12.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NexusSecondaryButton("Prev", onClick = {
                            hidController.setProfileMode(HidProfileMode.COMBO)
                            hidController.sendKeyTap(0x50.toByte()) // Left Arrow
                        }, modifier = Modifier.weight(1f))
                        NexusSecondaryButton("Play/Pause", onClick = {
                            hidController.setProfileMode(HidProfileMode.COMBO)
                            hidController.sendKeyTap(0x2C.toByte()) // Spacebar
                        }, modifier = Modifier.weight(1.3f))
                        NexusSecondaryButton("Next", onClick = {
                            hidController.setProfileMode(HidProfileMode.COMBO)
                            hidController.sendKeyTap(0x4F.toByte()) // Right Arrow
                        }, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NexusSecondaryButton("Vol -", onClick = {
                            hidController.setProfileMode(HidProfileMode.COMBO)
                            hidController.sendKeyTap(0x81.toByte()) // HID Volume Down
                        }, modifier = Modifier.weight(1f))
                        NexusSecondaryButton("Mute", onClick = {
                            hidController.setProfileMode(HidProfileMode.COMBO)
                            hidController.sendKeyTap(0x7F.toByte()) // HID Mute
                        }, modifier = Modifier.weight(1f))
                        NexusSecondaryButton("Vol +", onClick = {
                            hidController.setProfileMode(HidProfileMode.COMBO)
                            hidController.sendKeyTap(0x80.toByte()) // HID Volume Up
                        }, modifier = Modifier.weight(1f))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showMediaSheet = false }) { Text("Done", color = NexusPrimary) }
            }
        )
    }

    if (showPowerSheet) {
        AlertDialog(
            onDismissRequest = { showPowerSheet = false },
            containerColor = NexusSurface,
            title = { Text("Power Actions", color = NexusTextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Lock PC uses Windows Companion or Win+L via Bluetooth HID. Sleep, Restart, and Shutdown are blocked in read-only Companion mode unless explicitly enabled on Windows.",
                        color = NexusTextSecondary,
                        fontSize = 12.sp
                    )
                    NexusSecondaryButton("Lock Workstation (Win+L)", onClick = {
                        pendingPowerConfirm = "LOCK"
                    }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                TextButton(onClick = { showPowerSheet = false }) { Text("Close", color = NexusPrimary) }
            }
        )
    }

    pendingPowerConfirm?.let { action ->
        AlertDialog(
            onDismissRequest = { pendingPowerConfirm = null },
            containerColor = NexusSurface,
            title = { Text("Confirm $action", color = NexusError, fontWeight = FontWeight.Bold) },
            text = { Text("Send Lock Workstation (Win+L) over Bluetooth HID?", color = NexusTextSecondary) },
            confirmButton = {
                TextButton(onClick = {
                    hidController.setProfileMode(HidProfileMode.COMBO)
                    hidController.sendKeyTap(0x0F, 0x08) // Win + L
                    pendingPowerConfirm = null
                    showPowerSheet = false
                }) { Text("Confirm", color = NexusError) }
            },
            dismissButton = {
                TextButton(onClick = { pendingPowerConfirm = null }) { Text("Cancel", color = NexusTextSecondary) }
            }
        )
    }

    if (showPresenterSheet) {
        AlertDialog(
            onDismissRequest = { showPresenterSheet = false },
            containerColor = NexusSurface,
            title = { Text("Presenter Controls", color = NexusTextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NexusSecondaryButton("Prev Slide", onClick = {
                            hidController.setProfileMode(HidProfileMode.COMBO)
                            hidController.sendKeyTap(0x50, 0x00) // Left Arrow
                        }, modifier = Modifier.weight(1f))
                        NexusSecondaryButton("Next Slide", onClick = {
                            hidController.setProfileMode(HidProfileMode.COMBO)
                            hidController.sendKeyTap(0x4F, 0x00) // Right Arrow
                        }, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NexusSecondaryButton("Start (F5)", onClick = {
                            hidController.setProfileMode(HidProfileMode.COMBO)
                            hidController.sendKeyTap(0x3E, 0x00) // F5
                        }, modifier = Modifier.weight(1f))
                        NexusSecondaryButton("Black (B)", onClick = {
                            hidController.setProfileMode(HidProfileMode.COMBO)
                            hidController.sendKeyTap(0x05, 0x00) // B
                        }, modifier = Modifier.weight(1f))
                    }
                    NexusSecondaryButton("Open Air Mouse Pointer", onClick = {
                        showPresenterSheet = false
                        onOpenAirMouse()
                    }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                TextButton(onClick = { showPresenterSheet = false }) { Text("Done", color = NexusPrimary) }
            }
        )
    }
}

@Composable
private fun ControlGridTile(
    label: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(124.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(NexusCard)
            .border(1.dp, NexusBorder, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
    ) {
        NexusWaveMeshBackground(modifier = Modifier.fillMaxSize())
        Column(
            modifier = Modifier.fillMaxSize().padding(14.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(icon, contentDescription = label, tint = NexusTextPrimary, modifier = Modifier.size(30.dp))
            Spacer(Modifier.height(10.dp))
            Text(label, color = NexusTextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
        }
    }
}
