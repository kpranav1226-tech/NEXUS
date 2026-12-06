package com.novapad.bthid.ui.screens

import android.content.res.Configuration
import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novapad.bthid.bluetooth.BluetoothHidController
import com.novapad.bthid.core.input.InputEngine
import com.novapad.bthid.model.NexusSettings
import com.novapad.bthid.ui.theme.*

@Composable
fun GamepadScreen(
    hidController: BluetoothHidController,
    settings: NexusSettings,
    onBack: () -> Unit,
    onOpenGamepadSettings: () -> Unit
) {
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    var dUp by remember { mutableStateOf(false) }
    var dDown by remember { mutableStateOf(false) }
    var dLeft by remember { mutableStateOf(false) }
    var dRight by remember { mutableStateOf(false) }

    fun updateDpad() {
        hidController.setGamepadDpad(dUp, dDown, dLeft, dRight)
    }

    fun applyStick(rawX: Float, rawY: Float, isRight: Boolean): Pair<Float, Float> {
        return InputEngine.processAnalogStick(
            rawX = rawX,
            rawY = rawY,
            innerDeadzone = settings.gamepadDeadzone,
            sensitivity = settings.gamepadSensitivity,
            exponential = settings.gamepadExponential,
            precisionMode = settings.gamepadPrecision,
            invertY = isRight && settings.invertRightY
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NexusBackground)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Header Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!isLandscape) {
                    IconButton(onClick = onBack, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = NexusTextPrimary)
                    }
                    Spacer(Modifier.width(4.dp))
                }
                Text("PS5 Controller", color = NexusTextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "DualSense Layout",
                    color = NexusPrimary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(NexusCard)
                        .border(1.dp, NexusBorder, RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }

            IconButton(onClick = onOpenGamepadSettings, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Outlined.Tune, "Gamepad Settings", tint = NexusPrimary, modifier = Modifier.size(19.dp))
            }
        }

        if (isLandscape) {
            // ── Landscape PS5 DualSense Layout (Image 1 Bottom-Right) ─────
            Row(
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // LEFT SIDE: L2/L1, D-Pad, Left Stick + Share
                Column(
                    modifier = Modifier.weight(1.1f).fillMaxHeight(),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Ps5TriggerButton("L2", settings.gamepadVibration, Modifier.weight(1f).height(38.dp)) {
                            hidController.setGamepadLeftTrigger(if (it) 1f else 0f)
                        }
                        Ps5TriggerButton("L1", settings.gamepadVibration, Modifier.weight(1f).height(38.dp)) {
                            hidController.setGamepadButton(4, it)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Ps5Dpad(108.dp, { dUp = it; updateDpad() }, { dDown = it; updateDpad() }, { dLeft = it; updateDpad() }, { dRight = it; updateDpad() })
                        Ps5AnalogStick(
                            size = 112.dp,
                            onMove = { x, y ->
                                val (ax, ay) = applyStick(x, y, false)
                                hidController.setGamepadLeftStick(ax, ay)
                            },
                            onRelease = { hidController.setGamepadLeftStick(0f, 0f) }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Ps5TriggerButton("Share", settings.gamepadVibration, Modifier.width(86.dp).height(30.dp), NexusTextSecondary) {
                            hidController.setGamepadButton(8, it)
                        }
                        Ps5TriggerButton("L3", settings.gamepadVibration, Modifier.width(56.dp).height(26.dp), NexusTextSecondary) {
                            hidController.setGamepadButton(10, it)
                        }
                    }
                }

                Spacer(Modifier.width(8.dp))

                // CENTER: Touchpad + PS Home + Vibration Toggle
                Column(
                    modifier = Modifier.weight(0.75f).fillMaxHeight(),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    DualSenseTouchpad(
                        haptic = settings.gamepadVibration,
                        modifier = Modifier.fillMaxWidth().height(92.dp)
                    ) {
                        hidController.setGamepadButton(13, it)
                    }

                    Ps5RoundKey("PS", 44.dp, NexusPrimary, 12.sp, settings.gamepadVibration) {
                        hidController.setGamepadButton(12, it)
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(NexusCard)
                            .border(1.dp, NexusBorder, RoundedCornerShape(12.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Outlined.SportsEsports, null, tint = NexusPrimary, modifier = Modifier.size(14.dp))
                            Text("Vibration", color = NexusTextSecondary, fontSize = 10.sp)
                        }
                        Switch(
                            checked = settings.gamepadVibration,
                            onCheckedChange = {
                                settings.gamepadVibration = it
                                settings.save()
                            },
                            modifier = Modifier.scale(0.75f),
                            colors = SwitchDefaults.colors(checkedThumbColor = NexusBackground, checkedTrackColor = NexusPrimary)
                        )
                    }
                }

                Spacer(Modifier.width(8.dp))

                // RIGHT SIDE: R2/R1, Face Buttons, Right Stick + Options
                Column(
                    modifier = Modifier.weight(1.1f).fillMaxHeight(),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Ps5TriggerButton("R1", settings.gamepadVibration, Modifier.weight(1f).height(38.dp)) {
                            hidController.setGamepadButton(5, it)
                        }
                        Ps5TriggerButton("R2", settings.gamepadVibration, Modifier.weight(1f).height(38.dp)) {
                            hidController.setGamepadRightTrigger(if (it) 1f else 0f)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Ps5AnalogStick(
                            size = 112.dp,
                            onMove = { x, y ->
                                val (ax, ay) = applyStick(x, y, true)
                                hidController.setGamepadRightStick(ax, ay)
                            },
                            onRelease = { hidController.setGamepadRightStick(0f, 0f) }
                        )
                        Ps5FaceButtons(
                            size = 116.dp,
                            haptic = settings.gamepadVibration,
                            onSquare = { hidController.setGamepadButton(0, it) },
                            onCross = { hidController.setGamepadButton(1, it) },
                            onCircle = { hidController.setGamepadButton(2, it) },
                            onTriangle = { hidController.setGamepadButton(3, it) }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Ps5TriggerButton("R3", settings.gamepadVibration, Modifier.width(56.dp).height(26.dp), NexusTextSecondary) {
                            hidController.setGamepadButton(11, it)
                        }
                        Ps5TriggerButton("Options", settings.gamepadVibration, Modifier.width(86.dp).height(30.dp), NexusTextSecondary) {
                            hidController.setGamepadButton(9, it)
                        }
                    }
                }
            }
        } else {
            // ── Portrait PS5 DualSense Layout (Image 1 & 2) ───────────────
            Column(
                modifier = Modifier.fillMaxWidth().weight(1f),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top Shoulders + PS button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Ps5TriggerButton("L2", settings.gamepadVibration, Modifier.fillMaxWidth().height(42.dp)) {
                            hidController.setGamepadLeftTrigger(if (it) 1f else 0f)
                        }
                        Ps5TriggerButton("L1", settings.gamepadVibration, Modifier.fillMaxWidth().height(38.dp)) {
                            hidController.setGamepadButton(4, it)
                        }
                    }

                    Box(modifier = Modifier.weight(0.9f), contentAlignment = Alignment.Center) {
                        Ps5RoundKey("PS", 48.dp, NexusPrimary, 13.sp, settings.gamepadVibration) {
                            hidController.setGamepadButton(12, it)
                        }
                    }

                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Ps5TriggerButton("R2", settings.gamepadVibration, Modifier.fillMaxWidth().height(42.dp)) {
                            hidController.setGamepadRightTrigger(if (it) 1f else 0f)
                        }
                        Ps5TriggerButton("R1", settings.gamepadVibration, Modifier.fillMaxWidth().height(38.dp)) {
                            hidController.setGamepadButton(5, it)
                        }
                    }
                }

                // Middle: Share + Touchpad + Options
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Ps5TriggerButton("Share", settings.gamepadVibration, Modifier.weight(0.75f).height(34.dp), NexusTextSecondary) {
                        hidController.setGamepadButton(8, it)
                    }
                    DualSenseTouchpad(
                        haptic = settings.gamepadVibration,
                        modifier = Modifier.weight(1.4f).height(58.dp)
                    ) {
                        hidController.setGamepadButton(13, it)
                    }
                    Ps5TriggerButton("Options", settings.gamepadVibration, Modifier.weight(0.75f).height(34.dp), NexusTextSecondary) {
                        hidController.setGamepadButton(9, it)
                    }
                }

                // Lower Section: D-Pad + Face Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Ps5Dpad(124.dp, { dUp = it; updateDpad() }, { dDown = it; updateDpad() }, { dLeft = it; updateDpad() }, { dRight = it; updateDpad() })
                    Ps5FaceButtons(
                        size = 132.dp,
                        haptic = settings.gamepadVibration,
                        onSquare = { hidController.setGamepadButton(0, it) },
                        onCross = { hidController.setGamepadButton(1, it) },
                        onCircle = { hidController.setGamepadButton(2, it) },
                        onTriangle = { hidController.setGamepadButton(3, it) }
                    )
                }

                // Bottom: Dual Analog Sticks + L3/R3
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Ps5AnalogStick(
                            size = 124.dp,
                            onMove = { x, y ->
                                val (ax, ay) = applyStick(x, y, false)
                                hidController.setGamepadLeftStick(ax, ay)
                            },
                            onRelease = { hidController.setGamepadLeftStick(0f, 0f) }
                        )
                        Spacer(Modifier.height(4.dp))
                        Ps5TriggerButton("L3", settings.gamepadVibration, Modifier.width(56.dp).height(24.dp), NexusTextSecondary) {
                            hidController.setGamepadButton(10, it)
                        }
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Ps5AnalogStick(
                            size = 124.dp,
                            onMove = { x, y ->
                                val (ax, ay) = applyStick(x, y, true)
                                hidController.setGamepadRightStick(ax, ay)
                            },
                            onRelease = { hidController.setGamepadRightStick(0f, 0f) }
                        )
                        Spacer(Modifier.height(4.dp))
                        Ps5TriggerButton("R3", settings.gamepadVibration, Modifier.width(56.dp).height(24.dp), NexusTextSecondary) {
                            hidController.setGamepadButton(11, it)
                        }
                    }
                }

                // Vibration Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(NexusCard)
                        .border(1.dp, NexusBorder, RoundedCornerShape(14.dp))
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.SportsEsports, null, tint = NexusPrimary, modifier = Modifier.size(18.dp))
                        Text("Vibration", color = NexusTextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                    Switch(
                        checked = settings.gamepadVibration,
                        onCheckedChange = {
                            settings.gamepadVibration = it
                            settings.save()
                        },
                        colors = SwitchDefaults.colors(checkedThumbColor = NexusBackground, checkedTrackColor = NexusPrimary)
                    )
                }
            }
        }
    }
}

