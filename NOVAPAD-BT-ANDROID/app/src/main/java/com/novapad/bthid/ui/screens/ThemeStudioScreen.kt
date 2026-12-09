package com.novapad.bthid.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novapad.bthid.ui.components.NexusPanel
import com.novapad.bthid.ui.components.NexusPrimaryButton
import com.novapad.bthid.ui.components.NexusSecondaryButton
import com.novapad.bthid.ui.components.NexusWaveMeshBackground
import com.novapad.bthid.ui.theme.NexusBackground
import com.novapad.bthid.ui.theme.NexusBorder
import com.novapad.bthid.ui.theme.NexusCard
import com.novapad.bthid.ui.theme.NexusElevatedCard
import com.novapad.bthid.ui.theme.NexusPrimary
import com.novapad.bthid.ui.theme.NexusTextPrimary
import com.novapad.bthid.ui.theme.NexusTextSecondary
import com.novapad.bthid.ui.theme.NexusThemePalette
import com.novapad.bthid.ui.theme.NexusThemePresets
import com.novapad.bthid.ui.theme.ThemeCustomizationState
import com.novapad.bthid.ui.theme.ThemeRepository
import kotlinx.coroutines.launch

private enum class ThemeStudioTab(val label: String) {
    PRESETS("Presets"),
    CUSTOMIZE("Customize"),
    ADVANCED("Advanced")
}

@Composable
fun ThemeStudioScreen(
    themeRepo: ThemeRepository,
    onBack: () -> Unit
) {
    val state by themeRepo.stateFlow.collectAsState(initial = ThemeCustomizationState())
    val scope = rememberCoroutineScope()
    var selectedTab by remember { mutableStateOf(ThemeStudioTab.PRESETS) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NexusBackground)
            .statusBarsPadding()
    ) {
        // Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = NexusTextPrimary)
            }
            Text(
                text = "Themes",
                color = NexusTextPrimary,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold
            )
        }

        // 3 Pill Tabs: Presets | Customize | Advanced
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(NexusCard)
                .border(1.dp, NexusBorder, RoundedCornerShape(14.dp))
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            ThemeStudioTab.entries.forEach { tab ->
                val active = tab == selectedTab
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (active) NexusPrimary else Color.Transparent)
                        .clickable { selectedTab = tab }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = tab.label,
                        color = if (active) Color(0xFF071006) else NexusTextSecondary,
                        fontSize = 13.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (selectedTab) {
                ThemeStudioTab.PRESETS -> {
                    val pairs = NexusThemePresets.All.chunked(2)
                    pairs.forEach { rowPresets ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            rowPresets.forEach { preset ->
                                ThemePresetPreviewCard(
                                    preset = preset,
                                    selected = state.presetId == preset.id,
                                    modifier = Modifier.weight(1f),
                                    onClick = { scope.launch { themeRepo.selectPreset(preset.id) } }
                                )
                            }
                            if (rowPresets.size == 1) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    NexusSecondaryButton(
                        text = "Restore Default Theme (NEXUS Dark)",
                        onClick = { scope.launch { themeRepo.restoreDefault() } },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                ThemeStudioTab.CUSTOMIZE -> {
                    val accents = listOf(
                        0xFF39FF14L to "Signal Green",
                        0xFF20C997L to "Emerald",
                        0xFFA855F7L to "Aurora Purple",
                        0xFF38BDF8L to "Ocean Blue",
                        0xFFFF7A2FL to "Sunset Orange",
                        0xFFF43F5EL to "Crimson"
                    )
                    NexusPanel(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Accent Color", color = NexusTextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                accents.forEach { (argb, label) ->
                                    val c = Color(argb.toInt())
                                    val active = state.customAccentArgb == argb
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(c)
                                            .border(if (active) 2.5.dp else 1.dp, NexusTextPrimary, CircleShape)
                                            .clickable { scope.launch { themeRepo.setCustomAccent(argb) } }
                                    )
                                }
                            }
                        }
                    }

                    val surfaces = listOf(
                        Triple(0xFF080808L, 0xFF171717L, "Pure Black (#080808)"),
                        Triple(0xFF101010L, 0xFF1A1A1AL, "Charcoal (#101010)"),
                        Triple(0xFF0B0F17L, 0xFF141B29L, "Midnight Slate")
                    )
                    NexusPanel(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Background & Card Surface", color = NexusTextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            surfaces.forEach { (bg, card, name) ->
                                NexusSecondaryButton(
                                    text = name,
                                    onClick = {
                                        scope.launch {
                                            themeRepo.setCustomBackground(bg)
                                            themeRepo.setCustomCard(card)
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }

                    NexusPrimaryButton(
                        text = "Reset Customizations",
                        onClick = { scope.launch { themeRepo.restoreDefault() } },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                ThemeStudioTab.ADVANCED -> {
                    NexusPanel(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Geometric Mesh Textures", color = NexusTextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                    Text("Subtle wireframe curves inside hero & control cards", color = NexusTextSecondary, fontSize = 12.sp)
                                }
                                Switch(
                                    checked = state.showTextures,
                                    onCheckedChange = { scope.launch { themeRepo.setShowTextures(it) } },
                                    colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF071006), checkedTrackColor = NexusPrimary)
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Reduced Motion", color = NexusTextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                    Text("Minimize transition animations for battery & comfort", color = NexusTextSecondary, fontSize = 12.sp)
                                }
                                Switch(
                                    checked = state.reducedMotion,
                                    onCheckedChange = { scope.launch { themeRepo.setReducedMotion(it) } },
                                    colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF071006), checkedTrackColor = NexusPrimary)
                                )
                            }
                        }
                    }
                    NexusSecondaryButton(
                        text = "Restore Default Theme",
                        onClick = { scope.launch { themeRepo.restoreDefault() } },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun ThemePresetPreviewCard(
    preset: NexusThemePalette,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(144.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(preset.card)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) preset.primaryAccent else preset.border,
                shape = RoundedCornerShape(16.dp)
            )
            .clickable(onClick = onClick)
    ) {
        NexusWaveMeshBackground(
            modifier = Modifier.fillMaxSize(),
            primaryWaveColor = preset.primaryAccent,
            secondaryWaveColor = preset.graphAccent
        )
        if (selected) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(preset.primaryAccent),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Outlined.Check, contentDescription = "Selected", tint = Color(0xFF071006), modifier = Modifier.size(14.dp))
            }
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(14.dp)
        ) {
            Text(
                text = preset.name,
                color = preset.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = preset.subtitle,
                color = preset.textSecondary,
                fontSize = 12.sp
            )
        }
    }
}
