package com.novapad.bthid.features.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novapad.bthid.ui.theme.*

/**
 * Renders the customizable navigation panel (Left Rail, Right Rail, Top Bar, Bottom Bar, Floating Pill)
 * using the single-source-of-truth [NavigationLayoutSettings] without duplicating destinations.
 */
@Composable
fun AdaptiveNavigationContainer(
    layoutSettings: NavigationLayoutSettings,
    isLandscape: Boolean,
    isHubRoute: Boolean,
    activePanel: NavPanelId?,
    isHomeActive: Boolean,
    showNavigation: Boolean = true,
    onSelectPanel: (NavPanelId) -> Unit,
    onHome: () -> Unit,
    portraitHubBottomBar: @Composable () -> Unit,
    content: @Composable (Modifier) -> Unit
) {
    if (!showNavigation) {
        content(Modifier.fillMaxSize())
        return
    }
    // In portrait, side rails adapt to bottom horizontal bar so controls never lose width.
    val effectivePlacement = if (!isLandscape && (layoutSettings.placement == NavigationPlacement.LEFT_RAIL || layoutSettings.placement == NavigationPlacement.RIGHT_RAIL)) {
        NavigationPlacement.BOTTOM
    } else {
        layoutSettings.placement
    }

    if (isLandscape) {
        when (effectivePlacement) {
            NavigationPlacement.LEFT_RAIL -> {
                Row(modifier = Modifier.fillMaxSize()) {
                    CustomNavRail(layoutSettings.order, activePanel, isHomeActive, onSelectPanel, onHome)
                    content(Modifier.weight(1f).fillMaxHeight())
                }
            }
            NavigationPlacement.RIGHT_RAIL -> {
                Row(modifier = Modifier.fillMaxSize()) {
                    content(Modifier.weight(1f).fillMaxHeight())
                    CustomNavRail(layoutSettings.order, activePanel, isHomeActive, onSelectPanel, onHome)
                }
            }
            NavigationPlacement.TOP -> {
                Column(modifier = Modifier.fillMaxSize()) {
                    CustomNavBar(layoutSettings.order, activePanel, isHomeActive, onSelectPanel, onHome)
                    content(Modifier.fillMaxWidth().weight(1f))
                }
            }
            NavigationPlacement.BOTTOM -> {
                Column(modifier = Modifier.fillMaxSize()) {
                    content(Modifier.fillMaxWidth().weight(1f))
                    CustomNavBar(layoutSettings.order, activePanel, isHomeActive, onSelectPanel, onHome)
                }
            }
            NavigationPlacement.FLOATING -> {
                Box(modifier = Modifier.fillMaxSize()) {
                    content(Modifier.fillMaxSize())
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 8.dp)
                    ) {
                        FloatingNavPill(layoutSettings.order, activePanel, isHomeActive, onSelectPanel, onHome)
                    }
                }
            }
        }
    } else {
        // Portrait
        when (effectivePlacement) {
            NavigationPlacement.TOP -> {
                Column(modifier = Modifier.fillMaxSize()) {
                    if (!isHubRoute) {
                        CustomNavBar(layoutSettings.order, activePanel, isHomeActive, onSelectPanel, onHome)
                    }
                    content(Modifier.fillMaxWidth().weight(1f))
                    if (isHubRoute) portraitHubBottomBar()
                }
            }
            NavigationPlacement.FLOATING -> {
                Column(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                        content(Modifier.fillMaxSize())
                        if (!isHubRoute) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 6.dp)
                            ) {
                                FloatingNavPill(layoutSettings.order, activePanel, isHomeActive, onSelectPanel, onHome)
                            }
                        }
                    }
                    if (isHubRoute) portraitHubBottomBar()
                }
            }
            else -> {
                Column(modifier = Modifier.fillMaxSize()) {
                    content(Modifier.fillMaxWidth().weight(1f))
                    if (isHubRoute) {
                        portraitHubBottomBar()
                    } else {
                        CustomNavBar(layoutSettings.order, activePanel, isHomeActive, onSelectPanel, onHome)
                    }
                }
            }
        }
    }
}

@Composable
private fun CustomNavRail(
    order: List<NavPanelId>,
    activePanel: NavPanelId?,
    isHomeActive: Boolean,
    onSelectPanel: (NavPanelId) -> Unit,
    onHome: () -> Unit
) {
    Column(
        modifier = Modifier
            .width(56.dp)
            .fillMaxHeight()
            .background(NexusSurface)
            .border(1.dp, NexusBorder)
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceEvenly
    ) {
        order.forEach { panel ->
            NavChipIcon(
                icon = navPanelIcon(panel),
                label = panel.title,
                selected = activePanel == panel,
                onClick = { onSelectPanel(panel) }
            )
        }
        NavChipIcon(
            icon = Icons.Outlined.GridView,
            label = "Home",
            selected = isHomeActive,
            onClick = onHome
        )
    }
}

@Composable
private fun CustomNavBar(
    order: List<NavPanelId>,
    activePanel: NavPanelId?,
    isHomeActive: Boolean,
    onSelectPanel: (NavPanelId) -> Unit,
    onHome: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(NexusSurface)
            .border(1.dp, NexusBorder)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        order.forEach { panel ->
            NavChipHorizontal(
                icon = navPanelIcon(panel),
                label = panel.shortTitle,
                selected = activePanel == panel,
                onClick = { onSelectPanel(panel) }
            )
        }
        NavChipHorizontal(
            icon = Icons.Outlined.GridView,
            label = "Home",
            selected = isHomeActive,
            onClick = onHome
        )
    }
}

@Composable
private fun FloatingNavPill(
    order: List<NavPanelId>,
    activePanel: NavPanelId?,
    isHomeActive: Boolean,
    onSelectPanel: (NavPanelId) -> Unit,
    onHome: () -> Unit
) {
    Row(
        modifier = Modifier
            .shadow(10.dp, RoundedCornerShape(22.dp))
            .clip(RoundedCornerShape(22.dp))
            .background(NexusSurface.copy(alpha = 0.94f))
            .border(1.dp, NexusPrimary.copy(alpha = 0.45f), RoundedCornerShape(22.dp))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        order.forEach { panel ->
            NavChipHorizontal(
                icon = navPanelIcon(panel),
                label = panel.shortTitle,
                selected = activePanel == panel,
                onClick = { onSelectPanel(panel) }
            )
        }
        NavChipHorizontal(
            icon = Icons.Outlined.GridView,
            label = "Home",
            selected = isHomeActive,
            onClick = onHome
        )
    }
}

@Composable
private fun NavChipIcon(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) NexusPrimary.copy(alpha = 0.22f) else Color.Transparent)
            .border(1.dp, if (selected) NexusPrimary else Color.Transparent, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = label, tint = if (selected) NexusPrimary else NexusTextSecondary, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun NavChipHorizontal(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) NexusPrimary.copy(alpha = 0.20f) else Color.Transparent)
            .border(1.dp, if (selected) NexusPrimary else Color.Transparent, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(icon, contentDescription = label, tint = if (selected) NexusPrimary else NexusTextSecondary, modifier = Modifier.size(16.dp))
        Text(label, color = if (selected) NexusPrimary else NexusTextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}