@Composable
private fun DualSenseTouchpad(
    haptic: Boolean,
    modifier: Modifier = Modifier,
    onStateChange: (Boolean) -> Unit
) {
    val view = LocalView.current
    var pressed by remember { mutableStateOf(false) }
    val bg by animateColorAsState(if (pressed) NexusPrimary.copy(alpha = 0.22f) else NexusCard, label = "tpBg")

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .border(1.dp, if (pressed) NexusPrimary else NexusBorder, RoundedCornerShape(14.dp))
            .pointerInput(haptic) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    if (haptic) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_PRESS)
                    onStateChange(true)
                    waitForUpOrCancellation()
                    pressed = false
                    if (haptic) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_RELEASE)
                    onStateChange(false)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth(0.72f)
                .height(3.dp)
                .background(PsTouchpadLightbar, RoundedCornerShape(2.dp))
        )
        Text("TOUCHPAD", color = NexusTextSecondary, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
    }
}

@Composable
private fun Ps5Dpad(
    size: Dp,
    onUp: (Boolean) -> Unit,
    onDown: (Boolean) -> Unit,
    onLeft: (Boolean) -> Unit,
    onRight: (Boolean) -> Unit
) {
    val btnSize = size * 0.34f
    Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
        Ps5RoundKey("▲", btnSize, NexusPrimary, 12.sp, true, Modifier.align(Alignment.TopCenter), onUp)
        Ps5RoundKey("▼", btnSize, NexusPrimary, 12.sp, true, Modifier.align(Alignment.BottomCenter), onDown)
        Ps5RoundKey("◀", btnSize, NexusPrimary, 12.sp, true, Modifier.align(Alignment.CenterStart), onLeft)
        Ps5RoundKey("▶", btnSize, NexusPrimary, 12.sp, true, Modifier.align(Alignment.CenterEnd), onRight)
    }
}

