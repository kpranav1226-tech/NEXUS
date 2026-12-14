package com.novapad.bthid.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Centralized NEXUS shared design tokens used across both Laptop Mode and Mobile Mode.
 */
object NexusPaletteTokens {
    val MainBackground = Color(0xFF03070D)
    val SecondaryBackground = Color(0xFF060D16)
    val PrimaryCard = Color(0xFF0A1724)
    val SecondaryCard = Color(0xFF0D1C2B)
    val ElevatedCard = Color(0xFF102437)
    val PrimaryCyan = Color(0xFF00D9FF)
    val ElectricBlue = Color(0xFF258BFF)
    val DeepBlue = Color(0xFF1165C8)
    val PurpleAccent = Color(0xFFA855F7)
    val Success = Color(0xFF21E6A1)
    val PrimaryText = Color(0xFFFFFFFF)
    val SecondaryText = Color(0xFFA8B6C5)
    val MutedText = Color(0xFF718397)
    val Border = Color(0xFF183B55)
    val Error = Color(0xFFEF4444)
    val Warning = Color(0xFFF59E0B)
}

object NexusShapes {
    val Card = RoundedCornerShape(16.dp)
    val SecondaryCard = RoundedCornerShape(12.dp)
    val Button = RoundedCornerShape(24.dp)
    val Input = RoundedCornerShape(14.dp)
}

object NexusSpacing {
    val ScreenHorizontal = 16.dp
    val CardPadding = 16.dp
    val SectionGap = 14.dp
    val ItemGap = 10.dp
}

object NexusGradients {
    val PrimaryButton = Brush.horizontalGradient(
        listOf(NexusPaletteTokens.PrimaryCyan, NexusPaletteTokens.ElectricBlue)
    )
    val ActiveSegment = Brush.horizontalGradient(
        listOf(NexusPaletteTokens.ElectricBlue, NexusPaletteTokens.PrimaryCyan)
    )
    val BrandAccent = Brush.linearGradient(
        listOf(NexusPaletteTokens.PrimaryCyan, NexusPaletteTokens.ElectricBlue, NexusPaletteTokens.PurpleAccent)
    )
}
