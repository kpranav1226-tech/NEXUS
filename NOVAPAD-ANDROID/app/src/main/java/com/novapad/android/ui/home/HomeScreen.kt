package com.novapad.android.ui.home

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novapad.android.communication.ConnectionManager
import com.novapad.android.model.ConnectionState
import com.novapad.android.model.ControllerMode
import com.novapad.android.ui.components.ConnectionStatusBadge
import com.novapad.android.ui.theme.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    connectionManager: ConnectionManager,
    onNavigateToController: () -> Unit,
    onNavigateToSettings: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val connState by connectionManager.connectionState.collectAsState()
    val currentMode by connectionManager.currentMode.collectAsState()
    val discoveredPcs by connectionManager.discovery.discoveredPcs.collectAsState()
    val isDiscovering by connectionManager.discovery.isDiscovering.collectAsState()
    val pairingState by connectionManager.pairing.state.collectAsState()
    val latencyMs by connectionManager.heartbeat.latencyMs.collectAsState()

    var manualIp by remember { mutableStateOf(connectionManager.prefs.lastConnectedIp.ifEmpty { "192.168.1." }) }
    var pinInput by remember { mutableStateOf("") }
    var showPinDialog by remember { mutableStateOf(false) }

    LaunchedEffect(connState) {
        if (connState is ConnectionState.Pairing) {
            showPinDialog = true
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NovaDarkBackground)
            .padding(16.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "NOVA",
                            color = Color.White,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Black
                        )
                        Text(
                            text = "PAD",
                            color = NovaCyan,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                    Text(
                        text = "Mobile-to-PC Gaming Controller",
                        color = NovaTextSecondary,
                        fontSize = 12.sp
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ConnectionStatusBadge(state = connState)
                    IconButton(onClick = onNavigateToSettings) {
                        Icon(
                            Icons.Default.Settings,
                            contentDescription = "Settings",
                            tint = NovaTextSecondary
                        )
                    }
                }
            }

            // Mode Selector Cards
            Text(
                text = "CONTROLLER MODE",
                color = NovaCyan,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ControllerMode.entries.forEach { mode ->
                    val isSelected = currentMode == mode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSelected) NovaCyan.copy(alpha = 0.2f) else NovaSurface)
                            .border(
                                1.5.dp,
                                if (isSelected) NovaCyan else NovaBorder,
                                RoundedCornerShape(12.dp)
                            )
                            .clickable {
                                scope.launch {
                                    connectionManager.setControllerMode(mode)
                                }
                            }
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(text = mode.icon, fontSize = 20.sp)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = mode.displayName,
                                color = if (isSelected) NovaCyan else NovaTextPrimary,
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
            }

            // Connection Dashboard Card
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                colors = CardDefaults.cardColors(containerColor = NovaSurface),
                shape = RoundedCornerShape(16.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, NovaBorder)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (connState is ConnectionState.SessionActive) {
                        val session = connState as ConnectionState.SessionActive
                        // Active Session Info
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "CONNECTED TO",
                                    color = NovaGreen,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = session.pcName.ifEmpty { "Windows PC" },
                                    color = Color.White,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = session.pcAddress,
                                    color = NovaTextSecondary,
                                    fontSize = 13.sp
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "LATENCY",
                                    color = NovaTextSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${String.format("%.1f", latencyMs)} ms",
                                    color = if (latencyMs < 20) NovaGreen else NovaYellow,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Spacer(modifier = Modifier.weight(1f))

                        Button(
                            onClick = onNavigateToController,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = NovaCyan),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = "LAUNCH CONTROLLER SCREEN",
                                color = NovaDarkBackground,
                                fontWeight = FontWeight.Black,
                                fontSize = 15.sp
                            )
                        }

                        OutlinedButton(
                            onClick = { connectionManager.disconnect("User disconnected") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = NovaMagenta),
                            border = androidx.compose.foundation.BorderStroke(1.dp, NovaMagenta),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("DISCONNECT", fontWeight = FontWeight.Bold)
                        }
                    } else {
                        // Connection Actions
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "CONNECT TO PC",
                                color = NovaCyan,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )

                            Button(
                                onClick = {
                                    if (isDiscovering) connectionManager.stopDiscovery()
                                    else connectionManager.startDiscovery()
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isDiscovering) NovaMagenta else NovaSurfaceElevated
                                ),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Icon(
                                    Icons.Default.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isDiscovering) "Scanning..." else "Scan LAN")
                            }
                        }

                        // Manual IP Connect Field
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = manualIp,
                                onValueChange = { manualIp = it },
                                label = { Text("Windows PC IP Address") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = NovaCyan,
                                    unfocusedBorderColor = NovaBorder,
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White
                                )
                            )

                            Button(
                                onClick = {
                                    scope.launch {
                                        connectionManager.connectToHost(manualIp)
                                    }
                                },
                                modifier = Modifier.height(56.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = NovaCyan),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text("Connect", color = NovaDarkBackground, fontWeight = FontWeight.Bold)
                            }
                        }

                        // Discovered PCs List
                        Text(
                            text = "AVAILABLE PCS ON NETWORK (${discoveredPcs.size})",
                            color = NovaTextSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )

                        if (discoveredPcs.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (isDiscovering) "Searching for NovaPad Windows Companion..." else "No PCs found yet. Ensure NovaPad Companion is running on PC, or enter PC IP above.",
                                    color = NovaTextSecondary,
                                    fontSize = 13.sp,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                )
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(discoveredPcs) { pc ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(NovaSurfaceElevated)
                                            .clickable {
                                                scope.launch {
                                                    connectionManager.connectToPc(pc)
                                                }
                                            }
                                            .padding(12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.Computer,
                                                contentDescription = null,
                                                tint = NovaCyan
                                            )
                                            Column {
                                                Text(
                                                    text = pc.name,
                                                    color = Color.White,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 15.sp
                                                )
                                                Text(
                                                    text = pc.ipAddress,
                                                    color = NovaTextSecondary,
                                                    fontSize = 12.sp
                                                )
                                            }
                                        }

                                        Text(
                                            text = "PAIR",
                                            color = NovaCyan,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // PIN Dialog
        if (showPinDialog) {
            AlertDialog(
                onDismissRequest = { showPinDialog = false },
                title = {
                    Text(
                        "Pairing Security PIN",
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            "Enter the 6-digit PIN displayed on your Windows PC NovaPad Companion screen:",
                            color = NovaTextSecondary,
                            fontSize = 14.sp
                        )
                        OutlinedTextField(
                            value = pinInput,
                            onValueChange = { if (it.length <= 6) pinInput = it },
                            label = { Text("6-digit PIN") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = NovaCyan,
                                focusedTextColor = Color.White
                            )
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            if (pinInput.length == 6) {
                                scope.launch {
                                    connectionManager.submitPin(pinInput)
                                    showPinDialog = false
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = NovaCyan)
                    ) {
                        Text("Pair Device", color = NovaDarkBackground, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showPinDialog = false }) {
                        Text("Cancel", color = NovaTextSecondary)
                    }
                },
                containerColor = NovaSurfaceElevated
            )
        }
    }
}
