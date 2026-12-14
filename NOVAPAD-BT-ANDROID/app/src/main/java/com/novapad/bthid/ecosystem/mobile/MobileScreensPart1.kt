package com.novapad.bthid.ecosystem.mobile

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novapad.bthid.ecosystem.EcosystemConnectionState
import com.novapad.bthid.ecosystem.NexusDeviceRecord
import com.novapad.bthid.ecosystem.NexusDeviceType
import com.novapad.bthid.ecosystem.NexusEcosystemCoordinator
import com.novapad.bthid.ecosystem.NexusPeerServer
import com.novapad.bthid.ecosystem.TargetDeviceType

data class MobileCandidateTarget(
    val deviceId: String,
    val displayName: String,
    val model: String,
    val androidVersion: String,
    val nexusVersion: String = "v2.0",
    val host: String,
    val port: Int = NexusPeerServer.DEFAULT_PEER_PORT,
    val alreadyTrusted: Boolean = false,
    val prefilledCode: String = ""
)

@Composable
fun MobileDeviceSelectionScreen(
    onSelectMobilePhone: () -> Unit,
    onSelectLaptopPc: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MobileColors.Background)
            .statusBarsPadding()
    ) {
        NexusBluePurpleWaveBackground(
            modifier = Modifier
                .fillMaxWidth()
                .height(170.dp)
                .align(Alignment.BottomCenter)
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(16.dp))
            NexusInfinityLogo(modifier = Modifier.size(92.dp, 54.dp), strokeWidthDp = 7.dp)
            Spacer(Modifier.height(10.dp))
            Text(
                text = "NEXUS",
                color = MobileColors.TextPrimary,
                fontSize = 30.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 3.sp
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Universal Device Connectivity\nand Control Platform",
                color = MobileColors.TextSecondary,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                lineHeight = 18.sp
            )

            Spacer(Modifier.height(34.dp))
            Text(
                text = "What would you like to connect to?",
                color = MobileColors.TextPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(20.dp))

            SelectionCategoryCard(
                title = "Mobile Phone",
                subtitle = "Connect and interact with another Android phone",
                icon = Icons.Outlined.Smartphone,
                accentColor = MobileColors.Cyan,
                onClick = onSelectMobilePhone
            )
            Spacer(Modifier.height(16.dp))
            SelectionCategoryCard(
                title = "Laptop / PC",
                subtitle = "Connect and control a Windows computer",
                icon = Icons.Outlined.LaptopWindows,
                accentColor = MobileColors.ElectricBlue,
                onClick = onSelectLaptopPc
            )
            Spacer(Modifier.height(110.dp))
        }
    }
}

@Composable
private fun SelectionCategoryCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.98f else 1f, label = "selScale")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .scale(scale)
            .clip(RoundedCornerShape(18.dp))
            .background(MobileColors.Card)
            .border(1.5.dp, accentColor.copy(alpha = 0.65f), RoundedCornerShape(18.dp))
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 22.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(MobileColors.SecondaryCard),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = title, tint = accentColor, modifier = Modifier.size(30.dp))
        }
        Spacer(Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = MobileColors.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(subtitle, color = MobileColors.TextSecondary, fontSize = 12.sp, lineHeight = 16.sp)
        }
        Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = MobileColors.TextSecondary)
    }
}

