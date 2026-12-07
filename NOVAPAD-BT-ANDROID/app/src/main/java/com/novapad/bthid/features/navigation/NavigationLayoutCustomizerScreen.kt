package com.novapad.bthid.features.navigation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.novapad.bthid.ui.theme.*

@Composable
fun NavigationLayoutCustomizerScreen(
    repo: NavigationLayoutRepository,
    onBack: () -> Unit
) {
    val savedSettings by repo.settings.collectAsState()
    var draftOrder by remember(savedSettings) { mutableStateOf(savedSettings.order) }
    var draftPlacement by remember(savedSettings) { mutableStateOf(savedSettings.placement) }
    var editMode by remember { mutableStateOf(true) }
    var showPreview by remember { mutableStateOf(true) }
    var selectedIndex by remember { mutableIntStateOf(0) }

    var draggingIndex by remember { mutableStateOf<Int?>(null) }
    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    var itemWidthPx by remember { mutableFloatStateOf(160f) }

    val hasUnsavedChanges = draftOrder != savedSettings.order || draftPlacement != savedSettings.placement

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NexusBackground)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                IconButton(onClick = onBack, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = NexusTextPrimary)
                }
                Column {
                    Text("Navigation Layout", color = NexusTextPrimary, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    Text("Personalization · Reorder & Placement", color = NexusTextSecondary, fontSize = 11.sp)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                    selected = editMode,
                    onClick = { editMode = !editMode },
                    label = { Text(if (editMode) "Editing" else "Edit Layout", fontSize = 11.sp) }
                )
                FilterChip(
                    selected = showPreview,
                    onClick = { showPreview = !showPreview },
                    label = { Text("Preview", fontSize = 11.sp) }
                )
            }
        }

        Column(
            modifier = Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // ── Drag-and-Drop Horizontal Order Strip ──────────────────────
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(NexusCard)
                    .border(1.dp, NexusBorder, RoundedCornerShape(14.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("HORIZONTAL PANEL ORDER", color = NexusPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text(
                    if (editMode) "Long-press & drag a panel left/right, or use Move Left / Right below." else "Enable Edit Layout to reorder panels.",
                    color = NexusTextSecondary,
                    fontSize = 11.sp
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    draftOrder.forEachIndexed { idx, panel ->
                        val isDragging = draggingIndex == idx
                        val isSelected = selectedIndex == idx
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .zIndex(if (isDragging) 10f else 0f)
                                .onSizeChanged { if (it.width > 0) itemWidthPx = it.width.toFloat() }
                                .graphicsLayer {
                                    if (isDragging) {
                                        translationX = dragOffsetX
                                        scaleX = 1.06f
                                        scaleY = 1.06f
                                    }
                                }
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isDragging || isSelected) NexusPrimary.copy(alpha = 0.18f) else NexusSurface)
                                .border(
                                    width = if (isDragging || isSelected) 1.5.dp else 1.dp,
                                    color = if (isDragging || isSelected) NexusPrimary else NexusBorder,
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .clickable { selectedIndex = idx }
                                .pointerInput(editMode, draftOrder) {
                                    if (!editMode) return@pointerInput
                                    detectDragGesturesAfterLongPress(
                                        onDragStart = {
                                            draggingIndex = idx
                                            selectedIndex = idx
                                            dragOffsetX = 0f
                                        },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            val curIdx = draggingIndex ?: return@detectDragGesturesAfterLongPress
                                            dragOffsetX += dragAmount.x
                                            val threshold = itemWidthPx * 0.55f
                                            if (dragOffsetX > threshold && curIdx < draftOrder.lastIndex) {
                                                draftOrder = NavigationDragDropController.moveRightOrDown(draftOrder, curIdx)
                                                draggingIndex = curIdx + 1
                                                selectedIndex = curIdx + 1
                                                dragOffsetX -= itemWidthPx
                                            } else if (dragOffsetX < -threshold && curIdx > 0) {
                                                draftOrder = NavigationDragDropController.moveLeftOrUp(draftOrder, curIdx)
                                                draggingIndex = curIdx - 1
                                                selectedIndex = curIdx - 1
                                                dragOffsetX += itemWidthPx
                                            }
                                        },
                                        onDragEnd = {
                                            draggingIndex = null
                                            dragOffsetX = 0f
                                        },
                                        onDragCancel = {
                                            draggingIndex = null
                                            dragOffsetX = 0f
                                        }
                                    )
                                }
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(navPanelIcon(panel), null, tint = NexusPrimary, modifier = Modifier.size(18.dp))
                            Text(panel.shortTitle, color = NexusTextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                            if (editMode) {
                                Icon(Icons.Outlined.DragIndicator, null, tint = NexusTextSecondary, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }

                // Accessible Move Left / Right / Up / Down Buttons
                if (editMode && selectedIndex in draftOrder.indices) {
                    val selPanel = draftOrder[selectedIndex]
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Selected: ${selPanel.title}", color = NexusTextSecondary, fontSize = 11.sp, modifier = Modifier.weight(1f))
                        OutlinedButton(
                            onClick = {
                                draftOrder = NavigationDragDropController.moveLeftOrUp(draftOrder, selectedIndex)
                                selectedIndex = (selectedIndex - 1).coerceAtLeast(0)
                            },
                            enabled = selectedIndex > 0,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, null, modifier = Modifier.size(16.dp))
                            Text("Left / Up", fontSize = 11.sp)
                        }
                        OutlinedButton(
                            onClick = {
                                draftOrder = NavigationDragDropController.moveRightOrDown(draftOrder, selectedIndex)
                                selectedIndex = (selectedIndex + 1).coerceAtMost(draftOrder.lastIndex)
                            },
                            enabled = selectedIndex < draftOrder.lastIndex,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text("Right / Down", fontSize = 11.sp)
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            // ── Navigation Placement Options ──────────────────────────────
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(NexusCard)
                    .border(1.dp, NexusBorder, RoundedCornerShape(14.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("NAVIGATION PLACEMENT", color = NexusPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                NavigationPlacement.entries.chunked(3).forEach { row ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { place ->
                            val selected = draftPlacement == place
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) NexusPrimary.copy(alpha = 0.2f) else NexusSurface)
                                    .border(1.dp, if (selected) NexusPrimary else NexusBorder, RoundedCornerShape(10.dp))
                                    .clickable { draftPlacement = place }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = place.label,
                                    color = if (selected) NexusPrimary else NexusTextSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // ── Live Layout Preview ───────────────────────────────────────
            if (showPreview) {
                NavigationLayoutPreviewBox(draftOrder, draftPlacement)
            }
        }

        // ── Bottom Action Row: Reset / Cancel / Save Changes ──────────────
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = {
                    draftOrder = NavigationLayoutSettings.DEFAULT_ORDER
                    draftPlacement = NavigationPlacement.LEFT_RAIL
                },
                border = BorderStroke(1.dp, NexusBorder),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(0.9f)
            ) {
                Text("Reset", color = NexusWarning, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = {
                    draftOrder = savedSettings.order
                    draftPlacement = savedSettings.placement
                    onBack()
                },
                border = BorderStroke(1.dp, NexusBorder),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(0.9f)
            ) {
                Text("Cancel", color = NexusTextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Button(
                onClick = {
                    repo.saveLayout(NavigationLayoutSettings(draftOrder, draftPlacement))
                    onBack()
                },
                enabled = hasUnsavedChanges || true,
                colors = ButtonDefaults.buttonColors(containerColor = NexusPrimary),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1.3f)
            ) {
                Text("Save Changes", color = NexusBackground, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun NavigationLayoutPreviewBox(
    order: List<NavPanelId>,
    placement: NavigationPlacement
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(NexusSurface)
            .border(1.dp, NexusBorder, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("LIVE PREVIEW (${placement.label})", color = NexusTextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(NexusBackground)
                .border(1.dp, NexusBorder, RoundedCornerShape(12.dp))
                .padding(6.dp)
        ) {
            when (placement) {
                NavigationPlacement.LEFT_RAIL -> Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PreviewRail(order)
                    PreviewWorkspace(Modifier.weight(1f).fillMaxHeight())
                }
                NavigationPlacement.RIGHT_RAIL -> Row(modifier = Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PreviewWorkspace(Modifier.weight(1f).fillMaxHeight())
                    PreviewRail(order)
                }
                NavigationPlacement.TOP -> Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    PreviewBar(order)
                    PreviewWorkspace(Modifier.fillMaxWidth().weight(1f))
                }
                NavigationPlacement.BOTTOM -> Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    PreviewWorkspace(Modifier.fillMaxWidth().weight(1f))
                    PreviewBar(order)
                }
                NavigationPlacement.FLOATING -> Box(modifier = Modifier.fillMaxSize()) {
                    PreviewWorkspace(Modifier.fillMaxSize())
                    Box(modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp)) {
                        PreviewBar(order)
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewRail(order: List<NavPanelId>) {
    Column(
        modifier = Modifier
            .width(34.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(8.dp))
            .background(NexusCard)
            .border(1.dp, NexusPrimary.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceEvenly
    ) {
        order.forEach { panel ->
            Icon(navPanelIcon(panel), null, tint = NexusPrimary, modifier = Modifier.size(14.dp))
        }
    }
}

@Composable
private fun PreviewBar(order: List<NavPanelId>) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(28.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(NexusCard)
            .border(1.dp, NexusPrimary.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        order.forEach { panel ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Icon(navPanelIcon(panel), null, tint = NexusPrimary, modifier = Modifier.size(12.dp))
                Text(panel.shortTitle, color = NexusTextPrimary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun PreviewWorkspace(modifier: Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(NexusSurface.copy(alpha = 0.5f)),
        contentAlignment = Alignment.Center
    ) {
        Text("Control Workspace", color = NexusTextSecondary, fontSize = 10.sp)
    }
}

fun navPanelIcon(panel: NavPanelId): ImageVector = when (panel) {
    NavPanelId.MOUSE -> Icons.Outlined.Mouse
    NavPanelId.KEYBOARD -> Icons.Outlined.Keyboard
    NavPanelId.AIR_MOUSE -> Icons.Outlined.ScreenRotation
    NavPanelId.GAMEPAD -> Icons.Outlined.SportsEsports
}
