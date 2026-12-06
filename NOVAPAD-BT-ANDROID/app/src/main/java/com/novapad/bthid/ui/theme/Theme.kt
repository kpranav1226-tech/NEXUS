package com.novapad.bthid.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val NexusDarkColors = darkColorScheme(
    primary = NexusPrimary,
    onPrimary = NexusBackground,
    secondary = NexusSecondary,
    onSecondary = NexusBackground,
    background = NexusBackground,
    surface = NexusSurface,
    surfaceVariant = NexusCard,
    onBackground = NexusTextPrimary,
    onSurface = NexusTextPrimary,
    error = NexusError
)

@Composable
fun NovaPadBtTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = NexusDarkColors,
        content = content
    )
}
