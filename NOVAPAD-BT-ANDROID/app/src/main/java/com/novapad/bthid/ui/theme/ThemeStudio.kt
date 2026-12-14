package com.novapad.bthid.ui.theme

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.themeDataStore by preferencesDataStore(name = "nexus_theme_studio")

data class NexusThemePalette(
    val id: String,
    val name: String,
    val subtitle: String,
    val isLight: Boolean,
    val background: Color,
    val surface: Color,
    val card: Color,
    val elevatedCard: Color,
    val primaryAccent: Color,
    val secondaryAccent: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val border: Color,
    val graphAccent: Color
)

object NexusThemePresets {
    val NexusDark = NexusThemePalette(
        id = "nexus_dark",
        name = "NEXUS Dark",
        subtitle = "Default",
        isLight = false,
        background = NexusPaletteTokens.MainBackground,
        surface = NexusPaletteTokens.SecondaryBackground,
        card = NexusPaletteTokens.PrimaryCard,
        elevatedCard = NexusPaletteTokens.SecondaryCard,
        primaryAccent = NexusPaletteTokens.PrimaryCyan,
        secondaryAccent = NexusPaletteTokens.ElectricBlue,
        textPrimary = NexusPaletteTokens.PrimaryText,
        textSecondary = NexusPaletteTokens.SecondaryText,
        textMuted = NexusPaletteTokens.MutedText,
        border = NexusPaletteTokens.Border,
        graphAccent = NexusPaletteTokens.PurpleAccent
    )

