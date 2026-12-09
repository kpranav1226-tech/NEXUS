package com.novapad.bthid.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.novapad.bthid.R
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 5-scene (~2.35s) animated startup experience using the official stacked NEXUS logo asset.
 *
 * Band proportions measured from nexus_logo_stacked.jpg (1024x512):
 * - X symbol + orbital arcs: 0.000f .. 0.645f
 * - NEXUS wordmark:          0.645f .. 0.834f
 * - WIRELESS CONTROL HUB:    0.834f .. 1.000f
 */
@Composable
fun NexusStartupSplashScreen(
    onFinished: () -> Unit
) {
    val glowAlpha = remember { Animatable(0f) }
    val xProgress = remember { Animatable(0f) }
    val wordmarkProgress = remember { Animatable(0f) }
    val taglineProgress = remember { Animatable(0f) }
    val containerAlpha = remember { Animatable(1f) }

    LaunchedEffect(Unit) {
        coroutineScope {
            // Scene 1 (0-300 ms): Subtle green/blue glow & initial X emergence
            launch {
                glowAlpha.animateTo(
                    targetValue = 0.72f,
                    animationSpec = tween(durationMillis = 450, easing = FastOutSlowInEasing)
                )
            }
            // Scene 1 -> Scene 2 (0-800 ms): Reveal blue & neon-green X symbol
            xProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 780, easing = FastOutSlowInEasing)
            )
        }

        // Scene 3 (800-1500 ms): NEXUS wordmark emerges outward from the center X
        wordmarkProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 680, easing = FastOutSlowInEasing)
        )

        // Scene 4 (1500-1900 ms): WIRELESS CONTROL HUB tagline fade-in
        taglineProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 400, easing = LinearOutSlowInEasing)
        )

        // Scene 5 (1900-2350 ms): Hold complete logo briefly, then transition smoothly to dashboard
        delay(280)
        glowAlpha.animateTo(
            targetValue = 0.25f,
            animationSpec = tween(durationMillis = 160, easing = LinearOutSlowInEasing)
        )
        containerAlpha.animateTo(
            targetValue = 0f,
            animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)
        )
        onFinished()
    }

    val stackedPainter = painterResource(id = R.drawable.nexus_logo_stacked)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .alpha(containerAlpha.value),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.86f)
                .widthIn(max = 420.dp)
                .aspectRatio(2f) // Exact 1024x512 proportion of nexus_logo_stacked.jpg
                .padding(horizontal = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            // Layer 1: X Symbol band (top 0% .. 64.5%)
            val xVal = xProgress.value
            Image(
                painter = stackedPainter,
                contentDescription = "NEXUS X Symbol",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val s = 0.84f + 0.16f * xVal
                        scaleX = s
                        scaleY = s
                        alpha = xVal
                    }
                    .drawWithContent {
                        clipRect(
                            left = 0f,
                            top = 0f,
                            right = size.width,
                            bottom = size.height * 0.645f
                        ) {
                            this@drawWithContent.drawContent()
                        }
                    }
            )

            // Layer 2: NEXUS Wordmark band (64.5% .. 83.4%) expanding outward from center X
            val wordVal = wordmarkProgress.value
            if (wordVal > 0f) {
                Image(
                    painter = stackedPainter,
                    contentDescription = "NEXUS Wordmark",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = wordVal.coerceIn(0f, 1f)
                            translationY = (1f - wordVal) * -10.dp.toPx()
                        }
                        .drawWithContent {
                            val centerX = size.width * 0.5f
                            val halfReveal = (size.width * 0.5f) * (0.08f + 0.92f * wordVal)
                            clipRect(
                                left = (centerX - halfReveal).coerceAtLeast(0f),
                                top = size.height * 0.645f,
                                right = (centerX + halfReveal).coerceAtMost(size.width),
                                bottom = size.height * 0.834f
                            ) {
                                this@drawWithContent.drawContent()
                            }
                        }
                )
            }

            // Layer 3: WIRELESS CONTROL HUB Tagline band (83.4% .. 100%)
            val tagVal = taglineProgress.value
            if (tagVal > 0f) {
                Image(
                    painter = stackedPainter,
                    contentDescription = "WIRELESS CONTROL HUB",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = tagVal
                        }
                        .drawWithContent {
                            val centerX = size.width * 0.5f
                            val halfReveal = (size.width * 0.5f) * (0.2f + 0.8f * tagVal)
                            clipRect(
                                left = (centerX - halfReveal).coerceAtLeast(0f),
                                top = size.height * 0.834f,
                                right = (centerX + halfReveal).coerceAtMost(size.width),
                                bottom = size.height
                            ) {
                                this@drawWithContent.drawContent()
                            }
                        }
                )
            }
        }

        // Subtle green & blue ambient glow overlaid smoothly so black JPEG edges never show
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .alpha(glowAlpha.value * 0.65f)
        ) {
            val symbolCenter = Offset(size.width * 0.5f, size.height * 0.45f)
            val radius = size.minDimension * 0.44f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0x2A39FF14),
                        Color(0x1A00B4FF),
                        Color.Transparent
                    ),
                    center = symbolCenter,
                    radius = radius
                ),
                radius = radius,
                center = symbolCenter
            )
        }
    }
}
