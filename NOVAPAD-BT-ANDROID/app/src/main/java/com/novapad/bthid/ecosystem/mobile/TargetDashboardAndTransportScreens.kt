package com.novapad.bthid.ecosystem.mobile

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
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novapad.bthid.ecosystem.NexusEcosystemCoordinator
import com.novapad.bthid.ecosystem.PendingPeerApproval
import com.novapad.bthid.ecosystem.TargetCapability
import com.novapad.bthid.ecosystem.TransportModePreference

@Composable
fun TargetPermissionApprovalDialog(
    request: PendingPeerApproval,
    onApprove: (Set<TargetCapability>) -> Unit,
    onReject: () -> Unit
) {
    var customizeOpen by remember(request.requestId) { mutableStateOf(false) }
    var selectedCaps by remember(request.requestId) { mutableStateOf(request.selectedCapabilities) }

    AlertDialog(
        onDismissRequest = onReject,
        containerColor = MobileColors.Card,
        title = {
            Text(
                "Incoming Connection Request",
                color = MobileColors.TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("Device: ${request.peerName}", color = MobileColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Text("Model: ${request.peerModel} • ${request.peerAndroidVersion}", color = MobileColors.TextSecondary, fontSize = 12.sp)
                Text("Method: ${request.connectionMethod} (${request.remoteIp})", color = MobileColors.Cyan, fontSize = 12.sp)
                Text("Security: ${request.securityStatus}", color = MobileColors.Connected, fontSize = 12.sp)

                Spacer(Modifier.height(4.dp))
                TextButton(onClick = { customizeOpen = !customizeOpen }) {
                    Text(
                        if (customizeOpen) "Hide Capability Selection" else "Customize Permissions (${selectedCaps.size}/${TargetCapability.entries.size})",
                        color = MobileColors.Cyan,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                if (customizeOpen) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { selectedCaps = TargetCapability.entries.toSet() }) {
                            Text("Allow All", color = MobileColors.Connected, fontSize = 11.sp)
                        }
                        TextButton(onClick = { selectedCaps = emptySet() }) {
                            Text("Deny All", color = MobileColors.Error, fontSize = 11.sp)
                        }
                    }
                    TargetCapability.entries.forEach { cap ->
                        val checked = cap in selectedCaps
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    selectedCaps = if (checked) selectedCaps - cap else selectedCaps + cap
                                }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = {
                                    selectedCaps = if (it) selectedCaps + cap else selectedCaps - cap
                                }
                            )
                            Text(cap.label, color = MobileColors.TextPrimary, fontSize = 12.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onApprove(selectedCaps) },
                colors = ButtonDefaults.buttonColors(containerColor = MobileColors.Cyan, contentColor = Color.Black)
            ) { Text("Allow Selected (${selectedCaps.size})", fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onReject) {
                Text("Reject", color = MobileColors.Error)
            }
        }
    )
}

@Composable
fun TargetSessionDashboardScreen(
    coordinator: NexusEcosystemCoordinator,
    onBack: () -> Unit
) {
    val peerState by coordinator.peerServer.state.collectAsState()
    val grants by coordinator.peerServer.targetPermissions.grants.collectAsState()
    val transport by coordinator.dualTransport.metrics.collectAsState()
    val activeGrant = grants.values.maxByOrNull { it.updatedAtMs }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MobileColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
    ) {
        NexusTopBar(title = "Target Permission Control", onBack = onBack)
        Spacer(Modifier.height(8.dp))

        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MobileColors.Card)
                        .border(1.dp, MobileColors.Border, RoundedCornerShape(14.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        activeGrant?.deviceName ?: peerState.connectedPeerName ?: "No Active Controller",
                        color = MobileColors.TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    Text(
                        "Transport: ${transport.activeTransport.label} • Host: ${if (peerState.isRunning) "Listening" else "Stopped"}",
                        color = MobileColors.Cyan,
                        fontSize = 12.sp
                    )
                    Text(
                        "Screen Share: ${if (NexusScreenCaptureService.isSharing.collectAsState().value) "Active" else "Stopped"}",
                        color = MobileColors.TextSecondary,
                        fontSize = 12.sp
                    )
                    if (activeGrant != null) {
                        Spacer(Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NexusSecondaryButton(
                                text = "Revoke All",
                                modifier = Modifier.weight(1f),
                                onClick = { coordinator.peerServer.revokeAllImmediate(activeGrant.deviceId) }
                            )
                            NexusSecondaryButton(
                                text = "Disconnect",
                                modifier = Modifier.weight(1f),
                                onClick = { coordinator.peerServer.stop() }
                            )
                        }
                    }
                }
            }

            if (activeGrant == null) {
                item {
                    NexusEmptyState(
                        title = "No controller permissions configured",
                        subtitle = "When a controller phone pairs with this phone, its granted capabilities appear here for live control and instant revocation."
                    )
                }
            } else {
                items(TargetCapability.entries, key = { it.name }) { cap ->
                    val enabled = !activeGrant.revoked && cap in activeGrant.grantedCapabilities
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MobileColors.Card)
                            .border(1.dp, MobileColors.Border, RoundedCornerShape(12.dp))
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(cap.label, color = MobileColors.TextPrimary, fontWeight = FontWeight.Medium, fontSize = 14.sp)
                            Text(
                                if (enabled) "Authorized" else "Revoked / Denied",
                                color = if (enabled) MobileColors.Connected else MobileColors.Error,
                                fontSize = 11.sp
                            )
                        }
                        Switch(
                            checked = enabled,
                            onCheckedChange = {
                                coordinator.peerServer.setCapabilityEnabledImmediate(activeGrant.deviceId, cap, it)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun TransportManagerScreen(
    coordinator: NexusEcosystemCoordinator,
    onBack: () -> Unit
) {
    val metrics by coordinator.dualTransport.metrics.collectAsState()
    val eco by coordinator.uiState.collectAsState()

    LaunchedEffect(Unit) {
        coordinator.dualTransport.refreshCapabilities()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MobileColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
    ) {
        NexusTopBar(title = "Dual Transport Manager", onBack = onBack)
        Spacer(Modifier.height(8.dp))

        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MobileColors.Card)
                        .border(1.dp, MobileColors.Border, RoundedCornerShape(14.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Connection Mode", color = MobileColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    NexusSegmentedControl(
                        options = TransportModePreference.entries.map { it.label },
                        selectedIndex = TransportModePreference.entries.indexOf(metrics.preference),
                        onSelect = { idx -> coordinator.migrateTransport(TransportModePreference.entries[idx]) }
                    )
                    Text(metrics.statusDetail, color = MobileColors.Cyan, fontSize = 12.sp)
                }
            }

            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MobileColors.Card)
                        .border(1.dp, MobileColors.Border, RoundedCornerShape(14.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("Live Transport Telemetry", color = MobileColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text("Active Transport: ${metrics.activeTransport.label}", color = MobileColors.Connected, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text("Latency: ${metrics.latencyMs?.let { "${it} ms" } ?: "Not measured yet"}", color = MobileColors.TextSecondary, fontSize = 12.sp)
                    Text("Stability: ${metrics.stabilityLabel}", color = MobileColors.TextSecondary, fontSize = 12.sp)
                    Text("Wi-Fi Available: ${if (metrics.wifiAvailable) "Yes" else "No"}", color = MobileColors.TextSecondary, fontSize = 12.sp)
                    Text("Bluetooth RFCOMM: ${if (metrics.bluetoothAvailable) "Ready" else "Unavailable"}", color = MobileColors.TextSecondary, fontSize = 12.sp)
                }
            }

            if (metrics.bondedBtPeers.isNotEmpty() && eco.activeTarget != null) {
                item {
                    Text("Bind Bonded Bluetooth Peer (for BT RFCOMM)", color = MobileColors.TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                items(metrics.bondedBtPeers, key = { it.address }) { bt ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MobileColors.Card)
                            .border(1.dp, MobileColors.Border, RoundedCornerShape(12.dp))
                            .clickable {
                                val updated = eco.activeTarget!!.copy(bluetoothAddress = bt.address)
                                coordinator.security.registerOrUpdateDevice(updated)
                                coordinator.switchTargetDevice(updated)
                            }
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(bt.name, color = MobileColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text(bt.address, color = MobileColors.TextSecondary, fontSize = 11.sp)
                        }
                        Text(
                            if (eco.activeTarget?.bluetoothAddress == bt.address) "Bound" else "Bind",
                            color = MobileColors.Cyan,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}
