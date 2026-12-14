package com.novapad.bthid.ecosystem.mobile

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novapad.bthid.ecosystem.NexusEcosystemCoordinator

@Composable
fun MobileAppLauncherAndPermissionsScreen(
    coordinator: NexusEcosystemCoordinator,
    onBack: () -> Unit,
    onOpenTargetDashboard: () -> Unit = {},
    onOpenTransportManager: () -> Unit = {}
) {
    val context = LocalContext.current
    val eco by coordinator.uiState.collectAsState()
    var tabIndex by remember { mutableIntStateOf(0) } // 0 = Apps, 1 = Permissions
    var searchQuery by remember { mutableStateOf("") }
    var showAccessibilityDisclosure by remember { mutableStateOf(false) }

    if (showAccessibilityDisclosure) {
        AccessibilityDisclosureDialog(
            onDismiss = { showAccessibilityDisclosure = false },
            onAccept = {
                showAccessibilityDisclosure = false
                context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        )
    }

    LaunchedEffect(eco.activeTarget) {
        if (eco.activeTarget != null) {
            coordinator.fetchPeerApps()
        }
    }

    val permissions = remember(eco.screenShareConsentGranted, eco.activeTarget) {
        PermissionAndCapabilityManager.inspectAll(context, eco.screenShareConsentGranted)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MobileColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
    ) {
        NexusTopBar(title = "Apps & Permissions", onBack = onBack)
        Spacer(Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NexusSecondaryButton(text = "Target Control", modifier = Modifier.weight(1f), onClick = onOpenTargetDashboard)
            NexusSecondaryButton(text = "Transports", modifier = Modifier.weight(1f), onClick = onOpenTransportManager)
        }
        Spacer(Modifier.height(8.dp))

        NexusSegmentedControl(
            options = listOf("App Launcher", "Permissions"),
            selectedIndex = tabIndex,
            onSelect = { tabIndex = it }
        )

        Spacer(Modifier.height(12.dp))

        if (tabIndex == 0) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text("Search target apps") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Text(eco.statusMessage, color = MobileColors.TextSecondary, fontSize = 11.sp)
            Spacer(Modifier.height(8.dp))

            val filtered = eco.peerApps.filter {
                searchQuery.isBlank() ||
                    it.label.contains(searchQuery, ignoreCase = true) ||
                    it.packageName.contains(searchQuery, ignoreCase = true)
            }

            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (filtered.isEmpty()) {
                    item {
                        NexusEmptyState(
                            title = "No target apps loaded",
                            subtitle = "Connect an Android peer to list its launchable applications.",
                            actionLabel = "Refresh Apps",
                            onAction = { coordinator.fetchPeerApps() }
                        )
                    }
                } else {
                    items(filtered, key = { it.packageName }) { app ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MobileColors.Card)
                                .border(1.dp, MobileColors.Border, RoundedCornerShape(12.dp))
                                .clickable { coordinator.launchPeerApp(app.packageName) }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Outlined.Apps, contentDescription = null, tint = MobileColors.Cyan)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(app.label, color = MobileColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                Text(app.packageName, color = MobileColors.TextSecondary, fontSize = 11.sp)
                            }
                            Text("Launch", color = MobileColors.Cyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        } else {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NexusSecondaryButton(
                    text = "Accessibility",
                    icon = Icons.Outlined.AccessibilityNew,
                    modifier = Modifier.weight(1f),
                    onClick = { showAccessibilityDisclosure = true }
                )
                NexusSecondaryButton(
                    text = "Notifications",
                    icon = Icons.Outlined.NotificationsActive,
                    modifier = Modifier.weight(1f),
                    onClick = { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
                )
            }
            Spacer(Modifier.height(10.dp))

            LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(permissions, key = { it.featureName }) { item ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MobileColors.Card)
                            .border(1.dp, MobileColors.Border, RoundedCornerShape(12.dp))
                            .padding(12.dp)
                    ) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(item.featureName, color = MobileColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text(
                                item.grantState.label,
                                color = if (item.grantState == PermissionGrantState.GRANTED) MobileColors.Connected else MobileColors.Warning,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(item.requiredIntegration, color = MobileColors.TextSecondary, fontSize = 11.sp)
                        Text(item.actionHint, color = MobileColors.Cyan, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun AccessibilityDisclosureDialog(
    onDismiss: () -> Unit,
    onAccept: () -> Unit
) {
    NexusDialog(
        title = "Accessibility Service Disclosure",
        onDismiss = onDismiss,
        confirmText = "I Understand, Continue",
        onConfirm = onAccept
    ) {
        Text(
            text = "NEXUS Remote Control uses Android AccessibilityService ONLY when you explicitly enable it to perform Back, Home, Recents, pointer tap/swipe gestures, and focused text input on this device from an approved NEXUS peer.",
            color = MobileColors.TextPrimary,
            fontSize = 12.sp
        )
        Text(
            text = "NEXUS is not an accessibility tool and never collects screen content, passwords, or background data. You can disable this permission at any time in Android Settings.",
            color = MobileColors.TextSecondary,
            fontSize = 11.sp
        )
    }
}