@Composable
private fun Ps5FaceButtons(
    size: Dp,
    haptic: Boolean,
    onSquare: (Boolean) -> Unit,
    onCross: (Boolean) -> Unit,
    onCircle: (Boolean) -> Unit,
    onTriangle: (Boolean) -> Unit
) {
    val btnSize = size * 0.34f
    Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
        Ps5RoundKey("△", btnSize, PsTriangleGreen, 16.sp, haptic, Modifier.align(Alignment.TopCenter), onTriangle)
        Ps5RoundKey("✕", btnSize, PsCrossBlue, 16.sp, haptic, Modifier.align(Alignment.BottomCenter), onCross)
        Ps5RoundKey("□", btnSize, PsSquarePink, 16.sp, haptic, Modifier.align(Alignment.CenterStart), onSquare)
        Ps5RoundKey("○", btnSize, PsCircleRed, 16.sp, haptic, Modifier.align(Alignment.CenterEnd), onCircle)
    }
}

@Composable
private fun Ps5RoundKey(
    text: String,
    size: Dp,
    accent: Color,
    fontSize: TextUnit,
    haptic: Boolean,
    modifier: Modifier = Modifier,
    onStateChange: (Boolean) -> Unit
) {
    Ps5KeyBase(text, CircleShape, accent, fontSize, haptic, modifier.size(size), onStateChange)
}

