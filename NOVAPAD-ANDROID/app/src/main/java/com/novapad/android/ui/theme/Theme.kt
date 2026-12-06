package com.novapad.android.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val DarkColorScheme = darkColorScheme(
    primary = NovaCyan,
    onPrimary = NovaDarkBackground,
    secondary = NovaMagenta,
    onSecondary = NovaDarkBackground,
    background = NovaDarkBackground,
    surface = NovaSurface,
    onBackground = NovaTextPrimary,
    onSurface = NovaTextPrimary
)

@Composable
fun NovaPadTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColorScheme,
        content = content
    )
}
