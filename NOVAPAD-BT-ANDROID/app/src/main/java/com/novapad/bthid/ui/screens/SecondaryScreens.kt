package com.novapad.bthid.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novapad.bthid.R
import com.novapad.bthid.audio.MechanicalSoundPlayer
import com.novapad.bthid.bluetooth.BluetoothHidController
import com.novapad.bthid.bluetooth.HidProfileMode
import com.novapad.bthid.model.MacroAction
import com.novapad.bthid.model.NexusSettings
import com.novapad.bthid.model.OrientationMode
import com.novapad.bthid.model.ThemeMode
import com.novapad.bthid.ui.theme.*

@Composable
fun DevicesScreen(
    hidController: BluetoothHidController,
    hasPermissions: Boolean,
    onRequestPermissions: () -> Unit,
    onMakeDiscoverable: () -> Unit,
    onEnableBluetooth: () -> Unit,
    onBack: () -> Unit = {}
) {
    val profileMode by hidController.profileMode.collectAsState()
    val connectedDevice by hidController.connectedDevice.collectAsState()
    val bondedDevices by hidController.bondedDevices.collectAsState()
    val statusMessage by hidController.statusMessage.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NexusBackground)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(36.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = NexusTextPrimary)
            }
            Text("Devices", color = NexusTextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
        Text(statusMessage, color = NexusTextSecondary, fontSize = 12.sp)

        // HID Profile Selector
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            HidProfileMode.entries.forEach { mode ->
                val selected = profileMode == mode
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) NexusPrimary.copy(alpha = 0.16f) else NexusCard)
                        .border(1.dp, if (selected) NexusPrimary else NexusBorder, RoundedCornerShape(12.dp))
                        .clickable { hidController.setProfileMode(mode) }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = mode.label,
                        color = if (selected) NexusPrimary else NexusTextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = {
                    if (!hasPermissions) onRequestPermissions()
                    else if (!hidController.isBluetoothEnabled) onEnableBluetooth()
                    else onMakeDiscoverable()
                },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = NexusPrimary),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Outlined.Visibility, null, tint = NexusBackground, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Make Discoverable", color = NexusBackground, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }

            OutlinedButton(
                onClick = {
                    hidController.initialize()
                    hidController.refreshBondedDevices()
                },
                border = BorderStroke(1.dp, NexusBorder),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Outlined.Refresh, contentDescription = "Refresh", tint = NexusPrimary)
            }
        }

        Text(
            "PAIRED DEVICES (${bondedDevices.size})",
            color = NexusTextSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )

        if (bondedDevices.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "No paired Bluetooth devices.\nTap Make Discoverable and pair from your PC or device.",
                    color = NexusTextSecondary,
                    fontSize = 13.sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(bondedDevices) { item ->
                    val isThisConnected = connectedDevice?.address == item.address
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(NexusCard)
                            .border(
                                1.dp,
                                if (isThisConnected) NexusPrimary else NexusBorder,
                                RoundedCornerShape(14.dp)
                            )
                            .clickable {
                                if (isThisConnected) hidController.disconnect()
                                else hidController.connect(item.device)
                            }
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.name, color = NexusTextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text(item.address, color = NexusTextSecondary, fontSize = 11.sp)
                        }
                        Text(
                            text = if (isThisConnected) "DISCONNECT" else "CONNECT",
                            color = if (isThisConnected) NexusError else NexusPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ProfilesMacrosScreen(
    settings: NexusSettings,
    hidController: BluetoothHidController,
    onRunMacro: (MacroAction) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NexusBackground)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Profiles & Macros", color = NexusTextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text(
            "Tap any macro to execute its key combination on the connected Bluetooth device.",
            color = NexusTextSecondary,
            fontSize = 12.sp
        )

        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(settings.macros) { macro ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(NexusCard)
                        .border(1.dp, NexusBorder, RoundedCornerShape(14.dp))
                        .clickable { onRunMacro(macro) }
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Outlined.Bolt, null, tint = NexusPrimary)
                        Column {
                            Text(macro.name, color = NexusTextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text(macro.shortcutLabel, color = NexusTextSecondary, fontSize = 12.sp)
                        }
                    }
                    Text("RUN", color = NexusPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(
    settings: NexusSettings,
    soundPlayer: MechanicalSoundPlayer,
    onOpenDevices: () -> Unit,
    onOpenConnections: () -> Unit = {},
    onOpenConnectionDiagnostics: () -> Unit = {},
    onOpenThemeStudio: () -> Unit = {},
    onOpenMonitoring: () -> Unit = {},
    onOpenMouseSettings: () -> Unit,
    onOpenAirMouseSettings: () -> Unit = {},
    onOpenKeyboardSettings: () -> Unit,
    onOpenGamepadSettings: () -> Unit,
    onOpenNavigationLayout: () -> Unit,
    onOrientationChanged: (OrientationMode) -> Unit,
    userName: String = "",
    onboardingCompleted: Boolean = true,
    onUpdateUserName: (String) -> Unit = {},
    onResetOnboarding: () -> Unit = {},
    onSwitchDeviceCategory: () -> Unit = {}
) {
    var showEditNameDialog by remember { mutableStateOf(false) }
    var editedName by remember(userName) { mutableStateOf(userName) }
    var nameError by remember { mutableStateOf<String?>(null) }
    var showResetConfirm by remember { mutableStateOf(false) }

    if (showEditNameDialog) {
        AlertDialog(
            onDismissRequest = { showEditNameDialog = false },
            containerColor = NexusCard,
            title = { Text("Edit Display Name", color = NexusTextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = editedName,
                        onValueChange = {
                            editedName = it
                            nameError = null
                        },
                        label = { Text("Display Name") },
                        singleLine = true,
                        isError = nameError != null
                    )
                    nameError?.let {
                        Text(it, color = NexusError, fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val (valid, err) = com.novapad.bthid.ecosystem.UserProfileRepository.validateName(editedName)
                        if (valid != null) {
                            onUpdateUserName(valid)
                            showEditNameDialog = false
                        } else {
                            nameError = err
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NexusPrimary, contentColor = Color.Black)
                ) { Text("Save", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showEditNameDialog = false }) {
                    Text("Cancel", color = NexusTextSecondary)
                }
            }
        )
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            containerColor = NexusCard,
            title = { Text("Reset Onboarding?", color = NexusTextPrimary, fontWeight = FontWeight.Bold) },
            text = { Text("This clears your saved display name and shows the welcome name setup on next start.", color = NexusTextSecondary) },
            confirmButton = {
                Button(
                    onClick = {
                        showResetConfirm = false
                        onResetOnboarding()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NexusError, contentColor = Color.White)
                ) { Text("Reset", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text("Cancel", color = NexusTextSecondary)
                }
            }
        )
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NexusBackground)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Settings", color = NexusTextPrimary, fontSize = 24.sp, fontWeight = FontWeight.Bold)

        // Profile & Onboarding Section
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(NexusCard)
                .border(1.dp, NexusBorder, RoundedCornerShape(14.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Profile", color = NexusTextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    Text(userName.ifBlank { "Not set" }, color = NexusTextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "Onboarding: ${if (onboardingCompleted) "Completed" else "Pending"}",
                        color = NexusPrimary,
                        fontSize = 11.sp
                    )
                }
                OutlinedButton(onClick = {
                    editedName = userName
                    nameError = null
                    showEditNameDialog = true
                }) { Text("Edit Name", fontSize = 12.sp) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onSwitchDeviceCategory, modifier = Modifier.weight(1f)) {
                    Text("Switch Target Type", fontSize = 11.sp)
                }
                OutlinedButton(onClick = { showResetConfirm = true }, modifier = Modifier.weight(1f)) {
                    Text("Reset Onboarding", color = NexusError, fontSize = 11.sp)
                }
            }
        }

        SettingsNavRow("Appearance", "Themes, dark mode, accent & textures", Icons.Outlined.Palette, onOpenThemeStudio)
        SettingsNavRow("Connection", "QR pairing, Wi-Fi Direct, USB, Bluetooth", Icons.Outlined.Wifi, onOpenConnections)
        SettingsNavRow("Monitoring & Alerts", "Refresh rate, graph history & alert thresholds", Icons.Outlined.Analytics, onOpenMonitoring)
        SettingsNavRow("Mouse & Touchpad", "Cursor sensitivity, scroll & multi-finger gestures", Icons.Outlined.Mouse, onOpenMouseSettings)
        SettingsNavRow("Air Mouse Settings", "Gyro DPI, volume click, stabilization & profiles", Icons.Outlined.ScreenRotation, onOpenAirMouseSettings)
        SettingsNavRow("Privacy & Security", "Trusted devices, TLS & revocation", Icons.Outlined.Security, onOpenConnectionDiagnostics)
        SettingsNavRow("Keyboard Settings", "Mechanical sound, macros & cursor", Icons.Outlined.Keyboard, onOpenKeyboardSettings)
        SettingsNavRow("Controller Layout", "Gamepad deadzone, curves, compatibility", Icons.Outlined.Gamepad, onOpenGamepadSettings)
        SettingsNavRow("Bluetooth Devices", "Pair / Manage Bluetooth HID devices", Icons.Outlined.Bluetooth, onOpenDevices)

        Text("Advanced & Personalization", color = NexusTextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 4.dp))
        SettingsNavRow("Navigation Layout", "Reorder panels, left/right rail & bar placement", Icons.Outlined.DashboardCustomize, onOpenNavigationLayout)

        // Haptic Feedback Toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(NexusCard)
                .border(1.dp, NexusBorder, RoundedCornerShape(14.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Outlined.Vibration, null, tint = NexusPrimary)
                Text("Haptic Feedback", color = NexusTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
            Switch(
                checked = settings.hapticEnabled,
                onCheckedChange = {
                    settings.hapticEnabled = it
                    settings.save()
                },
                colors = SwitchDefaults.colors(checkedThumbColor = NexusBackground, checkedTrackColor = NexusPrimary)
            )
        }

        // Orientation Lock Selector
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(NexusCard)
                .border(1.dp, NexusBorder, RoundedCornerShape(14.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Outlined.ScreenRotation, null, tint = NexusPrimary)
                Text("Orientation", color = NexusTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OrientationMode.entries.forEach { mode ->
                    val selected = settings.orientationMode == mode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) NexusPrimary else NexusSurface)
                            .border(1.dp, if (selected) NexusPrimary else NexusBorder, RoundedCornerShape(10.dp))
                            .clickable {
                                settings.orientationMode = mode
                                settings.save()
                                onOrientationChanged(mode)
                            }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = mode.label,
                            color = if (selected) NexusBackground else NexusTextSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // About NEXUS
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(NexusCard)
                .border(1.dp, NexusBorder, RoundedCornerShape(14.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.Black)
                    .padding(vertical = 8.dp, horizontal = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.nexus_logo_horizontal),
                    contentDescription = "NEXUS Wireless Control Hub",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(72.dp)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Outlined.Info, null, tint = NexusPrimary)
                    Text("About NEXUS", color = NexusTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
                Text("v1.0.0", color = NexusTextSecondary, fontSize = 12.sp)
            }
        }
    }
}