@Composable
private fun Ps5TriggerButton(
    text: String,
    haptic: Boolean,
    modifier: Modifier = Modifier,
    accent: Color = NexusPrimary,
    onStateChange: (Boolean) -> Unit
) {
    Ps5KeyBase(text, RoundedCornerShape(10.dp), accent, 12.sp, haptic, modifier, onStateChange)
}

@Composable
private fun Ps5KeyBase(
    text: String,
    shape: Shape,
    accent: Color,
    fontSize: TextUnit,
    haptic: Boolean,
    modifier: Modifier = Modifier,
    onStateChange: (Boolean) -> Unit
) {
    val view = LocalView.current
    var pressed by remember { mutableStateOf(false) }

    val scale by animateFloatAsState(if (pressed) 0.90f else 1f, label = "psScale")
    val bg by animateColorAsState(if (pressed) accent else NexusCard, label = "psBg")
    val fg by animateColorAsState(if (pressed) NexusBackground else accent, label = "psFg")

    Box(
        modifier = modifier
            .scale(scale)
            .clip(shape)
            .background(bg)
            .border(1.2.dp, accent.copy(alpha = if (pressed) 1f else 0.55f), shape)
            .pointerInput(haptic) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    if (haptic) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_PRESS)
                    onStateChange(true)
                    waitForUpOrCancellation()
                    pressed = false
                    if (haptic) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_RELEASE)
                    onStateChange(false)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Text(text = text, color = fg, fontSize = fontSize, fontWeight = FontWeight.Black)
    }
}

@Composable
private fun Ps5AnalogStick(
    size: Dp,
    onMove: (Float, Float) -> Unit,
    onRelease: () -> Unit
) {
    var thumbOffset by remember { mutableStateOf(Offset.Zero) }

    Box(
        modifier = Modifier
            .size(size)
            .pointerInput(Unit) {
                val radius = this.size.width / 2f
                val center = Offset(radius, radius)
                val maxDrag = radius * 0.72f

                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val pointerId = down.id

                    fun update(pos: Offset) {
                        val delta = pos - center
                        val dist = delta.getDistance()
                        val clamped = if (dist > maxDrag) {
                            Offset(delta.x / dist * maxDrag, delta.y / dist * maxDrag)
                        } else delta
                        thumbOffset = clamped
                        onMove((clamped.x / maxDrag).coerceIn(-1f, 1f), (-clamped.y / maxDrag).coerceIn(-1f, 1f))
                    }

                    update(down.position)
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                        if (!change.pressed) {
                            change.consume()
                            break
                        }
                        change.consume()
                        update(change.position)
                    }
                    thumbOffset = Offset.Zero
                    onRelease()
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val baseRadius = this.size.width / 2f - 4.dp.toPx()
            val thumbRadius = this.size.width * 0.27f

            drawCircle(color = NexusCard, radius = baseRadius, center = center)
            drawCircle(
                color = NexusPrimary.copy(alpha = 0.5f),
                radius = baseRadius,
                center = center,
                style = Stroke(width = 2.dp.toPx())
            )
            val knobCenter = center + thumbOffset
            drawCircle(color = NexusPrimary.copy(alpha = 0.25f), radius = thumbRadius + 4.dp.toPx(), center = knobCenter)
            drawCircle(color = Color(0xFF1D281E), radius = thumbRadius, center = knobCenter)
            drawCircle(color = NexusPrimary, radius = thumbRadius, center = knobCenter, style = Stroke(2.dp.toPx()))
        }
    }
}
