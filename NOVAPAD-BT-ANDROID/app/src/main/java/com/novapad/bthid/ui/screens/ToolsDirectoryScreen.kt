package com.novapad.bthid.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.DevicesOther
import androidx.compose.material.icons.outlined.HealthAndSafety
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.MedicalServices
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.RocketLaunch
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novapad.bthid.ui.components.NexusActionRowCard
import com.novapad.bthid.ui.components.NexusWaveMeshBackground
import com.novapad.bthid.ui.theme.NexusBackground
import com.novapad.bthid.ui.theme.NexusTextPrimary
import com.novapad.bthid.ui.theme.NexusTextSecondary

@Composable
fun ToolsDirectoryScreen(
    onOpenMonitor: () -> Unit,
    onOpenMyPc: () -> Unit = onOpenMonitor,
    onOpenAutomation: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenConnectionDoctor: () -> Unit,
    onOpenDevices: () -> Unit,
    onOpenProTools: () -> Unit,
    onOpenMacros: () -> Unit,
    onOpenEcosystemDevices: () -> Unit = onOpenDevices,
    onOpenTransferHub: () -> Unit = {},
    onOpenMediaNotifications: () -> Unit = {},
    onOpenSecurityAudit: () -> Unit = {}
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NexusBackground)
            .statusBarsPadding()
    ) {
        NexusWaveMeshBackground(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .align(androidx.compose.ui.Alignment.BottomCenter)
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(modifier = Modifier.padding(bottom = 4.dp)) {
                Text("Tools", color = NexusTextPrimary, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Text("System tools & optimization", color = NexusTextSecondary, fontSize = 13.sp)
            }

            NexusActionRowCard(
                title = "Universal Devices & Peer Hub",
                subtitle = "Switch PC/Android targets, pair phones & Emergency Stop",
                icon = Icons.Outlined.DevicesOther,
                onClick = onOpenEcosystemDevices
            )
            NexusActionRowCard(
                title = "File Transfer & Clipboard",
                subtitle = "Multi-file SHA-256 transfers & user-initiated clipboard",
                icon = Icons.Outlined.SwapHoriz,
                onClick = onOpenTransferHub
            )
            NexusActionRowCard(
                title = "Phone Media, Screen & Alerts",
                subtitle = "Android peer telemetry, consent screen share & notifications",
                icon = Icons.Outlined.NotificationsActive,
                onClick = onOpenMediaNotifications
            )
            NexusActionRowCard(
                title = "Security & Audit Log",
                subtitle = "Device identity, replay protection & session audit",
                icon = Icons.Outlined.Security,
                onClick = onOpenSecurityAudit
            )
            NexusActionRowCard(
                title = "Performance Analyzer",
                subtitle = "Analyze live CPU, RAM, GPU & network graphs",
                icon = Icons.Outlined.Analytics,
                onClick = onOpenMonitor
            )
            NexusActionRowCard(
                title = "Pro Layout & Calibration",
                subtitle = "Smart Layout Studio & Analog Calibration Lab",
                icon = Icons.Outlined.RocketLaunch,
                onClick = onOpenProTools
            )
            NexusActionRowCard(
                title = "Health Center",
                subtitle = "Inspect PC subsystem health, hardware & status",
                icon = Icons.Outlined.HealthAndSafety,
                onClick = onOpenMyPc
            )
            NexusActionRowCard(
                title = "Automation",
                subtitle = "Run task profiles & mode presets",
                icon = Icons.Outlined.Bolt,
                onClick = onOpenAutomation
            )
            NexusActionRowCard(
                title = "Diagnostics",
                subtitle = "Inspect Wi-Fi Direct, USB, LAN & BT status",
                icon = Icons.Outlined.MedicalServices,
                onClick = onOpenDiagnostics
            )
            NexusActionRowCard(
                title = "Connection Doctor",
                subtitle = "Troubleshoot Bluetooth HID pairing & latency",
                icon = Icons.Outlined.Tune,
                onClick = onOpenConnectionDoctor
            )
            NexusActionRowCard(
                title = "Device Manager",
                subtitle = "Manage connected PCs & paired transports",
                icon = Icons.Outlined.Devices,
                onClick = onOpenDevices
            )
            NexusActionRowCard(
                title = "Macro Studio & History",
                subtitle = "Custom keyboard/mouse macros & execution",
                icon = Icons.Outlined.History,
                onClick = onOpenMacros
            )
        }
    }
}
