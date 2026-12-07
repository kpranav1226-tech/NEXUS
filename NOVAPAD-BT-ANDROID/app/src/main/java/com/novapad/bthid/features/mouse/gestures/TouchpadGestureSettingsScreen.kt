package com.novapad.bthid.features.mouse.gestures

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Gesture
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novapad.bthid.bluetooth.BluetoothHidController
import com.novapad.bthid.ui.theme.*
import kotlinx.coroutines.launch

private enum class GestureScreenTab(val label: String) {
    SETTINGS("Settings"),
    MAPPINGS("Mappings"),
    TEST_TUTORIAL("Test & Tutorial")
}

@Composable
fun TouchpadGestureSettingsScreen(
    repo: GestureSettingsRepository,
    hidController: BluetoothHidController,
    onBack: () -> Unit
) {
    val settings by repo.settings.collectAsState()
    var activeTab by remember { mutableStateOf(GestureScreenTab.SETTINGS) }
    var editingGesture by remember { mutableStateOf<GestureType?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NexusBackground)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                IconButton(onClick = onBack, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = NexusTextPrimary)
                }
                Text("Touchpad Gestures", color = NexusTextPrimary, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            }
            TextButton(onClick = { repo.resetToDefault() }) {
                Text("Reset", color = NexusWarning, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        // Tabs: Settings / Mappings / Test & Tutorial
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            GestureScreenTab.entries.forEach { tab ->
                val selected = activeTab == tab
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (selected) NexusPrimary.copy(alpha = 0.2f) else NexusCard)
                        .border(1.dp, if (selected) NexusPrimary else NexusBorder, RoundedCornerShape(10.dp))
                        .clickable { activeTab = tab }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(tab.label, color = if (selected) NexusPrimary else NexusTextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        when (activeTab) {
            GestureScreenTab.SETTINGS -> {
                Column(
                    modifier = Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(NexusCard)
                            .border(1.dp, NexusBorder, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Enable Multi-Finger Gestures", color = NexusTextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Switch(
                            checked = settings.gesturesEnabled,
                            onCheckedChange = { v -> repo.updateSettings { it.copy(gesturesEnabled = v) } },
                            colors = SwitchDefaults.colors(checkedThumbColor = NexusBackground, checkedTrackColor = NexusPrimary)
                        )
                    }

                    // Host OS Profile
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(NexusCard)
                            .border(1.dp, NexusBorder, RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("HOST OPERATING SYSTEM PROFILE", color = NexusPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            HostOsProfile.entries.forEach { os ->
                                val selected = settings.hostOs == os
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (selected) NexusPrimary else NexusSurface)
                                        .border(1.dp, if (selected) NexusPrimary else NexusBorder, RoundedCornerShape(8.dp))
                                        .clickable { repo.selectOsProfile(os) }
                                        .padding(vertical = 7.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(os.label, color = if (selected) NexusBackground else NexusTextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        Text(settings.hostOs.note, color = NexusTextSecondary, fontSize = 10.sp)
                    }

                    GestureSliderCard("Swipe Threshold", "${settings.swipeThresholdPx.toInt()} px", settings.swipeThresholdPx, 45f..160f) { v ->
                        repo.updateSettings { it.copy(swipeThresholdPx = v) }
                    }
                    GestureSliderCard("Tap Max Duration", "${settings.tapMaxDurationMs} ms", settings.tapMaxDurationMs.toFloat(), 140f..360f) { v ->
                        repo.updateSettings { it.copy(tapMaxDurationMs = v.toLong()) }
                    }
                    GestureSliderCard("Pinch Sensitivity", "${String.format("%.2f", settings.pinchSensitivity)}x", settings.pinchSensitivity, 0.5f..2.0f) { v ->
                        repo.updateSettings { it.copy(pinchSensitivity = v) }
                    }
                    GestureSliderCard("Scroll Sensitivity", "${String.format("%.2f", settings.scrollSensitivity)}x", settings.scrollSensitivity, 0.5f..2.2f) { v ->
                        repo.updateSettings { it.copy(scrollSensitivity = v) }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(NexusCard)
                            .border(1.dp, NexusBorder, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Gesture Haptic Feedback", color = NexusTextPrimary, fontSize = 13.sp)
                        Switch(
                            checked = settings.hapticFeedback,
                            onCheckedChange = { v -> repo.updateSettings { it.copy(hapticFeedback = v) } },
                            colors = SwitchDefaults.colors(checkedThumbColor = NexusBackground, checkedTrackColor = NexusPrimary)
                        )
                    }
                }
            }

            GestureScreenTab.MAPPINGS -> {
                Column(
                    modifier = Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Tap any gesture to customize its HID action:", color = NexusTextSecondary, fontSize = 11.sp)
                    GestureType.entries.forEach { gType ->
                        val act = settings.mappings[gType]
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(NexusCard)
                                .border(1.dp, NexusBorder, RoundedCornerShape(12.dp))
                                .clickable { editingGesture = gType }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(gType.label, color = NexusTextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                Text("${gType.fingerCount} finger(s)", color = NexusTextSecondary, fontSize = 10.sp)
                            }
                            Text(act?.label ?: "Unassigned", color = NexusPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            GestureScreenTab.TEST_TUTORIAL -> {
                GestureTestSandbox(settings = settings, hidController = hidController)
            }
        }
    }

    val targetGesture = editingGesture
    if (targetGesture != null) {
        AlertDialog(
            onDismissRequest = { editingGesture = null },
            containerColor = NexusSurface,
            title = { Text("Assign: ${targetGesture.label}", color = NexusTextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PRESET_GESTURE_ACTIONS.forEach { act ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(NexusCard)
                                .border(1.dp, NexusBorder, RoundedCornerShape(8.dp))
                                .clickable {
                                    repo.updateSettings { cur ->
                                        val nextMap = cur.mappings.toMutableMap()
                                        nextMap[targetGesture] = act
                                        cur.copy(hostOs = HostOsProfile.CUSTOM, mappings = nextMap)
                                    }
                                    editingGesture = null
                                }
                                .padding(10.dp)
                        ) {
                            Text(act.label, color = NexusPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { editingGesture = null }) {
                    Text("Close", color = NexusTextSecondary)
                }
            }
        )
    }
}

@Composable
private fun ColumnScope.GestureTestSandbox(
    settings: GestureSettingsData,
    hidController: BluetoothHidController
) {
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val engine = remember { TouchpadGestureEngine() }
    var diag by remember { mutableStateOf(engine.diagnostics) }
    var lastActionStr by remember { mutableStateOf("Idle") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(NexusSurface)
            .border(1.dp, NexusBorder, RoundedCornerShape(12.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text("LIVE GESTURE TELEMETRY", color = NexusPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Text("Fingers: ${diag.fingerCount}  ·  State: ${diag.state.name}", color = NexusTextPrimary, fontSize = 12.sp)
        Text("Swipe Dist: ${diag.swipeDistancePx.toInt()}px  ·  Pinch Scale: ${String.format("%.2f", diag.pinchScale)}x", color = NexusTextSecondary, fontSize = 11.sp)
        Text("Recognized: ${diag.lastGestureLabel}  →  $lastActionStr", color = NexusPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f)
            .clip(RoundedCornerShape(18.dp))
            .background(NexusCard)
            .border(1.5.dp, NexusPrimary.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
            .pointerInput(settings) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        val isCancel = event.type == PointerEventType.Exit
                        val pressed = event.changes.filter { it.pressed }.map {
                            TouchpadGestureEngine.PointerPoint(it.id.value, it.position.x, it.position.y)
                        }
                        val outputs = engine.onFrame(
                            pressedPointers = pressed,
                            nowMs = System.currentTimeMillis(),
                            settings = settings,
                            tapToClickEnabled = true,
                            naturalScrolling = false,
                            scrollSpeed = 1.0f,
                            isCancelled = isCancel
                        )
                        outputs.forEach { out ->
                            if (out is TouchpadGestureEngine.OutputEvent.TriggerGesture) {
                                val act = settings.mappings[out.gesture]
                                if (act != null) {
                                    lastActionStr = act.label
                                    if (settings.hapticFeedback) view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                                    scope.launch { GestureActionMapper.executeAction(act, hidController, 0, 1) }
                                }
                            }
                        }
                        diag = engine.diagnostics
                        event.changes.forEach { it.consume() }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Outlined.Gesture, null, tint = NexusPrimary, modifier = Modifier.size(32.dp))
            Text("Practice 1, 2, 3 & 4-finger taps, swipes & pinch here", color = NexusTextSecondary, fontSize = 12.sp)
            Text("Try: 2-finger scroll · Pinch · 3-finger swipe up/down/left/right", color = NexusTextSecondary.copy(alpha = 0.7f), fontSize = 10.sp)
        }
    }
}

@Composable
private fun GestureSliderCard(label: String, valueText: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(NexusCard)
            .border(1.dp, NexusBorder, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = NexusTextPrimary, fontSize = 13.sp)
            Text(valueText, color = NexusPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = NexusPrimary, activeTrackColor = NexusPrimary)
        )
    }
}