@Composable
fun MobileDeviceDiscoveryScreen(
    coordinator: NexusEcosystemCoordinator,
    onBack: () -> Unit,
    onSelectCandidate: (MobileCandidateTarget) -> Unit
) {
    val eco by coordinator.uiState.collectAsState()
    val peerHost by coordinator.peerServer.state.collectAsState()
    var showManualDialog by remember { mutableStateOf(false) }
    var showQrScanner by remember { mutableStateOf(false) }
    var manualIp by remember { mutableStateOf("") }
    var manualPort by remember { mutableStateOf(NexusPeerServer.DEFAULT_PEER_PORT.toString()) }

    LaunchedEffect(Unit) {
        coordinator.selectTargetCategory(TargetDeviceType.MOBILE_PHONE)
    }

    peerHost.pendingApproval?.let { req ->
        TargetPermissionApprovalDialog(
            request = req,
            onApprove = { selected -> coordinator.peerServer.resolveApproval(req.requestId, true, selected) },
            onReject = { coordinator.peerServer.resolveApproval(req.requestId, false) }
        )
    }

    if (showQrScanner) {
        MobileQrScannerDialog(
            onDismiss = { showQrScanner = false },
            onScanned = { cand, _ ->
                showQrScanner = false
                showManualDialog = false
                onSelectCandidate(cand)
            }
        )
    }

    if (showManualDialog) {
        NexusDialog(
            title = "Connect via QR or IP",
            onDismiss = { showManualDialog = false },
            confirmText = "Continue",
            onConfirm = {
                if (manualIp.isNotBlank()) {
                    showManualDialog = false
                    onSelectCandidate(
                        MobileCandidateTarget(
                            deviceId = "manual-${manualIp.trim()}",
                            displayName = manualIp.trim(),
                            model = "Android Peer",
                            androidVersion = "Android",
                            host = manualIp.trim(),
                            port = manualPort.toIntOrNull() ?: NexusPeerServer.DEFAULT_PEER_PORT
                        )
                    )
                }
            }
        ) {
            NexusPrimaryButton(
                text = "Scan Peer QR Code",
                icon = Icons.Outlined.QrCodeScanner,
                modifier = Modifier.fillMaxWidth(),
                onClick = { showQrScanner = true }
            )
            OutlinedTextField(
                value = manualIp,
                onValueChange = { manualIp = it },
                label = { Text("Phone IP Address") },
                singleLine = true
            )
            OutlinedTextField(
                value = manualPort,
                onValueChange = { manualPort = it },
                label = { Text("Port (default 47726)") },
                singleLine = true
            )
            HorizontalDivider(color = MobileColors.Border)
            val qrCodeStr = peerHost.activePairingCode?.let { code ->
                MobileQrCodec.buildPeerQrPayload(
                    deviceId = eco.localDeviceId,
                    host = peerHost.localIp,
                    port = peerHost.port,
                    code = code
                )
            }
            val qrBmp = remember(qrCodeStr) {
                qrCodeStr?.let { MobileQrCodec.generateQrBitmap(it, 360)?.asImageBitmap() }
            }
            if (qrBmp != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White)
                        .padding(8.dp)
                ) {
                    Image(bitmap = qrBmp, contentDescription = "Mobile Peer QR", modifier = Modifier.size(164.dp))
                }
                Text(
                    text = "Code: ${peerHost.activePairingCode} • ${peerHost.localIp}:${peerHost.port}",
                    color = MobileColors.Cyan,
                    fontSize = 12.sp,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
            } else {
                Text(
                    text = "Or host this phone to display a scannable QR code.",
                    color = MobileColors.TextSecondary,
                    fontSize = 12.sp
                )
            }
            NexusSecondaryButton(
                text = if (peerHost.isRunning && peerHost.activePairingCode != null) "Regenerate QR Code" else "Show My QR Code",
                icon = Icons.Outlined.QrCode2,
                onClick = {
                    if (!peerHost.isRunning) coordinator.peerServer.start()
                    coordinator.peerServer.generatePairingSession()
                }
            )
        }
    }

    val trustedPhones = eco.trustedDevices.filter { it.deviceType == NexusDeviceType.ANDROID_PHONE }
    val candidates = buildList {
        eco.discoveredPeers.forEach { p ->
            add(
                MobileCandidateTarget(
                    deviceId = p.deviceId,
                    displayName = p.displayName,
                    model = p.deviceType.label,
                    androidVersion = p.osVersion,
                    host = p.host,
                    port = p.port,
                    alreadyTrusted = trustedPhones.any { it.deviceId == p.deviceId }
                )
            )
        }
        trustedPhones.forEach { t ->
            if (none { it.deviceId == t.deviceId }) {
                add(
                    MobileCandidateTarget(
                        deviceId = t.deviceId,
                        displayName = t.displayName,
                        model = t.model.ifBlank { "Trusted Android" },
                        androidVersion = t.osVersion.ifBlank { "Android" },
                        host = t.host,
                        port = t.port,
                        alreadyTrusted = true
                    )
                )
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MobileColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        NexusTopBar(title = "Connect to a Mobile Phone", onBack = onBack)

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(10.dp))
            AnimatedRadarIndicator(scanning = eco.isScanningPeers)
            Spacer(Modifier.height(14.dp))
            Text(
                text = if (eco.isScanningPeers) "Searching for nearby NEXUS devices..." else eco.statusMessage,
                color = MobileColors.TextSecondary,
                fontSize = 13.sp,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(10.dp))

            // Always-visible Host status bar so the other phone can see IP + 6-digit code immediately
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MobileColors.Card)
                    .border(1.dp, MobileColors.Border, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (peerHost.isRunning) "This Phone: ${peerHost.localIp}:${peerHost.port}" else "Starting Peer Host...",
                        color = MobileColors.TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = peerHost.activePairingCode?.let { "Pair Code: $it" } ?: "Tap Show QR for code",
                        color = MobileColors.Cyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                TextButton(onClick = {
                    if (!peerHost.isRunning) coordinator.peerServer.start()
                    if (peerHost.activePairingCode == null) coordinator.peerServer.generatePairingSession()
                    showManualDialog = true
                }) {
                    Text("Show QR", color = MobileColors.Cyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(Modifier.height(12.dp))

            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (eco.isScanningPeers && candidates.isEmpty()) {
                    item { NexusLoadingIndicator("Scanning Wi-Fi LAN for NEXUS Android peers...") }
                } else if (candidates.isEmpty()) {
                    item {
                        NexusEmptyState(
                            title = "No nearby NEXUS phones found",
                            subtitle = "Start Peer Host on the target phone or tap Enter IP / QR below to connect directly.",
                            actionLabel = "Scan Again",
                            onAction = { coordinator.scanForAndroidPeers() }
                        )
                    }
                } else {
                    items(candidates, key = { it.deviceId }) { dev ->
                        NexusDeviceCard(
                            name = dev.displayName,
                            subtitle = "NEXUS • ${dev.androidVersion}${if (dev.alreadyTrusted) " • Trusted" else ""}",
                            signalStrength = if (dev.alreadyTrusted) 4 else 3,
                            onClick = { onSelectCandidate(dev) }
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                NexusSecondaryButton(
                    text = "Scan Again",
                    icon = Icons.Outlined.Refresh,
                    modifier = Modifier.weight(1f),
                    onClick = { coordinator.scanForAndroidPeers() }
                )
                NexusSecondaryButton(
                    text = "Enter IP / QR",
                    icon = Icons.Outlined.QrCodeScanner,
                    modifier = Modifier.weight(1f),
                    onClick = { showManualDialog = true }
                )
            }
        }
    }
}

@Composable
private fun AnimatedRadarIndicator(scanning: Boolean) {
    val transition = rememberInfiniteTransition(label = "radar")
    val pulse by transition.animateFloat(
        initialValue = 0.6f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(tween(1500, easing = LinearEasing), RepeatMode.Restart),
        label = "radarPulse"
    )

    Box(modifier = Modifier.size(150.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val maxR = size.minDimension / 2f
            listOf(0.45f, 0.72f, 0.98f).forEachIndexed { idx, frac ->
                val radius = maxR * frac * if (scanning && idx == 2) pulse else 1f
                drawCircle(
                    color = MobileColors.Cyan.copy(alpha = 0.35f - idx * 0.08f),
                    radius = radius,
                    style = Stroke(width = 1.5.dp.toPx())
                )
            }
        }
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(MobileColors.SecondaryCard)
                .border(1.5.dp, MobileColors.Cyan.copy(alpha = 0.7f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Outlined.Smartphone, contentDescription = null, tint = MobileColors.Cyan, modifier = Modifier.size(28.dp))
        }
    }
}

@Composable
fun MobileConnectionRequestScreen(
    candidate: MobileCandidateTarget,
    coordinator: NexusEcosystemCoordinator,
    onBack: () -> Unit,
    onConnected: () -> Unit
) {
    val eco by coordinator.uiState.collectAsState()
    var pairingCode by remember(candidate) { mutableStateOf(candidate.prefilledCode) }
    var submittedConnect by remember { mutableStateOf(false) }

    LaunchedEffect(eco.connectionState, eco.activeTarget) {
        if (submittedConnect &&
            eco.connectionState == EcosystemConnectionState.CONNECTED &&
            eco.activeTarget?.deviceType == NexusDeviceType.ANDROID_PHONE
        ) {
            onConnected()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MobileColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = MobileColors.TextPrimary)
            }
        }

        Spacer(Modifier.height(10.dp))

        // Two-phone connection illustration
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            PhoneOutlineGlyph()
            Spacer(Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MobileColors.SecondaryCard)
                    .border(1.dp, MobileColors.Cyan.copy(alpha = 0.7f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                NexusInfinityLogo(modifier = Modifier.size(28.dp, 18.dp), strokeWidthDp = 3.dp)
            }
            Spacer(Modifier.width(10.dp))
            PhoneOutlineGlyph()
        }

        Spacer(Modifier.height(22.dp))
        Text("Connection Request", color = MobileColors.TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text(
            "Connect to\n${candidate.displayName}?",
            color = MobileColors.TextSecondary,
            fontSize = 15.sp,
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(20.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MobileColors.Card)
                .border(1.dp, MobileColors.Border, RoundedCornerShape(16.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            InfoKeyValueRow("Device:", candidate.displayName)
            InfoKeyValueRow("Model:", candidate.model)
            InfoKeyValueRow("Android:", candidate.androidVersion)
            InfoKeyValueRow("NEXUS:", candidate.nexusVersion)
            InfoKeyValueRow("Endpoint:", "${candidate.host}:${candidate.port}")
        }

        if (!candidate.alreadyTrusted) {
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(
                value = pairingCode,
                onValueChange = { pairingCode = it },
                label = { Text("6-Digit Pairing Code from Target Phone") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (eco.connectionState == EcosystemConnectionState.PAIRING ||
            eco.connectionState == EcosystemConnectionState.AUTHENTICATING
        ) {
            Spacer(Modifier.height(12.dp))
            NexusLoadingIndicator(eco.statusMessage)
        } else if (eco.connectionState == EcosystemConnectionState.FAILED) {
            Spacer(Modifier.height(12.dp))
            NexusErrorState(eco.statusMessage)
        }

        Spacer(Modifier.weight(1f))

        NexusPrimaryButton(
            text = "Connect",
            icon = Icons.Outlined.Link,
            enabled = candidate.alreadyTrusted || pairingCode.trim().length >= 6,
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                submittedConnect = true
                if (candidate.alreadyTrusted) {
                    val existing = eco.trustedDevices.firstOrNull { it.deviceId == candidate.deviceId }
                    if (existing != null) {
                        coordinator.switchTargetDevice(existing)
                    }
                } else {
                    coordinator.pairWithAndroidPeer(
                        host = candidate.host,
                        port = candidate.port,
                        code = pairingCode.trim()
                    )
                }
            }
        )
        Spacer(Modifier.height(12.dp))
        NexusSecondaryButton(
            text = "Cancel",
            modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp),
            onClick = onBack
        )
    }
}

@Composable
private fun PhoneOutlineGlyph() {
    Box(
        modifier = Modifier
            .size(48.dp, 76.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MobileColors.Card)
            .border(1.5.dp, MobileColors.Cyan.copy(alpha = 0.65f), RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.TopCenter
    ) {
        Box(
            modifier = Modifier
                .padding(top = 6.dp)
                .size(16.dp, 3.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(MobileColors.Border)
        )
    }
}

@Composable
private fun InfoKeyValueRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = MobileColors.TextSecondary, fontSize = 13.sp)
        Text(value, color = MobileColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun MobileDashboardScreen(
    userName: String,
    coordinator: NexusEcosystemCoordinator,
    onBack: () -> Unit,
    onSwitchDevice: () -> Unit,
    onOpenRemoteControl: () -> Unit,
    onOpenGamepad: () -> Unit,
    onOpenScreenShare: () -> Unit,
    onOpenFileTransfer: () -> Unit,
    onOpenClipboard: () -> Unit,
    onOpenMediaControl: () -> Unit,
    onOpenDeviceInfo: () -> Unit,
    onOpenTools: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val eco by coordinator.uiState.collectAsState()
    val targetName = eco.activeTarget?.displayName ?: "No Phone Connected"
    val isConnected = eco.connectionState == EcosystemConnectionState.CONNECTED

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MobileColors.Background)
            .statusBarsPadding()
    ) {
        NexusTopBar(
            title = "Mobile-to-Mobile",
            onBack = onBack,
            trailingIcon = Icons.Outlined.MoreVert,
            onTrailingClick = onOpenTools
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Personalized Greeting matching Laptop Mode
            Column(modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                Text("Welcome back,", color = MobileColors.TextSecondary, fontSize = 13.sp)
                Text(
                    text = userName.ifBlank { "User" },
                    color = MobileColors.TextPrimary,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Connected Device Header Card
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MobileColors.Card)
                    .border(1.dp, MobileColors.Border, RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MobileColors.SecondaryCard),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Outlined.Smartphone, contentDescription = null, tint = MobileColors.Cyan, modifier = Modifier.size(24.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(targetName, color = MobileColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    NexusConnectionIndicator(
                        connected = isConnected,
                        label = if (isConnected) "Connected" else eco.connectionState.label
                    )
                }
                IconButton(
                    onClick = onSwitchDevice,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MobileColors.SecondaryCard)
                ) {
                    Icon(Icons.Outlined.SwapHoriz, contentDescription = "Connect or Switch Device", tint = MobileColors.Cyan)
                }
            }

            if (!isConnected) {
                NexusPrimaryButton(
                    text = "Connect Device",
                    icon = Icons.Outlined.Link,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onSwitchDevice
                )
            }

            // 2-Column Feature Grid (8 cards matching reference)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NexusFeatureCard(
                    title = "Remote Control",
                    subtitle = "Control the other phone",
                    icon = Icons.Outlined.TouchApp,
                    accentColor = MobileColors.Cyan,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenRemoteControl
                )
                NexusFeatureCard(
                    title = "Gamepad",
                    subtitle = "Play games remotely",
                    icon = Icons.Outlined.SportsEsports,
                    accentColor = MobileColors.Purple,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenGamepad
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NexusFeatureCard(
                    title = "Screen Share",
                    subtitle = "View or share screen",
                    icon = Icons.Outlined.ScreenShare,
                    accentColor = MobileColors.Connected,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenScreenShare
                )
                NexusFeatureCard(
                    title = "File Transfer",
                    subtitle = "Send and receive files",
                    icon = Icons.Outlined.FolderCopy,
                    accentColor = MobileColors.ElectricBlue,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenFileTransfer
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NexusFeatureCard(
                    title = "Clipboard",
                    subtitle = "Share text and links",
                    icon = Icons.Outlined.ContentPaste,
                    accentColor = MobileColors.Cyan,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenClipboard
                )
                NexusFeatureCard(
                    title = "Media Control",
                    subtitle = "Control media playback",
                    icon = Icons.Outlined.PlayCircleOutline,
                    accentColor = MobileColors.Purple,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenMediaControl
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NexusFeatureCard(
                    title = "Device Info",
                    subtitle = "View device details",
                    icon = Icons.Outlined.PermDeviceInformation,
                    accentColor = MobileColors.ElectricBlue,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenDeviceInfo
                )
                NexusFeatureCard(
                    title = "Tools",
                    subtitle = "Additional utilities",
                    icon = Icons.Outlined.GridView,
                    accentColor = MobileColors.Cyan,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenTools
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        NexusBottomNavigation(
            selectedTab = MobileNavTab.HOME,
            onSelectTab = { tab ->
                when (tab) {
                    MobileNavTab.HOME -> Unit
                    MobileNavTab.CONTROL -> onOpenRemoteControl()
                    MobileNavTab.TRANSFER -> onOpenFileTransfer()
                    MobileNavTab.TOOLS -> onOpenTools()
                    MobileNavTab.SETTINGS -> onOpenSettings()
                }
            }
        )
    }
}
