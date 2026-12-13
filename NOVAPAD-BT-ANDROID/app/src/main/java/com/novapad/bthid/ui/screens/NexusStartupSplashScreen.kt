package com.novapad.bthid.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novapad.bthid.ecosystem.mobile.MobileColors
import com.novapad.bthid.ecosystem.mobile.NexusInfinityLogo
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Animated startup experience using the Blue/Cyan/Purple NEXUS Infinity Logo.
 */
@Composable
fun NexusStartupSplashScreen(
    onFinished: () -> Unit
) {
    val glowAlpha = remember { Animatable(0f) }
    val logoScale = remember { Animatable(0.76f) }
    val logoAlpha = remember { Animatable(0f) }
    val wordmarkAlpha = remember { Animatable(0f) }
    val taglineAlpha = remember { Animatable(0f) }
    val containerAlpha = remember { Animatable(1f) }

    LaunchedEffect(Unit) {
        coroutineScope {
            launch {
                glowAlpha.animateTo(0.85f, tween(450, easing = FastOutSlowInEasing))
            }
            launch {
                logoAlpha.animateTo(1f, tween(550, easing = FastOutSlowInEasing))
            }
            launch {
                logoScale.animateTo(1f, tween(680, easing = FastOutSlowInEasing))
            }
        }
        wordmarkAlpha.animateTo(1f, tween(480, easing = FastOutSlowInEasing))
        taglineAlpha.animateTo(1f, tween(340, easing = LinearOutSlowInEasing))
        delay(260)
        containerAlpha.animateTo(0f, tween(240, easing = FastOutSlowInEasing))
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MobileColors.Background)
            .alpha(containerAlpha.value),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        MobileColors.Cyan.copy(alpha = 0.22f * glowAlpha.value),
                        MobileColors.ElectricBlue.copy(alpha = 0.14f * glowAlpha.value),
                        MobileColors.Purple.copy(alpha = 0.08f * glowAlpha.value),
                        Color.Transparent
                    ),
                    center = center,
                    radius = size.minDimension * 0.48f
                ),
                center = center,
                radius = size.minDimension * 0.48f
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            NexusInfinityLogo(
                modifier = Modifier
                    .size(116.dp, 68.dp)
                    .graphicsLayer {
                        scaleX = logoScale.value
                        scaleY = logoScale.value
                    }
                    .alpha(logoAlpha.value),
                strokeWidthDp = 8.dp
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = "NEXUS",
                color = MobileColors.TextPrimary,
                fontSize = 32.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 4.sp,
                modifier = Modifier.alpha(wordmarkAlpha.value)
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "WIRELESS CONTROL HUB",
                color = MobileColors.Cyan,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 2.5.sp,
                modifier = Modifier.alpha(taglineAlpha.value)
            )
        }
    }
}
