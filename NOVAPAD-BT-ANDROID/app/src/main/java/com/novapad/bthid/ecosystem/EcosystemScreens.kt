package com.novapad.bthid.ecosystem

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novapad.bthid.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private object NexusColors {
    val Background get() = NexusBackground
    val Card get() = NexusCard
    val ElevatedCard get() = NexusElevatedCard
    val Border get() = NexusBorder
    val NeonGreen get() = NexusPrimary
    val Cyan get() = NexusSecondary
    val TextPrimary get() = NexusTextPrimary
    val TextSecondary get() = NexusTextSecondary
    val TextMuted get() = NexusTextMuted
    val Warning get() = NexusWarning
    val Critical get() = NexusError
}

@Composable
fun EcosystemDevicesScreen(
    coordinator: NexusEcosystemCoordinator,
    onBack: () -> Unit,
    onOpenTransfer: () -> Unit,
    onOpenMediaNotifications: () -> Unit,
    onOpenSecurityAudit: () -> Unit,
    onOpenPcConnections: () -> Unit
) {
    val eco by coordinator.uiState.collectAsState()
    val peerHost by coordinator.peerServer.state.collectAsState()

    var manualHost by remember { mutableStateOf("") }
    var manualPort by remember { mutableStateOf(NexusPeerServer.DEFAULT_PEER_PORT.toString()) }
    var manualCode by remember { mutableStateOf("") }
    var oneSessionOnly by remember { mutableStateOf(false) }

    // Explicit approval dialog when another phone requests pairing
    peerHost.pendingApproval?.let { req ->
        AlertDialog(
            onDismissRequest = { coordinator.peerServer.resolveApproval(req.requestId, false) },
            containerColor = NexusColors.Card,
            title = { Text("Approve NEXUS Peer?", color = NexusColors.TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${req.peerName} (${req.peerModel}) wants to connect.", color = NexusColors.TextSecondary)
                    Text("IP: ${req.remoteIp} • Code: ${req.pairingCode}", color = NexusColors.NeonGreen, fontSize = 13.sp)
                }
            },
            confirmButton = {
                Button(
                    onClick = { coordinator.peerServer.resolveApproval(req.requestId, true) },
                    colors = ButtonDefaults.buttonColors(containerColor = NexusColors.NeonGreen, contentColor = Color.Black)
                ) { Text("Approve", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                OutlinedButton(onClick = { coordinator.peerServer.resolveApproval(req.requestId, false) }) {
                    Text("Reject", color = NexusColors.Critical)
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NexusColors.Background)
            .padding(16.dp)
    ) {
        EcoTopBar(
            title = "Universal Devices",
            subtitle = "Switch targets, pair phones & inspect capabilities",
            onBack = onBack,
            trailing = {
                IconButton(onClick = onOpenSecurityAudit) {
                    Icon(Icons.Outlined.Security, contentDescription = "Security Audit", tint = NexusColors.NeonGreen)
                }
            }
        )

        Spacer(Modifier.height(10.dp))

        // Emergency Stop All Connections
        Button(
            onClick = { coordinator.emergencyStopAllConnections() },
            colors = ButtonDefaults.buttonColors(containerColor = NexusColors.Critical, contentColor = Color.White),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().height(44.dp)
        ) {
            Icon(Icons.Outlined.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("EMERGENCY STOP ALL CONNECTIONS", fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }

        Spacer(Modifier.height(12.dp))

        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Active Target & Capability Manifest
            item {
                EcoCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                eco.activeTarget?.displayName ?: "No Active Target",
                                color = NexusColors.TextPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            )
                            Text(
                                "${eco.activeTargetType.label} • ${eco.connectionState.label}",
                                color = if (eco.connectionState == EcosystemConnectionState.CONNECTED) NexusColors.NeonGreen else NexusColors.TextSecondary,
                                fontSize = 12.sp
                            )
                            Text(eco.statusMessage, color = NexusColors.TextMuted, fontSize = 11.sp)
                        }
                        OutlinedButton(onClick = onOpenPcConnections) {
                            Text("PC Links", fontSize = 11.sp)
                        }
                    }

                    if (eco.resolvedCapabilities.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Text("Capability Manifest", color = NexusColors.TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(6.dp))
                        eco.resolvedCapabilities.take(8).forEach { cap ->
                            val badgeColor = when (cap.availability) {
                                CapabilityAvailability.ACTIVE,
                                CapabilityAvailability.AUTHORIZED,
                                CapabilityAvailability.CONNECTED -> NexusColors.NeonGreen
                                CapabilityAvailability.AVAILABLE,
                                CapabilityAvailability.SUPPORTED -> NexusColors.Cyan
                                CapabilityAvailability.UNAVAILABLE -> NexusColors.Warning
                                CapabilityAvailability.UNSUPPORTED -> NexusColors.TextMuted
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(cap.capability.title, color = NexusColors.TextPrimary, fontSize = 12.sp)
                                Text(cap.availability.label, color = badgeColor, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onOpenTransfer, modifier = Modifier.weight(1f)) {
                            Text("Transfer & Clip", fontSize = 11.sp)
                        }
                        OutlinedButton(onClick = onOpenMediaNotifications, modifier = Modifier.weight(1f)) {
                            Text("Phone & Media", fontSize = 11.sp)
                        }
                    }
                }
            }

            // Android-to-Android Peer Host Mode
            item {
                EcoCard {
                    Text("This Phone (Peer Host Mode)", color = NexusColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        peerHost.lastEvent,
                        color = if (peerHost.isRunning) NexusColors.NeonGreen else NexusColors.TextSecondary,
                        fontSize = 12.sp
                    )
                    if (peerHost.activePairingCode != null) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "One-time Pairing Code: ${peerHost.activePairingCode}",
                            color = NexusColors.NeonGreen,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                if (peerHost.isRunning) coordinator.peerServer.stop() else coordinator.peerServer.start()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (peerHost.isRunning) NexusColors.Critical else NexusColors.NeonGreen,
                                contentColor = if (peerHost.isRunning) Color.White else Color.Black
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (peerHost.isRunning) "Stop Host" else "Start Peer Host", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = {
                                if (!peerHost.isRunning) coordinator.peerServer.start()
                                coordinator.peerServer.generatePairingSession()
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("New Pair Code", fontSize = 12.sp)
                        }
                    }
                }
            }

            // Discover & Pair Another Android Phone
            item {
                EcoCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Pair Another Android Phone", color = NexusColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        TextButton(onClick = { coordinator.scanForAndroidPeers() }) {
                            Text(if (eco.isScanningPeers) "Scanning..." else "Scan LAN", color = NexusColors.NeonGreen, fontSize = 12.sp)
                        }
                    }

                    eco.discoveredPeers.forEach { peer ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(NexusColors.ElevatedCard)
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(peer.displayName, color = NexusColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Text("${peer.host}:${peer.port} • ${peer.osVersion}", color = NexusColors.TextSecondary, fontSize = 11.sp)
                            }
                            TextButton(onClick = {
                                manualHost = peer.host
                                manualPort = peer.port.toString()
                            }) {
                                Text("Select", color = NexusColors.NeonGreen, fontSize = 12.sp)
                            }
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = manualHost,
                        onValueChange = { manualHost = it },
                        label = { Text("Peer IP Address") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = manualPort,
                            onValueChange = { manualPort = it },
                            label = { Text("Port") },
                            singleLine = true,
                            modifier = Modifier.weight(0.4f)
                        )
                        OutlinedTextField(
                            value = manualCode,
                            onValueChange = { manualCode = it },
                            label = { Text("6-Digit Code") },
                            singleLine = true,
                            modifier = Modifier.weight(0.6f)
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = oneSessionOnly, onCheckedChange = { oneSessionOnly = it })
                        Text("Temporary one-session access only", color = NexusColors.TextSecondary, fontSize = 12.sp)
                    }
                    Button(
                        onClick = {
                            coordinator.pairWithAndroidPeer(
                                host = manualHost.trim(),
                                port = manualPort.toIntOrNull() ?: NexusPeerServer.DEFAULT_PEER_PORT,
                                code = manualCode.trim(),
                                oneSessionOnly = oneSessionOnly
                            )
                        },
                        enabled = manualHost.isNotBlank() && manualCode.length >= 6,
                        colors = ButtonDefaults.buttonColors(containerColor = NexusColors.NeonGreen, contentColor = Color.Black),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Pair & Connect Peer", fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Trusted Devices Registry
            if (eco.trustedDevices.isNotEmpty()) {
                item {
                    Text("Trusted Devices (${eco.trustedDevices.size})", color = NexusColors.TextSecondary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                }
                items(eco.trustedDevices, key = { it.deviceId }) { dev ->
                    EcoCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(dev.displayName, color = NexusColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text("${dev.deviceType.label} • ${dev.host}:${dev.port}", color = NexusColors.TextSecondary, fontSize = 11.sp)
                            }
                            Row {
                                TextButton(onClick = { coordinator.switchTargetDevice(dev) }) {
                                    Text("Switch", color = NexusColors.NeonGreen, fontSize = 12.sp)
                                }
                                TextButton(onClick = { coordinator.security.revokeDevice(dev.deviceId) }) {
                                    Text("Revoke", color = NexusColors.Critical, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TransferAndClipboardScreen(
    coordinator: NexusEcosystemCoordinator,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val eco by coordinator.uiState.collectAsState()
    val jobs by coordinator.transferEngine.jobs.collectAsState()
    val clipHistory by coordinator.clipboardManager.history.collectAsState()
    val clipEnabled by coordinator.clipboardManager.syncEnabled.collectAsState()

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            coordinator.sendFilesToActiveTarget(uris)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NexusColors.Background)
            .padding(16.dp)
    ) {
        EcoTopBar(
            title = "Transfer & Clipboard",
            subtitle = "Target: ${eco.activeTarget?.displayName ?: "None"}",
            onBack = onBack
        )

        Spacer(Modifier.height(12.dp))

        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                EcoCard {
                    Text("File Transfer Engine", color = NexusColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Receive folder: ${coordinator.transferEngine.receiveDirectory.absolutePath}",
                        color = NexusColors.TextMuted,
                        fontSize = 11.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { filePicker.launch(arrayOf("*/*")) },
                            enabled = eco.activeTarget?.deviceType == NexusDeviceType.ANDROID_PHONE,
                            colors = ButtonDefaults.buttonColors(containerColor = NexusColors.NeonGreen, contentColor = Color.Black),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Select Files", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = { coordinator.transferEngine.clearCompletedHistory() },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Clear Done", fontSize = 12.sp)
                        }
                    }
                    if (eco.activeTarget?.deviceType != NexusDeviceType.ANDROID_PHONE) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Connect an Android peer to stream files with SHA-256 verification.",
                            color = NexusColors.Warning,
                            fontSize = 11.sp
                        )
                    }
                }
            }

            items(jobs, key = { it.jobId }) { job ->
                EcoCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(job.fileName, color = NexusColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Text(job.state.name, color = NexusColors.NeonGreen, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(4.dp))
                    LinearProgressIndicator(
                        progress = { job.progress },
                        modifier = Modifier.fillMaxWidth().height(6.dp),
                        color = NexusColors.NeonGreen
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "${job.bytesTransferred}/${job.totalBytes} B • ${job.speedBytesPerSec / 1024} KB/s • ETA ${job.etaSeconds}s",
                        color = NexusColors.TextSecondary,
                        fontSize = 11.sp
                    )
                    if (job.sha256.isNotBlank()) {
                        Text("SHA-256: ${job.sha256.take(16)}...", color = NexusColors.TextMuted, fontSize = 10.sp)
                    }
                    job.error?.let { Text(it, color = NexusColors.Critical, fontSize = 11.sp) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (job.state == TransferState.TRANSFERRING) {
                            TextButton(onClick = { coordinator.transferEngine.pauseJob(job.jobId) }) {
                                Text("Pause", fontSize = 11.sp)
                            }
                            TextButton(onClick = { coordinator.transferEngine.cancelJob(job.jobId) }) {
                                Text("Cancel", color = NexusColors.Critical, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }

            item {
                EcoCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Universal Clipboard", color = NexusColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text("User-initiated sync (respects Android privacy)", color = NexusColors.TextMuted, fontSize = 11.sp)
                        }
                        Switch(
                            checked = clipEnabled,
                            onCheckedChange = { coordinator.clipboardManager.setSyncEnabled(it) }
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { coordinator.pushClipboardToActiveTarget() },
                            enabled = clipEnabled,
                            colors = ButtonDefaults.buttonColors(containerColor = NexusColors.NeonGreen, contentColor = Color.Black),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Send Clipboard", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = { coordinator.clipboardManager.clearHistory() },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Delete History", fontSize = 12.sp)
                        }
                    }
                }
            }

            items(clipHistory, key = { it.id }) { entry ->
                EcoCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(entry.sourceDeviceName, color = NexusColors.NeonGreen, fontSize = 11.sp)
                            Text(entry.text, color = NexusColors.TextPrimary, fontSize = 12.sp, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        }
                        TextButton(onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("NEXUS", entry.text))
                            Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
                        }) {
                            Text("Copy", fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MediaAndNotificationsScreen(
    coordinator: NexusEcosystemCoordinator,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val eco by coordinator.uiState.collectAsState()
    val notifications by NotificationSyncRepository.notifications.collectAsState()
    val syncEnabled by NotificationSyncRepository.syncEnabled.collectAsState()
    val hasNotifPerm = remember( eco ) { NotificationSyncRepository.hasListenerPermission(context) }

    val projectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK && res.data != null) {
            coordinator.updateScreenShareConsent(granted = true, active = true)
        } else {
            coordinator.updateScreenShareConsent(granted = false, active = false)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NexusColors.Background)
            .padding(16.dp)
    ) {
        EcoTopBar(
            title = "Phone, Media & Alerts",
            subtitle = "Target telemetry, consent screen share & notifications",
            onBack = onBack
        )

        Spacer(Modifier.height(12.dp))

        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Peer Phone Telemetry Dashboard
            eco.peerTelemetry?.let { tel ->
                item {
                    EcoCard {
                        Text("${tel.displayName} (Android ${tel.androidVersion})", color = NexusColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Spacer(Modifier.height(6.dp))
                        Text("Battery: ${tel.batteryPercent}% ${if (tel.isCharging) "(Charging)" else ""}", color = NexusColors.NeonGreen, fontSize = 12.sp)
                        Text("RAM Available: ${tel.ramAvailableBytes / (1024 * 1024)} MB / ${tel.ramTotalBytes / (1024 * 1024)} MB", color = NexusColors.TextSecondary, fontSize = 12.sp)
                        Text("Storage Free: ${tel.storageFreeBytes / (1024 * 1024 * 1024)} GB / ${tel.storageTotalBytes / (1024 * 1024 * 1024)} GB", color = NexusColors.TextSecondary, fontSize = 12.sp)
                        Text("Screen: ${tel.screenWidthPx}x${tel.screenHeightPx} (${tel.screenDensityDpi} dpi) • ${tel.networkSummary}", color = NexusColors.TextMuted, fontSize = 11.sp)
                    }
                }
            }

            // Media Controls
            item {
                EcoCard {
                    Text("Remote Media Controls", color = NexusColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("PREVIOUS" to "Prev", "PLAY_PAUSE" to "Play/Pause", "NEXT" to "Next").forEach { (act, lbl) ->
                            OutlinedButton(
                                onClick = { coordinator.sendMediaActionToPeer(act) },
                                enabled = eco.activeTarget?.deviceType == NexusDeviceType.ANDROID_PHONE,
                                modifier = Modifier.weight(1f)
                            ) { Text(lbl, fontSize = 11.sp) }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("VOLUME_DOWN" to "Vol -", "STOP" to "Stop", "VOLUME_UP" to "Vol +").forEach { (act, lbl) ->
                            OutlinedButton(
                                onClick = { coordinator.sendMediaActionToPeer(act) },
                                enabled = eco.activeTarget?.deviceType == NexusDeviceType.ANDROID_PHONE,
                                modifier = Modifier.weight(1f)
                            ) { Text(lbl, fontSize = 11.sp) }
                        }
                    }
                }
            }

            // Consent-Based Screen Sharing
            item {
                EcoCard {
                    Text("Screen Sharing (MediaProjection Consent)", color = NexusColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        eco.screenShareStatus,
                        color = if (eco.screenShareActive) NexusColors.NeonGreen else NexusColors.TextSecondary,
                        fontSize = 12.sp
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
                                if (mpm != null) {
                                    projectionLauncher.launch(mpm.createScreenCaptureIntent())
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = NexusColors.NeonGreen, contentColor = Color.Black),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Request Consent", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = { coordinator.updateScreenShareConsent(granted = false, active = false) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Stop Share", color = NexusColors.Critical, fontSize = 12.sp)
                        }
                    }
                }
            }

            // Notification Sync
            item {
                EcoCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Notification Sync (Opt-In)", color = NexusColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text(
                                if (hasNotifPerm) "Listener permission granted" else "Permission required in Android Settings",
                                color = if (hasNotifPerm) NexusColors.NeonGreen else NexusColors.Warning,
                                fontSize = 11.sp
                            )
                        }
                        Switch(
                            checked = syncEnabled,
                            onCheckedChange = { NotificationSyncRepository.setSyncEnabled(it) }
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!hasNotifPerm) {
                            OutlinedButton(
                                onClick = {
                                    context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Grant Access", fontSize = 12.sp)
                            }
                        }
                        OutlinedButton(
                            onClick = { NotificationSyncRepository.clearHistory() },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Clear (${notifications.size})", fontSize = 12.sp)
                        }
                    }
                }
            }

            items(notifications, key = { it.key }) { item ->
                EcoCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.appLabel, color = NexusColors.NeonGreen, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            Text(item.title, color = NexusColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            if (item.text.isNotBlank()) {
                                Text(item.text, color = NexusColors.TextSecondary, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        TextButton(onClick = { NotificationSyncRepository.dismiss(item.key) }) {
                            Text("Dismiss", fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SecurityAuditScreen(
    coordinator: NexusEcosystemCoordinator,
    onBack: () -> Unit
) {
    val audit by coordinator.security.auditLog.collectAsState()
    val fmt = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NexusColors.Background)
            .padding(16.dp)
    ) {
        EcoTopBar(
            title = "Security & Audit Log",
            subtitle = "ID: ${coordinator.security.localDeviceId.take(12)}...",
            onBack = onBack,
            trailing = {
                TextButton(onClick = { coordinator.security.clearAuditLog() }) {
                    Text("Clear", color = NexusColors.Critical, fontSize = 12.sp)
                }
            }
        )
        Spacer(Modifier.height(12.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(audit, key = { it.eventId }) { ev ->
                EcoCard {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(ev.action, color = NexusColors.NeonGreen, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        Text(fmt.format(Date(ev.timestampMs)), color = NexusColors.TextMuted, fontSize = 11.sp)
                    }
                    Text("${ev.result} • ${ev.detail}", color = NexusColors.TextSecondary, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun EcoTopBar(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    trailing: @Composable (() -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = NexusColors.TextPrimary)
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = NexusColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text(subtitle, color = NexusColors.TextSecondary, fontSize = 11.sp)
        }
        trailing?.invoke()
    }
}

@Composable
private fun EcoCard(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(NexusColors.Card)
            .border(1.dp, NexusColors.Border, RoundedCornerShape(14.dp))
            .padding(14.dp),
        content = content
    )
}
