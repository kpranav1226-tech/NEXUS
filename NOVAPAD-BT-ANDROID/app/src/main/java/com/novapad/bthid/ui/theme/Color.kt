package com.novapad.bthid.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/**
 * Live design tokens backed by NexusThemeRuntime (defaulting to NEXUS Dark).
 */
var NexusIsLightTheme by mutableStateOf(false)

val NexusPrimary: Color
    get() = NexusThemeRuntime.activePalette.primaryAccent

val NexusSecondary: Color
    get() = NexusThemeRuntime.activePalette.secondaryAccent

val NexusGraphAccent: Color
    get() = NexusThemeRuntime.activePalette.graphAccent

val NexusBackground: Color
    get() = NexusThemeRuntime.activePalette.background

val NexusSurface: Color
    get() = NexusThemeRuntime.activePalette.surface

val NexusCard: Color
    get() = NexusThemeRuntime.activePalette.card

val NexusElevatedCard: Color
    get() = NexusThemeRuntime.activePalette.elevatedCard

val NexusBorder: Color
    get() = NexusThemeRuntime.activePalette.border

val NexusTextPrimary: Color
    get() = NexusThemeRuntime.activePalette.textPrimary

val NexusTextSecondary: Color
    get() = NexusThemeRuntime.activePalette.textSecondary

val NexusTextMuted: Color
    get() = NexusThemeRuntime.activePalette.textMuted

val NexusError = Color(0xFFE45B52)
val NexusWarning = Color(0xFFE7B85C)

// PlayStation symbol accents for PS5-style controller
val PsCrossBlue = Color(0xFF38BDF8)
val PsSquarePink = Color(0xFFE879F9)
val PsCircleRed = Color(0xFFFB7185)
val PsTriangleGreen = Color(0xFF22C55E)
val PsTouchpadLightbar = Color(0xFF38BDF8)
