package com.novapad.bthid.features.connections

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.HealthAndSafety
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Usb
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.outlined.WifiTethering
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novapad.bthid.core.connections.ConnectionTransportState
import com.novapad.bthid.core.connections.TransportStatus
import com.novapad.bthid.core.connections.TransportType
import com.novapad.bthid.core.connections.UniversalConnectionManager
import com.novapad.bthid.features.pcmonitor.PairedPcProfile
import com.novapad.bthid.ui.components.NexusPanel
import com.novapad.bthid.ui.components.NexusSectionTitle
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
import java.text.DateFormat
import java.util.Date

@Composable
fun ConnectionDashboardScreen(
    manager: UniversalConnectionManager,
    onOpenBluetoothDevices: () -> Unit,
    onOpenPcMonitor: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onBack: () -> Unit
) {
    val snapshot by manager.snapshot.collectAsState()
    val wifiPeers by manager.wifiDirectManager.peers.collectAsState()
    val lanDiscovered by manager.lanManager.discoveredPcs.collectAsState()
    val usbPeer by manager.usbManager.discoveredPeer.collectAsState()
    val usbCable by manager.usbManager.usbCableConnected.collectAsState()
    val savedComputers by manager.savedComputers.collectAsState(initial = emptyList())
    val prefs by manager.connectionPreferences.collectAsState(initial = com.novapad.bthid.core.connections.ConnectionPreferences())
    val monitorPrefs by manager.monitorRepo.preferencesFlow.collectAsState(initial = com.novapad.bthid.features.pcmonitor.PcMonitorPreferences())
    val scope = rememberCoroutineScope()

    val wifiPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) manager.wifiDirectManager.discoverPeers()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NexusBackground)
            .statusBarsPadding()
    ) {
        // Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = NexusTextPrimary)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Connect to Your Computer",
                    color = NexusTextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Bluetooth HID + Wi-Fi Direct + Same Wi-Fi + USB",
                    color = NexusTextSecondary,
                    fontSize = 12.sp
                )
            }
            IconButton(onClick = onOpenDiagnostics) {
                Icon(Icons.Outlined.HealthAndSafety, contentDescription = "Diagnostics", tint = NexusSecondary)
            }
            IconButton(onClick = { manager.scanAllTransports() }) {
                Icon(Icons.Outlined.Refresh, contentDescription = "Scan All", tint = NexusPrimary)
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Bluetooth HID (Independent Input Transport)
            TransportCard(
                title = "Bluetooth HID",
                icon = Icons.Outlined.Bluetooth,
                status = snapshot.bluetoothHid
            ) {
                val btReady = snapshot.bluetoothHid.isConnected
                Text(
                    text = "Mouse: ${if (manager.bluetoothManager.isMouseKeyboardReady()) "Ready" else if (btReady) "Switch to Combo" else "Disconnected"} • " +
                        "Keyboard: ${if (manager.bluetoothManager.isMouseKeyboardReady()) "Ready" else "Disconnected"} • " +
                        "Gamepad: ${if (manager.bluetoothManager.isGamepadReady()) "Ready" else "Standby"}",
                    color = NexusTextSecondary,
                    fontSize = 12.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onOpenBluetoothDevices,
                        colors = ButtonDefaults.buttonColors(containerColor = NexusPrimary, contentColor = NexusBackground)
                    ) {
                        Text("Manage Bluetooth", fontWeight = FontWeight.Bold)
                    }
                    if (btReady) {
                        OutlinedButton(onClick = { manager.bluetoothManager.disconnectSafely() }) {
                            Text("Disconnect", color = NexusError)
                        }
                    }
                }
            }

            // 2. Wi-Fi Direct
            TransportCard(
                title = "Wi-Fi Direct",
                icon = Icons.Outlined.WifiTethering,
                status = snapshot.wifiDirect
            ) {
                if (!manager.wifiDirectManager.hasRequiredPermission()) {
                    OutlinedButton(onClick = {
                        wifiPermLauncher.launch(manager.wifiDirectManager.requiredPermissionName())
                    }) {
                        Text("Grant Nearby Wi-Fi Permission", color = NexusWarning)
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { manager.wifiDirectManager.discoverPeers() },
                            colors = ButtonDefaults.buttonColors(containerColor = NexusSecondary, contentColor = NexusBackground)
                        ) {
                            Text("Discover Peers", fontWeight = FontWeight.Bold)
                        }
                        if (snapshot.wifiDirect.state == ConnectionTransportState.CONNECTED ||
                            snapshot.wifiDirect.state == ConnectionTransportState.CONNECTING
                        ) {
                            OutlinedButton(onClick = { manager.wifiDirectManager.disconnect() }) {
                                Text("Disconnect", color = NexusError)
                            }
                        }
                    }
                }
                wifiPeers.forEach { peer ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(NexusCard)
                            .border(1.dp, NexusBorder, RoundedCornerShape(10.dp))
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(peer.deviceName, color = NexusTextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text("${peer.deviceAddress} • ${peer.statusLabel}", color = NexusTextSecondary, fontSize = 11.sp)
                        }
                        Text(
                            text = "CONNECT",
                            color = NexusPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable { manager.wifiDirectManager.connectToPeer(peer) }
                        )
                    }
                }
            }

            // 3. Same Wi-Fi
            TransportCard(
                title = "Same Wi-Fi",
                icon = Icons.Outlined.Wifi,
                status = snapshot.sameWifi
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { manager.lanManager.startDiscovery(monitorPrefs.pairedPcs) },
                        colors = ButtonDefaults.buttonColors(containerColor = NexusSecondary, contentColor = NexusBackground)
                    ) {
                        Text("Search Companion", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(onClick = onOpenPcMonitor) {
                        Text("Open PC Monitor", color = NexusTextPrimary)
                    }
                }
                lanDiscovered.forEach { pc ->
                    val trusted = monitorPrefs.pairedPcs.firstOrNull {
                        (pc.companionId.isNotBlank() && it.companionId == pc.companionId) ||
                            (it.host == pc.host && it.port == pc.port)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(NexusCard)
                            .border(1.dp, NexusBorder, RoundedCornerShape(10.dp))
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(pc.hostname, color = NexusTextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = "${pc.os} • ${pc.host}:${pc.port} • ${if (trusted != null) "Paired" else "Pairing required"}",
                                color = NexusTextSecondary,
                                fontSize = 11.sp
                            )
                        }
                        Text(
                            text = if (trusted != null) "CONNECT" else "PAIR IN MONITOR",
                            color = NexusPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable {
                                if (trusted != null) {
                                    scope.launch {
                                        manager.connectTelemetry(trusted.copy(host = pc.host, port = pc.port), TransportType.SAME_WIFI)
                                        onOpenPcMonitor()
                                    }
                                } else {
                                    onOpenPcMonitor()
                                }
                            }
                        )
                    }
                }
            }

            // 4. USB
            TransportCard(
                title = "USB",
                icon = Icons.Outlined.Usb,
                status = snapshot.usb
            ) {
                Text(
                    text = "Cable: ${if (usbCable) "Attached" else "Not Detected"} • Transport: USB Tethering (RNDIS/NCM)",
                    color = NexusTextSecondary,
                    fontSize = 12.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { manager.usbManager.scanUsbLink() },
                        colors = ButtonDefaults.buttonColors(containerColor = NexusSecondary, contentColor = NexusBackground)
                    ) {
                        Text("Check USB", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(onClick = { manager.usbManager.openUsbTetheringSettings() }) {
                        Text("USB Tethering", color = NexusTextPrimary)
                    }
                }
                usbPeer?.let { peer ->
                    val trusted = monitorPrefs.pairedPcs.firstOrNull {
                        (peer.companionId.isNotBlank() && it.companionId == peer.companionId) ||
                            it.hostname == peer.hostname
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(NexusCard)
                            .border(1.dp, NexusPrimary, RoundedCornerShape(10.dp))
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${peer.hostname} (USB)", color = NexusTextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text("${peer.interfaceName} -> ${peer.companionHost}:${peer.port}", color = NexusTextSecondary, fontSize = 11.sp)
                        }
                        Text(
                            text = if (trusted != null) "CONNECT" else "PAIR",
                            color = NexusPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable {
                                if (trusted != null) {
                                    scope.launch {
                                        manager.connectTelemetry(
                                            trusted.copy(host = peer.companionHost, port = peer.port),
                                            TransportType.USB
                                        )
                                        onOpenPcMonitor()
                                    }
                                } else {
                                    onOpenPcMonitor()
                                }
                            }
                        )
                    }
                }
            }

            // 5. Preferred Telemetry Policy
            NexusSectionTitle("Preferred Telemetry Transport")
            NexusPanel(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(TransportType.SAME_WIFI, TransportType.WIFI_DIRECT, TransportType.USB).forEach { t ->
                            val active = prefs.preferredTelemetryTransport == t
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (active) NexusPrimary.copy(alpha = 0.18f) else NexusCard)
                                    .border(1.dp, if (active) NexusPrimary else NexusBorder, RoundedCornerShape(8.dp))
                                    .clickable { scope.launch { manager.stateRepository.setPreferredTransport(t) } }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(t.label, color = if (active) NexusPrimary else NexusTextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Auto-reconnect trusted PCs", color = NexusTextPrimary, fontSize = 13.sp)
                        Switch(
                            checked = prefs.autoReconnectTrusted,
                            onCheckedChange = { scope.launch { manager.stateRepository.setAutoReconnect(it) } },
                            colors = SwitchDefaults.colors(checkedThumbColor = NexusBackground, checkedTrackColor = NexusPrimary)
                        )
                    }
                }
            }

            // 6. Saved Devices
            if (savedComputers.isNotEmpty()) {
                NexusSectionTitle("Saved Devices")
                savedComputers.forEach { dev ->
                    NexusPanel(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(dev.hostname, color = NexusTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    text = "${dev.os} • ${if (dev.trusted) "Trusted" else "Untrusted"} • Pref: ${dev.preferredTransport.label}",
                                    color = NexusSecondary,
                                    fontSize = 11.sp
                                )
                                dev.lastConnectedMs?.let { ts ->
                                    Text(
                                        text = "Last: ${DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(ts))}",
                                        color = NexusTextSecondary,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                            IconButton(onClick = {
                                scope.launch {
                                    manager.stateRepository.removeSavedComputer(dev.id)
                                    manager.monitorRepo.removePairedPc(dev.id)
                                }
                            }) {
                                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove", tint = NexusError)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TransportCard(
    title: String,
    icon: ImageVector,
    status: TransportStatus,
    content: @Composable () -> Unit
) {
    val stateColor = when (status.state) {
        ConnectionTransportState.CONNECTED -> NexusPrimary
        ConnectionTransportState.CONNECTING,
        ConnectionTransportState.DISCOVERING,
        ConnectionTransportState.RECONNECTING,
        ConnectionTransportState.PAIRING -> NexusWarning
        ConnectionTransportState.DEVICE_FOUND -> NexusSecondary
        ConnectionTransportState.CONNECTION_FAILED -> NexusError
        ConnectionTransportState.UNAVAILABLE,
        ConnectionTransportState.PAIRING_REQUIRED,
        ConnectionTransportState.DISCONNECTED -> NexusTextSecondary
    }

    NexusPanel(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(icon, contentDescription = null, tint = stateColor, modifier = Modifier.size(20.dp))
                    Text(title, color = NexusTextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(stateColor))
                    Text(status.state.label, color = stateColor, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
            Text(
                text = status.detail,
                color = NexusTextSecondary,
                fontSize = 12.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            status.errorReason?.let { err ->
                Text(
                    text = err,
                    color = NexusError,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
            content()
        }
    }
}
