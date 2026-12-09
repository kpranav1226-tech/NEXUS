package com.novapad.bthid.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.DashboardCustomize
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novapad.bthid.bluetooth.BluetoothHidController
import com.novapad.bthid.bluetooth.HidConnectionState
import com.novapad.bthid.features.navigation.NavPanelId
import com.novapad.bthid.features.navigation.NavigationLayoutSettings
import com.novapad.bthid.features.pcmonitor.GraphTimeRange
import com.novapad.bthid.features.pcmonitor.MonitorConnectionState
import com.novapad.bthid.features.pcmonitor.PcMonitorClient
import com.novapad.bthid.ui.components.NexusAreaSparkline
import com.novapad.bthid.ui.components.NexusCircularProgressRing
import com.novapad.bthid.ui.components.NexusStatusDot
import com.novapad.bthid.ui.components.NexusWaveMeshBackground
import com.novapad.bthid.ui.theme.*
import kotlin.math.roundToInt

@Composable
fun HomeScreen(
    hidController: BluetoothHidController,
    monitorClient: PcMonitorClient,
    userName: String,
    hasPermissions: Boolean,
    navPanelOrder: List<NavPanelId> = NavigationLayoutSettings.DEFAULT_ORDER,
    onRequestPermissions: () -> Unit,
    onOpenControl: () -> Unit,
    onOpenMyPc: () -> Unit,
    onOpenAutomation: () -> Unit,
    onOpenTools: () -> Unit,
    onOpenMonitor: () -> Unit,
    onOpenConnections: () -> Unit,
    onOpenThemeStudio: () -> Unit
) {
    val btState by hidController.connectionState.collectAsState()
    val btDevice by hidController.connectedDevice.collectAsState()
    val monState by monitorClient.uiState.collectAsState()

    val snap = monState.snapshot
    val monConnected = monState.connectionState == MonitorConnectionState.CONNECTED && snap != null
    val btConnected = btState == HidConnectionState.CONNECTED

    val displayName = userName.ifBlank { "User" }
    val pcName = snap?.hardware?.hostname
        ?: runCatching { btDevice?.name }.getOrNull()
        ?: "No PC Paired"
    val statusLine = when {
        monConnected && btConnected -> "$pcName • Connected (Wi-Fi + BT)"
        monConnected -> "$pcName • Connected"
        btConnected -> "$pcName • Bluetooth HID"
        else -> "Not Connected • Tap to pair"
    }

    val initials = displayName.trim().split(" ")
        .filter { it.isNotBlank() }
        .take(2)
        .joinToString("") { it.first().uppercaseChar().toString() }
        .ifBlank { "NX" }

    val netSamples = remember(monState.historyVersion) {
        monitorClient.history.samplesForRange(GraphTimeRange.FIVE_MIN).map { it.netDownKbps }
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
        // ── Top Section: NEXUS Logo + Controller + Bell + Profile Initials ──
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                NexusLogoMark(modifier = Modifier.size(30.dp))
                Column {
                    Text("NEXUS", color = NexusTextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text("Controller", color = NexusTextSecondary, fontSize = 11.sp)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                IconButton(onClick = onOpenConnections) {
                    Icon(Icons.Outlined.Notifications, contentDescription = "Connections & Alerts", tint = NexusTextPrimary)
                }
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(NexusCard)
                        .border(1.dp, NexusBorder, CircleShape)
                        .clickable(onClick = onOpenThemeStudio),
                    contentAlignment = Alignment.Center
                ) {
                    Text(initials, color = NexusTextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // ── Welcome Card with Mesh Texture ─────────────────────────────────
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(NexusCard)
                .border(1.dp, NexusBorder, RoundedCornerShape(18.dp))
                .clickable { if (monConnected) onOpenMyPc() else onOpenConnections() }
        ) {
            NexusWaveMeshBackground(modifier = Modifier.matchParentSize())
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("Welcome back,", color = NexusTextSecondary, fontSize = 14.sp)
                Text(displayName, color = NexusTextPrimary, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NexusStatusDot(active = monConnected || btConnected, size = 8.dp)
                    Text(
                        text = statusLine,
                        color = if (monConnected || btConnected) NexusTextPrimary else NexusTextSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        // ── 4 Hardware Summary Cards (CPU, GPU, RAM, Storage) ──────────────
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val cpuPct = if (monConnected) snap!!.cpu.utilizationPercent else null
            val gpuPct = if (monConnected) snap!!.gpu.utilizationPercent else null
            val ramPct = if (monConnected) snap!!.ram.usagePercent else null
            val storPct = if (monConnected) snap!!.storage.drives.firstOrNull()?.usagePercent else null

            HomeHardwareRingCard("CPU", cpuPct, Modifier.weight(1f), onOpenMonitor)
            HomeHardwareRingCard("GPU", gpuPct, Modifier.weight(1f), onOpenMonitor)
            HomeHardwareRingCard("RAM", ramPct, Modifier.weight(1f), onOpenMonitor)
            HomeHardwareRingCard("Storage", storPct, Modifier.weight(1f), onOpenMonitor)
        }

        // ── Network Card with Purple Area Sparkline ────────────────────────
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(NexusCard)
                .border(1.dp, NexusBorder, RoundedCornerShape(18.dp))
                .clickable(onClick = onOpenMonitor)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.Wifi, contentDescription = null, tint = NexusTextPrimary, modifier = Modifier.size(18.dp))
                    Text(
                        text = snap?.network?.wifiSsid ?: snap?.network?.interfaces?.firstOrNull()?.name ?: "Network",
                        color = NexusTextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                val upText = if (monConnected) formatRateShort(snap!!.network.uploadKbps) else "--"
                val dnText = if (monConnected) formatRateShort(snap!!.network.downloadKbps) else "--"
                Text(
                    text = "↑ $upText   ↓ $dnText",
                    color = NexusTextSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }
            if (netSamples.size >= 2) {
                NexusAreaSparkline(
                    values = netSamples,
                    lineColor = NexusGraphAccent,
                    modifier = Modifier.fillMaxWidth().height(54.dp)
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(NexusSurface),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (monConnected) "Collecting live network samples..." else "Connect Windows Companion for live network graph",
                        color = NexusTextMuted,
                        fontSize = 11.sp
                    )
                }
            }
        }

        // ── Quick-Action Row: Control, Files (My PC), Automation, Tools ─────
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            HomeQuickAction("Control", Icons.Outlined.SportsEsports, Modifier.weight(1f), onOpenControl)
            HomeQuickAction("My PC", Icons.Outlined.Computer, Modifier.weight(1f), onOpenMyPc)
            HomeQuickAction("Automation", Icons.Outlined.Bolt, Modifier.weight(1f), onOpenAutomation)
            HomeQuickAction("Tools", Icons.Outlined.DashboardCustomize, Modifier.weight(1f), onOpenTools)
        }
    }
}

@Composable
private fun HomeHardwareRingCard(
    title: String,
    percent: Float?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(NexusCard)
            .border(1.dp, NexusBorder, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(title, color = NexusTextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        NexusCircularProgressRing(
            progress = percent?.let { it / 100f },
            centerLabel = percent?.let { "${it.roundToInt()}%" } ?: "--",
            size = 46.dp,
            accentColor = if (percent != null) NexusPrimary else NexusTextMuted
        )
    }
}

@Composable
private fun HomeQuickAction(
    label: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(NexusCard)
            .border(1.dp, NexusBorder, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(icon, contentDescription = label, tint = NexusTextPrimary, modifier = Modifier.size(20.dp))
        Text(label, color = NexusTextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

@Composable
fun NexusLogoMark(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val pad = w * 0.14f
        drawLine(
            color = NexusPrimary,
            start = Offset(pad, h - pad),
            end = Offset(pad, pad),
            strokeWidth = w * 0.16f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = NexusPrimary,
            start = Offset(pad, pad),
            end = Offset(w - pad, h - pad),
            strokeWidth = w * 0.16f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = NexusPrimary,
            start = Offset(w - pad, h - pad),
            end = Offset(w - pad, pad),
            strokeWidth = w * 0.16f,
            cap = StrokeCap.Round
        )
    }
}

private fun formatRateShort(kbps: Float): String =
    if (kbps >= 1024f) String.format("%.1f MB/s", kbps / 1024f) else String.format("%.0f KB/s", kbps)
