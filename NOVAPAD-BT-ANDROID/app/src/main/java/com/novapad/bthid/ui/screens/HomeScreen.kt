package com.novapad.bthid.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.BluetoothConnected
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.DashboardCustomize
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.Mouse
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import com.novapad.bthid.features.navigation.navPanelIcon
import com.novapad.bthid.ui.theme.*

@Composable
fun HomeScreen(
    hidController: BluetoothHidController,
    hasPermissions: Boolean,
    navPanelOrder: List<NavPanelId> = NavigationLayoutSettings.DEFAULT_ORDER,
    onRequestPermissions: () -> Unit,
    onOpenMouse: () -> Unit,
    onOpenAirMouse: () -> Unit,
    onOpenKeyboard: () -> Unit,
    onOpenGamepad: () -> Unit,
    onOpenDevices: () -> Unit,
    onOpenProfiles: () -> Unit,
    onOpenProTools: () -> Unit,
    onOpenPcMonitor: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val connState by hidController.connectionState.collectAsState()
    val connectedDevice by hidController.connectedDevice.collectAsState()
    val isConnected = connState == HidConnectionState.CONNECTED

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NexusBackground)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // ── Header: NEXUS Logo + v1.0 + Profile & Settings ────────────────
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                NexusLogoMark(modifier = Modifier.size(34.dp))
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "NEXUS",
                            color = NexusTextPrimary,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.5.sp
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "v1.0",
                            color = NexusTextSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Text(
                        text = "Wireless Control Hub",
                        color = NexusTextSecondary,
                        fontSize = 11.sp
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(onClick = onOpenProfiles) {
                    Icon(Icons.Outlined.Person, contentDescription = "Profiles", tint = NexusTextSecondary)
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Outlined.Settings, contentDescription = "Settings", tint = NexusTextSecondary)
                }
            }
        }

        // ── Bluetooth Connection Card ─────────────────────────────────────
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(NexusSurface)
                .border(
                    1.dp,
                    if (isConnected) NexusPrimary.copy(alpha = 0.45f) else NexusBorder,
                    RoundedCornerShape(16.dp)
                )
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(NexusCard)
                            .border(1.dp, NexusBorder, RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isConnected) Icons.Outlined.BluetoothConnected else Icons.Outlined.Bluetooth,
                            contentDescription = "Bluetooth",
                            tint = if (isConnected) NexusPrimary else NexusTextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Column {
                        Text(
                            text = "Bluetooth",
                            color = NexusTextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when (connState) {
                                            HidConnectionState.CONNECTED -> NexusPrimary
                                            HidConnectionState.CONNECTING,
                                            HidConnectionState.REGISTERING -> NexusWarning
                                            else -> NexusTextSecondary.copy(alpha = 0.5f)
                                        }
                                    )
                            )
                            Text(
                                text = when {
                                    !hasPermissions -> "Permission Required"
                                    !hidController.isBluetoothEnabled -> "Bluetooth Disabled"
                                    isConnected -> connectedDevice?.name ?: "Connected"
                                    connState == HidConnectionState.CONNECTING -> "Connecting..."
                                    else -> "Not Connected"
                                },
                                color = if (isConnected) NexusPrimary else NexusTextSecondary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Button(
                    onClick = {
                        if (!hasPermissions) {
                            onRequestPermissions()
                        } else if (isConnected) {
                            hidController.disconnect()
                        } else {
                            onOpenDevices()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isConnected) NexusError.copy(alpha = 0.18f) else NexusPrimary
                    ),
                    border = if (isConnected) BorderStroke(1.dp, NexusError) else null,
                    shape = RoundedCornerShape(20.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    modifier = Modifier.height(36.dp)
                ) {
                    Text(
                        text = when {
                            !hasPermissions -> "Allow"
                            isConnected -> "Disconnect"
                            else -> "Connect"
                        },
                        color = if (isConnected) NexusError else NexusBackground,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // ── Choose a Control Mode ─────────────────────────────────────────
        Text(
            text = "Choose a Control",
            color = NexusTextPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold
        )

        navPanelOrder.chunked(2).forEach { rowPanels ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                rowPanels.forEach { panel ->
                    ModeHubCard(
                        title = panel.title,
                        subtitle = panel.subtitle,
                        icon = navPanelIcon(panel),
                        isConnected = isConnected,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            when (panel) {
                                NavPanelId.MOUSE -> onOpenMouse()
                                NavPanelId.AIR_MOUSE -> onOpenAirMouse()
                                NavPanelId.KEYBOARD -> onOpenKeyboard()
                                NavPanelId.GAMEPAD -> onOpenGamepad()
                            }
                        }
                    )
                }
            }
        }

        // ── Quick Actions ─────────────────────────────────────────────────
        Text(
            text = "Quick Actions",
            color = NexusTextPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            QuickActionTile(
                label = "PC Monitor",
                icon = Icons.Outlined.Computer,
                modifier = Modifier.weight(1f),
                onClick = onOpenPcMonitor
            )
            QuickActionTile(
                label = "Pro Tools",
                icon = Icons.Outlined.DashboardCustomize,
                modifier = Modifier.weight(1f),
                onClick = onOpenProTools
            )
            QuickActionTile(
                label = "Macros",
                icon = Icons.Outlined.Bolt,
                modifier = Modifier.weight(1f),
                onClick = onOpenProfiles
            )
            QuickActionTile(
                label = "Devices",
                icon = Icons.Outlined.Devices,
                modifier = Modifier.weight(1f),
                onClick = onOpenDevices
            )
            QuickActionTile(
                label = "Settings",
                icon = Icons.Outlined.Settings,
                modifier = Modifier.weight(1f),
                onClick = onOpenSettings
            )
        }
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
            start = Offset(pad, pad),
            end = Offset(w - pad, h - pad),
            strokeWidth = w * 0.16f,
            cap = StrokeCap.Round
        )
        drawLine(
            color = NexusSecondary,
            start = Offset(w - pad, pad),
            end = Offset(pad, h - pad),
            strokeWidth = w * 0.16f,
            cap = StrokeCap.Round
        )
    }
}

@Composable
private fun ModeHubCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    isConnected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .height(128.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(NexusSurface)
            .border(1.dp, NexusBorder, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(NexusCard)
                .border(1.dp, NexusBorder, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = title, tint = NexusTextPrimary, modifier = Modifier.size(20.dp))
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = title,
                color = NexusTextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 16.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = subtitle,
                    color = if (isConnected) NexusPrimary else NexusTextSecondary,
                    fontSize = 11.sp
                )
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = NexusTextSecondary,
                    modifier = Modifier.size(12.dp)
                )
            }
        }
    }
}

@Composable
private fun QuickActionTile(
    label: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(NexusSurface)
            .border(1.dp, NexusBorder, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(icon, contentDescription = label, tint = NexusTextSecondary, modifier = Modifier.size(18.dp))
        Text(
            text = label,
            color = NexusTextPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}