    val All: List<NexusThemePalette> = listOf(
        NexusDark,
        NexusThemePalette(
            id = "aurora_purple",
            name = "Aurora",
            subtitle = "Purple",
            isLight = false,
            background = Color(0xFF090710),
            surface = Color(0xFF110E1C),
            card = Color(0xFF191528),
            elevatedCard = Color(0xFF241E38),
            primaryAccent = Color(0xFFA855F7),
            secondaryAccent = Color(0xFF7C3AED),
            textPrimary = Color(0xFFFFFFFF),
            textSecondary = Color(0xFFB4A9CC),
            textMuted = Color(0xFF7B6F94),
            border = Color(0xFF32294D),
            graphAccent = Color(0xFF38BDF8)
        ),
        NexusThemePalette(
            id = "ocean_blue",
            name = "Ocean",
            subtitle = "Blue",
            isLight = false,
            background = Color(0xFF060B12),
            surface = Color(0xFF0C1420),
            card = Color(0xFF131D2D),
            elevatedCard = Color(0xFF1A283D),
            primaryAccent = Color(0xFF38BDF8),
            secondaryAccent = Color(0xFF0284C7),
            textPrimary = Color(0xFFFFFFFF),
            textSecondary = Color(0xFF9EB3C8),
            textMuted = Color(0xFF667C92),
            border = Color(0xFF26384E),
            graphAccent = Color(0xFF8B5CF6)
        ),
        NexusThemePalette(
            id = "sunset_orange",
            name = "Sunset",
            subtitle = "Orange",
            isLight = false,
            background = Color(0xFF0F0907),
            surface = Color(0xFF18100C),
            card = Color(0xFF211712),
            elevatedCard = Color(0xFF2C1F18),
            primaryAccent = Color(0xFFFF7A2F),
            secondaryAccent = Color(0xFFE65A25),
            textPrimary = Color(0xFFFFFFFF),
            textSecondary = Color(0xFFC4A89B),
            textMuted = Color(0xFF876C60),
            border = Color(0xFF3D2B22),
            graphAccent = Color(0xFFF59E0B)
        ),
        NexusThemePalette(
            id = "frost_light",
            name = "Frost",
            subtitle = "Light",
            isLight = true,
            background = Color(0xFFF3F5F7),
            surface = Color(0xFFFFFFFF),
            card = Color(0xFFEAECEF),
            elevatedCard = Color(0xFFE0E4E8),
            primaryAccent = Color(0xFF15803D),
            secondaryAccent = Color(0xFF16A34A),
            textPrimary = Color(0xFF111412),
            textSecondary = Color(0xFF525B56),
            textMuted = Color(0xFF7B847E),
            border = Color(0xFFD0D6D2),
            graphAccent = Color(0xFF7C3AED)
        ),
        NexusThemePalette(
            id = "matrix_green",
            name = "Matrix",
            subtitle = "Green",
            isLight = false,
            background = Color(0xFF040A05),
            surface = Color(0xFF0A140C),
            card = Color(0xFF101F13),
            elevatedCard = Color(0xFF162B1A),
            primaryAccent = Color(0xFF22C55E),
            secondaryAccent = Color(0xFF16A34A),
            textPrimary = Color(0xFFECFDF3),
            textSecondary = Color(0xFF8BB899),
            textMuted = Color(0xFF567D62),
            border = Color(0xFF1E3B25),
            graphAccent = Color(0xFF10B981)
        ),
        NexusThemePalette(
            id = "midnight_silver",
            name = "Midnight",
            subtitle = "Silver",
            isLight = false,
            background = Color(0xFF0A0B0E),
            surface = Color(0xFF13151A),
            card = Color(0xFF1B1E24),
            elevatedCard = Color(0xFF252932),
            primaryAccent = Color(0xFFE2E8F0),
            secondaryAccent = Color(0xFF94A3B8),
            textPrimary = Color(0xFFFFFFFF),
            textSecondary = Color(0xFFA1A8B3),
            textMuted = Color(0xFF6B7280),
            border = Color(0xFF333945),
            graphAccent = Color(0xFF60A5FA)
        ),
        NexusThemePalette(
            id = "crimson_edge",
            name = "Crimson",
            subtitle = "Edge",
            isLight = false,
            background = Color(0xFF0D0708),
            surface = Color(0xFF170D0F),
            card = Color(0xFF211215),
            elevatedCard = Color(0xFF2D191D),
            primaryAccent = Color(0xFFF43F5E),
            secondaryAccent = Color(0xFFE11D48),
            textPrimary = Color(0xFFFFFFFF),
            textSecondary = Color(0xFFC29EA4),
            textMuted = Color(0xFF856268),
            border = Color(0xFF422228),
            graphAccent = Color(0xFFFB7185)
        ),
        NexusThemePalette(
            id = "cyber_violet",
            name = "Cyber",
            subtitle = "Violet",
            isLight = false,
            background = Color(0xFF080712),
            surface = Color(0xFF110F22),
            card = Color(0xFF191630),
            elevatedCard = Color(0xFF242042),
            primaryAccent = Color(0xFFD946EF),
            secondaryAccent = Color(0xFFA21CAF),
            textPrimary = Color(0xFFFFFFFF),
            textSecondary = Color(0xFFB5A9CE),
            textMuted = Color(0xFF796E94),
            border = Color(0xFF332C59),
            graphAccent = Color(0xFF38BDF8)
        ),
        NexusThemePalette(
            id = "arctic_blue",
            name = "Arctic",
            subtitle = "Blue",
            isLight = false,
            background = Color(0xFF070C10),
            surface = Color(0xFF0E161D),
            card = Color(0xFF15202A),
            elevatedCard = Color(0xFF1D2C39),
            primaryAccent = Color(0xFF2DD4BF),
            secondaryAccent = Color(0xFF0D9488),
            textPrimary = Color(0xFFFFFFFF),
            textSecondary = Color(0xFF9EBAC4),
            textMuted = Color(0xFF637E88),
            border = Color(0xFF253845),
            graphAccent = Color(0xFF38BDF8)
        ),
        NexusThemePalette(
            id = "graphite_pro",
            name = "Graphite",
            subtitle = "Pro",
            isLight = false,
            background = Color(0xFF101010),
            surface = Color(0xFF161616),
            card = Color(0xFF1E1E1E),
            elevatedCard = Color(0xFF272727),
            primaryAccent = Color(0xFF20C997),
            secondaryAccent = Color(0xFF3B82F6),
            textPrimary = Color(0xFFF5F5F5),
            textSecondary = Color(0xFF929292),
            textMuted = Color(0xFF666666),
            border = Color(0xFF303030),
            graphAccent = Color(0xFF8B5CF6)
        )
    )

