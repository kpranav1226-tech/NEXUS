package com.novapad.bthid.features.protools

import android.content.res.Configuration
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novapad.bthid.ui.theme.*
import java.util.UUID
import kotlin.math.roundToInt

@Composable
fun LayoutStudioScreen(
    repo: ProToolsRepository,
    onBack: () -> Unit
) {
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    var activeDevice by remember { mutableStateOf(StudioDeviceType.GAMEPAD) }
    var workingItems by remember { mutableStateOf(repo.layoutControls.toList()) }
    val undoStack = remember { mutableStateListOf<List<LayoutControlItem>>() }
    val redoStack = remember { mutableStateListOf<List<LayoutControlItem>>() }

    var selectedId by remember { mutableStateOf<String?>(null) }
    var showGrid by remember { mutableStateOf(true) }
    var snapToGrid by remember { mutableStateOf(true) }
    var previewMode by remember { mutableStateOf(false) }
    var savedBanner by remember { mutableStateOf(false) }

    fun pushUndo(snapshot: List<LayoutControlItem>) {
        undoStack.add(snapshot)
        if (undoStack.size > 20) undoStack.removeAt(0)
        redoStack.clear()
    }

    fun updateItem(updated: LayoutControlItem, recordUndo: Boolean = true) {
        if (recordUndo) pushUndo(workingItems)
        workingItems = workingItems.map { if (it.id == updated.id) updated else it }
    }

    val deviceItems = workingItems.filter { it.deviceType == activeDevice }
    val selectedItem = deviceItems.firstOrNull { it.id == selectedId }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NexusBackground)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // ── Studio Header ─────────────────────────────────────────────────
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(onClick = onBack, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = NexusTextPrimary)
                }
                Text("Layout Studio", color = NexusTextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = {
                        if (undoStack.isNotEmpty()) {
                            redoStack.add(workingItems)
                            workingItems = undoStack.removeAt(undoStack.lastIndex)
                        }
                    },
                    enabled = undoStack.isNotEmpty(),
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.Undo, "Undo", tint = if (undoStack.isNotEmpty()) NexusPrimary else NexusTextSecondary)
                }
                IconButton(
                    onClick = {
                        if (redoStack.isNotEmpty()) {
                            undoStack.add(workingItems)
                            workingItems = redoStack.removeAt(redoStack.lastIndex)
                        }
                    },
                    enabled = redoStack.isNotEmpty(),
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.Redo, "Redo", tint = if (redoStack.isNotEmpty()) NexusPrimary else NexusTextSecondary)
                }
                IconButton(onClick = { previewMode = !previewMode }, modifier = Modifier.size(32.dp)) {
                    Icon(
                        if (previewMode) Icons.Outlined.Edit else Icons.Outlined.Visibility,
                        "Preview",
                        tint = if (previewMode) NexusPrimary else NexusTextSecondary
                    )
                }
                Button(
                    onClick = {
                        repo.saveLayouts(workingItems)
                        savedBanner = true
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NexusPrimary),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier.height(32.dp)
                ) {
                    Text("Save", color = NexusBackground, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        if (savedBanner) {
            Text(
                "Layout saved with normalized coordinates.",
                color = NexusPrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }

        // ── Device Tabs & Grid Controls ───────────────────────────────────
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(NexusSurface)
                    .border(1.dp, NexusBorder, RoundedCornerShape(10.dp))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                StudioDeviceType.entries.forEach { dev ->
                    val sel = activeDevice == dev
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (sel) NexusPrimary else Color.Transparent)
                            .clickable {
                                activeDevice = dev
                                selectedId = null
                            }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(dev.label, color = if (sel) NexusBackground else NexusTextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SmallChipToggle("Grid", showGrid) { showGrid = !showGrid }
                SmallChipToggle("Snap", snapToGrid) { snapToGrid = !snapToGrid }
                SmallChipToggle("Reset", false) {
                    pushUndo(workingItems)
                    val others = workingItems.filter { it.deviceType != activeDevice }
                    workingItems = others + repo.defaultLayoutFor(activeDevice)
                    selectedId = null
                }
            }
        }

        // ── Canvas + Properties Panel (Adaptive Portrait / Landscape) ─────
        if (isLandscape) {
            Row(modifier = Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StudioCanvas(
                    items = deviceItems,
                    selectedId = selectedId,
                    showGrid = showGrid,
                    snapToGrid = snapToGrid,
                    previewMode = previewMode,
                    onSelect = { selectedId = it },
                    onMove = { item, nx, ny -> updateItem(item.copy(normX = nx, normY = ny), recordUndo = false) },
                    modifier = Modifier.weight(0.65f).fillMaxHeight()
                )
                StudioPropertiesPanel(
                    selected = selectedItem,
                    onUpdate = { updateItem(it) },
                    onAdd = {
                        pushUndo(workingItems)
                        val newItem = LayoutControlItem(
                            id = "custom_${UUID.randomUUID().toString().take(6)}",
                            label = "Btn",
                            deviceType = activeDevice,
                            normX = 0.5f,
                            normY = 0.5f,
                            widthDp = 64f,
                            heightDp = 44f
                        )
                        workingItems = workingItems + newItem
                        selectedId = newItem.id
                    },
                    onDuplicate = { src ->
                        pushUndo(workingItems)
                        val copy = src.copy(
                            id = "dup_${UUID.randomUUID().toString().take(6)}",
                            normX = (src.normX + 0.08f).coerceAtMost(0.90f),
                            normY = (src.normY + 0.08f).coerceAtMost(0.90f)
                        )
                        workingItems = workingItems + copy
                        selectedId = copy.id
                    },
                    onDelete = { src ->
                        pushUndo(workingItems)
                        workingItems = workingItems.filterNot { it.id == src.id }
                        selectedId = null
                    },
                    modifier = Modifier.weight(0.35f).fillMaxHeight()
                )
            }
        } else {
            Column(modifier = Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StudioCanvas(
                    items = deviceItems,
                    selectedId = selectedId,
                    showGrid = showGrid,
                    snapToGrid = snapToGrid,
                    previewMode = previewMode,
                    onSelect = { selectedId = it },
                    onMove = { item, nx, ny -> updateItem(item.copy(normX = nx, normY = ny), recordUndo = false) },
                    modifier = Modifier.fillMaxWidth().weight(0.58f)
                )
                StudioPropertiesPanel(
                    selected = selectedItem,
                    onUpdate = { updateItem(it) },
                    onAdd = {
                        pushUndo(workingItems)
                        val newItem = LayoutControlItem(
                            id = "custom_${UUID.randomUUID().toString().take(6)}",
                            label = "Btn",
                            deviceType = activeDevice,
                            normX = 0.5f,
                            normY = 0.5f,
                            widthDp = 64f,
                            heightDp = 44f
                        )
                        workingItems = workingItems + newItem
                        selectedId = newItem.id
                    },
                    onDuplicate = { src ->
                        pushUndo(workingItems)
                        val copy = src.copy(
                            id = "dup_${UUID.randomUUID().toString().take(6)}",
                            normX = (src.normX + 0.08f).coerceAtMost(0.90f),
                            normY = (src.normY + 0.08f).coerceAtMost(0.90f)
                        )
                        workingItems = workingItems + copy
                        selectedId = copy.id
                    },
                    onDelete = { src ->
                        pushUndo(workingItems)
                        workingItems = workingItems.filterNot { it.id == src.id }
                        selectedId = null
                    },
                    modifier = Modifier.fillMaxWidth().weight(0.42f)
                )
            }
        }
    }
}

