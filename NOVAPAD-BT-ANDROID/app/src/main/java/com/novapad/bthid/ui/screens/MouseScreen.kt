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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novapad.bthid.bluetooth.BluetoothHidController
import com.novapad.bthid.bluetooth.MouseInputSource
import com.novapad.bthid.core.input.InputEngine
import com.novapad.bthid.model.NexusSettings
import com.novapad.bthid.ui.theme.*
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun MouseScreen(
    hidController: BluetoothHidController,
    settings: NexusSettings,
    onBack: () -> Unit,
    onOpenMouseSettings: () -> Unit
) {
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    var dragModeActive by remember { mutableStateOf(false) }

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
            IconButton(onClick = onOpenMouseSettings, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Outlined.Tune, "Mouse Settings", tint = NexusPrimary, modifier = Modifier.size(20.dp))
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
                    primaryBtnIndex = primaryBtnIndex,
                    secondaryBtnIndex = secondaryBtnIndex,
                    modifier = Modifier.weight(0.73f).fillMaxHeight()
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
                        ) { hidController.setMouseButton(primaryBtnIndex, it) }
                        MouseClickTile(
                            label = "R",
                            accent = NexusPrimary,
                            hapticEnabled = settings.hapticEnabled,
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        ) { hidController.setMouseButton(secondaryBtnIndex, it) }
                    }

                    VerticalScrollPad(
                        hidController = hidController,
                        settings = settings,
                        modifier = Modifier.fillMaxWidth().weight(1f)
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
                            onClick = {
                                hidController.setMouseButton(2, true)
                                hidController.setMouseButton(2, false)
                            }
                        )
                    }
                }
            }
        } else {
            // ── Portrait Layout (60% Touchpad + Click/Scroll + Quick Pills) ──
            NexusTouchpad(
                hidController = hidController,
                settings = settings,
                primaryBtnIndex = primaryBtnIndex,
                secondaryBtnIndex = secondaryBtnIndex,
                modifier = Modifier.fillMaxWidth().weight(1f)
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
                ) { hidController.setMouseButton(primaryBtnIndex, it) }

                VerticalScrollPad(
                    hidController = hidController,
                    settings = settings,
                    modifier = Modifier.weight(0.75f).fillMaxHeight()
                )

                MouseClickTile(
                    label = "Right",
                    accent = NexusPrimary,
                    hapticEnabled = settings.hapticEnabled,
                    modifier = Modifier.weight(1.3f).fillMaxHeight()
                ) { hidController.setMouseButton(secondaryBtnIndex, it) }
            }

            Row(
                modifier = Modifier.fillMaxWidth().height(48.dp),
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
                    label = "Mid Click",
                    icon = Icons.Outlined.Mouse,
                    active = false,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    onClick = {
                        hidController.setMouseButton(2, true)
                        hidController.setMouseButton(2, false)
                    }
                )
                ActionPill(
                    label = "Double",
                    icon = Icons.Outlined.AdsClick,
                    active = false,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    onClick = {
                        hidController.setMouseButton(primaryBtnIndex, true)
                        hidController.setMouseButton(primaryBtnIndex, false)
                        hidController.setMouseButton(primaryBtnIndex, true)
                        hidController.setMouseButton(primaryBtnIndex, false)
                    }
                )
                ActionPill(
                    label = "More",
                    icon = Icons.Outlined.Tune,
                    active = false,
                    modifier = Modifier.weight(0.85f).fillMaxHeight(),
                    onClick = onOpenMouseSettings
                )
            }
        }
    }
}

@Composable
private fun NexusTouchpad(
    hidController: BluetoothHidController,
    settings: NexusSettings,
    primaryBtnIndex: Int,
    secondaryBtnIndex: Int,
    modifier: Modifier = Modifier
) {
    var remX by remember { mutableFloatStateOf(0f) }
    var remY by remember { mutableFloatStateOf(0f) }
    var scrollRem by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF132215), NexusSurface),
                    radius = 650f
                )
            )
            .border(1.2.dp, NexusPrimary.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
            .pointerInput(
                settings.pointerSpeed,
                settings.pointerAcceleration,
                settings.tapToClick,
                settings.naturalScrolling,
                settings.scrollSpeed
            ) {
                awaitEachGesture {
                    val firstDown = awaitFirstDown(requireUnconsumed = false)
                    val downTime = System.currentTimeMillis()
                    var maxPointers = 1
                    var totalMoved = 0f
                    var lastPos = firstDown.position
                    var lastTwoFingerY: Float? = null

                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break

                        if (pressed.size > maxPointers) maxPointers = pressed.size

                        if (pressed.size == 1 && maxPointers == 1) {
                            val p = pressed[0]
                            val delta = p.position - lastPos
                            lastPos = p.position
                            totalMoved += abs(delta.x) + abs(delta.y)

                            val totalX = InputEngine.processMouseDelta(delta.x, settings.pointerSpeed, settings.pointerAcceleration) + remX
                            val totalY = InputEngine.processMouseDelta(delta.y, settings.pointerSpeed, settings.pointerAcceleration) + remY
                            val dx = totalX.roundToInt()
                            val dy = totalY.roundToInt()
                            remX = totalX - dx
                            remY = totalY - dy
                            if (dx != 0 || dy != 0) {
                                hidController.moveMouse(dx, dy)
                            }
                            p.consume()
                        } else if (pressed.size >= 2) {
                            val avgY = pressed.map { it.position.y }.average().toFloat()
                            val prevY = lastTwoFingerY
                            lastTwoFingerY = avgY
                            if (prevY != null) {
                                val dy = avgY - prevY
                                totalMoved += abs(dy)
                                val dir = if (settings.naturalScrolling) 1f else -1f
                                scrollRem += (dy * dir * settings.scrollSpeed) / 18f
                                val step = scrollRem.toInt()
                                if (step != 0) {
                                    scrollRem -= step
                                    hidController.moveMouse(0, 0, step)
                                }
                            }
                            pressed.forEach { it.consume() }
                        }
                    }

                    remX = 0f
                    remY = 0f
                    scrollRem = 0f

                    val elapsed = System.currentTimeMillis() - downTime
                    if (elapsed < 220L && totalMoved < 18f) {
                        if (maxPointers >= 2) {
                            hidController.setMouseButton(secondaryBtnIndex, true)
                            hidController.setMouseButton(secondaryBtnIndex, false)
                        } else if (settings.tapToClick) {
                            hidController.setMouseButton(primaryBtnIndex, true)
                            hidController.setMouseButton(primaryBtnIndex, false)
                        }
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
    }
}

@Composable
private fun VerticalScrollPad(
    hidController: BluetoothHidController,
    settings: NexusSettings,
    modifier: Modifier = Modifier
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
                        hidController.moveMouse(0, 0, step)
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
