package com.novapad.bthid.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novapad.bthid.ui.theme.*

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
