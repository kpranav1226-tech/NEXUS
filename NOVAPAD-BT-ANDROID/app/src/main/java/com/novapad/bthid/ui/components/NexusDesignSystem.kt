package com.novapad.bthid.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novapad.bthid.ui.theme.*
import kotlin.math.sin

/**
 * Constrained Generative UI Component Registry for NEXUS.
 * Enforces 4dp spacing rhythm, nested corner radii, hairline borders,
 * sentence-case labels, and tabular numeric telemetry.
 */
object NexusTokens {
    val SpaceXs: Dp = 4.dp
    val SpaceSm: Dp = 8.dp
    val SpaceMd: Dp = 12.dp
    val SpaceLg: Dp = 16.dp
    val SpaceXl: Dp = 24.dp

    val RadiusControl: Dp = 8.dp
    val RadiusCard: Dp = 12.dp
    val RadiusPanel: Dp = 16.dp

    val TabularMetaStyle = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontFeatureSettings = "tnum",
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium
    )
}

@Composable
fun NexusPanel(
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    padding: Dp = NexusTokens.SpaceMd,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(NexusTokens.RadiusPanel))
            .background(NexusSurface)
            .border(
                width = 1.dp,
                color = if (highlighted) NexusPrimary.copy(alpha = 0.45f) else NexusBorder,
                shape = RoundedCornerShape(NexusTokens.RadiusPanel)
            )
            .padding(padding),
        verticalArrangement = Arrangement.spacedBy(NexusTokens.SpaceSm),
        content = content
    )
}

@Composable
fun NexusSectionTitle(
    title: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = title,
        color = NexusTextSecondary,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        modifier = modifier.padding(top = NexusTokens.SpaceXs)
    )
}

@Composable
fun NexusStatusDot(
    active: Boolean,
    warning: Boolean = false,
    size: Dp = 8.dp
) {
    val color = when {
        active -> NexusPrimary
        warning -> NexusWarning
        else -> NexusTextSecondary.copy(alpha = 0.4f)
    }
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(color)
    )
}

@Composable
fun NexusKeycapBadge(
    text: String,
    modifier: Modifier = Modifier,
    accent: Color = NexusTextSecondary
) {
    Text(
        text = text,
        color = accent,
        fontSize = 10.sp,
        fontWeight = FontWeight.Medium,
        fontFamily = FontFamily.Monospace,
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(NexusCard)
            .border(1.dp, NexusBorder, RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    )
}

@Composable
fun NexusWaveMeshBackground(
    modifier: Modifier = Modifier,
    primaryWaveColor: Color = NexusPrimary,
    secondaryWaveColor: Color = NexusGraphAccent
) {
    if (!NexusThemeRuntime.showTextures) return
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        // Subtle radial glow
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(primaryWaveColor.copy(alpha = 0.14f), Color.Transparent),
                center = Offset(w * 0.82f, h * 0.25f),
                radius = w * 0.6f
            ),
            radius = w * 0.6f,
            center = Offset(w * 0.82f, h * 0.25f)
        )

        // Flowing wireframe wave lines
        for (lineIdx in 0 until 5) {
            val path = Path()
            val yBase = h * (0.35f + lineIdx * 0.12f)
            val amp = h * 0.10f
            val steps = 28
            for (i in 0..steps) {
                val t = i.toFloat() / steps
                val x = t * w
                val y = yBase + sin((t * 5.2f) + lineIdx * 0.55f) * amp
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            val color = if (lineIdx % 2 == 0) secondaryWaveColor else primaryWaveColor
            drawPath(
                path = path,
                color = color.copy(alpha = 0.18f - lineIdx * 0.02f),
                style = Stroke(width = 1.dp.toPx(), cap = StrokeCap.Round)
            )
        }
    }
}

@Composable
fun NexusCircularProgressRing(
    progress: Float?,
    centerLabel: String,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    accentColor: Color = NexusPrimary
) {
    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 4.dp.toPx()
            drawArc(
                color = NexusBorder,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            if (progress != null) {
                drawArc(
                    color = accentColor,
                    startAngle = -90f,
                    sweepAngle = 360f * progress.coerceIn(0f, 1f),
                    useCenter = false,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            }
        }
        Text(
            text = centerLabel,
            color = NexusTextPrimary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

@Composable
fun NexusAreaSparkline(
    values: List<Float>,
    modifier: Modifier = Modifier,
    lineColor: Color = NexusGraphAccent
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (values.size < 2 || w <= 0f || h <= 0f) return@Canvas
        val maxVal = (values.maxOrNull() ?: 100f).coerceAtLeast(10f)
        val linePath = Path()
        val fillPath = Path()
        values.forEachIndexed { idx, v ->
            val x = (idx.toFloat() / (values.size - 1).coerceAtLeast(1)) * w
            val y = h - ((v / maxVal).coerceIn(0f, 1f) * (h * 0.85f)) - (h * 0.05f)
            if (idx == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, h)
                fillPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(w, h)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(lineColor.copy(alpha = 0.36f), Color.Transparent)
            )
        )
        drawPath(
            path = linePath,
            color = lineColor,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}

@Composable
fun NexusPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 46.dp),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = NexusPrimary,
            contentColor = Color(0xFF071006)
        )
    ) {
        Text(text = text, fontWeight = FontWeight.Bold, fontSize = 14.sp)
    }
}

@Composable
fun NexusSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 44.dp),
        shape = RoundedCornerShape(12.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, NexusBorder)
    ) {
        Text(text = text, color = NexusTextPrimary, fontWeight = FontWeight.Medium, fontSize = 13.sp)
    }
}

@Composable
fun NexusActionRowCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    statusBadge: String? = null,
    statusColor: Color = NexusPrimary
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(NexusCard)
            .border(1.dp, NexusBorder, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(NexusElevatedCard)
                .border(1.dp, NexusBorder, RoundedCornerShape(11.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = NexusPrimary, modifier = Modifier.size(20.dp))
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text = title, color = NexusTextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(text = subtitle, color = NexusTextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (statusBadge != null) {
            Text(
                text = statusBadge,
                color = statusColor,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(statusColor.copy(alpha = 0.14f))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = NexusTextSecondary
        )
    }
}
