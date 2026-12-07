package com.novapad.bthid.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.novapad.bthid.model.ThemeMode

private val NexusDarkColors = darkColorScheme(
    primary = Color(0xFF39FF14),
    onPrimary = Color(0xFF050805),
    secondary = Color(0xFF00C853),
    onSecondary = Color(0xFF050805),
    background = Color(0xFF050805),
    surface = Color(0xFF101610),
    surfaceVariant = Color(0xFF151D17),
    onBackground = Color(0xFFFFFFFF),
    onSurface = Color(0xFFFFFFFF),
    error = NexusError
)

private val NexusLightColors = lightColorScheme(
    primary = Color(0xFF009E28),
    onPrimary = Color(0xFFFFFFFF),
    secondary = Color(0xFF007A1F),
    onSecondary = Color(0xFFFFFFFF),
    background = Color(0xFFF3F6F3),
    surface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFFE9EFEA),
    onBackground = Color(0xFF0A140B),
    onSurface = Color(0xFF0A140B),
    error = NexusError
)

@Composable
fun NovaPadBtTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> !isSystemInDarkTheme()
    }
    NexusIsLightTheme = !isDark

    MaterialTheme(
        colorScheme = if (isDark) NexusDarkColors else NexusLightColors,
        content = content
    )
}
