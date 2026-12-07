package com.novapad.bthid.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/**
 * NEXUS Hardware-Inspired Neutral Ramp (Unslopped: quiet matte graphite chrome,
 * hairline borders, and a single restrained signal-green accent).
 */
var NexusIsLightTheme by mutableStateOf(false)

val NexusPrimary: Color
    get() = if (NexusIsLightTheme) Color(0xFF15803D) else Color(0xFF22C55E)

val NexusSecondary: Color
    get() = if (NexusIsLightTheme) Color(0xFF166534) else Color(0xFF16A34A)

val NexusBackground: Color
    get() = if (NexusIsLightTheme) Color(0xFFF5F6F5) else Color(0xFF0B0D0C)

val NexusSurface: Color
    get() = if (NexusIsLightTheme) Color(0xFFFFFFFF) else Color(0xFF121513)

val NexusCard: Color
    get() = if (NexusIsLightTheme) Color(0xFFECEFED) else Color(0xFF181C1A)

val NexusBorder: Color
    get() = if (NexusIsLightTheme) Color(0xFF0A140B).copy(alpha = 0.10f) else Color(0xFFE8ECE9).copy(alpha = 0.09f)

val NexusTextPrimary: Color
    get() = if (NexusIsLightTheme) Color(0xFF111412) else Color(0xFFE8ECE9)

val NexusTextSecondary: Color
    get() = if (NexusIsLightTheme) Color(0xFF566058) else Color(0xFF939E95)

val NexusError = Color(0xFFEF4444)
val NexusWarning = Color(0xFFF59E0B)

// PlayStation symbol accents for PS5-style controller
val PsCrossBlue = Color(0xFF38BDF8)
val PsSquarePink = Color(0xFFE879F9)
val PsCircleRed = Color(0xFFFB7185)
val PsTriangleGreen = Color(0xFF22C55E)
val PsTouchpadLightbar = Color(0xFF2563EB)
