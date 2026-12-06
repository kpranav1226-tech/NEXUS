package com.novapad.bthid.features.protools

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novapad.bthid.core.input.InputEngine
import com.novapad.bthid.model.NexusSettings
import com.novapad.bthid.ui.screens.SettingsSliderCard
import com.novapad.bthid.ui.screens.SettingsToggleCard
import com.novapad.bthid.ui.theme.*
import kotlin.math.hypot

enum class CalibrationTab(val label: String) {
    LIVE_TEST("Live Test"),
    DEAD_ZONE("Dead Zone"),
    SENSITIVITY("Sensitivity"),
    RESPONSE_CURVE("Response Curve"),
    WIZARD("Wizard")
}

@Composable
fun CalibrationLabScreen(
    settings: NexusSettings,
    repo: ProToolsRepository,
    onBack: () -> Unit
) {
    var activeTab by remember { mutableStateOf(CalibrationTab.LIVE_TEST) }
    var leftRaw by remember { mutableStateOf(0f to 0f) }
    var rightRaw by remember { mutableStateOf(0f to 0f) }

    val leftOut = InputEngine.processAnalogStick(
        leftRaw.first, leftRaw.second,
        innerDeadzone = settings.gamepadDeadzone,
        sensitivity = settings.gamepadSensitivity,
        exponential = settings.gamepadExponential,
        precisionMode = settings.gamepadPrecision
    )
    val rightOut = InputEngine.processAnalogStick(
        rightRaw.first, rightRaw.second,
        innerDeadzone = settings.gamepadDeadzone,
        sensitivity = settings.gamepadSensitivity,
        exponential = settings.gamepadExponential,
        precisionMode = settings.gamepadPrecision,
        invertY = settings.invertRightY
    )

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
                Text("Analog Calibration Lab", color = NexusTextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
            TextButton(onClick = {
                settings.gamepadDeadzone = 0.08f
                settings.gamepadSensitivity = 1.0f
                settings.gamepadExponential = false
                settings.gamepadPrecision = false
                settings.invertRightY = false
                settings.save()
            }) {
                Text("Reset", color = NexusWarning, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        // 5-Tab Strip
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CalibrationTab.entries.forEach { tab ->
                val sel = activeTab == tab
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (sel) NexusPrimary else NexusCard)
                        .border(1.dp, if (sel) NexusPrimary else NexusBorder, RoundedCornerShape(10.dp))
                        .clickable { activeTab = tab }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Text(tab.label, color = if (sel) NexusBackground else NexusTextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Tab Content
        Column(
            modifier = Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (activeTab) {
                CalibrationTab.LIVE_TEST -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        StickLiveTile("Left Stick", leftOut, settings.gamepadDeadzone) { x, y ->
                            leftRaw = x to y
                        }
                        StickLiveTile("Right Stick", rightOut, settings.gamepadDeadzone) { x, y ->
                            rightRaw = x to y
                        }
                    }

                    // Calibration Profiles Quick Bar
                    Text("Calibration Presets", color = NexusTextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        repo.calibrationProfiles.forEach { prof ->
                            OutlinedButton(
                                onClick = {
                                    settings.gamepadDeadzone = prof.leftInnerDeadzone
                                    settings.gamepadSensitivity = prof.leftSensitivity
                                    settings.gamepadExponential = prof.curveType == ResponseCurveType.EXPONENTIAL
                                    settings.gamepadPrecision = prof.curveType == ResponseCurveType.PRECISION
                                    settings.save()
                                },
                                border = BorderStroke(1.dp, NexusBorder),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(prof.name, color = NexusPrimary, fontSize = 11.sp)
                            }
                        }
                    }
                }

                CalibrationTab.DEAD_ZONE -> {
                    SettingsSliderCard(
                        label = "Radial Inner Dead Zone",
                        valueText = "${(settings.gamepadDeadzone * 100).toInt()}%",
                        value = settings.gamepadDeadzone,
                        range = 0.0f..0.25f
                    ) {
                        settings.gamepadDeadzone = it
                        settings.save()
                    }
                    Text(
                        "Touch displacement inside the dead zone outputs 0.00. Default is 8%.",
                        color = NexusTextSecondary,
                        fontSize = 12.sp
                    )
                }

                CalibrationTab.SENSITIVITY -> {
                    SettingsSliderCard(
                        label = "Overall Stick Sensitivity",
                        valueText = "${String.format("%.2f", settings.gamepadSensitivity)}x",
                        value = settings.gamepadSensitivity,
                        range = 0.5f..2.0f
                    ) {
                        settings.gamepadSensitivity = it
                        settings.save()
                    }
                    SettingsToggleCard("Precision Aim Mode (0.55x scale)", settings.gamepadPrecision) {
                        settings.gamepadPrecision = it
                        settings.save()
                    }
                    SettingsToggleCard("Invert Right Stick Y-Axis", settings.invertRightY) {
                        settings.invertRightY = it
                        settings.save()
                    }
                }

                CalibrationTab.RESPONSE_CURVE -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val isExp = settings.gamepadExponential
                        val isPrec = settings.gamepadPrecision
                        CurvePresetChip("Linear", !isExp && !isPrec) {
                            settings.gamepadExponential = false
                            settings.gamepadPrecision = false
                            settings.save()
                        }
                        CurvePresetChip("Exponential", isExp) {
                            settings.gamepadExponential = true
                            settings.gamepadPrecision = false
                            settings.save()
                        }
                        CurvePresetChip("Precision", !isExp && isPrec) {
                            settings.gamepadExponential = false
                            settings.gamepadPrecision = true
                            settings.save()
                        }
                    }

                    // Interactive Response Curve Graph
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(NexusCard)
                            .border(1.dp, NexusBorder, RoundedCornerShape(16.dp))
                            .padding(16.dp)
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            // Grid
                            for (i in 1..3) {
                                val x = size.width * (i / 4f)
                                val y = size.height * (i / 4f)
                                drawLine(NexusBorder, Offset(x, 0f), Offset(x, size.height), 1f)
                                drawLine(NexusBorder, Offset(0f, y), Offset(size.width, y), 1f)
                            }
                            // Curve Path
                            val path = Path()
                            val steps = 40
                            for (s in 0..steps) {
                                val t = s / steps.toFloat()
                                val (out, _) = InputEngine.processAnalogStick(
                                    rawX = t,
                                    rawY = 0f,
                                    innerDeadzone = settings.gamepadDeadzone,
                                    sensitivity = settings.gamepadSensitivity,
                                    exponential = settings.gamepadExponential,
                                    precisionMode = settings.gamepadPrecision
                                )
                                val px = t * size.width
                                val py = size.height - (out.coerceIn(0f, 1f) * size.height)
                                if (s == 0) path.moveTo(px, py) else path.lineTo(px, py)
                            }
                            drawPath(path, color = NexusPrimary, style = Stroke(3.dp.toPx()))
                        }
                    }
                }

                CalibrationTab.WIZARD -> {
                    CalibrationWizardCard(
                        onApplyDeadzone = { dz ->
                            settings.gamepadDeadzone = dz
                            settings.save()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun StickLiveTile(
    title: String,
    output: Pair<Float, Float>,
    deadzone: Float,
    onRawMove: (Float, Float) -> Unit
) {
    val mag = hypot(output.first.toDouble(), output.second.toDouble()).toFloat().coerceIn(0f, 1f)
    val isNeutral = mag < 0.01f

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(title, color = NexusTextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        LabStickPad(size = 136.dp, deadzone = deadzone, onMove = onRawMove)
        Text(
            text = "X:${String.format("%+.2f", output.first)}  Y:${String.format("%+.2f", output.second)}",
            color = NexusPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = if (isNeutral) "NEUTRAL" else "MAG: ${String.format("%.2f", mag)}",
            color = if (isNeutral) NexusTextSecondary else NexusWarning,
            fontSize = 10.sp
        )
    }
}

@Composable
private fun LabStickPad(
    size: Dp,
    deadzone: Float,
    onMove: (Float, Float) -> Unit
) {
    var thumbOffset by remember { mutableStateOf(Offset.Zero) }

    Box(
        modifier = Modifier
            .size(size)
            .pointerInput(Unit) {
                val radius = this.size.width / 2f
                val center = Offset(radius, radius)
                val maxDrag = radius * 0.74f

                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val pid = down.id
                    fun update(pos: Offset) {
                        val d = pos - center
                        val dist = d.getDistance()
                        val clamped = if (dist > maxDrag) Offset(d.x / dist * maxDrag, d.y / dist * maxDrag) else d
                        thumbOffset = clamped
                        onMove((clamped.x / maxDrag).coerceIn(-1f, 1f), (-clamped.y / maxDrag).coerceIn(-1f, 1f))
                    }
                    update(down.position)
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull { it.id == pid } ?: break
                        if (!ch.pressed) { ch.consume(); break }
                        ch.consume()
                        update(ch.position)
                    }
                    thumbOffset = Offset.Zero
                    onMove(0f, 0f)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val baseR = this.size.width / 2f - 4.dp.toPx()
            drawCircle(NexusCard, radius = baseR, center = center)
            drawCircle(NexusBorder, radius = baseR, center = center, style = Stroke(2.dp.toPx()))
            // Deadzone ring
            drawCircle(NexusWarning.copy(alpha = 0.45f), radius = baseR * deadzone.coerceIn(0.02f, 0.4f), center = center, style = Stroke(1.5.dp.toPx()))
            // Knob
            drawCircle(NexusPrimary, radius = 14.dp.toPx(), center = center + thumbOffset)
        }
    }
}

@Composable
private fun CurvePresetChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) NexusPrimary else NexusCard)
            .border(1.dp, if (selected) NexusPrimary else NexusBorder, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(label, color = if (selected) NexusBackground else NexusTextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun CalibrationWizardCard(onApplyDeadzone: (Float) -> Unit) {
    var step by remember { mutableIntStateOf(0) }
    var maxReach by remember { mutableFloatStateOf(0f) }

    val prompts = listOf(
        "Step 1: Release the stick to verify neutral center.",
        "Step 2: Push Up, Down, Left, Right, and Diagonals on the pad below to measure full touch travel.",
        "Step 3: Calibration complete! Recommended dead zone: 8%."
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(NexusCard)
            .border(1.dp, NexusBorder, RoundedCornerShape(16.dp))
            .padding(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(prompts[step], color = NexusTextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)

        if (step == 1) {
            LabStickPad(size = 130.dp, deadzone = 0.08f) { x, y ->
                val m = hypot(x.toDouble(), y.toDouble()).toFloat()
                if (m > maxReach) maxReach = m
            }
            Text("Peak Measured Travel: ${(maxReach * 100).toInt()}%", color = NexusPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }

        Button(
            onClick = {
                if (step < 2) step++ else {
                    onApplyDeadzone(0.08f)
                    step = 0
                    maxReach = 0f
                }
            },
            colors = ButtonDefaults.buttonColors(containerColor = NexusPrimary),
            shape = RoundedCornerShape(10.dp)
        ) {
            Text(
                text = if (step < 2) "Next Step" else "Apply Calibration",
                color = NexusBackground,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
