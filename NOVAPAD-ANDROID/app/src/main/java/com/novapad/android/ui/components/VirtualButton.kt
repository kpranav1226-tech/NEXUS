package com.novapad.android.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novapad.android.ui.theme.NovaCyan
import com.novapad.android.ui.theme.NovaDarkBackground
import com.novapad.android.ui.theme.NovaSurfaceElevated

@Composable
fun VirtualButton(
    text: String,
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
    shape: Shape = CircleShape,
    accentColor: Color = NovaCyan,
    textColor: Color = Color.White,
    fontSize: TextUnit = 18.sp,
    onStateChange: (pressed: Boolean) -> Unit
) {
    val view = LocalView.current
    var isPressed by remember { mutableStateOf(false) }

    val scale by animateFloatAsState(targetValue = if (isPressed) 0.90f else 1.0f, label = "btnScale")
    val bgColor by animateColorAsState(
        targetValue = if (isPressed) accentColor else NovaSurfaceElevated,
        label = "btnBg"
    )
    val currentTextColor by animateColorAsState(
        targetValue = if (isPressed) NovaDarkBackground else textColor,
        label = "btnText"
    )

    Box(
        modifier = modifier
            .size(size)
            .scale(scale)
            .clip(shape)
            .background(bgColor)
            .border(2.dp, accentColor.copy(alpha = if (isPressed) 1f else 0.6f), shape)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    isPressed = true
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_PRESS)
                    onStateChange(true)

                    waitForUpOrCancellation()
                    isPressed = false
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_RELEASE)
                    onStateChange(false)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = currentTextColor,
            fontSize = fontSize,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun VirtualRectButton(
    text: String,
    modifier: Modifier = Modifier,
    width: Dp = 80.dp,
    height: Dp = 44.dp,
    accentColor: Color = NovaCyan,
    onStateChange: (pressed: Boolean) -> Unit
) {
    val view = LocalView.current
    var isPressed by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(8.dp)

    val scale by animateFloatAsState(targetValue = if (isPressed) 0.92f else 1.0f, label = "rectScale")
    val bgColor by animateColorAsState(
        targetValue = if (isPressed) accentColor else NovaSurfaceElevated,
        label = "rectBg"
    )
    val textColor by animateColorAsState(
        targetValue = if (isPressed) NovaDarkBackground else Color.White,
        label = "rectText"
    )

    Box(
        modifier = modifier
            .size(width = width, height = height)
            .scale(scale)
            .clip(shape)
            .background(bgColor)
            .border(1.5.dp, accentColor.copy(alpha = if (isPressed) 1f else 0.5f), shape)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    isPressed = true
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_PRESS)
                    onStateChange(true)

                    waitForUpOrCancellation()
                    isPressed = false
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_RELEASE)
                    onStateChange(false)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = textColor,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
        )
    }
}
