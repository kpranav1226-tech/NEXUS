package com.novapad.bthid.features.protools

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novapad.bthid.bluetooth.HidKeycodes
import com.novapad.bthid.ui.theme.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.UUID

enum class MacroStudioTab(val label: String) {
    MY_MACROS("My Macros"),
    EDITOR("Macro Editor"),
    TESTING("Macro Testing")
}

@Composable
fun MacroStudioScreen(
    repo: ProToolsRepository,
    macroEngine: MacroEngine,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val execState by macroEngine.state.collectAsState()

    var activeTab by remember { mutableStateOf(MacroStudioTab.MY_MACROS) }
    var runningJob by remember { mutableStateOf<Job?>(null) }
    var ioMessage by remember { mutableStateOf<String?>(null) }

    // Editor working state
    var editingMacroId by remember { mutableStateOf<String?>(null) }
    var draftName by remember { mutableStateOf("New Macro") }
    var draftDesc by remember { mutableStateOf("Custom action sequence") }
    var draftDevice by remember { mutableStateOf(StudioDeviceType.KEYBOARD) }
    var draftRepeat by remember { mutableIntStateOf(1) }
    val draftSteps = remember { mutableStateListOf<MacroStep>() }

    fun loadIntoEditor(m: MacroSequence) {
        editingMacroId = m.id
        draftName = m.name
        draftDesc = m.description
        draftDevice = m.deviceType
        draftRepeat = m.repeatCount
        draftSteps.clear()
        draftSteps.addAll(m.steps)
        activeTab = MacroStudioTab.EDITOR
    }

    fun runMacro(m: MacroSequence) {
        runningJob?.cancel()
        runningJob = scope.launch {
            macroEngine.execute(m)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NexusBackground)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                IconButton(onClick = onBack, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = NexusTextPrimary)
                }
                Text("Macro Studio", color = NexusTextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = {
                    clipboard.setText(AnnotatedString(repo.exportMacrosJson()))
                    ioMessage = "Macros JSON copied to clipboard"
                }) {
                    Text("Export", color = NexusPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                TextButton(onClick = {
                    val txt = clipboard.getText()?.text ?: ""
                    val count = repo.importMacrosJson(txt)
                    ioMessage = if (count > 0) "Imported $count macros" else "Clipboard has no valid macro JSON"
                }) {
                    Text("Import", color = NexusTextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        ioMessage?.let {
            Text(it, color = NexusPrimary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
        }

        // 3 Section Tabs
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MacroStudioTab.entries.forEach { tab ->
                val sel = activeTab == tab
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (sel) NexusPrimary else NexusCard)
                        .border(1.dp, if (sel) NexusPrimary else NexusBorder, RoundedCornerShape(10.dp))
                        .clickable { activeTab = tab }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(tab.label, color = if (sel) NexusBackground else NexusTextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        when (activeTab) {
            MacroStudioTab.MY_MACROS -> {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(repo.macroSequences, key = { it.id }) { macro ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(NexusCard)
                                .border(1.dp, NexusBorder, RoundedCornerShape(14.dp))
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(macro.name, color = NexusTextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    "${macro.category.label} • ${macro.steps.size} steps • ${macro.deviceType.label}",
                                    color = NexusTextSecondary,
                                    fontSize = 11.sp
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                IconButton(onClick = { runMacro(macro) }, modifier = Modifier.size(34.dp)) {
                                    Icon(Icons.Outlined.PlayArrow, "Run", tint = NexusPrimary)
                                }
                                IconButton(onClick = { loadIntoEditor(macro) }, modifier = Modifier.size(34.dp)) {
                                    Icon(Icons.Outlined.Edit, "Edit", tint = NexusTextSecondary)
                                }
                                IconButton(onClick = {
                                    repo.macroSequences.removeAll { it.id == macro.id }
                                    repo.saveMacros()
                                }, modifier = Modifier.size(34.dp)) {
                                    Icon(Icons.Outlined.Delete, "Delete", tint = NexusError)
                                }
                            }
                        }
                    }
                }
            }

            MacroStudioTab.EDITOR -> {
                Column(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = draftName,
                        onValueChange = { draftName = it },
                        label = { Text("Macro Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = NexusPrimary,
                            unfocusedBorderColor = NexusBorder,
                            focusedTextColor = NexusTextPrimary,
                            unfocusedTextColor = NexusTextPrimary
                        )
                    )

                    // Action Library Quick Add Strip
                    Text("Action Library (Tap to add to timeline)", color = NexusTextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        LibraryAddChip("+ Key 'Space'") {
                            draftSteps.add(MacroStep.KeyPress(keyLabel = "Space", keyCode = HidKeycodes.KEY_SPACE))
                        }
                        LibraryAddChip("+ Key 'Enter'") {
                            draftSteps.add(MacroStep.KeyPress(keyLabel = "Enter", keyCode = HidKeycodes.KEY_ENTER))
                        }
                        LibraryAddChip("+ Ctrl+C") {
                            draftSteps.add(MacroStep.KeyPress(keyLabel = "Ctrl+C", keyCode = HidKeycodes.KEY_C, modifier = HidKeycodes.MOD_LEFT_CTRL))
                        }
                        LibraryAddChip("+ Left Click") {
                            draftSteps.add(MacroStep.MouseClick(buttonIndex = 0))
                        }
                        LibraryAddChip("+ Pad Cross (✕)") {
                            draftDevice = StudioDeviceType.GAMEPAD
                            draftSteps.add(MacroStep.GamepadButton(buttonName = "Cross (✕)", buttonIndex = 1))
                        }
                        LibraryAddChip("+ Delay 100ms") {
                            draftSteps.add(MacroStep.DelayStep(delayMs = 100L))
                        }
                    }

                    // Timeline
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        itemsIndexed(draftSteps) { idx, step ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(NexusCard)
                                    .border(1.dp, NexusBorder, RoundedCornerShape(10.dp))
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("${idx + 1}. ${step.title} (${step.subtitle})", color = NexusTextPrimary, fontSize = 12.sp)
                                Row {
                                    if (idx > 0) {
                                        IconButton(onClick = {
                                            val item = draftSteps.removeAt(idx)
                                            draftSteps.add(idx - 1, item)
                                        }, modifier = Modifier.size(28.dp)) {
                                            Icon(Icons.Outlined.KeyboardArrowUp, "Up", tint = NexusPrimary)
                                        }
                                    }
                                    IconButton(onClick = { draftSteps.removeAt(idx) }, modifier = Modifier.size(28.dp)) {
                                        Icon(Icons.Outlined.Close, "Remove", tint = NexusError)
                                    }
                                }
                            }
                        }
                    }

                    Button(
                        onClick = {
                            if (draftName.isNotBlank() && draftSteps.isNotEmpty()) {
                                val seq = MacroSequence(
                                    id = editingMacroId ?: UUID.randomUUID().toString(),
                                    name = draftName.trim(),
                                    description = draftDesc.trim(),
                                    category = MacroCategory.CUSTOM,
                                    deviceType = draftDevice,
                                    steps = draftSteps.toList(),
                                    repeatCount = draftRepeat
                                )
                                val existingIdx = repo.macroSequences.indexOfFirst { it.id == seq.id }
                                if (existingIdx >= 0) repo.macroSequences[existingIdx] = seq
                                else repo.macroSequences.add(seq)
                                repo.saveMacros()
                                editingMacroId = null
                                activeTab = MacroStudioTab.MY_MACROS
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = NexusPrimary),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Save Macro to Library", color = NexusBackground, fontWeight = FontWeight.Bold)
                    }
                }
            }

            MacroStudioTab.TESTING -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(NexusCard)
                        .border(1.dp, NexusBorder, RoundedCornerShape(16.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Macro Execution Engine", color = NexusPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    val statusText = when (val s = execState) {
                        is MacroEngine.ExecutionState.Idle -> "Idle — Select a macro from My Macros to test."
                        is MacroEngine.ExecutionState.Running -> "Running '${s.macroName}' (Step ${s.stepIndex}/${s.totalSteps})..."
                        is MacroEngine.ExecutionState.Completed -> "Completed '${s.macroName}' safely (all inputs released)."
                        is MacroEngine.ExecutionState.Failed -> "Failed: ${s.reason}"
                    }
                    Text(statusText, color = NexusTextPrimary, fontSize = 13.sp)

                    Button(
                        onClick = {
                            runningJob?.cancel()
                            macroEngine.resetStatus()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = NexusError.copy(alpha = 0.2f)),
                        border = BorderStroke(1.dp, NexusError),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Emergency Stop & Release Inputs", color = NexusError, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryAddChip(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(NexusCard)
            .border(1.dp, NexusPrimary.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(label, color = NexusPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}
