package com.novapad.bthid.ecosystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novapad.bthid.core.connections.UniversalConnectionManager
import com.novapad.bthid.ui.components.NexusWaveMeshBackground
import com.novapad.bthid.ui.theme.*

@Composable
fun TargetDeviceSelectionScreen(
    coordinator: NexusEcosystemCoordinator,
    onSelectCategory: (TargetDeviceType) -> Unit,
    onOpenTrustedDevices: () -> Unit,
    onSkipToClassicHome: () -> Unit
) {
    val eco by coordinator.uiState.collectAsState()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NexusBackground)
            .statusBarsPadding()
    ) {
        NexusWaveMeshBackground(
            modifier = Modifier
                .fillMaxWidth()
                .height(240.dp)
                .align(Alignment.BottomCenter)
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            "NEXUS",
                            color = NexusPrimary,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.sp,
                            letterSpacing = 2.sp
                        )
                        Text(
                            "Target Device Selection",
                            color = NexusTextSecondary,
                            fontSize = 12.sp
                        )
                    }
                    if (eco.trustedDevices.isNotEmpty()) {
                        OutlinedButton(onClick = onOpenTrustedDevices) {
                            Text("Trusted (${eco.trustedDevices.size})", fontSize = 12.sp)
                        }
                    }
                }

                Spacer(Modifier.height(26.dp))

                Text(
                    "What device would you like to connect to?",
                    color = NexusTextPrimary,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 32.sp
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Choose a target category to filter discovery, validate capabilities, and load a dedicated workspace.",
                    color = NexusTextSecondary,
                    fontSize = 13.sp
                )

                Spacer(Modifier.height(24.dp))

                TargetCategoryCard(
                    title = TargetDeviceType.MOBILE_PHONE.label,
                    subtitle = TargetDeviceType.MOBILE_PHONE.subtitle,
                    icon = Icons.Outlined.Smartphone,
                    accentColor = NexusSecondary,
                    badge = "Android ↔ Android",
                    onClick = { onSelectCategory(TargetDeviceType.MOBILE_PHONE) }
                )

                Spacer(Modifier.height(16.dp))

                TargetCategoryCard(
                    title = TargetDeviceType.LAPTOP_PC.label,
                    subtitle = TargetDeviceType.LAPTOP_PC.subtitle,
                    icon = Icons.Outlined.LaptopWindows,
                    accentColor = NexusPrimary,
                    badge = "Android → Windows",
                    onClick = { onSelectCategory(TargetDeviceType.LAPTOP_PC) }
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                eco.activeTarget?.let { active ->
                    OutlinedButton(
                        onClick = {
                            val cat = if (active.deviceType == NexusDeviceType.ANDROID_PHONE) {
                                TargetDeviceType.MOBILE_PHONE
                            } else {
                                TargetDeviceType.LAPTOP_PC
                            }
                            onSelectCategory(cat)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Resume Active: ${active.displayName}", color = NexusPrimary)
                    }
                }
                TextButton(
                    onClick = onSkipToClassicHome,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Text("Open Classic Dashboard", color = NexusTextMuted, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun TargetCategoryCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    badge: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(NexusCard)
            .border(1.5.dp, accentColor.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(accentColor.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = title, tint = accentColor, modifier = Modifier.size(30.dp))
        }
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(badge, color = accentColor, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(2.dp))
            Text(title, color = NexusTextPrimary, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(subtitle, color = NexusTextSecondary, fontSize = 13.sp, lineHeight = 18.sp)
        }
        Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = accentColor)
    }
}

@Composable
fun CategoryWorkspaceScreen(
    category: TargetDeviceType,
    coordinator: NexusEcosystemCoordinator,
    universalConnectionManager: UniversalConnectionManager,
    onBackToSelection: () -> Unit,
    onSwitchDevice: () -> Unit,
    onFeatureClick: (WorkspaceFeatureId) -> Unit,
    onOpenQrPairing: () -> Unit,
    onOpenBluetoothDevices: () -> Unit
) {
    val eco by coordinator.uiState.collectAsState()
    val peerHost by coordinator.peerServer.state.collectAsState()
    val discoveredPcs by universalConnectionManager.lanManager.discoveredPcs.collectAsState()
    val connSnap by universalConnectionManager.snapshot.collectAsState()

    val workspace = eco.workspaceConfiguration ?: AdaptiveWorkspaceManager.buildWorkspace(
        selectedCategory = category,
        manifest = eco.activeManifest,
        session = eco.activeSession,
        resolvedCapabilities = eco.resolvedCapabilities,
        connectionState = eco.connectionState
    )

    var manualHost by remember { mutableStateOf("") }
    var manualCode by remember { mutableStateOf("") }

    // Approval prompt when acting as mobile peer host
    peerHost.pendingApproval?.let { req ->
        AlertDialog(
            onDismissRequest = { coordinator.peerServer.resolveApproval(req.requestId, false) },
            containerColor = NexusCard,
            title = { Text("Approve Mobile Connection?", color = NexusTextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "${req.peerName} (${req.peerModel}) at ${req.remoteIp} wants to pair (Code ${req.pairingCode}).",
                    color = NexusTextSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = { coordinator.peerServer.resolveApproval(req.requestId, true) },
                    colors = ButtonDefaults.buttonColors(containerColor = NexusPrimary, contentColor = Color.Black)
                ) { Text("Approve", fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                OutlinedButton(onClick = { coordinator.peerServer.resolveApproval(req.requestId, false) }) {
                    Text("Reject", color = NexusError)
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NexusBackground)
            .padding(16.dp)
    ) {
        // Header with Back to Device Selection & Device Switcher
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBackToSelection) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back to Device Selection", tint = NexusTextPrimary)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(workspace.title, color = NexusTextPrimary, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text(
                    "${eco.activeTarget?.displayName ?: "No device connected"} • ${eco.connectionState.label}",
                    color = if (eco.connectionState == EcosystemConnectionState.CONNECTED) NexusPrimary else NexusTextSecondary,
                    fontSize = 11.sp
                )
            }
            OutlinedButton(onClick = onSwitchDevice) {
                Text("Switch", fontSize = 11.sp)
            }
        }

        Spacer(Modifier.height(10.dp))

        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Category-filtered Discovery & Pairing Card
            item {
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
                        Text(
                            if (category == TargetDeviceType.MOBILE_PHONE) {
                                "Compatible Android Phones"
                            } else {
                                "Compatible Windows PCs"
                            },
                            color = NexusTextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                        TextButton(onClick = { coordinator.selectTargetCategory(category) }) {
                            Text("Rescan", color = NexusPrimary, fontSize = 12.sp)
                        }
                    }

                    Text(eco.statusMessage, color = NexusTextSecondary, fontSize = 11.sp)

                    if (category == TargetDeviceType.MOBILE_PHONE) {
                        eco.discoveredPeers.forEach { peer ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(NexusElevatedCard)
                                    .padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(peer.displayName, color = NexusTextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                    Text("${peer.host}:${peer.port} • ${peer.osVersion}", color = NexusTextSecondary, fontSize = 11.sp)
                                }
                                TextButton(onClick = { manualHost = peer.host }) {
                                    Text("Select", color = NexusPrimary, fontSize = 12.sp)
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = manualHost,
                                onValueChange = { manualHost = it },
                                label = { Text("Phone IP") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = manualCode,
                                onValueChange = { manualCode = it },
                                label = { Text("6-Digit Code") },
                                singleLine = true,
                                modifier = Modifier.weight(0.75f)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    coordinator.pairWithAndroidPeer(
                                        host = manualHost.trim(),
                                        port = NexusPeerServer.DEFAULT_PEER_PORT,
                                        code = manualCode.trim()
                                    )
                                },
                                enabled = manualHost.isNotBlank() && manualCode.length >= 6,
                                colors = ButtonDefaults.buttonColors(containerColor = NexusPrimary, contentColor = Color.Black),
                                modifier = Modifier.weight(1f)
                            ) { Text("Pair Phone", fontWeight = FontWeight.Bold, fontSize = 12.sp) }

                            OutlinedButton(
                                onClick = {
                                    if (!peerHost.isRunning) coordinator.peerServer.start()
                                    coordinator.peerServer.generatePairingSession()
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    peerHost.activePairingCode?.let { "Code: $it" } ?: "Host This Phone",
                                    fontSize = 11.sp
                                )
                            }
                        }
                    } else {
                        // LAPTOP_PC discovery + BT HID + QR pairing
                        Text(
                            "Bluetooth HID: ${connSnap.bluetoothHid.state.label}${connSnap.bluetoothHid.deviceName?.let { " ($it)" } ?: ""}",
                            color = if (connSnap.bluetoothHid.isConnected) NexusPrimary else NexusTextSecondary,
                            fontSize = 12.sp
                        )
                        discoveredPcs.forEach { pc ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(NexusElevatedCard)
                                    .padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(pc.hostname, color = NexusTextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                    Text("${pc.host}:${pc.port} • ${pc.os}", color = NexusTextSecondary, fontSize = 11.sp)
                                }
                                Text(
                                    if (pc.isPaired) "Paired" else "Found",
                                    color = NexusPrimary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onOpenQrPairing,
                                colors = ButtonDefaults.buttonColors(containerColor = NexusPrimary, contentColor = Color.Black),
                                modifier = Modifier.weight(1f)
                            ) { Text("QR / Manual PC Pair", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                            OutlinedButton(
                                onClick = onOpenBluetoothDevices,
                                modifier = Modifier.weight(1f)
                            ) { Text("Bluetooth HID", fontSize = 12.sp) }
                        }
                    }
                }
            }

            // Adaptive Workspace Features
            item {
                Text(
                    "${workspace.title} Controls",
                    color = NexusTextSecondary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp
                )
            }

            items(workspace.features, key = { it.feature.name }) { item ->
                val badgeColor = when (item.availability) {
                    CapabilityAvailability.ACTIVE,
                    CapabilityAvailability.AUTHORIZED,
                    CapabilityAvailability.CONNECTED -> NexusPrimary
                    CapabilityAvailability.AVAILABLE,
                    CapabilityAvailability.SUPPORTED -> NexusSecondary
                    CapabilityAvailability.UNAVAILABLE -> NexusWarning
                    CapabilityAvailability.UNSUPPORTED -> NexusTextMuted
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(NexusCard)
                        .border(1.dp, NexusBorder, RoundedCornerShape(12.dp))
                        .clickable { onFeatureClick(item.feature) }
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.feature.label, color = NexusTextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text(item.detail, color = NexusTextSecondary, fontSize = 11.sp)
                    }
                    Text(item.availability.label, color = badgeColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