@Composable
fun SubSettingsScreen(
    title: String,
    onBack: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NexusBackground)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = NexusTextPrimary)
            }
            Text(title, color = NexusTextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content
        )
    }
}

@Composable
fun SettingsToggleCard(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(NexusCard)
            .border(1.dp, NexusBorder, RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = NexusTextPrimary, fontSize = 14.sp)
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = NexusBackground, checkedTrackColor = NexusPrimary)
        )
    }
}

@Composable
fun SettingsSliderCard(label: String, valueText: String, value: Float, range: ClosedFloatingPointRange<Float>, onValueChange: (Float) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(NexusCard)
            .border(1.dp, NexusBorder, RoundedCornerShape(14.dp))
            .padding(14.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = NexusTextPrimary, fontSize = 14.sp)
            Text(valueText, color = NexusPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = NexusPrimary, activeTrackColor = NexusPrimary)
        )
    }
}

@Composable
private fun SettingsNavRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(NexusCard)
            .border(1.dp, NexusBorder, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(icon, contentDescription = null, tint = NexusTextSecondary, modifier = Modifier.size(20.dp))
            Column {
                Text(title, color = NexusTextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text(subtitle, color = NexusTextSecondary, fontSize = 11.sp)
            }
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = NexusTextSecondary)
    }
}
