package com.novapad.bthid.ui.screens

import android.content.res.Configuration
import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novapad.bthid.bluetooth.BluetoothHidController
import com.novapad.bthid.bluetooth.HidConnectionState
import com.novapad.bthid.bluetooth.MouseInputSource
import com.novapad.bthid.features.pcmonitor.MonitorConnectionState
import com.novapad.bthid.features.pcmonitor.PcMonitorClient
import com.novapad.bthid.core.input.InputEngine
import com.novapad.bthid.features.mouse.gestures.GestureActionMapper
import com.novapad.bthid.features.mouse.gestures.GestureSettingsData
import com.novapad.bthid.features.mouse.gestures.GestureSettingsRepository
import com.novapad.bthid.features.mouse.gestures.TouchpadGestureEngine
import com.novapad.bthid.model.NexusSettings
import com.novapad.bthid.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun MouseScreen(
    hidController: BluetoothHidController,
    settings: NexusSettings,
    gestureRepo: GestureSettingsRepository,
    onBack: () -> Unit,
    onOpenMouseSettings: () -> Unit,
    onOpenGestureSettings: () -> Unit,
    monitorClient: PcMonitorClient? = null
) {
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    var dragModeActive by remember { mutableStateOf(false) }
    val gestureSettings by gestureRepo.settings.collectAsState()
    val btState by hidController.connectionState.collectAsState()
    val monState = monitorClient?.uiState?.collectAsState()?.value
    val useWifiMouse = btState != HidConnectionState.CONNECTED &&
        monState?.connectionState == MonitorConnectionState.CONNECTED

    fun dispatchMove(dx: Int, dy: Int) {
        if (useWifiMouse) monitorClient?.sendMouseMove(dx, dy) else hidController.moveMouse(dx, dy)
    }

    fun dispatchScroll(steps: Int) {
        if (useWifiMouse) monitorClient?.sendMouseScroll(steps * 120) else hidController.moveMouse(0, 0, steps)
    }

    fun dispatchClick(buttonIndex: Int, doubleClick: Boolean = false) {
        if (useWifiMouse) {
            val btn = when (buttonIndex) {
                1 -> "RIGHT"
                2 -> "MIDDLE"
                else -> "LEFT"
            }
            monitorClient?.sendMouseClick(btn, doubleClick)
        } else if (doubleClick) {
            hidController.doubleTapMouseButton(buttonIndex)
        } else {
            hidController.tapMouseButton(buttonIndex)
        }
    }

    DisposableEffect(Unit) {
        hidController.acquireMouseSource(MouseInputSource.TOUCH_MOUSE)
        onDispose {
            dragModeActive = false
            hidController.releaseMouseSource(MouseInputSource.TOUCH_MOUSE)
        }
    }

    val primaryBtnIndex = if (settings.leftHandedMouse) 1 else 0
    val secondaryBtnIndex = if (settings.leftHandedMouse) 0 else 1

    fun toggleDragMode() {
        dragModeActive = !dragModeActive
        hidController.setMouseButton(primaryBtnIndex, dragModeActive)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NexusBackground)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!isLandscape) {
                    IconButton(onClick = onBack, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = NexusTextPrimary)
                    }
                    Spacer(Modifier.width(4.dp))
                }
                Text("Mouse", color = NexusTextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                IconButton(onClick = onOpenGestureSettings, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Outlined.Gesture, "Gesture Controls", tint = NexusTextSecondary, modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = onOpenMouseSettings, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Outlined.Tune, "Mouse Settings", tint = NexusPrimary, modifier = Modifier.size(20.dp))
                }
            }
        }

        if (isLandscape) {
            // ── Landscape Layout (72% Touchpad + Right Controls) ──────────
            Row(
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                NexusTouchpad(
                    hidController = hidController,
                    settings = settings,
                    gestureSettings = gestureSettings,
                    primaryBtnIndex = primaryBtnIndex,
                    secondaryBtnIndex = secondaryBtnIndex,
                    modifier = Modifier.weight(0.73f).fillMaxHeight(),
                    onWifiMove = if (useWifiMouse) ::dispatchMove else null,
                    onWifiScroll = if (useWifiMouse) ::dispatchScroll else null,
                    onWifiClick = if (useWifiMouse) { btn -> dispatchClick(btn) } else null
                )

                Column(
                    modifier = Modifier.weight(0.27f).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().height(54.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MouseClickTile(
                            label = "L",
                            accent = NexusPrimary,
                            hapticEnabled = settings.hapticEnabled,
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        ) {
                            if (useWifiMouse) { if (!it) dispatchClick(primaryBtnIndex) }
                            else hidController.setMouseButton(primaryBtnIndex, it)
                        }
                        MouseClickTile(
                            label = "R",
                            accent = NexusPrimary,
                            hapticEnabled = settings.hapticEnabled,
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        ) {
                            if (useWifiMouse) { if (!it) dispatchClick(secondaryBtnIndex) }
                            else hidController.setMouseButton(secondaryBtnIndex, it)
                        }
                    }

                    VerticalScrollPad(
                        hidController = hidController,
                        settings = settings,
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        onWifiScroll = if (useWifiMouse) ::dispatchScroll else null
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth().height(42.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ActionPill(
                            label = if (dragModeActive) "Dragging" else "Drag",
                            icon = Icons.Outlined.PanToolAlt,
                            active = dragModeActive,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            onClick = { toggleDragMode() }
                        )
                        ActionPill(
                            label = "Mid",
                            icon = Icons.Outlined.MoreHoriz,
                            active = false,
                            modifier = Modifier.weight(0.7f).fillMaxHeight(),
                            onClick = { dispatchClick(2) }
                        )
                    }
                }
            }
        } else {
            // ── Portrait Layout (60% Touchpad + Click/Scroll + Quick Pills) ──
            NexusTouchpad(
                hidController = hidController,
                settings = settings,
                gestureSettings = gestureSettings,
                primaryBtnIndex = primaryBtnIndex,
                secondaryBtnIndex = secondaryBtnIndex,
                modifier = Modifier.fillMaxWidth().weight(1f),
                onWifiMove = if (useWifiMouse) ::dispatchMove else null,
                onWifiScroll = if (useWifiMouse) ::dispatchScroll else null,
                onWifiClick = if (useWifiMouse) { btn -> dispatchClick(btn) } else null
            )

            Row(
                modifier = Modifier.fillMaxWidth().height(76.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MouseClickTile(
                    label = "Left",
                    accent = NexusPrimary,
                    hapticEnabled = settings.hapticEnabled,
                    modifier = Modifier.weight(1.3f).fillMaxHeight()
                ) {
                    if (useWifiMouse) { if (!it) dispatchClick(primaryBtnIndex) }
                    else hidController.setMouseButton(primaryBtnIndex, it)
                }

                VerticalScrollPad(
                    hidController = hidController,
                    settings = settings,
                    modifier = Modifier.weight(0.75f).fillMaxHeight(),
                    onWifiScroll = if (useWifiMouse) ::dispatchScroll else null
                )

                MouseClickTile(
                    label = "Right",
                    accent = NexusPrimary,
                    hapticEnabled = settings.hapticEnabled,
                    modifier = Modifier.weight(1.3f).fillMaxHeight()
                ) {
                    if (useWifiMouse) { if (!it) dispatchClick(secondaryBtnIndex) }
                    else hidController.setMouseButton(secondaryBtnIndex, it)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().height(48.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ActionPill(
                    label = if (dragModeActive) "Dragging" else "Drag Lock",
                    icon = Icons.Outlined.PanToolAlt,
                    active = dragModeActive,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    onClick = { toggleDragMode() }
                )
                ActionPill(
                    label = "Mid Click",
                    icon = Icons.Outlined.Mouse,
                    active = false,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    onClick = { dispatchClick(2) }
                )
                ActionPill(
                    label = "Double Click",
                    icon = Icons.Outlined.AdsClick,
                    active = false,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    onClick = { dispatchClick(primaryBtnIndex, doubleClick = true) }
                )
            }
        }
    }
}

@Composable
private fun NexusTouchpad(
    hidController: BluetoothHidController,
    settings: NexusSettings,
    gestureSettings: GestureSettingsData,
    primaryBtnIndex: Int,
    secondaryBtnIndex: Int,
    modifier: Modifier = Modifier,
    onWifiMove: ((Int, Int) -> Unit)? = null,
    onWifiScroll: ((Int) -> Unit)? = null,
    onWifiClick: ((Int) -> Unit)? = null
) {
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val gestureEngine = remember { TouchpadGestureEngine() }
    var remX by remember { mutableFloatStateOf(0f) }
    var remY by remember { mutableFloatStateOf(0f) }
    var gestureToast by remember { mutableStateOf<String?>(null) }
    val latestPointerSpeed by rememberUpdatedState(settings.pointerSpeed)
    val latestPointerAccel by rememberUpdatedState(settings.pointerAcceleration)
    val latestTapToClick by rememberUpdatedState(settings.tapToClick)
    val latestNaturalScrolling by rememberUpdatedState(settings.naturalScrolling)
    val latestScrollSpeed by rememberUpdatedState(settings.scrollSpeed)
    val latestGestureSettings by rememberUpdatedState(gestureSettings)

    LaunchedEffect(gestureToast) {
        if (gestureToast != null) {
            delay(1400L)
            gestureToast = null
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            gestureEngine.cancel()
        }
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(NexusSurface)
            .border(1.dp, NexusBorder, RoundedCornerShape(16.dp))
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        val isCancel = event.type == PointerEventType.Exit
                        val pressed = event.changes.filter { it.pressed }.map {
                            TouchpadGestureEngine.PointerPoint(it.id.value, it.position.x, it.position.y)
                        }
                        val activeGestures = latestGestureSettings
                        val outputs = gestureEngine.onFrame(
                            pressedPointers = pressed,
                            nowMs = System.currentTimeMillis(),
                            settings = activeGestures,
                            tapToClickEnabled = latestTapToClick,
                            naturalScrolling = latestNaturalScrolling,
                            scrollSpeed = latestScrollSpeed,
                            isCancelled = isCancel
                        )
                        outputs.forEach { out ->
                            when (out) {
                                is TouchpadGestureEngine.OutputEvent.MoveCursor -> {
                                    val totalX = InputEngine.processMouseDelta(out.dx, latestPointerSpeed, latestPointerAccel) + remX
                                    val totalY = InputEngine.processMouseDelta(out.dy, latestPointerSpeed, latestPointerAccel) + remY
                                    val dx = totalX.roundToInt()
                                    val dy = totalY.roundToInt()
                                    remX = totalX - dx
                                    remY = totalY - dy
                                    if (dx != 0 || dy != 0) {
                                        if (onWifiMove != null) onWifiMove(dx, dy)
                                        else hidController.moveMouse(dx, dy)
                                    }
                                }
                                is TouchpadGestureEngine.OutputEvent.Scroll -> {
                                    if (out.verticalSteps != 0) {
                                        if (onWifiScroll != null) onWifiScroll(out.verticalSteps)
                                        else hidController.moveMouse(0, 0, out.verticalSteps)
                                    }
                                }
                                is TouchpadGestureEngine.OutputEvent.DragStateChanged -> {
                                    hidController.setMouseButton(primaryBtnIndex, out.dragging)
                                    if (out.dragging) gestureToast = "Drag Active"
                                }
                                is TouchpadGestureEngine.OutputEvent.TriggerGesture -> {
                                    val act = activeGestures.mappings[out.gesture]
                                    if (act != null) {
                                        if (activeGestures.hapticFeedback && settings.hapticEnabled) {
                                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_PRESS)
                                        }
                                        if (out.gesture.fingerCount >= 2) {
                                            gestureToast = "${out.gesture.label} · ${act.label}"
                                        }
                                        scope.launch {
                                            GestureActionMapper.executeAction(act, hidController, primaryBtnIndex, secondaryBtnIndex)
                                        }
                                    }
                                }
                            }
                        }
                        if (pressed.isEmpty() || isCancel) {
                            remX = 0f
                            remY = 0f
                        }
                        event.changes.forEach { it.consume() }
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        // Dotted grid + glowing green ripple & cursor icon matching NEXUS UI
        Canvas(modifier = Modifier.fillMaxSize()) {
            val step = 28.dp.toPx()
            var x = step
            while (x < size.width) {
                var y = step
                while (y < size.height) {
                    drawCircle(
                        color = NexusPrimary.copy(alpha = 0.12f),
                        radius = 1.2.dp.toPx(),
                        center = Offset(x, y)
                    )
                    y += step
                }
                x += step
            }

            val cx = size.width / 2f
            val cy = size.height / 2f
            drawCircle(color = NexusPrimary.copy(alpha = 0.08f), radius = 58.dp.toPx(), center = Offset(cx, cy), style = Stroke(1.5.dp.toPx()))
            drawCircle(color = NexusPrimary.copy(alpha = 0.18f), radius = 38.dp.toPx(), center = Offset(cx, cy), style = Stroke(1.5.dp.toPx()))
            drawCircle(color = NexusPrimary.copy(alpha = 0.28f), radius = 20.dp.toPx(), center = Offset(cx, cy), style = Stroke(1.5.dp.toPx()))

            val cursorPath = Path().apply {
                moveTo(cx - 4.dp.toPx(), cy - 10.dp.toPx())
                lineTo(cx + 12.dp.toPx(), cy + 2.dp.toPx())
                lineTo(cx + 3.dp.toPx(), cy + 4.dp.toPx())
                lineTo(cx + 7.dp.toPx(), cy + 12.dp.toPx())
                lineTo(cx + 2.dp.toPx(), cy + 14.dp.toPx())
                lineTo(cx - 2.dp.toPx(), cy + 6.dp.toPx())
                lineTo(cx - 8.dp.toPx(), cy + 10.dp.toPx())
                close()
            }
            drawPath(cursorPath, color = NexusPrimary)
        }

        val toast = gestureToast
        if (toast != null) {
            Text(
                text = toast,
                color = NexusPrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 10.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(NexusBackground.copy(alpha = 0.86f))
                    .border(1.dp, NexusPrimary.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun VerticalScrollPad(
    hidController: BluetoothHidController,
    settings: NexusSettings,
    modifier: Modifier = Modifier,
    onWifiScroll: ((Int) -> Unit)? = null
) {
    var scrollAcc by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(NexusCard)
            .border(1.dp, NexusBorder, RoundedCornerShape(14.dp))
            .pointerInput(settings.scrollSpeed, settings.naturalScrolling) {
                detectDragGestures(
                    onDragEnd = { scrollAcc = 0f },
                    onDragCancel = { scrollAcc = 0f }
                ) { change, dragAmount ->
                    change.consume()
                    val dir = if (settings.naturalScrolling) 1f else -1f
                    scrollAcc += (dragAmount.y * dir * settings.scrollSpeed) / 16f
                    val step = scrollAcc.toInt()
                    if (step != 0) {
                        scrollAcc -= step
                        if (onWifiScroll != null) onWifiScroll(step)
                        else hidController.moveMouse(0, 0, step)
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("▲", color = NexusPrimary.copy(alpha = 0.7f), fontSize = 10.sp)
            Box(
                modifier = Modifier
                    .width(8.dp)
                    .height(22.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(NexusPrimary.copy(alpha = 0.25f))
                    .border(1.dp, NexusPrimary, RoundedCornerShape(4.dp))
            )
            Text("▼", color = NexusPrimary.copy(alpha = 0.7f), fontSize = 10.sp)
        }
    }
}

@Composable
private fun MouseClickTile(
    label: String,
    accent: Color,
    hapticEnabled: Boolean,
    modifier: Modifier = Modifier,
    onStateChange: (Boolean) -> Unit
) {
    val view = LocalView.current
    var pressed by remember { mutableStateOf(false) }
    val bg by animateColorAsState(if (pressed) accent.copy(alpha = 0.28f) else NexusCard, label = "mcBg")
    val border by animateColorAsState(if (pressed) accent else NexusBorder, label = "mcBorder")

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .border(1.2.dp, border, RoundedCornerShape(14.dp))
            .pointerInput(hapticEnabled) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    if (hapticEnabled) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_PRESS)
                    onStateChange(true)
                    waitForUpOrCancellation()
                    pressed = false
                    if (hapticEnabled) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_RELEASE)
                    onStateChange(false)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (pressed) NexusPrimary else NexusTextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun ActionPill(
    label: String,
    icon: ImageVector,
    active: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (active) NexusPrimary.copy(alpha = 0.18f) else NexusCard)
            .border(1.dp, if (active) NexusPrimary else NexusBorder, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(icon, contentDescription = label, tint = if (active) NexusPrimary else NexusTextSecondary, modifier = Modifier.size(16.dp))
        Text(label, color = if (active) NexusPrimary else NexusTextSecondary, fontSize = 10.sp, maxLines = 1)
    }
}
