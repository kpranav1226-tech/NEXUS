package com.novapad.bthid.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.HealthAndSafety
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novapad.bthid.features.pcmonitor.MonitorConnectionState
import com.novapad.bthid.features.pcmonitor.PcMonitorClient
import com.novapad.bthid.ui.components.NexusActionRowCard
import com.novapad.bthid.ui.components.NexusPanel
import com.novapad.bthid.ui.components.NexusStatusDot
import com.novapad.bthid.ui.theme.NexusBackground
import com.novapad.bthid.ui.theme.NexusPrimary
import com.novapad.bthid.ui.theme.NexusSurface
import com.novapad.bthid.ui.theme.NexusTextPrimary
import com.novapad.bthid.ui.theme.NexusTextSecondary
import com.novapad.bthid.ui.theme.NexusWarning

@Composable
fun MyPcScreen(
    monitorClient: PcMonitorClient,
    onOpenMonitor: () -> Unit,
    onOpenConnections: () -> Unit,
    onBack: () -> Unit
) {
    val monState by monitorClient.uiState.collectAsState()
    val snap = monState.snapshot
    val isOnline = monState.connectionState == MonitorConnectionState.CONNECTED && snap != null
    var infoDialogTitle by remember { mutableStateOf<String?>(null) }
    var infoDialogBody by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NexusBackground)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = NexusTextPrimary)
            }
            Text("My PC", color = NexusTextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            NexusPanel(modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(Icons.Outlined.Computer, contentDescription = null, tint = NexusTextPrimary, modifier = Modifier.size(38.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = snap?.hardware?.hostname ?: "No Windows PC Connected",
                            color = NexusTextPrimary,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = snap?.hardware?.os ?: "Pair with NEXUS Companion to inspect PC",
                            color = NexusTextSecondary,
                            fontSize = 13.sp
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(top = 4.dp)
                        ) {
                            NexusStatusDot(active = isOnline, size = 7.dp)
                            Text(
                                text = if (isOnline) "Online" else monState.connectionState.label,
                                color = if (isOnline) NexusPrimary else NexusTextSecondary,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }

            NexusActionRowCard(
                title = "System Information",
                subtitle = snap?.hardware?.let { "${it.architecture} · ${it.motherboard}" } ?: "Unavailable (connect PC)",
                icon = Icons.Outlined.Memory,
                onClick = {
                    infoDialogTitle = "System Information"
                    infoDialogBody = if (snap != null) {
                        "Hostname: ${snap.hardware.hostname}\nOS: ${snap.hardware.os} (${snap.hardware.osVersion})\nArch: ${snap.hardware.architecture}\nCPU: ${snap.cpu.model}\nMotherboard: ${snap.hardware.motherboard}\nBIOS: ${snap.hardware.bios}"
                    } else {
                        "Unavailable: Connect to NEXUS Windows Companion first."
                    }
                }
            )
            NexusActionRowCard(
                title = "Running Processes",
                subtitle = snap?.let { "${it.processes.size} sampled processes" } ?: "Connect PC to view",
                icon = Icons.Outlined.Apps,
                onClick = onOpenMonitor
            )
            NexusActionRowCard(
                title = "Startup Programs",
                subtitle = "Unavailable (read-only companion scope)",
                icon = Icons.Outlined.PowerSettingsNew,
                statusBadge = "Unavailable",
                statusColor = NexusWarning,
                onClick = {
                    infoDialogTitle = "Startup Programs"
                    infoDialogBody = "Not exposed: NEXUS Companion enforces read-only telemetry (PC_OVERVIEW_READONLY) and does not enumerate startup registry entries."
                }
            )
            NexusActionRowCard(
                title = "Drivers & GPU Adapters",
                subtitle = snap?.gpu?.model ?: "Unavailable",
                icon = Icons.Outlined.Layers,
                onClick = {
                    infoDialogTitle = "Drivers & GPU Adapters"
                    infoDialogBody = if (snap != null && snap.hardware.gpuAdapters.isNotEmpty()) {
                        snap.hardware.gpuAdapters.joinToString("\n\n") {
                            "${it.name}\nDriver: ${it.driverVersion}"
                        }
                    } else {
                        "No GPU driver details received yet."
                    }
                }
            )
            NexusActionRowCard(
                title = "System Health",
                subtitle = if (isOnline) "View live subsystem health & alerts" else "Disconnected",
                icon = Icons.Outlined.HealthAndSafety,
                statusBadge = if (isOnline) "Live" else "Offline",
                statusColor = if (isOnline) NexusPrimary else NexusWarning,
                onClick = onOpenMonitor
            )
            NexusActionRowCard(
                title = "Connection Details",
                subtitle = "Wi-Fi Direct, Same Wi-Fi, USB & Bluetooth",
                icon = Icons.Outlined.Wifi,
                onClick = onOpenConnections
            )
        }
    }

    infoDialogTitle?.let { title ->
        AlertDialog(
            onDismissRequest = { infoDialogTitle = null },
            containerColor = NexusSurface,
            title = { Text(title, color = NexusTextPrimary, fontWeight = FontWeight.Bold) },
            text = { Text(infoDialogBody, color = NexusTextSecondary, fontSize = 13.sp, lineHeight = 19.sp) },
            confirmButton = {
                TextButton(onClick = { infoDialogTitle = null }) { Text("Close", color = NexusPrimary) }
            }
        )
    }
}
