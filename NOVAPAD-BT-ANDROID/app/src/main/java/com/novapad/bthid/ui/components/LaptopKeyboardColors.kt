package com.novapad.bthid.ui.components

import androidx.compose.ui.graphics.Color

/**
 * Physical Laptop Keyboard colour tokens & key classification.
 */
enum class LaptopKeyRole {
    NORMAL,
    MODIFIER,
    ACCENT
}

object LaptopKeyboardColors {
    val FrameBackground = Color(0xFF202020)
    val KeyboardFrame = Color(0xFF303030)
    val FrameBorder = Color(0xFF3E3E3E)

    val NormalBezel = Color(0xFFA7A7A3)
    val NormalSurface = Color(0xFFF2F2EF)
    val NormalSurfacePressed = Color(0xFFD9D9D4)
    val NormalText = Color(0xFF242424)
    val NormalBorder = Color(0xFFA7A7A3)
    val NormalSubtleBase = Color(0xFFE6E6E3)

    val ModifierBezel = Color(0xFF292929)
    val ModifierSurface = Color(0xFF505050)
    val ModifierSurfacePressed = Color(0xFF3B3B3B)
    val ModifierText = Color(0xFFF5F5F5)
    val ModifierBorder = Color(0xFF292929)
    val ModifierSubtleBase = Color(0xFF424242)

    val AccentBezel = Color(0xFFB54218)
    val AccentSurface = Color(0xFFE65A25)
    val AccentSurfacePressed = Color(0xFFC94B1C)
    val AccentText = Color(0xFF222222)
    val AccentBorder = Color(0xFFB54218)

    val PreviewSurface = Color(0xFF282828)
    val PreviewBorder = Color(0xFF3D3D3D)
    val PreviewText = Color(0xFFF2F2EF)
    val PreviewMuted = Color(0xFFA7A7A3)
}
