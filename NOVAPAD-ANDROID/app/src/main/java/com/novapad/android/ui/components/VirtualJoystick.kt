package com.novapad.android.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.novapad.android.ui.theme.NovaCyan
import com.novapad.android.ui.theme.NovaSurfaceElevated
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

@Composable
fun VirtualJoystick(
    modifier: Modifier = Modifier,
    size: Dp = 150.dp,
    thumbRadiusRatio: Float = 0.28f,
    onMove: (x: Float, y: Float) -> Unit,
    onRelease: () -> Unit
) {
    var thumbOffset by remember { mutableStateOf(Offset.Zero) }

    Box(
        modifier = modifier
            .size(size)
            .pointerInput(Unit) {
                val radius = this.size.width / 2f
                val maxDrag = radius * 0.75f

                detectDragGestures(
                    onDragStart = { offset ->
                        val center = Offset(radius, radius)
                        val delta = offset - center
                        val dist = delta.getDistance()
                        val clampedDelta = if (dist > maxDrag) {
                            Offset(delta.x / dist * maxDrag, delta.y / dist * maxDrag)
                        } else delta
                        thumbOffset = clampedDelta
                        val normX = (clampedDelta.x / maxDrag).coerceIn(-1f, 1f)
                        val normY = (-clampedDelta.y / maxDrag).coerceIn(-1f, 1f) // Invert Y so up is positive
                        onMove(normX, normY)
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        val newOffset = thumbOffset + dragAmount
                        val dist = newOffset.getDistance()
                        val clamped = if (dist > maxDrag) {
                            Offset(newOffset.x / dist * maxDrag, newOffset.y / dist * maxDrag)
                        } else newOffset
                        thumbOffset = clamped
                        val normX = (clamped.x / maxDrag).coerceIn(-1f, 1f)
                        val normY = (-clamped.y / maxDrag).coerceIn(-1f, 1f)
                        onMove(normX, normY)
                    },
                    onDragEnd = {
                        thumbOffset = Offset.Zero
                        onMove(0f, 0f)
                        onRelease()
                    },
                    onDragCancel = {
                        thumbOffset = Offset.Zero
                        onMove(0f, 0f)
                        onRelease()
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val baseRadius = this.size.width / 2f - 4.dp.toPx()
            val thumbRadius = this.size.width * thumbRadiusRatio

            // Base circle
            drawCircle(
                color = NovaSurfaceElevated.copy(alpha = 0.65f),
                radius = baseRadius,
                center = center
            )
            // Outer ring
            drawCircle(
                color = NovaCyan.copy(alpha = 0.5f),
                radius = baseRadius,
                center = center,
                style = Stroke(width = 3.dp.toPx())
            )
            // Center crosshair
            drawLine(
                color = Color.White.copy(alpha = 0.2f),
                start = Offset(center.x - 12.dp.toPx(), center.y),
                end = Offset(center.x + 12.dp.toPx(), center.y),
                strokeWidth = 2.dp.toPx()
            )
            drawLine(
                color = Color.White.copy(alpha = 0.2f),
                start = Offset(center.x, center.y - 12.dp.toPx()),
                end = Offset(center.x, center.y + 12.dp.toPx()),
                strokeWidth = 2.dp.toPx()
            )

            // Thumb knob
            val currentThumbCenter = center + thumbOffset
            drawCircle(
                color = NovaCyan.copy(alpha = 0.25f),
                radius = thumbRadius + 4.dp.toPx(),
                center = currentThumbCenter
            )
            drawCircle(
                color = NovaCyan,
                radius = thumbRadius,
                center = currentThumbCenter
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.8f),
                radius = thumbRadius * 0.45f,
                center = currentThumbCenter
            )
        }
    }
}