@Composable
private fun StudioCanvas(
    items: List<LayoutControlItem>,
    selectedId: String?,
    showGrid: Boolean,
    snapToGrid: Boolean,
    previewMode: Boolean,
    onSelect: (String) -> Unit,
    onMove: (LayoutControlItem, Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(NexusSurface)
            .border(1.dp, NexusBorder, RoundedCornerShape(16.dp))
    ) {
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }

        if (showGrid && !previewMode) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cols = 10
                val rows = 10
                for (i in 1 until cols) {
                    val x = size.width * (i / cols.toFloat())
                    drawLine(NexusBorder.copy(alpha = 0.45f), Offset(x, 0f), Offset(x, size.height), 1f)
                }
                for (j in 1 until rows) {
                    val y = size.height * (j / rows.toFloat())
                    drawLine(NexusBorder.copy(alpha = 0.45f), Offset(0f, y), Offset(size.width, y), 1f)
                }
            }
        }

        items.filter { it.visible }.forEach { item ->
            val isSelected = item.id == selectedId && !previewMode
            val boxW = (item.widthDp * item.scale).dp
            val boxH = (item.heightDp * item.scale).dp
            val boxWPx = with(density) { boxW.toPx() }
            val boxHPx = with(density) { boxH.toPx() }

            val offsetX = (item.normX * widthPx - boxWPx / 2f).roundToInt()
            val offsetY = (item.normY * heightPx - boxHPx / 2f).roundToInt()

            Box(
                modifier = Modifier
                    .offset { IntOffset(offsetX, offsetY) }
                    .size(boxW, boxH)
                    .alpha(item.opacity)
                    .clip(RoundedCornerShape(item.cornerRadiusDp.dp))
                    .background(if (isSelected) NexusPrimary.copy(alpha = 0.2f) else NexusCard)
                    .border(
                        if (isSelected) 2.dp else 1.dp,
                        if (isSelected) NexusPrimary else NexusBorder,
                        RoundedCornerShape(item.cornerRadiusDp.dp)
                    )
                    .clickable { onSelect(item.id) }
                    .pointerInput(item.id, item.locked, previewMode, snapToGrid, widthPx, heightPx) {
                        if (previewMode || item.locked) return@pointerInput
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            onSelect(item.id)
                            var nx = ((item.normX * widthPx + dragAmount.x) / widthPx).coerceIn(0.08f, 0.92f)
                            var ny = ((item.normY * heightPx + dragAmount.y) / heightPx).coerceIn(0.08f, 0.92f)
                            if (snapToGrid) {
                                nx = (nx * 20f).roundToInt() / 20f
                                ny = (ny * 20f).roundToInt() / 20f
                            }
                            onMove(item, nx, ny)
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                if (item.showLabel) {
                    Text(
                        text = if (item.locked) "🔒 ${item.label}" else item.label,
                        color = if (isSelected) NexusPrimary else NexusTextPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun StudioPropertiesPanel(
    selected: LayoutControlItem?,
    onUpdate: (LayoutControlItem) -> Unit,
    onAdd: () -> Unit,
    onDuplicate: (LayoutControlItem) -> Unit,
    onDelete: (LayoutControlItem) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(NexusCard)
            .border(1.dp, NexusBorder, RoundedCornerShape(16.dp))
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = selected?.let { "${it.label} (${String.format("%.2f", it.normX)}, ${String.format("%.2f", it.normY)})" }
                    ?: "Tap a control to edit",
                color = NexusPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
            SmallChipToggle("+ Add", false, onClick = onAdd)
        }

        if (selected != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SmallChipToggle(if (selected.locked) "Unlock" else "Lock", selected.locked) {
                    onUpdate(selected.copy(locked = !selected.locked))
                }
                SmallChipToggle("Duplicate", false) { onDuplicate(selected) }
                SmallChipToggle("Delete", false) { onDelete(selected) }
            }

            Text("Scale: ${String.format("%.2f", selected.scale)}x", color = NexusTextSecondary, fontSize = 11.sp)
            Slider(
                value = selected.scale,
                onValueChange = { onUpdate(selected.copy(scale = it)) },
                valueRange = 0.6f..1.6f,
                colors = SliderDefaults.colors(thumbColor = NexusPrimary, activeTrackColor = NexusPrimary)
            )

            Text("Opacity: ${(selected.opacity * 100).toInt()}%", color = NexusTextSecondary, fontSize = 11.sp)
            Slider(
                value = selected.opacity,
                onValueChange = { onUpdate(selected.copy(opacity = it)) },
                valueRange = 0.25f..1.0f,
                colors = SliderDefaults.colors(thumbColor = NexusPrimary, activeTrackColor = NexusPrimary)
            )
        }
    }
}

@Composable
private fun SmallChipToggle(label: String, active: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) NexusPrimary.copy(alpha = 0.2f) else NexusSurface)
            .border(1.dp, if (active) NexusPrimary else NexusBorder, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(label, color = if (active) NexusPrimary else NexusTextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}
