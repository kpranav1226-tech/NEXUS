package com.novapad.bthid.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

/**
 * Reactive theme palette state driven by [NovaPadBtTheme] from [ThemeMode].
 * Updating [NexusIsLightTheme] immediately re-themes all Compose screens.
 */
var NexusIsLightTheme by mutableStateOf(false)

val NexusPrimary: Color
    get() = if (NexusIsLightTheme) Color(0xFF009E28) else Color(0xFF39FF14)

val NexusSecondary: Color
    get() = if (NexusIsLightTheme) Color(0xFF007A1F) else Color(0xFF00C853)

val NexusBackground: Color
    get() = if (NexusIsLightTheme) Color(0xFFF3F6F3) else Color(0xFF050805)

val NexusSurface: Color
    get() = if (NexusIsLightTheme) Color(0xFFFFFFFF) else Color(0xFF101610)

val NexusCard: Color
    get() = if (NexusIsLightTheme) Color(0xFFE9EFEA) else Color(0xFF151D17)

val NexusBorder: Color
    get() = if (NexusIsLightTheme) Color(0xFFC5D3C7) else Color(0xFF253529)

val NexusTextPrimary: Color
    get() = if (NexusIsLightTheme) Color(0xFF0A140B) else Color(0xFFFFFFFF)

val NexusTextSecondary: Color
    get() = if (NexusIsLightTheme) Color(0xFF475B4B) else Color(0xFFA5B2A7)

val NexusError = Color(0xFFFF4545)
val NexusWarning = Color(0xFFFFB020)

// PlayStation symbol accents for PS5-style controller
val PsCrossBlue = Color(0xFF38BDF8)
val PsSquarePink = Color(0xFFE879F9)
val PsCircleRed = Color(0xFFFB7185)
val PsTriangleGreen = Color(0xFF39FF14)
val PsTouchpadLightbar = Color(0xFF2563EB)
