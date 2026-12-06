package com.novapad.bthid.features.protools

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novapad.bthid.bluetooth.BluetoothHidController
import com.novapad.bthid.bluetooth.HidConnectionState
import com.novapad.bthid.ui.screens.NexusLogoMark
import com.novapad.bthid.ui.theme.*

@Composable
fun ProToolsDashboardScreen(
    hidController: BluetoothHidController,
    repo: ProToolsRepository,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenLayoutStudio: () -> Unit,
    onOpenCalibrationLab: () -> Unit,
    onOpenMacroStudio: () -> Unit,
    onOpenConnectionDoctor: () -> Unit
) {
    val connState by hidController.connectionState.collectAsState()
    val connectedDevice by hidController.connectedDevice.collectAsState()
    val isConnected = connState == HidConnectionState.CONNECTED

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NexusBackground)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(onClick = onBack, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = NexusTextPrimary)
                }
                NexusLogoMark(Modifier.size(26.dp))
                Column {
                    Text("Pro Tools", color = NexusTextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Black)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(if (isConnected) NexusPrimary else NexusTextSecondary)
                        )
                        Text(
                            text = if (isConnected) (connectedDevice?.name ?: "Connected") else "Not Connected",
                            color = if (isConnected) NexusPrimary else NexusTextSecondary,
                            fontSize = 11.sp
                        )
                    }
                }
            }

            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Outlined.Settings, "Settings", tint = NexusTextSecondary)
            }
        }

        // Active Profile Strip (5 Shared Profiles)
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Active Profile", color = NexusTextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                repo.profilePresets.forEach { preset ->
                    val selected = repo.activeProfileId == preset.id
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) NexusPrimary else NexusCard)
                            .border(1.dp, if (selected) NexusPrimary else NexusBorder, RoundedCornerShape(10.dp))
                            .clickable { repo.applyProfilePreset(preset) }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = preset.name,
                            color = if (selected) NexusBackground else NexusTextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // 4 Pro Tools Cards
        ProToolCard(
            title = "Smart Layout Studio",
            description = "Design your own mouse, keyboard and controller layouts with snap-to-grid.",
            buttonLabel = "Open Studio",
            icon = Icons.Outlined.DashboardCustomize,
            onClick = onOpenLayoutStudio
        )
        ProToolCard(
            title = "Analog Calibration Lab",
            description = "Test and calibrate joystick sensitivity, radial dead zones and response curves.",
            buttonLabel = "Calibrate",
            icon = Icons.Outlined.Tune,
            onClick = onOpenCalibrationLab
        )
        ProToolCard(
            title = "Macro Studio",
            description = "Create custom keyboard shortcuts, mouse clicks and gamepad action sequences.",
            buttonLabel = "Open Macros",
            icon = Icons.Outlined.AccountTree,
            onClick = onOpenMacroStudio
        )
        ProToolCard(
            title = "Connection Doctor",
            description = "Diagnose Bluetooth connectivity, HID registration, report delivery and fixes.",
            buttonLabel = "Run Diagnostics",
            icon = Icons.Outlined.MonitorHeart,
            onClick = onOpenConnectionDoctor
        )

        // Summary Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(NexusCard)
                .border(1.dp, NexusBorder, RoundedCornerShape(16.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text("Ecosystem Summary", color = NexusPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Text("Saved Macros: ${repo.macroSequences.size}  •  Studio Controls: ${repo.layoutControls.size}", color = NexusTextPrimary, fontSize = 12.sp)
            Text("Last Diagnostic: ${repo.lastDiagnosticSummary}", color = NexusTextSecondary, fontSize = 12.sp)
        }
    }
}

@Composable
private fun ProToolCard(
    title: String,
    description: String,
    buttonLabel: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Brush.verticalGradient(listOf(NexusCard, NexusSurface)))
            .border(1.dp, NexusBorder, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f).padding(end = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(NexusPrimary.copy(alpha = 0.12f))
                    .border(1.dp, NexusPrimary.copy(alpha = 0.4f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = title, tint = NexusPrimary, modifier = Modifier.size(22.dp))
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, color = NexusTextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text(description, color = NexusTextSecondary, fontSize = 11.sp, lineHeight = 15.sp)
            }
        }

        OutlinedButton(
            onClick = onClick,
            border = BorderStroke(1.dp, NexusPrimary),
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Text(buttonLabel, color = NexusPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
    }
}
