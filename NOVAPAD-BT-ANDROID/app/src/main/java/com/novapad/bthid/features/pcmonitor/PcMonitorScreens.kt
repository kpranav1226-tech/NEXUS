package com.novapad.bthid.features.pcmonitor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AddLink
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.NetworkCheck
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.WifiFind
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novapad.bthid.ui.components.NexusPanel
import com.novapad.bthid.ui.components.NexusSectionTitle
import com.novapad.bthid.ui.components.NexusStatusDot
import com.novapad.bthid.ui.theme.NexusBackground
import com.novapad.bthid.ui.theme.NexusBorder
import com.novapad.bthid.ui.theme.NexusCard
import com.novapad.bthid.ui.theme.NexusError
import com.novapad.bthid.ui.theme.NexusPrimary
import com.novapad.bthid.ui.theme.NexusSecondary
import com.novapad.bthid.ui.theme.NexusSurface
import com.novapad.bthid.ui.theme.NexusTextPrimary
import com.novapad.bthid.ui.theme.NexusTextSecondary
import com.novapad.bthid.ui.theme.NexusWarning
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun PcMonitorRootScreen(
    repository: PcMonitorRepository,
    client: PcMonitorClient,
    initialTab: PcMonitorTab = PcMonitorTab.OVERVIEW,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val discovery = remember { PcMonitorDiscovery(context.applicationContext) }
    val discoveryState by discovery.state.collectAsState()
    val prefs by repository.preferencesFlow.collectAsState(initial = PcMonitorPreferences())
    val uiState by client.uiState.collectAsState()
    val scope = rememberCoroutineScope()

    var selectedTab by remember(initialTab) { mutableStateOf(initialTab) }
    var showCameraScanner by remember { mutableStateOf(false) }
    var showQrOrManualDialog by remember { mutableStateOf(false) }
    var manualDialogInitialMode by remember { mutableStateOf(false) }
    var pairingTarget by remember { mutableStateOf<DiscoveredPc?>(null) }
    var autoReconnectAttempted by remember { mutableStateOf(false) }

    // Automatically scan local Wi-Fi on open
    LaunchedEffect(Unit) {
        discovery.startScan(prefs.pairedPcs)
    }

    // Reconnect ONLY to previously paired & trusted PCs when discovered
    LaunchedEffect(discoveryState.discoveredPcs, prefs.pairedPcs, prefs.autoReconnect) {
        if (!autoReconnectAttempted &&
            prefs.autoReconnect &&
            uiState.connectionState == MonitorConnectionState.DISCONNECTED &&
            prefs.pairedPcs.isNotEmpty()
        ) {
            val matchedDiscovered = discoveryState.discoveredPcs.firstOrNull { d ->
                prefs.pairedPcs.any { p ->
                    (d.companionId.isNotBlank() && p.companionId == d.companionId) ||
                        (p.host == d.host && p.port == d.port)
                }
            }
            if (matchedDiscovered != null) {
                val trustedProfile = prefs.pairedPcs.first { p ->
                    (matchedDiscovered.companionId.isNotBlank() && p.companionId == matchedDiscovered.companionId) ||
                        (p.host == matchedDiscovered.host && p.port == matchedDiscovered.port)
                }.copy(
                    host = matchedDiscovered.host,
                    port = matchedDiscovered.port,
                    hostname = matchedDiscovered.hostname,
                    os = matchedDiscovered.os
                )
                autoReconnectAttempted = true
                repository.upsertPairedPc(trustedProfile)
                client.updateSettings(prefs)
                client.connect(trustedProfile)
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            discovery.stopScan()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NexusBackground)
            .statusBarsPadding()
    ) {
        // ── Top Bar ───────────────────────────────────────────────────────
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                    contentDescription = "Back",
                    tint = NexusTextPrimary
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "NEXUS PC Monitor",
                    color = NexusTextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val dotColor = when (uiState.connectionState) {
                        MonitorConnectionState.CONNECTED -> NexusPrimary
                        MonitorConnectionState.CONNECTING -> NexusWarning
                        MonitorConnectionState.AUTH_FAILED,
                        MonitorConnectionState.TLS_ERROR,
                        MonitorConnectionState.ERROR -> NexusError
                        MonitorConnectionState.DISCONNECTED -> NexusTextSecondary
                    }
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                    Text(
                        text = buildString {
                            append(uiState.connectionState.label)
                            uiState.latencyMs?.let { append(" • ${it}ms") }
                        },
                        color = NexusTextSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(onClick = {
                showCameraScanner = true
            }) {
                Icon(
                    imageVector = Icons.Outlined.QrCodeScanner,
                    contentDescription = "QR Pairing",
                    tint = NexusPrimary
                )
            }
            val activePc = prefs.activePc
            if (activePc != null) {
                IconButton(
                    onClick = {
                        if (uiState.connectionState == MonitorConnectionState.CONNECTED ||
                            uiState.connectionState == MonitorConnectionState.CONNECTING
                        ) {
                            client.disconnect()
                        } else {
                            client.updateSettings(prefs)
                            client.connect(activePc)
                        }
                    }
                ) {
                    Icon(
                        imageVector = if (uiState.connectionState == MonitorConnectionState.CONNECTED) {
                            Icons.Outlined.LinkOff
                        } else {
                            Icons.Outlined.Refresh
                        },
                        contentDescription = "Toggle Connection",
                        tint = NexusTextPrimary
                    )
                }
            }
        }

        // ── Tab Strip ─────────────────────────────────────────────────────
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(PcMonitorTab.entries) { tab ->
                val active = tab == selectedTab
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (active) NexusPrimary.copy(alpha = 0.16f) else NexusSurface)
                        .border(
                            1.dp,
                            if (active) NexusPrimary else NexusBorder,
                            RoundedCornerShape(10.dp)
                        )
                        .clickable { selectedTab = tab }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = tab.label,
                        color = if (active) NexusPrimary else NexusTextSecondary,
                        fontSize = 12.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }

        // ── Active Alerts Banner ──────────────────────────────────────────
        if (uiState.alerts.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(NexusError.copy(alpha = 0.12f))
                    .border(1.dp, NexusError.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.WarningAmber,
                    contentDescription = null,
                    tint = NexusError,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = uiState.alerts.joinToString(" • ") { "${it.title}: ${it.detail}" },
                    color = NexusTextPrimary,
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // ── Screen Content ────────────────────────────────────────────────
        val snapshot = uiState.snapshot
        if (selectedTab != PcMonitorTab.SETTINGS && snapshot == null) {
            DeviceDiscoveryScreen(
                prefs = prefs,
                uiState = uiState,
                discoveryState = discoveryState,
                onScanAgain = { discovery.startScan(prefs.pairedPcs) },
                onSelectDiscovered = { pc ->
                    val trusted = prefs.pairedPcs.firstOrNull {
                        (pc.companionId.isNotBlank() && it.companionId == pc.companionId) ||
                            (it.host == pc.host && it.port == pc.port)
                    }
                    if (trusted != null) {
                        val updated = trusted.copy(
                            host = pc.host,
                            port = pc.port,
                            hostname = pc.hostname,
                            os = pc.os
                        )
                        scope.launch {
                            repository.upsertPairedPc(updated)
                            client.updateSettings(prefs)
                            client.connect(updated)
                        }
                    } else {
                        pairingTarget = pc
                    }
                },
                onConnectSaved = { pc ->
                    client.updateSettings(prefs)
                    client.connect(pc)
                },
                onOpenQrPairing = {
                    showCameraScanner = true
                },
                onOpenManualIp = {
                    manualDialogInitialMode = true
                    showQrOrManualDialog = true
                },
                onOpenSettings = { selectedTab = PcMonitorTab.SETTINGS }
            )
        } else {
            when (selectedTab) {
                PcMonitorTab.OVERVIEW -> OverviewTab(snapshot!!, uiState, prefs, client)
                PcMonitorTab.CPU -> CpuTab(snapshot!!, prefs, client)
                PcMonitorTab.GPU -> GpuTab(snapshot!!, prefs, client)
                PcMonitorTab.RAM -> RamTab(snapshot!!, prefs, client)
                PcMonitorTab.STORAGE -> StorageTab(snapshot!!)
                PcMonitorTab.NETWORK -> NetworkTab(snapshot!!, prefs, client)
                PcMonitorTab.BATTERY -> BatteryTab(snapshot!!)
                PcMonitorTab.PROCESSES -> ProcessesTab(snapshot!!)
                PcMonitorTab.HARDWARE -> HardwareTab(snapshot!!)
                PcMonitorTab.SETTINGS -> MonitoringSettingsTab(
                    prefs = prefs,
                    repository = repository,
                    client = client,
                    onPairClick = {
                        manualDialogInitialMode = false
                        showQrOrManualDialog = true
                    }
                )
            }
        }
    }

    pairingTarget?.let { target ->
        OneTimeCodePairingDialog(
            target = target,
            client = client,
            onDismiss = { pairingTarget = null },
            onPaired = { profile ->
                scope.launch {
                    repository.upsertPairedPc(profile)
                    client.updateSettings(prefs.copy(pairedPcs = prefs.pairedPcs + profile, activePcId = profile.id))
                    client.connect(profile)
                    pairingTarget = null
                }
            }
        )
    }

    if (showCameraScanner) {
        QrScannerPairingDialog(
            client = client,
            onDismiss = { showCameraScanner = false },
            onPaired = { profile ->
                scope.launch {
                    repository.upsertPairedPc(profile)
                    client.updateSettings(prefs.copy(pairedPcs = prefs.pairedPcs + profile, activePcId = profile.id))
                    client.connect(profile)
                    showCameraScanner = false
                }
            },
            onSwitchToManual = {
                showCameraScanner = false
                manualDialogInitialMode = false
                showQrOrManualDialog = true
            }
        )
    }

    if (showQrOrManualDialog) {
        PairPcDialog(
            client = client,
            startInManualMode = manualDialogInitialMode,
            onDismiss = { showQrOrManualDialog = false },
            onSaveAndConnect = { profile ->
                scope.launch {
                    repository.upsertPairedPc(profile)
                    client.updateSettings(prefs.copy(pairedPcs = prefs.pairedPcs + profile, activePcId = profile.id))
                    client.connect(profile)
                    showQrOrManualDialog = false
                }
            }
        )
    }
}

@Composable
private fun DeviceDiscoveryScreen(
    prefs: PcMonitorPreferences,
    uiState: PcMonitorUiState,
    discoveryState: DiscoveryUiState,
    onScanAgain: () -> Unit,
    onSelectDiscovered: (DiscoveredPc) -> Unit,
    onConnectSaved: (PairedPcProfile) -> Unit,
    onOpenQrPairing: () -> Unit,
    onOpenManualIp: () -> Unit,
    onOpenSettings: () -> Unit
) {
    var showAdvanced by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // ── Discovery Status Header ───────────────────────────────────────
        NexusPanel(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (discoveryState.scanState == DiscoveryScanState.SEARCHING ||
                        uiState.connectionState == MonitorConnectionState.CONNECTING
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            color = NexusPrimary,
                            strokeWidth = 2.5.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.WifiFind,
                            contentDescription = null,
                            tint = when (discoveryState.scanState) {
                                DiscoveryScanState.FOUND -> NexusPrimary
                                DiscoveryScanState.NETWORK_UNAVAILABLE,
                                DiscoveryScanState.BLOCKED_OR_ERROR -> NexusError
                                else -> NexusSecondary
                            },
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        val headline = when (uiState.connectionState) {
                            MonitorConnectionState.CONNECTING -> "Connecting..."
                            MonitorConnectionState.AUTH_FAILED,
                            MonitorConnectionState.TLS_ERROR,
                            MonitorConnectionState.ERROR -> "Connection failed"
                            else -> discoveryState.scanState.label
                        }
                        Text(
                            text = headline,
                            color = NexusTextPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (uiState.connectionState == MonitorConnectionState.DISCONNECTED) {
                                discoveryState.statusMessage
                            } else {
                                uiState.statusDetail
                            },
                            color = NexusTextSecondary,
                            fontSize = 12.sp,
                            lineHeight = 16.sp
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onScanAgain,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NexusPrimary,
                            contentColor = NexusBackground
                        )
                    ) {
                        Text("Scan Again", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(onClick = onOpenQrPairing) {
                        Text("QR Pairing", color = NexusTextPrimary)
                    }
                }
            }
        }

        // ── Discovered Windows Computers ──────────────────────────────────
        if (discoveryState.discoveredPcs.isNotEmpty()) {
            NexusSectionTitle("Discovered Windows PCs")
            discoveryState.discoveredPcs.forEach { pc ->
                NexusPanel(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = pc.hostname,
                                color = NexusTextPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${pc.os} • Companion Available (${pc.discoverySource})",
                                color = NexusSecondary,
                                fontSize = 12.sp
                            )
                            Text(
                                text = if (pc.isPaired) {
                                    "Paired & Trusted • TLS Ready"
                                } else {
                                    "Pairing required • 6-digit code"
                                },
                                color = if (pc.isPaired) NexusPrimary else NexusWarning,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Button(
                            onClick = { onSelectDiscovered(pc) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (pc.isPaired) NexusPrimary else NexusSecondary,
                                contentColor = NexusBackground
                            )
                        ) {
                            Text(
                                text = if (pc.isPaired) "Connect" else "Pair",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        // ── Previously Paired PCs (if offline / not currently discovered) ──
        val offlinePaired = prefs.pairedPcs.filter { saved ->
            discoveryState.discoveredPcs.none { d ->
                (d.companionId.isNotBlank() && d.companionId == saved.companionId) ||
                    (d.host == saved.host && d.port == saved.port)
            }
        }
        if (offlinePaired.isNotEmpty()) {
            NexusSectionTitle("Saved Paired PCs")
            offlinePaired.forEach { pc ->
                NexusPanel(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = pc.hostname,
                                color = NexusTextPrimary,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${pc.os} • Companion unavailable on LAN",
                                color = NexusTextSecondary,
                                fontSize = 12.sp
                            )
                        }
                        OutlinedButton(onClick = { onConnectSaved(pc) }) {
                            Text("Retry", color = NexusTextPrimary)
                        }
                    }
                }
            }
        }

        // ── Advanced Options (Manual IP Fallback) ─────────────────────────
        NexusPanel(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showAdvanced = !showAdvanced },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Advanced Options",
                        color = NexusTextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (showAdvanced) "Hide" else "Show",
                        color = NexusPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (showAdvanced) {
                    Text(
                        text = "Phone and PC must be on the same Wi-Fi network. If router AP isolation or mDNS blocking prevents discovery, use Connect by IP or QR Pairing.",
                        color = NexusTextSecondary,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onOpenManualIp) {
                            Text("Connect by IP", color = NexusTextPrimary)
                        }
                        OutlinedButton(onClick = onOpenSettings) {
                            Text("Monitor Settings", color = NexusTextPrimary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OneTimeCodePairingDialog(
    target: DiscoveredPc,
    client: PcMonitorClient,
    onDismiss: () -> Unit,
    onPaired: (PairedPcProfile) -> Unit
) {
    val scope = rememberCoroutineScope()
    var challenge by remember { mutableStateOf<PairingChallenge?>(null) }
    var codeInput by remember { mutableStateOf("") }
    var statusText by remember { mutableStateOf("Requesting 6-digit pairing code from ${target.hostname}...") }
    var isBusy by remember { mutableStateOf(true) }

    LaunchedEffect(target) {
        isBusy = true
        val res = client.initiatePairing(target.host, target.port, target.certSha256Full)
        isBusy = false
        res.onSuccess { ch ->
            challenge = ch
            statusText = "Enter the 6-digit one-time code displayed in the NEXUS Companion window on ${ch.hostname}."
        }.onFailure { err ->
            statusText = "Pairing request failed: ${err.message}"
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NexusSurface,
        title = {
            Text("Pair with ${target.hostname}", color = NexusTextPrimary, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(statusText, color = NexusTextSecondary, fontSize = 13.sp, lineHeight = 18.sp)
                if (challenge != null) {
                    OutlinedTextField(
                        value = codeInput,
                        onValueChange = { next -> codeInput = next.filter(Char::isDigit).take(6) },
                        label = { Text("6-Digit Pairing Code") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = NexusTextPrimary,
                            unfocusedTextColor = NexusTextPrimary,
                            focusedBorderColor = NexusPrimary,
                            unfocusedBorderColor = NexusBorder,
                            focusedLabelColor = NexusPrimary,
                            unfocusedLabelColor = NexusTextSecondary
                        )
                    )
                    Text(
                        text = "TLS SHA-256: ${challenge!!.certSha256.take(20)}...",
                        color = NexusTextSecondary,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !isBusy && challenge != null && codeInput.length == 6,
                onClick = {
                    val ch = challenge ?: return@TextButton
                    isBusy = true
                    statusText = "Verifying code over TLS..."
                    scope.launch {
                        val res = client.completePairing(ch, codeInput)
                        isBusy = false
                        res.onSuccess { profile ->
                            onPaired(profile)
                        }.onFailure { err ->
                            statusText = "Verification failed: ${err.message}"
                        }
                    }
                }
            ) {
                Text(if (isBusy) "Working..." else "Verify & Pair", color = NexusPrimary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = NexusTextSecondary)
            }
        }
    )
}

@Composable
private fun OverviewTab(
    snapshot: PcTelemetrySnapshot,
    uiState: PcMonitorUiState,
    prefs: PcMonitorPreferences,
    client: PcMonitorClient
) {
    val samples = remember(uiState.historyVersion, prefs.graphRange) {
        client.history.samplesForRange(prefs.graphRange)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Host Banner
        NexusPanel(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = snapshot.hardware.hostname,
                        color = NexusTextPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${snapshot.hardware.os} • Uptime ${formatUptime(snapshot.hardware.uptimeSeconds)}",
                        color = NexusTextSecondary,
                        fontSize = 12.sp
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Security,
                        contentDescription = null,
                        tint = NexusPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "TLS",
                        color = NexusPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Primary 2x2 Summary Grid
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MetricSummaryCard(
                title = "CPU",
                value = "${snapshot.cpu.utilizationPercent.roundToInt()}%",
                subtitle = snapshot.cpu.temperatureC?.let { "${it.roundToInt()} °C" }
                    ?: snapshot.cpu.temperatureStatus.displayLabel,
                progress = snapshot.cpu.utilizationPercent / 100f,
                accent = NexusPrimary,
                modifier = Modifier.weight(1f)
            )
            MetricSummaryCard(
                title = "GPU",
                value = snapshot.gpu.utilizationPercent?.let { "${it.roundToInt()}%" }
                    ?: snapshot.gpu.utilizationStatus.displayLabel,
                subtitle = snapshot.gpu.temperatureC?.let { "${it.roundToInt()} °C" }
                    ?: snapshot.gpu.temperatureStatus.displayLabel,
                progress = (snapshot.gpu.utilizationPercent ?: 0f) / 100f,
                accent = NexusSecondary,
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MetricSummaryCard(
                title = "RAM",
                value = "${snapshot.ram.usagePercent.roundToInt()}%",
                subtitle = "${formatBytes(snapshot.ram.usedBytes)} / ${formatBytes(snapshot.ram.totalBytes)}",
                progress = snapshot.ram.usagePercent / 100f,
                accent = NexusPrimary,
                modifier = Modifier.weight(1f)
            )
            MetricSummaryCard(
                title = "Network",
                value = "↓ ${formatRateKbps(snapshot.network.downloadKbps)}",
                subtitle = "↑ ${formatRateKbps(snapshot.network.uploadKbps)}",
                progress = null,
                accent = NexusSecondary,
                modifier = Modifier.weight(1f)
            )
        }

        // Live CPU + RAM Trend Graph
        NexusPanel(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "CPU & Memory History (${prefs.graphRange.label})",
                        color = NexusTextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "${samples.size} pts",
                        color = NexusTextSecondary,
                        fontSize = 11.sp
                    )
                }
                TelemetryLineChart(
                    primarySeries = samples.map { it.cpuPercent },
                    secondarySeries = samples.map { it.ramPercent },
                    primaryColor = NexusPrimary,
                    secondaryColor = NexusWarning,
                    maxValue = 100f,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(130.dp)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    LegendDot("CPU %", NexusPrimary)
                    LegendDot("RAM %", NexusWarning)
                }
            }
        }

        // Quick Storage & Battery row
        NexusPanel(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Storage & Power",
                    color = NexusTextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Disk I/O: Read ${snapshot.storage.readMbps} MB/s • Write ${snapshot.storage.writeMbps} MB/s",
                    color = NexusTextSecondary,
                    fontSize = 12.sp
                )
                val batText = if (snapshot.battery.present) {
                    "Battery: ${snapshot.battery.percent?.roundToInt() ?: 0}% (${snapshot.battery.state})"
                } else {
                    "Battery: Desktop / Unavailable"
                }
                Text(text = batText, color = NexusTextSecondary, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun CpuTab(snapshot: PcTelemetrySnapshot, prefs: PcMonitorPreferences, client: PcMonitorClient) {
    val samples = client.history.samplesForRange(prefs.graphRange)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        NexusPanel(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(snapshot.cpu.model, color = NexusTextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                KeyValueRow("Utilization", "${snapshot.cpu.utilizationPercent}%")
                KeyValueRow(
                    "Temperature",
                    snapshot.cpu.temperatureC?.let { "$it °C" }
                        ?: "Unavailable (${snapshot.cpu.temperatureStatus.displayLabel})"
                )
                KeyValueRow(
                    "Clock Speed",
                    snapshot.cpu.clockMhz?.let { "${it.roundToInt()} MHz (Max ${snapshot.cpu.maxClockMhz?.roundToInt() ?: 0} MHz)" }
                        ?: "Unavailable"
                )
                KeyValueRow("Cores / Threads", "${snapshot.cpu.physicalCores}C / ${snapshot.cpu.logicalThreads}T")
            }
        }

        NexusPanel(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("CPU Utilization (${prefs.graphRange.label})", color = NexusTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                TelemetryLineChart(
                    primarySeries = samples.map { it.cpuPercent },
                    primaryColor = NexusPrimary,
                    maxValue = 100f,
                    modifier = Modifier.fillMaxWidth().height(120.dp)
                )
            }
        }

        if (snapshot.cpu.perCorePercent.isNotEmpty()) {
            NexusSectionTitle("Per-Core Utilization")
            NexusPanel(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    snapshot.cpu.perCorePercent.forEachIndexed { idx, pct ->
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Core $idx", color = NexusTextSecondary, fontSize = 12.sp)
                                Text("${pct.roundToInt()}%", color = NexusTextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            }
                            LinearProgressIndicator(
                                progress = { (pct / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                                color = NexusPrimary,
                                trackColor = NexusBorder
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GpuTab(snapshot: PcTelemetrySnapshot, prefs: PcMonitorPreferences, client: PcMonitorClient) {
    val samples = client.history.samplesForRange(prefs.graphRange)
    val gpu = snapshot.gpu
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        NexusPanel(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(gpu.model, color = NexusTextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                KeyValueRow(
                    "Utilization",
                    gpu.utilizationPercent?.let { "${it.roundToInt()}%" } ?: gpu.utilizationStatus.displayLabel
                )
                KeyValueRow(
                    "Temperature",
                    gpu.temperatureC?.let { "$it °C" } ?: gpu.temperatureStatus.displayLabel
                )
                KeyValueRow(
                    "VRAM",
                    when {
                        gpu.memoryUsedMb != null && gpu.memoryTotalMb != null ->
                            "${gpu.memoryUsedMb.roundToInt()} / ${gpu.memoryTotalMb.roundToInt()} MB"
                        gpu.memoryTotalMb != null -> "${gpu.memoryTotalMb.roundToInt()} MB Total (Usage unavailable)"
                        else -> gpu.memoryStatus.displayLabel
                    }
                )
                KeyValueRow(
                    "Graphics Clock",
                    gpu.clockMhz?.let { "${it.roundToInt()} MHz" } ?: gpu.clockStatus.displayLabel
                )
                KeyValueRow("Sensor Source", gpu.source)
            }
        }

        val gpuSeries = samples.mapNotNull { it.gpuPercent }
        if (gpuSeries.isNotEmpty()) {
            NexusPanel(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("GPU Utilization (${prefs.graphRange.label})", color = NexusTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    TelemetryLineChart(
                        primarySeries = gpuSeries,
                        primaryColor = NexusSecondary,
                        maxValue = 100f,
                        modifier = Modifier.fillMaxWidth().height(120.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun RamTab(snapshot: PcTelemetrySnapshot, prefs: PcMonitorPreferences, client: PcMonitorClient) {
    val samples = client.history.samplesForRange(prefs.graphRange)
    val ram = snapshot.ram
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        NexusPanel(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Physical Memory", color = NexusTextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                LinearProgressIndicator(
                    progress = { (ram.usagePercent / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                    color = NexusPrimary,
                    trackColor = NexusBorder
                )
                KeyValueRow("Usage", "${ram.usagePercent}%")
                KeyValueRow("Total", formatBytes(ram.totalBytes))
                KeyValueRow("Used", formatBytes(ram.usedBytes))
                KeyValueRow("Available", formatBytes(ram.availableBytes))
                KeyValueRow("Swap / Pagefile", "${formatBytes(ram.swapUsedBytes)} / ${formatBytes(ram.swapTotalBytes)}")
                KeyValueRow("Hardware Spec", ram.spec)
            }
        }

        NexusPanel(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Memory Trend (${prefs.graphRange.label})", color = NexusTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                TelemetryLineChart(
                    primarySeries = samples.map { it.ramPercent },
                    primaryColor = NexusWarning,
                    maxValue = 100f,
                    modifier = Modifier.fillMaxWidth().height(120.dp)
                )
            }
        }
    }
}

@Composable
private fun StorageTab(snapshot: PcTelemetrySnapshot) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        NexusPanel(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Disk I/O Throughput", color = NexusTextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                KeyValueRow("Read Rate", "${snapshot.storage.readMbps} MB/s")
                KeyValueRow("Write Rate", "${snapshot.storage.writeMbps} MB/s")
            }
        }
        NexusSectionTitle("Logical Drives")
        snapshot.storage.drives.forEach { d ->
            NexusPanel(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("${d.mount} (${d.fsType})", color = NexusTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        Text("${d.usagePercent}%", color = if (d.usagePercent >= 90f) NexusError else NexusPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                    LinearProgressIndicator(
                        progress = { (d.usagePercent / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp)),
                        color = if (d.usagePercent >= 90f) NexusError else NexusPrimary,
                        trackColor = NexusBorder
                    )
                    KeyValueRow("Used / Total", "${formatBytes(d.usedBytes)} / ${formatBytes(d.totalBytes)}")
                    KeyValueRow("Free Space", formatBytes(d.freeBytes))
                }
            }
        }
    }
}

@Composable
private fun NetworkTab(snapshot: PcTelemetrySnapshot, prefs: PcMonitorPreferences, client: PcMonitorClient) {
    val samples = client.history.samplesForRange(prefs.graphRange)
    val net = snapshot.network
    val maxThroughput = (samples.maxOfOrNull { maxOf(it.netDownKbps, it.netUpKbps) } ?: 100f).coerceAtLeast(100f)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        NexusPanel(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Live Traffic", color = NexusTextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                KeyValueRow("Download", formatRateKbps(net.downloadKbps))
                KeyValueRow("Upload", formatRateKbps(net.uploadKbps))
                KeyValueRow("Total Received", formatBytes(net.totalReceivedBytes))
                KeyValueRow("Total Sent", formatBytes(net.totalSentBytes))
                net.wifiSsid?.let {
                    KeyValueRow("Wi-Fi SSID", "$it (${net.wifiSignalPercent ?: 0}%)")
                }
            }
        }

        NexusPanel(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Throughput (${prefs.graphRange.label})", color = NexusTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                TelemetryLineChart(
                    primarySeries = samples.map { it.netDownKbps },
                    secondarySeries = samples.map { it.netUpKbps },
                    primaryColor = NexusPrimary,
                    secondaryColor = NexusSecondary,
                    maxValue = maxThroughput,
                    modifier = Modifier.fillMaxWidth().height(120.dp)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    LegendDot("Download", NexusPrimary)
                    LegendDot("Upload", NexusSecondary)
                }
            }
        }

        if (net.interfaces.isNotEmpty()) {
            NexusSectionTitle("Active Interfaces")
            net.interfaces.forEach { iface ->
                NexusPanel(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(iface.name, color = NexusTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        KeyValueRow("IPv4", iface.ipv4)
                        KeyValueRow("Link Speed", if (iface.speedMbps > 0) "${iface.speedMbps} Mbps" else "Unknown")
                    }
                }
            }
        }
    }
}

@Composable
private fun BatteryTab(snapshot: PcTelemetrySnapshot) {
    val b = snapshot.battery
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        NexusPanel(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.BatteryChargingFull, contentDescription = null, tint = NexusPrimary)
                    Text("Power & Battery", color = NexusTextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
                if (!b.present) {
                    Text(
                        "No battery detected (desktop PC or battery sensor unavailable).",
                        color = NexusTextSecondary,
                        fontSize = 13.sp
                    )
                } else {
                    LinearProgressIndicator(
                        progress = { ((b.percent ?: 0f) / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                        color = NexusPrimary,
                        trackColor = NexusBorder
                    )
                    KeyValueRow("Charge Level", "${b.percent?.roundToInt() ?: 0}%")
                    KeyValueRow("State", b.state)
                    KeyValueRow("AC Power", if (b.powerPlugged == true) "Plugged In" else "On Battery")
                    KeyValueRow(
                        "Estimated Time",
                        b.secondsRemaining?.let { formatUptime(it.toLong()) } ?: "Calculating / Unavailable"
                    )
                }
            }
        }
    }
}

@Composable
private fun ProcessesTab(snapshot: PcTelemetrySnapshot) {
    var sortBy by remember { mutableStateOf(ProcessSortField.CPU) }
    val sorted = remember(snapshot.processes, sortBy) {
        when (sortBy) {
            ProcessSortField.CPU -> snapshot.processes.sortedByDescending { it.cpuPercent }
            ProcessSortField.MEMORY -> snapshot.processes.sortedByDescending { it.memoryMb }
            ProcessSortField.NAME -> snapshot.processes.sortedBy { it.name.lowercase() }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Top Processes (Read-Only)", color = NexusTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ProcessSortField.entries.forEach { field ->
                    val active = field == sortBy
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (active) NexusPrimary.copy(alpha = 0.18f) else NexusSurface)
                            .border(1.dp, if (active) NexusPrimary else NexusBorder, RoundedCornerShape(8.dp))
                            .clickable { sortBy = field }
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(field.label, color = if (active) NexusPrimary else NexusTextSecondary, fontSize = 11.sp)
                    }
                }
            }
        }

        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(sorted, key = { it.pid }) { proc ->
                NexusPanel(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = proc.name,
                                color = NexusTextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "PID ${proc.pid} • ${proc.status}",
                                color = NexusTextSecondary,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "CPU ${proc.cpuPercent}%",
                                color = NexusPrimary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${proc.memoryMb.roundToInt()} MB",
                                color = NexusTextSecondary,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HardwareTab(snapshot: PcTelemetrySnapshot) {
    val hw = snapshot.hardware
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        NexusPanel(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("System & Motherboard", color = NexusTextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                KeyValueRow("Hostname", hw.hostname)
                KeyValueRow("OS", "${hw.os} (${hw.osVersion})")
                KeyValueRow("Architecture", hw.architecture)
                KeyValueRow("Motherboard", hw.motherboard)
                KeyValueRow("BIOS", hw.bios)
                KeyValueRow("Uptime", formatUptime(hw.uptimeSeconds))
                KeyValueRow("Companion Ver", snapshot.companionVersion)
            }
        }

        NexusPanel(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Thermal & Fan Sensors", color = NexusTextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                KeyValueRow("Sensor Provider", snapshot.sensorSource)
                KeyValueRow("Fan Telemetry", snapshot.fanStatus.displayLabel)
                snapshot.fans.forEach { fan ->
                    KeyValueRow(fan.name, "${fan.rpm} RPM")
                }
            }
        }

        if (hw.gpuAdapters.isNotEmpty()) {
            NexusSectionTitle("Installed GPU Adapters")
            hw.gpuAdapters.forEach { g ->
                NexusPanel(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(g.name, color = NexusTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        KeyValueRow("Driver", g.driverVersion)
                        KeyValueRow("Adapter RAM", g.adapterRamMb?.let { "${it.roundToInt()} MB" } ?: "Unavailable")
                    }
                }
            }
        }
    }
}

@Composable
private fun MonitoringSettingsTab(
    prefs: PcMonitorPreferences,
    repository: PcMonitorRepository,
    client: PcMonitorClient,
    onPairClick: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var thresholds by remember(prefs.thresholds) { mutableStateOf(prefs.thresholds) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Refresh Interval
        NexusPanel(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Polling Refresh Interval", color = NexusTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RefreshIntervalOption.entries.forEach { opt ->
                        val active = opt == prefs.refreshInterval
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) NexusPrimary.copy(alpha = 0.18f) else NexusCard)
                                .border(1.dp, if (active) NexusPrimary else NexusBorder, RoundedCornerShape(8.dp))
                                .clickable {
                                    scope.launch {
                                        repository.setRefreshInterval(opt)
                                        client.updateSettings(prefs.copy(refreshInterval = opt))
                                    }
                                }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(opt.label, color = if (active) NexusPrimary else NexusTextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Graph Time Range
        NexusPanel(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Graph History Window", color = NexusTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GraphTimeRange.entries.forEach { range ->
                        val active = range == prefs.graphRange
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) NexusPrimary.copy(alpha = 0.18f) else NexusCard)
                                .border(1.dp, if (active) NexusPrimary else NexusBorder, RoundedCornerShape(8.dp))
                                .clickable { scope.launch { repository.setGraphRange(range) } }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(range.label, color = if (active) NexusPrimary else NexusTextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Auto-Reconnect
        NexusPanel(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Auto Reconnect", color = NexusTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text("Automatically retry TLS session if interrupted", color = NexusTextSecondary, fontSize = 12.sp)
                }
                Switch(
                    checked = prefs.autoReconnect,
                    onCheckedChange = { enabled ->
                        scope.launch {
                            repository.setAutoReconnect(enabled)
                            client.updateSettings(prefs.copy(autoReconnect = enabled))
                        }
                    },
                    colors = SwitchDefaults.colors(checkedThumbColor = NexusBackground, checkedTrackColor = NexusPrimary)
                )
            }
        }

        // Alert Thresholds
        NexusPanel(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Alert Thresholds", color = NexusTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                ThresholdSlider("CPU High", thresholds.cpuHighPercent, 50f..99f, "%") {
                    thresholds = thresholds.copy(cpuHighPercent = it)
                }
                ThresholdSlider("RAM High", thresholds.ramHighPercent, 50f..99f, "%") {
                    thresholds = thresholds.copy(ramHighPercent = it)
                }
                ThresholdSlider("Temperature High", thresholds.tempHighC, 60f..105f, "°C") {
                    thresholds = thresholds.copy(tempHighC = it)
                }
                ThresholdSlider("Disk Full", thresholds.diskHighPercent, 60f..99f, "%") {
                    thresholds = thresholds.copy(diskHighPercent = it)
                }
                Button(
                    onClick = {
                        scope.launch {
                            repository.updateThresholds(thresholds)
                            client.updateSettings(prefs.copy(thresholds = thresholds))
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NexusPrimary, contentColor = NexusBackground)
                ) {
                    Text("Save Thresholds", fontWeight = FontWeight.Bold)
                }
            }
        }

        // Paired PCs Management
        NexusSectionTitle("Paired Computers")
        Button(
            onClick = onPairClick,
            colors = ButtonDefaults.buttonColors(containerColor = NexusSecondary, contentColor = NexusBackground)
        ) {
            Text("Add / Pair Windows PC", fontWeight = FontWeight.Bold)
        }
        prefs.pairedPcs.forEach { pc ->
            val isActive = prefs.activePc?.id == pc.id
            NexusPanel(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clickable {
                                scope.launch {
                                    repository.setActivePc(pc.id)
                                    client.connect(pc)
                                }
                            }
                    ) {
                        Text(
                            text = if (isActive) "${pc.hostname} (Active)" else pc.hostname,
                            color = if (isActive) NexusPrimary else NexusTextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${pc.host}:${pc.port}",
                            color = NexusTextSecondary,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                    IconButton(onClick = {
                        scope.launch {
                            if (isActive) client.disconnect()
                            repository.removePairedPc(pc.id)
                        }
                    }) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove PC", tint = NexusError)
                    }
                }
            }
        }
    }
}

@Composable
private fun PairPcDialog(
    client: PcMonitorClient,
    startInManualMode: Boolean = false,
    onDismiss: () -> Unit,
    onSaveAndConnect: (PairedPcProfile) -> Unit
) {
    val scope = rememberCoroutineScope()
    var manualMode by remember(startInManualMode) { mutableStateOf(startInManualMode) }
    var payloadInput by remember { mutableStateOf("") }
    var companionId by remember { mutableStateOf("") }
    var host by remember { mutableStateOf("") }
    var portText by remember { mutableStateOf("47725") }
    var token by remember { mutableStateOf("") }
    var certSha by remember { mutableStateOf("") }
    var hostname by remember { mutableStateOf("") }
    var testStatus by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = NexusTextPrimary,
        unfocusedTextColor = NexusTextPrimary,
        focusedBorderColor = NexusPrimary,
        unfocusedBorderColor = NexusBorder,
        focusedLabelColor = NexusPrimary,
        unfocusedLabelColor = NexusTextSecondary
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NexusSurface,
        title = {
            Text(
                text = if (manualMode) "Advanced: Connect by IP" else "QR Pairing",
                color = NexusTextPrimary,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { manualMode = false },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("QR Payload", color = if (!manualMode) NexusPrimary else NexusTextSecondary, fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = { manualMode = true },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Manual IP", color = if (manualMode) NexusPrimary else NexusTextSecondary, fontSize = 12.sp)
                    }
                }
                if (!manualMode) {
                    OutlinedTextField(
                        value = payloadInput,
                        onValueChange = { raw ->
                            payloadInput = raw
                            TelemetryJsonParser.parsePairingPayload(raw)?.let { parsed ->
                                companionId = parsed.companionId
                                host = parsed.host
                                portText = parsed.port.toString()
                                token = parsed.token
                                certSha = parsed.certSha256
                                hostname = parsed.hostname
                                testStatus = "Parsed QR payload for ${parsed.hostname} (${parsed.host}:${parsed.port})"
                            }
                        },
                        label = { Text("Paste QR / Companion Payload JSON") },
                        colors = fieldColors,
                        maxLines = 4
                    )
                }
                if (manualMode || host.isNotBlank()) {
                    OutlinedTextField(
                        value = host,
                        onValueChange = { host = it },
                        label = { Text("PC IP Address") },
                        colors = fieldColors,
                        singleLine = true
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = portText,
                            onValueChange = { portText = it.filter(Char::isDigit) },
                            label = { Text("Port") },
                            colors = fieldColors,
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = hostname,
                            onValueChange = { hostname = it },
                            label = { Text("Name") },
                            colors = fieldColors,
                            singleLine = true,
                            modifier = Modifier.weight(1.5f)
                        )
                    }
                    OutlinedTextField(
                        value = token,
                        onValueChange = { token = it },
                        label = { Text("Pairing Token") },
                        colors = fieldColors,
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = certSha,
                        onValueChange = { certSha = it },
                        label = { Text("TLS SHA-256 (optional TOFU)") },
                        colors = fieldColors,
                        singleLine = true
                    )
                }
                testStatus?.let {
                    Text(it, color = NexusSecondary, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(
                    enabled = !testing && host.isNotBlank() && token.isNotBlank(),
                    onClick = {
                        testing = true
                        testStatus = "Testing TLS handshake..."
                        val profile = PairedPcProfile(
                            companionId = companionId,
                            hostname = hostname.ifBlank { host },
                            host = host.trim(),
                            port = portText.toIntOrNull() ?: 47725,
                            token = token.trim(),
                            certSha256 = certSha.trim().uppercase()
                        )
                        scope.launch {
                            val (ok, msg) = client.testConnection(profile)
                            testStatus = msg
                            testing = false
                            if (ok) onSaveAndConnect(profile)
                        }
                    }
                ) {
                    Text(if (testing) "Testing..." else "Verify & Connect", color = NexusPrimary)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = NexusTextSecondary)
            }
        }
    )
}

@Composable
private fun MetricSummaryCard(
    title: String,
    value: String,
    subtitle: String,
    progress: Float?,
    accent: Color,
    modifier: Modifier = Modifier
) {
    NexusPanel(modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, color = NexusTextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Text(
                text = value,
                color = NexusTextPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (progress != null) {
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                    color = accent,
                    trackColor = NexusBorder
                )
            }
            Text(
                text = subtitle,
                color = NexusTextSecondary,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TelemetryLineChart(
    primarySeries: List<Float>,
    secondarySeries: List<Float> = emptyList(),
    primaryColor: Color,
    secondaryColor: Color = NexusSecondary,
    maxValue: Float = 100f,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(NexusCard)
            .border(1.dp, NexusBorder, RoundedCornerShape(10.dp))
            .padding(8.dp)
    ) {
        if (primarySeries.size < 2) {
            Text(
                text = "Collecting live samples...",
                color = NexusTextSecondary,
                fontSize = 12.sp,
                modifier = Modifier.align(Alignment.Center)
            )
        } else {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val safeMax = maxValue.coerceAtLeast(1f)
                // Horizontal guide lines
                listOf(0.25f, 0.5f, 0.75f).forEach { frac ->
                    drawLine(
                        color = NexusBorder.copy(alpha = 0.6f),
                        start = Offset(0f, h * frac),
                        end = Offset(w, h * frac),
                        strokeWidth = 1.dp.toPx()
                    )
                }

                fun drawSeries(values: List<Float>, color: Color) {
                    if (values.size < 2) return
                    val path = Path()
                    values.forEachIndexed { idx, v ->
                        val x = (idx.toFloat() / (values.size - 1).coerceAtLeast(1)) * w
                        val y = h - ((v / safeMax).coerceIn(0f, 1f) * h)
                        if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(
                        path = path,
                        color = color,
                        style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
                    )
                }

                if (secondarySeries.size >= 2) {
                    drawSeries(secondarySeries, secondaryColor)
                }
                drawSeries(primarySeries, primaryColor)
            }
        }
    }
}

@Composable
private fun ThresholdSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    unit: String,
    onChange: (Float) -> Unit
) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = NexusTextSecondary, fontSize = 12.sp)
            Text("${value.roundToInt()}$unit", color = NexusTextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = NexusPrimary, activeTrackColor = NexusPrimary)
        )
    }
}

@Composable
private fun KeyValueRow(key: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(key, color = NexusTextSecondary, fontSize = 12.sp)
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            color = NexusTextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
        Text(label, color = NexusTextSecondary, fontSize = 11.sp)
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val gb = bytes / (1024.0 * 1024.0 * 1024.0)
    if (gb >= 1.0) return String.format("%.1f GB", gb)
    val mb = bytes / (1024.0 * 1024.0)
    return String.format("%.0f MB", mb)
}

private fun formatRateKbps(kbps: Float): String {
    return if (kbps >= 1024f) {
        String.format("%.1f MB/s", kbps / 1024f)
    } else {
        String.format("%.0f KB/s", kbps)
    }
}

private fun formatUptime(seconds: Long): String {
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    return "${h}h ${m}m"
}
