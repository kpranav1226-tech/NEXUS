package com.novapad.bthid.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novapad.bthid.bluetooth.BluetoothHidController
import com.novapad.bthid.bluetooth.HidProfileMode
import com.novapad.bthid.ui.components.NexusPrimaryButton
import com.novapad.bthid.ui.components.NexusSectionTitle
import com.novapad.bthid.ui.components.NexusWaveMeshBackground
import com.novapad.bthid.ui.theme.NexusBackground
import com.novapad.bthid.ui.theme.NexusBorder
import com.novapad.bthid.ui.theme.NexusCard
import com.novapad.bthid.ui.theme.NexusElevatedCard
import com.novapad.bthid.ui.theme.NexusPrimary
import com.novapad.bthid.ui.theme.NexusSecondary
import com.novapad.bthid.ui.theme.NexusSurface
import com.novapad.bthid.ui.theme.NexusTextPrimary
import com.novapad.bthid.ui.theme.NexusTextSecondary

private data class AutomationProfileItem(
    val id: String,
    val name: String,
    val description: String,
    val icon: ImageVector,
    val hidKeyCode: Byte,
    val hidModifier: Byte
)

@Composable
fun AutomationScreen(
    hidController: BluetoothHidController,
    onOpenMacroStudio: () -> Unit,
    onBack: () -> Unit
) {
    val profiles = remember {
        mutableStateListOf(
            AutomationProfileItem("study", "Study Mode", "Mute audio & switch to Combo HID", Icons.AutoMirrored.Outlined.MenuBook, 0x0F, 0x08),
            AutomationProfileItem("gaming", "Gaming Mode", "Switch Bluetooth HID to PS5 Gamepad", Icons.Outlined.SportsEsports, 0x00, 0x00),
            AutomationProfileItem("work", "Work Mode", "Open Task View (Win+Tab) & Combo HID", Icons.Outlined.WorkOutline, 0x2B, 0x08),
            AutomationProfileItem("custom", "Custom Profile", "Open Macro Studio to customize sequences", Icons.Outlined.Layers, 0x00, 0x00)
        )
    }
    var lastStatus by remember { mutableStateOf("Automation ready · User-triggered only (no shell execution)") }
    var showCreateDialog by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var newDesc by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NexusBackground)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = NexusTextPrimary)
            }
            Text("Automation", color = NexusTextPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Textured Header Card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(NexusCard)
                    .border(1.dp, NexusBorder, RoundedCornerShape(18.dp))
            ) {
                NexusWaveMeshBackground(modifier = Modifier.matchParentSize())
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.Bolt, contentDescription = null, tint = NexusPrimary, modifier = Modifier.size(24.dp))
                        Text("Automation", color = NexusTextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        text = "Automate repetitive tasks and boost productivity",
                        color = NexusTextSecondary,
                        fontSize = 13.sp
                    )
                    Text(
                        text = lastStatus,
                        color = NexusSecondary,
                        fontSize = 12.sp
                    )
                }
            }

            NexusSectionTitle("Profiles")

            profiles.forEach { profile ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(NexusCard)
                        .border(1.dp, NexusBorder, RoundedCornerShape(16.dp))
                        .clickable {
                            when (profile.id) {
                                "gaming" -> {
                                    hidController.setProfileMode(HidProfileMode.GAMEPAD)
                                    lastStatus = "Activated Gaming Mode (PS5 Gamepad HID)"
                                }
                                "custom" -> onOpenMacroStudio()
                                else -> {
                                    hidController.setProfileMode(HidProfileMode.COMBO)
                                    if (profile.hidKeyCode != 0.toByte()) {
                                        hidController.sendKeyTap(profile.hidKeyCode, profile.hidModifier)
                                    }
                                    lastStatus = "Executed ${profile.name}"
                                }
                            }
                        }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(NexusElevatedCard)
                            .border(1.dp, NexusBorder, RoundedCornerShape(10.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(profile.icon, contentDescription = null, tint = NexusTextPrimary, modifier = Modifier.size(20.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(profile.name, color = NexusTextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text(profile.description, color = NexusTextSecondary, fontSize = 12.sp)
                    }
                    Icon(Icons.Outlined.PlayArrow, contentDescription = "Run", tint = NexusPrimary)
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            NexusPrimaryButton(
                text = "+  Create Automation",
                onClick = { showCreateDialog = true },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    if (showCreateDialog) {
        val colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = NexusTextPrimary,
            unfocusedTextColor = NexusTextPrimary,
            focusedBorderColor = NexusPrimary,
            unfocusedBorderColor = NexusBorder,
            focusedLabelColor = NexusPrimary,
            unfocusedLabelColor = NexusTextSecondary
        )
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            containerColor = NexusSurface,
            title = { Text("Create Automation Profile", color = NexusTextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = newName, onValueChange = { newName = it }, label = { Text("Profile Name") }, colors = colors, singleLine = true)
                    OutlinedTextField(value = newDesc, onValueChange = { newDesc = it }, label = { Text("Description") }, colors = colors, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(
                    enabled = newName.isNotBlank(),
                    onClick = {
                        profiles.add(
                            AutomationProfileItem(
                                id = "user_${profiles.size}",
                                name = newName.trim(),
                                description = newDesc.trim().ifBlank { "User-defined HID profile" },
                                icon = Icons.Outlined.Bolt,
                                hidKeyCode = 0x2B,
                                hidModifier = 0x08
                            )
                        )
                        lastStatus = "Added '${newName.trim()}'"
                        newName = ""
                        newDesc = ""
                        showCreateDialog = false
                    }
                ) { Text("Save", color = NexusPrimary) }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("Cancel", color = NexusTextSecondary) }
            }
        )
    }
}