    fun findById(id: String?): NexusThemePalette =
        All.firstOrNull { it.id == id } ?: NexusDark
}

data class ThemeCustomizationState(
    val presetId: String = NexusThemePresets.NexusDark.id,
    val customAccentArgb: Long? = null,
    val customBackgroundArgb: Long? = null,
    val customCardArgb: Long? = null,
    val showTextures: Boolean = true,
    val reducedMotion: Boolean = false
)

object NexusThemeRuntime {
    var activePalette by mutableStateOf(NexusThemePresets.NexusDark)
    var showTextures by mutableStateOf(true)
    var reducedMotion by mutableStateOf(false)

    fun applyState(state: ThemeCustomizationState) {
        val base = NexusThemePresets.findById(state.presetId)
        activePalette = base.copy(
            primaryAccent = state.customAccentArgb?.let { Color(it.toInt()) } ?: base.primaryAccent,
            background = state.customBackgroundArgb?.let { Color(it.toInt()) } ?: base.background,
            card = state.customCardArgb?.let { Color(it.toInt()) } ?: base.card
        )
        NexusIsLightTheme = activePalette.isLight
        showTextures = state.showTextures
        reducedMotion = state.reducedMotion
    }
}

class ThemeRepository(private val context: Context) {
    private object Keys {
        val PRESET_ID = stringPreferencesKey("preset_id")
        val CUSTOM_ACCENT = longPreferencesKey("custom_accent")
        val CUSTOM_BG = longPreferencesKey("custom_bg")
        val CUSTOM_CARD = longPreferencesKey("custom_card")
        val SHOW_TEXTURES = booleanPreferencesKey("show_textures")
        val REDUCED_MOTION = booleanPreferencesKey("reduced_motion")
    }

    val stateFlow: Flow<ThemeCustomizationState> = context.themeDataStore.data.map { p ->
        ThemeCustomizationState(
            presetId = p[Keys.PRESET_ID] ?: NexusThemePresets.NexusDark.id,
            customAccentArgb = p[Keys.CUSTOM_ACCENT],
            customBackgroundArgb = p[Keys.CUSTOM_BG],
            customCardArgb = p[Keys.CUSTOM_CARD],
            showTextures = p[Keys.SHOW_TEXTURES] ?: true,
            reducedMotion = p[Keys.REDUCED_MOTION] ?: false
        )
    }

    suspend fun selectPreset(id: String) {
        context.themeDataStore.edit {
            it[Keys.PRESET_ID] = id
            it.remove(Keys.CUSTOM_ACCENT)
            it.remove(Keys.CUSTOM_BG)
            it.remove(Keys.CUSTOM_CARD)
        }
    }

    suspend fun setCustomAccent(argb: Long?) {
        context.themeDataStore.edit {
            if (argb == null) it.remove(Keys.CUSTOM_ACCENT) else it[Keys.CUSTOM_ACCENT] = argb
        }
    }

    suspend fun setCustomBackground(argb: Long?) {
        context.themeDataStore.edit {
            if (argb == null) it.remove(Keys.CUSTOM_BG) else it[Keys.CUSTOM_BG] = argb
        }
    }

    suspend fun setCustomCard(argb: Long?) {
        context.themeDataStore.edit {
            if (argb == null) it.remove(Keys.CUSTOM_CARD) else it[Keys.CUSTOM_CARD] = argb
        }
    }

    suspend fun setShowTextures(enabled: Boolean) {
        context.themeDataStore.edit { it[Keys.SHOW_TEXTURES] = enabled }
    }

    suspend fun setReducedMotion(enabled: Boolean) {
        context.themeDataStore.edit { it[Keys.REDUCED_MOTION] = enabled }
    }

    suspend fun restoreDefault() {
        context.themeDataStore.edit { it.clear() }
    }
}
