package com.novapad.bthid.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeStudioTest {

    @Test
    fun `default theme is NEXUS Dark with exact design tokens`() {
        val def = NexusThemePresets.NexusDark
        assertEquals("nexus_dark", def.id)
        assertEquals("NEXUS Dark", def.name)
        assertFalse(def.isLight)
        assertEquals(Color(0xFF080808), def.background)
        assertEquals(Color(0xFF171717), def.card)
        assertEquals(Color(0xFF39FF14), def.primaryAccent)
    }

    @Test
    fun `theme studio includes all 11 presets and runtime switching works`() {
        assertEquals(11, NexusThemePresets.All.size)
        val frost = NexusThemePresets.findById("frost_light")
        assertTrue(frost.isLight)

        NexusThemeRuntime.applyState(ThemeCustomizationState(presetId = "aurora_purple"))
        assertEquals("aurora_purple", NexusThemeRuntime.activePalette.id)
        assertFalse(NexusIsLightTheme)

        // Restore default
        NexusThemeRuntime.applyState(ThemeCustomizationState())
        assertEquals("nexus_dark", NexusThemeRuntime.activePalette.id)
    }
}
