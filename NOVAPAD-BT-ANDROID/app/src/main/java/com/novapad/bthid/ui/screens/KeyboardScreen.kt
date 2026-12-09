package com.novapad.bthid.ui.screens

import android.content.res.Configuration
import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.outlined.ClearAll
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.SelectAll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalTextInputService
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novapad.bthid.audio.MechanicalSoundPlayer
import com.novapad.bthid.bluetooth.BluetoothHidController
import com.novapad.bthid.bluetooth.HidKeycodes
import com.novapad.bthid.features.keyboard.editing.KeyboardTextBuffer
import com.novapad.bthid.features.keyboard.editing.SpacebarCursorController
import com.novapad.bthid.features.protools.MacroEngine
import com.novapad.bthid.features.protools.ProToolsRepository
import com.novapad.bthid.model.NexusSettings
import com.novapad.bthid.ui.components.LaptopKeyRole
import com.novapad.bthid.ui.components.LaptopKeyboardColors
import com.novapad.bthid.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class KeyboardModeTab(val label: String) {
    STANDARD("Standard"),
    GAMING("Gaming"),
    FUNCTION("Function"),
    NUMPAD("Numpad"),
    CUSTOM("Custom")
}

private data class NexusKeySpec(
    val label: String,
    val shiftLabel: String? = null,
    val code: Byte,
    val weight: Float = 1f,
    val role: LaptopKeyRole = LaptopKeyRole.NORMAL,
    val isWideThock: Boolean = false
)

@Composable
fun KeyboardScreen(
    hidController: BluetoothHidController,
    soundPlayer: MechanicalSoundPlayer,
    settings: NexusSettings,
    proToolsRepo: ProToolsRepository,
    macroEngine: MacroEngine,
    onOpenLayoutStudio: () -> Unit,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    var activeTab by remember { mutableStateOf(KeyboardModeTab.STANDARD) }
    var soundEnabled by remember { mutableStateOf(settings.mechSoundEnabled) }
    var fnActive by remember { mutableStateOf(false) }
    var capsActive by remember { mutableStateOf(false) }
    var shiftHeld by remember { mutableStateOf(false) }
    var ctrlHeld by remember { mutableStateOf(false) }
    var altHeld by remember { mutableStateOf(false) }
    var winHeld by remember { mutableStateOf(false) }

    val textBuffer = remember { KeyboardTextBuffer() }
    var textFieldValue by remember { mutableStateOf(textBuffer.value) }
    var composeMode by remember { mutableStateOf(settings.composeAndSendMode) }

    val shiftVisual = shiftHeld || capsActive

    fun syncBuffer() {
        textFieldValue = textBuffer.value
    }

    fun handleKey(code: Byte, pressed: Boolean) {
        if (!composeMode) {
            hidController.setKey(code, pressed)
        }
        if (pressed) {
            textBuffer.applyHidKeyDown(
                keyCode = code,
                shiftHeld = shiftHeld,
                capsActive = capsActive,
                ctrlHeld = ctrlHeld,
                altHeld = altHeld,
                winHeld = winHeld
            )
            syncBuffer()
        }
    }

    fun handleSpacebarCursorStep(steps: Int) {
        if (steps == 0) return
        val dir = if (steps < 0) -1 else 1
        val count = kotlin.math.abs(steps)
        repeat(count) {
            textBuffer.moveCursorHorizontal(dir, extendSelection = false)
            if (!composeMode) {
                hidController.sendKeyTap(if (dir < 0) HidKeycodes.KEY_LEFT else HidKeycodes.KEY_RIGHT)
            }
        }
        syncBuffer()
    }

    // Safety: release any held keys on mode switch, rotation, or when leaving keyboard screen
    DisposableEffect(activeTab, isLandscape) {
        onDispose {
            shiftHeld = false
            ctrlHeld = false
            altHeld = false
            winHeld = false
            hidController.releaseAllKeys()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(LaptopKeyboardColors.FrameBackground)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // ── Top Bar: 5 Mode Pills (Standard / Gaming / Function / Numpad / Custom) + Toolbar ──
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (!isLandscape) {
                    IconButton(onClick = onBack, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = NexusTextPrimary)
                    }
                }
                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .clip(RoundedCornerShape(10.dp))
                        .background(NexusSurface)
                        .border(1.dp, NexusBorder, RoundedCornerShape(10.dp))
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    KeyboardModeTab.entries.forEach { tab ->
                        val selected = activeTab == tab
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .background(if (selected) NexusPrimary else Color.Transparent)
                                .clickable { activeTab = tab }
                                .padding(horizontal = if (isLandscape) 10.dp else 7.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = tab.label,
                                color = if (selected) NexusBackground else NexusTextSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // Toolbar icons: Compose/Live pill, Paste, Select All, Undo, Redo, Mech SFX
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (composeMode) NexusWarning.copy(alpha = 0.22f) else NexusPrimary.copy(alpha = 0.16f))
                        .border(1.dp, if (composeMode) NexusWarning else NexusPrimary, RoundedCornerShape(7.dp))
                        .clickable {
                            composeMode = !composeMode
                            settings.composeAndSendMode = composeMode
                            settings.save()
                        }
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = if (composeMode) "Compose" else "Live",
                        color = if (composeMode) NexusWarning else NexusPrimary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                IconButton(
                    onClick = {
                        val txt = clipboard.getText()?.text
                        if (!txt.isNullOrEmpty()) {
                            textBuffer.insertText(txt)
                            syncBuffer()
                            if (!composeMode) {
                                scope.launch { hidController.typeText(txt) }
                            }
                        }
                    },
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(Icons.Outlined.ContentPaste, "Paste", tint = NexusTextSecondary, modifier = Modifier.size(16.dp))
                }
                IconButton(
                    onClick = {
                        textBuffer.selectAll()
                        syncBuffer()
                        if (!composeMode) {
                            hidController.sendKeyTap(HidKeycodes.KEY_A, HidKeycodes.MOD_LEFT_CTRL)
                        }
                    },
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(Icons.Outlined.SelectAll, "Select All", tint = NexusTextSecondary, modifier = Modifier.size(16.dp))
                }
                IconButton(
                    onClick = {
                        if (textBuffer.undo()) syncBuffer()
                        if (!composeMode) {
                            hidController.sendKeyTap(HidKeycodes.KEY_Z, HidKeycodes.MOD_LEFT_CTRL)
                        }
                    },
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.Undo, "Undo", tint = NexusTextSecondary, modifier = Modifier.size(16.dp))
                }
                IconButton(
                    onClick = {
                        if (textBuffer.redo()) syncBuffer()
                        if (!composeMode) {
                            hidController.sendKeyTap(HidKeycodes.KEY_Y, HidKeycodes.MOD_LEFT_CTRL)
                        }
                    },
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.Redo, "Redo", tint = NexusTextSecondary, modifier = Modifier.size(16.dp))
                }
                IconButton(
                    onClick = {
                        soundEnabled = !soundEnabled
                        settings.mechSoundEnabled = soundEnabled
                        settings.save()
                        soundPlayer.enabled = soundEnabled
                    },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = if (soundEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                        contentDescription = "Mechanical Sound",
                        tint = if (soundEnabled) NexusPrimary else NexusTextSecondary,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }

        // ── Persistent Interactive Smart Text Preview (Always visible above keyboard) ──
        InteractiveSmartTextPreview(
            value = textFieldValue,
            canUndo = textBuffer.canUndo,
            canRedo = textBuffer.canRedo,
            composeMode = composeMode,
            isLandscape = isLandscape,
            onValueChange = { nextVal ->
                textBuffer.onValueChange(nextVal)
                syncBuffer()
            },
            onCut = {
                val cut = textBuffer.cutSelection()
                if (cut.isNotEmpty()) {
                    clipboard.setText(AnnotatedString(cut))
                    syncBuffer()
                    if (!composeMode) hidController.sendKeyTap(HidKeycodes.KEY_X, HidKeycodes.MOD_LEFT_CTRL)
                }
            },
            onCopy = {
                val sel = textBuffer.selectedText()
                if (sel.isNotEmpty()) {
                    clipboard.setText(AnnotatedString(sel))
                }
            },
            onPaste = {
                val txt = clipboard.getText()?.text
                if (!txt.isNullOrEmpty()) {
                    textBuffer.insertText(txt)
                    syncBuffer()
                    if (!composeMode) scope.launch { hidController.typeText(txt) }
                }
            },
            onSelectAll = {
                textBuffer.selectAll()
                syncBuffer()
                if (!composeMode) hidController.sendKeyTap(HidKeycodes.KEY_A, HidKeycodes.MOD_LEFT_CTRL)
            },
            onUndo = {
                if (textBuffer.undo()) syncBuffer()
                if (!composeMode) hidController.sendKeyTap(HidKeycodes.KEY_Z, HidKeycodes.MOD_LEFT_CTRL)
            },
            onRedo = {
                if (textBuffer.redo()) syncBuffer()
                if (!composeMode) hidController.sendKeyTap(HidKeycodes.KEY_Y, HidKeycodes.MOD_LEFT_CTRL)
            },
            onClear = {
                textBuffer.clear()
                syncBuffer()
            },
            onSendComposed = {
                val payload = textBuffer.value.text
                if (payload.isNotEmpty()) {
                    scope.launch { hidController.typeText(payload) }
                }
            }
        )

        if (!isLandscape) {
            Spacer(modifier = Modifier.weight(1f))
        }

        // ── Active Keyboard Mode Body (Adaptive Portrait vs Landscape) ──
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (!isLandscape) {
                        Modifier.wrapContentHeight()
                    } else {
                        Modifier.weight(1f)
                    }
                )
                .clip(RoundedCornerShape(10.dp))
                .background(LaptopKeyboardColors.KeyboardFrame)
                .border(1.dp, LaptopKeyboardColors.FrameBorder, RoundedCornerShape(10.dp))
                .padding(5.dp)
        ) {
            val useCompactPortrait = !isLandscape && maxWidth < 600.dp
            when (activeTab) {
                KeyboardModeTab.STANDARD -> if (useCompactPortrait) {
                    PortraitQwertyBody(
                        onKeyEvent = ::handleKey,
                        onSymbolTap = { code, needsShift ->
                            if (!composeMode) {
                                hidController.sendKeyTap(
                                    code,
                                    if (needsShift) HidKeycodes.MOD_LEFT_SHIFT else HidKeycodes.MOD_NONE
                                )
                            }
                            textBuffer.applyHidKeyDown(
                                keyCode = code,
                                shiftHeld = needsShift || shiftHeld,
                                capsActive = false,
                                ctrlHeld = false,
                                altHeld = false,
                                winHeld = false
                            )
                            syncBuffer()
                        },
                        soundPlayer = soundPlayer,
                        hapticEnabled = settings.hapticEnabled,
                        spacebarCursorEnabled = settings.spacebarCursorEnabled,
                        onSpacebarCursorStep = ::handleSpacebarCursorStep,
                        fnActive = fnActive,
                        onToggleFn = { fnActive = !fnActive },
                        shiftVisual = shiftVisual,
                        onShiftChanged = { pressed ->
                            shiftHeld = pressed
                            hidController.setModifier(HidKeycodes.MOD_LEFT_SHIFT, pressed)
                        },
                        onCtrlChanged = { pressed ->
                            ctrlHeld = pressed
                            hidController.setModifier(HidKeycodes.MOD_LEFT_CTRL, pressed)
                        },
                        onWinChanged = { pressed ->
                            winHeld = pressed
                            hidController.setModifier(HidKeycodes.MOD_LEFT_GUI, pressed)
                        },
                        onAltChanged = { pressed ->
                            altHeld = pressed
                            hidController.setModifier(HidKeycodes.MOD_LEFT_ALT, pressed)
                        }
                    )
                } else {
                    StandardQwertyBody(
                        onKeyEvent = ::handleKey,
                        soundPlayer = soundPlayer,
                        hapticEnabled = settings.hapticEnabled,
                        spacebarCursorEnabled = settings.spacebarCursorEnabled,
                        onSpacebarCursorStep = ::handleSpacebarCursorStep,
                        fnActive = fnActive,
                        onToggleFn = { fnActive = !fnActive },
                        capsActive = capsActive,
                        onToggleCaps = {
                            capsActive = !capsActive
                            hidController.sendKeyTap(HidKeycodes.KEY_CAPS_LOCK)
                        },
                        shiftHeld = shiftHeld,
                        shiftVisual = shiftVisual,
                        onShiftChanged = { pressed ->
                            shiftHeld = pressed
                            hidController.setModifier(HidKeycodes.MOD_LEFT_SHIFT, pressed)
                        },
                        onCtrlChanged = { pressed ->
                            ctrlHeld = pressed
                            hidController.setModifier(HidKeycodes.MOD_LEFT_CTRL, pressed)
                        },
                        onWinChanged = { pressed ->
                            winHeld = pressed
                            hidController.setModifier(HidKeycodes.MOD_LEFT_GUI, pressed)
                        },
                        onAltChanged = { pressed ->
                            altHeld = pressed
                            hidController.setModifier(HidKeycodes.MOD_LEFT_ALT, pressed)
                        }
                    )
                }
                KeyboardModeTab.GAMING -> GamingKeyboardBody(
                    hidController = hidController,
                    soundPlayer = soundPlayer,
                    proToolsRepo = proToolsRepo,
                    macroEngine = macroEngine,
                    globalHapticEnabled = settings.hapticEnabled,
                    onOpenLayoutStudio = onOpenLayoutStudio
                )
                KeyboardModeTab.FUNCTION -> FunctionKeyboardBody(
                    onKeyEvent = ::handleKey,
                    soundPlayer = soundPlayer,
                    hapticEnabled = settings.hapticEnabled
                )
                KeyboardModeTab.NUMPAD -> NumpadBody(
                    onKeyEvent = ::handleKey,
                    soundPlayer = soundPlayer,
                    hapticEnabled = settings.hapticEnabled
                )
                KeyboardModeTab.CUSTOM -> CustomKeyboardBody(
                    hidController = hidController,
                    soundPlayer = soundPlayer,
                    proToolsRepo = proToolsRepo,
                    macroEngine = macroEngine,
                    hapticEnabled = settings.hapticEnabled,
                    onOpenLayoutStudio = onOpenLayoutStudio
                )
            }
        }
    }
}

@Suppress("DEPRECATION")
@Composable
private fun InteractiveSmartTextPreview(
    value: TextFieldValue,
    canUndo: Boolean,
    canRedo: Boolean,
    composeMode: Boolean,
    isLandscape: Boolean,
    onValueChange: (TextFieldValue) -> Unit,
    onCut: () -> Unit,
    onCopy: () -> Unit,
    onPaste: () -> Unit,
    onSelectAll: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onClear: () -> Unit,
    onSendComposed: () -> Unit
) {
    val hasSelection = !value.selection.collapsed
    val scrollState = rememberScrollState()
    val customSelectionColors = remember {
        TextSelectionColors(
            handleColor = NexusPrimary,
            backgroundColor = NexusPrimary.copy(alpha = 0.28f)
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(NexusSurface)
            .border(1.dp, if (hasSelection) NexusPrimary.copy(alpha = 0.7f) else NexusBorder, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // Contextual Editing Toolbar + Status
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (hasSelection) {
                    "SELECTED ${value.selection.length} CHARS"
                } else {
                    "${if (composeMode) "COMPOSE" else "LIVE"} · ${value.text.length}c · pos ${value.selection.start}"
                },
                color = if (hasSelection) NexusPrimary else NexusTextSecondary,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                if (hasSelection) {
                    IconButton(onClick = onCut, modifier = Modifier.size(24.dp)) {
                        Icon(Icons.Outlined.ContentCut, "Cut", tint = NexusPrimary, modifier = Modifier.size(14.dp))
                    }
                    IconButton(onClick = onCopy, modifier = Modifier.size(24.dp)) {
                        Icon(Icons.Outlined.ContentCopy, "Copy", tint = NexusPrimary, modifier = Modifier.size(14.dp))
                    }
                }
                IconButton(onClick = onPaste, modifier = Modifier.size(24.dp)) {
                    Icon(Icons.Outlined.ContentPaste, "Paste", tint = NexusTextSecondary, modifier = Modifier.size(14.dp))
                }
                IconButton(onClick = onSelectAll, enabled = value.text.isNotEmpty(), modifier = Modifier.size(24.dp)) {
                    Icon(Icons.Outlined.SelectAll, "Select All", tint = if (value.text.isNotEmpty()) NexusTextSecondary else NexusTextSecondary.copy(alpha = 0.35f), modifier = Modifier.size(14.dp))
                }
                IconButton(onClick = onUndo, enabled = canUndo, modifier = Modifier.size(24.dp)) {
                    Icon(Icons.AutoMirrored.Filled.Undo, "Undo", tint = if (canUndo) NexusPrimary else NexusTextSecondary.copy(alpha = 0.35f), modifier = Modifier.size(14.dp))
                }
                IconButton(onClick = onRedo, enabled = canRedo, modifier = Modifier.size(24.dp)) {
                    Icon(Icons.AutoMirrored.Filled.Redo, "Redo", tint = if (canRedo) NexusPrimary else NexusTextSecondary.copy(alpha = 0.35f), modifier = Modifier.size(14.dp))
                }
                IconButton(onClick = onClear, enabled = value.text.isNotEmpty(), modifier = Modifier.size(24.dp)) {
                    Icon(Icons.Outlined.ClearAll, "Clear", tint = if (value.text.isNotEmpty()) NexusWarning else NexusTextSecondary.copy(alpha = 0.35f), modifier = Modifier.size(14.dp))
                }
                if (composeMode) {
                    IconButton(onClick = onSendComposed, enabled = value.text.isNotEmpty(), modifier = Modifier.size(26.dp)) {
                        Icon(Icons.AutoMirrored.Filled.Send, "Send Text", tint = if (value.text.isNotEmpty()) NexusPrimary else NexusTextSecondary.copy(alpha = 0.35f), modifier = Modifier.size(15.dp))
                    }
                }
            }
        }

        // Interactive BasicTextField with suppressed system soft keyboard
        CompositionLocalProvider(
            LocalTextInputService provides null,
            LocalTextSelectionColors provides customSelectionColors
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = if (isLandscape) 26.dp else 38.dp, max = if (isLandscape) 42.dp else 88.dp)
                    .verticalScroll(scrollState)
            ) {
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    textStyle = TextStyle(
                        color = NexusTextPrimary,
                        fontSize = if (isLandscape) 12.sp else 13.sp,
                        lineHeight = 18.sp,
                        fontFamily = FontFamily.Monospace
                    ),
                    cursorBrush = SolidColor(NexusPrimary),
                    modifier = Modifier.fillMaxWidth(),
                    decorationBox = { innerTextField ->
                        if (value.text.isEmpty()) {
                            Text(
                                text = "Tap to place cursor · Type or paste here",
                                color = NexusTextSecondary.copy(alpha = 0.55f),
                                fontSize = if (isLandscape) 11.sp else 12.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                        innerTextField()
                    }
                )
            }
        }
    }
}

private data class PortraitSymKey(
    val label: String,
    val code: Byte,
    val needsShift: Boolean = false
)

/**
 * Dedicated smartphone Portrait QWERTY layout preserving the physical NEXUS laptop keycap colors.
 * Includes a compact accessory modifier/navigation strip, expandable Fn row, and ?123 symbol toggle.
 */
@Composable
private fun PortraitQwertyBody(
    onKeyEvent: (Byte, Boolean) -> Unit,
    onSymbolTap: (Byte, Boolean) -> Unit,
    soundPlayer: MechanicalSoundPlayer,
    hapticEnabled: Boolean,
    spacebarCursorEnabled: Boolean,
    onSpacebarCursorStep: (Int) -> Unit,
    fnActive: Boolean,
    onToggleFn: () -> Unit,
    shiftVisual: Boolean,
    onShiftChanged: (Boolean) -> Unit,
    onCtrlChanged: (Boolean) -> Unit,
    onWinChanged: (Boolean) -> Unit,
    onAltChanged: (Boolean) -> Unit
) {
    var symbolsMode by remember { mutableStateOf(false) }

    val accessoryKeys = remember {
        listOf(
            NexusKeySpec("Esc", null, HidKeycodes.KEY_ESC, 1f, LaptopKeyRole.ACCENT),
            NexusKeySpec("Tab", null, HidKeycodes.KEY_TAB, 1f, LaptopKeyRole.MODIFIER),
            NexusKeySpec("Del", null, HidKeycodes.KEY_DELETE, 1f, LaptopKeyRole.MODIFIER),
            NexusKeySpec("◀", null, HidKeycodes.KEY_LEFT, 1f, LaptopKeyRole.ACCENT),
            NexusKeySpec("▲", null, HidKeycodes.KEY_UP, 1f, LaptopKeyRole.ACCENT),
            NexusKeySpec("▼", null, HidKeycodes.KEY_DOWN, 1f, LaptopKeyRole.ACCENT),
            NexusKeySpec("▶", null, HidKeycodes.KEY_RIGHT, 1f, LaptopKeyRole.ACCENT)
        )
    }

    val fnRowKeys = remember {
        listOf(
            NexusKeySpec("F1", null, HidKeycodes.KEY_F1),
            NexusKeySpec("F2", null, HidKeycodes.KEY_F2),
            NexusKeySpec("F3", null, HidKeycodes.KEY_F3),
            NexusKeySpec("F4", null, HidKeycodes.KEY_F4),
            NexusKeySpec("F5", null, HidKeycodes.KEY_F5),
            NexusKeySpec("F6", null, HidKeycodes.KEY_F6),
            NexusKeySpec("F7", null, HidKeycodes.KEY_F7),
            NexusKeySpec("F8", null, HidKeycodes.KEY_F8),
            NexusKeySpec("F9", null, HidKeycodes.KEY_F9),
            NexusKeySpec("F10", null, HidKeycodes.KEY_F10),
            NexusKeySpec("F11", null, HidKeycodes.KEY_F11),
            NexusKeySpec("F12", null, HidKeycodes.KEY_F12)
        )
    }

    val qwertyRow1 = remember {
        listOf(
            NexusKeySpec("q", "1", HidKeycodes.KEY_Q),
            NexusKeySpec("w", "2", HidKeycodes.KEY_W),
            NexusKeySpec("e", "3", HidKeycodes.KEY_E),
            NexusKeySpec("r", "4", HidKeycodes.KEY_R),
            NexusKeySpec("t", "5", HidKeycodes.KEY_T),
            NexusKeySpec("y", "6", HidKeycodes.KEY_Y),
            NexusKeySpec("u", "7", HidKeycodes.KEY_U),
            NexusKeySpec("i", "8", HidKeycodes.KEY_I),
            NexusKeySpec("o", "9", HidKeycodes.KEY_O),
            NexusKeySpec("p", "0", HidKeycodes.KEY_P)
        )
    }

    val qwertyRow2 = remember {
        listOf(
            NexusKeySpec("a", null, HidKeycodes.KEY_A),
            NexusKeySpec("s", null, HidKeycodes.KEY_S),
            NexusKeySpec("d", null, HidKeycodes.KEY_D),
            NexusKeySpec("f", null, HidKeycodes.KEY_F),
            NexusKeySpec("g", null, HidKeycodes.KEY_G),
            NexusKeySpec("h", null, HidKeycodes.KEY_H),
            NexusKeySpec("j", null, HidKeycodes.KEY_J),
            NexusKeySpec("k", null, HidKeycodes.KEY_K),
            NexusKeySpec("l", null, HidKeycodes.KEY_L)
        )
    }

    val qwertyRow3 = remember {
        listOf(
            NexusKeySpec("z", null, HidKeycodes.KEY_Z),
            NexusKeySpec("x", null, HidKeycodes.KEY_X),
            NexusKeySpec("c", null, HidKeycodes.KEY_C),
            NexusKeySpec("v", null, HidKeycodes.KEY_V),
            NexusKeySpec("b", null, HidKeycodes.KEY_B),
            NexusKeySpec("n", null, HidKeycodes.KEY_N),
            NexusKeySpec("m", null, HidKeycodes.KEY_M)
        )
    }

    val symRow1 = remember {
        listOf(
            PortraitSymKey("1", HidKeycodes.KEY_1),
            PortraitSymKey("2", HidKeycodes.KEY_2),
            PortraitSymKey("3", HidKeycodes.KEY_3),
            PortraitSymKey("4", HidKeycodes.KEY_4),
            PortraitSymKey("5", HidKeycodes.KEY_5),
            PortraitSymKey("6", HidKeycodes.KEY_6),
            PortraitSymKey("7", HidKeycodes.KEY_7),
            PortraitSymKey("8", HidKeycodes.KEY_8),
            PortraitSymKey("9", HidKeycodes.KEY_9),
            PortraitSymKey("0", HidKeycodes.KEY_0)
        )
    }

    val symRow2 = remember {
        listOf(
            PortraitSymKey("-", HidKeycodes.KEY_MINUS),
            PortraitSymKey("/", HidKeycodes.KEY_SLASH),
            PortraitSymKey(":", HidKeycodes.KEY_SEMICOLON, true),
            PortraitSymKey(";", HidKeycodes.KEY_SEMICOLON),
            PortraitSymKey("(", HidKeycodes.KEY_9, true),
            PortraitSymKey(")", HidKeycodes.KEY_0, true),
            PortraitSymKey("$", HidKeycodes.KEY_4, true),
            PortraitSymKey("&", HidKeycodes.KEY_7, true),
            PortraitSymKey("@", HidKeycodes.KEY_2, true),
            PortraitSymKey("\"", HidKeycodes.KEY_APOSTROPHE, true)
        )
    }

    val symRow3 = remember {
        listOf(
            PortraitSymKey("#", HidKeycodes.KEY_3, true),
            PortraitSymKey("%", HidKeycodes.KEY_5, true),
            PortraitSymKey("*", HidKeycodes.KEY_8, true),
            PortraitSymKey("+", HidKeycodes.KEY_EQUAL, true),
            PortraitSymKey("=", HidKeycodes.KEY_EQUAL),
            PortraitSymKey("!", HidKeycodes.KEY_1, true),
            PortraitSymKey("?", HidKeycodes.KEY_SLASH, true)
        )
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        // Compact modifier & navigation accessory strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            NexusMechKey("Ctrl", LaptopKeyRole.MODIFIER, soundPlayer, hapticEnabled, Modifier.weight(1f).fillMaxHeight()) {
                onCtrlChanged(it)
            }
            NexusMechKey("Alt", LaptopKeyRole.MODIFIER, soundPlayer, hapticEnabled, Modifier.weight(1f).fillMaxHeight()) {
                onAltChanged(it)
            }
            NexusMechKey("Win", LaptopKeyRole.MODIFIER, soundPlayer, hapticEnabled, Modifier.weight(1f).fillMaxHeight()) {
                onWinChanged(it)
            }
            accessoryKeys.forEach { k ->
                NexusMechKey(
                    label = k.label,
                    role = k.role,
                    soundPlayer = soundPlayer,
                    hapticEnabled = hapticEnabled,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                ) { pressed -> onKeyEvent(k.code, pressed) }
            }
        }

        // Expandable Fn row (F1-F12) when Fn is active
        if (fnActive) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                fnRowKeys.forEach { k ->
                    NexusMechKey(
                        label = k.label,
                        role = LaptopKeyRole.MODIFIER,
                        soundPlayer = soundPlayer,
                        hapticEnabled = hapticEnabled,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        fontSizeSp = 9
                    ) { pressed -> onKeyEvent(k.code, pressed) }
                }
            }
        }

        if (!symbolsMode) {
            // Row 1: Q W E R T Y U I O P
            Row(modifier = Modifier.fillMaxWidth().height(50.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                qwertyRow1.forEach { k ->
                    val label = if (shiftVisual) k.label.uppercase() else k.label
                    NexusMechKey(
                        label = label,
                        role = LaptopKeyRole.NORMAL,
                        soundPlayer = soundPlayer,
                        hapticEnabled = hapticEnabled,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        fontSizeSp = 15
                    ) { pressed -> onKeyEvent(k.code, pressed) }
                }
            }

            // Row 2: A S D F G H J K L (centered smartphone ergonomics)
            Row(modifier = Modifier.fillMaxWidth().height(50.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Spacer(modifier = Modifier.weight(0.45f))
                qwertyRow2.forEach { k ->
                    val label = if (shiftVisual) k.label.uppercase() else k.label
                    NexusMechKey(
                        label = label,
                        role = LaptopKeyRole.NORMAL,
                        soundPlayer = soundPlayer,
                        hapticEnabled = hapticEnabled,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        fontSizeSp = 15
                    ) { pressed -> onKeyEvent(k.code, pressed) }
                }
                Spacer(modifier = Modifier.weight(0.45f))
            }

            // Row 3: Shift + Z X C V B N M + Backspace
            Row(modifier = Modifier.fillMaxWidth().height(50.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                NexusMechKey(
                    label = "⇧",
                    role = LaptopKeyRole.MODIFIER,
                    soundPlayer = soundPlayer,
                    hapticEnabled = hapticEnabled,
                    modifier = Modifier.weight(1.45f).fillMaxHeight(),
                    fontSizeSp = 15
                ) { onShiftChanged(it) }
                qwertyRow3.forEach { k ->
                    val label = if (shiftVisual) k.label.uppercase() else k.label
                    NexusMechKey(
                        label = label,
                        role = LaptopKeyRole.NORMAL,
                        soundPlayer = soundPlayer,
                        hapticEnabled = hapticEnabled,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        fontSizeSp = 15
                    ) { pressed -> onKeyEvent(k.code, pressed) }
                }
                NexusMechKey(
                    label = "⌫",
                    role = LaptopKeyRole.MODIFIER,
                    soundPlayer = soundPlayer,
                    hapticEnabled = hapticEnabled,
                    modifier = Modifier.weight(1.45f).fillMaxHeight(),
                    fontSizeSp = 15
                ) { pressed -> onKeyEvent(HidKeycodes.KEY_BACKSPACE, pressed) }
            }
        } else {
            // ?123 Row 1: 1..0
            Row(modifier = Modifier.fillMaxWidth().height(50.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                symRow1.forEach { s ->
                    NexusMechKey(
                        label = s.label,
                        role = LaptopKeyRole.NORMAL,
                        soundPlayer = soundPlayer,
                        hapticEnabled = hapticEnabled,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        fontSizeSp = 15
                    ) { pressed -> if (pressed) onSymbolTap(s.code, s.needsShift) }
                }
            }

            // ?123 Row 2: - / : ; ( ) $ & @ "
            Row(modifier = Modifier.fillMaxWidth().height(50.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                symRow2.forEach { s ->
                    NexusMechKey(
                        label = s.label,
                        role = LaptopKeyRole.NORMAL,
                        soundPlayer = soundPlayer,
                        hapticEnabled = hapticEnabled,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        fontSizeSp = 15
                    ) { pressed -> if (pressed) onSymbolTap(s.code, s.needsShift) }
                }
            }

            // ?123 Row 3: Home + # % * + = ! ? + Backspace
            Row(modifier = Modifier.fillMaxWidth().height(50.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                NexusMechKey(
                    label = "Home",
                    role = LaptopKeyRole.MODIFIER,
                    soundPlayer = soundPlayer,
                    hapticEnabled = hapticEnabled,
                    modifier = Modifier.weight(1.45f).fillMaxHeight(),
                    fontSizeSp = 10
                ) { pressed -> onKeyEvent(HidKeycodes.KEY_HOME, pressed) }
                symRow3.forEach { s ->
                    NexusMechKey(
                        label = s.label,
                        role = LaptopKeyRole.NORMAL,
                        soundPlayer = soundPlayer,
                        hapticEnabled = hapticEnabled,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        fontSizeSp = 15
                    ) { pressed -> if (pressed) onSymbolTap(s.code, s.needsShift) }
                }
                NexusMechKey(
                    label = "⌫",
                    role = LaptopKeyRole.MODIFIER,
                    soundPlayer = soundPlayer,
                    hapticEnabled = hapticEnabled,
                    modifier = Modifier.weight(1.45f).fillMaxHeight(),
                    fontSizeSp = 15
                ) { pressed -> onKeyEvent(HidKeycodes.KEY_BACKSPACE, pressed) }
            }
        }

        // Row 4: ?123/ABC + , + Fn + Space + . + Enter
        Row(modifier = Modifier.fillMaxWidth().height(50.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            NexusToggleKey(
                label = if (symbolsMode) "ABC" else "?123",
                active = symbolsMode,
                soundPlayer = soundPlayer,
                hapticEnabled = hapticEnabled,
                modifier = Modifier.weight(1.3f).fillMaxHeight(),
                onToggle = { symbolsMode = !symbolsMode }
            )
            NexusMechKey(
                label = ",",
                role = LaptopKeyRole.NORMAL,
                soundPlayer = soundPlayer,
                hapticEnabled = hapticEnabled,
                modifier = Modifier.weight(0.95f).fillMaxHeight(),
                fontSizeSp = 15
            ) { onKeyEvent(HidKeycodes.KEY_COMMA, it) }
            NexusToggleKey(
                label = "Fn",
                active = fnActive,
                soundPlayer = soundPlayer,
                hapticEnabled = hapticEnabled,
                modifier = Modifier.weight(1.0f).fillMaxHeight(),
                onToggle = onToggleFn
            )
            SpacebarCursorKey(
                soundPlayer = soundPlayer,
                hapticEnabled = hapticEnabled,
                spacebarCursorEnabled = spacebarCursorEnabled,
                modifier = Modifier.weight(3.5f).fillMaxHeight(),
                onSpaceKey = { pressed -> onKeyEvent(HidKeycodes.KEY_SPACE, pressed) },
                onCursorStep = onSpacebarCursorStep
            )
            NexusMechKey(
                label = ".",
                role = LaptopKeyRole.NORMAL,
                soundPlayer = soundPlayer,
                hapticEnabled = hapticEnabled,
                modifier = Modifier.weight(0.95f).fillMaxHeight(),
                fontSizeSp = 15
            ) { onKeyEvent(HidKeycodes.KEY_PERIOD, it) }
            NexusMechKey(
                label = "Enter",
                role = LaptopKeyRole.ACCENT,
                soundPlayer = soundPlayer,
                hapticEnabled = hapticEnabled,
                modifier = Modifier.weight(1.55f).fillMaxHeight(),
                fontSizeSp = 12
            ) { onKeyEvent(HidKeycodes.KEY_ENTER, it) }
        }
    }
}

@Composable
private fun StandardQwertyBody(
    onKeyEvent: (Byte, Boolean) -> Unit,
    soundPlayer: MechanicalSoundPlayer,
    hapticEnabled: Boolean,
    spacebarCursorEnabled: Boolean,
    onSpacebarCursorStep: (Int) -> Unit,
    fnActive: Boolean,
    onToggleFn: () -> Unit,
    capsActive: Boolean,
    onToggleCaps: () -> Unit,
    shiftHeld: Boolean,
    shiftVisual: Boolean,
    onShiftChanged: (Boolean) -> Unit,
    onCtrlChanged: (Boolean) -> Unit,
    onWinChanged: (Boolean) -> Unit,
    onAltChanged: (Boolean) -> Unit
) {
    val row0Func = remember {
        listOf(
            NexusKeySpec("Esc", null, HidKeycodes.KEY_ESC, 1.15f, LaptopKeyRole.ACCENT),
            NexusKeySpec("F1", null, HidKeycodes.KEY_F1),
            NexusKeySpec("F2", null, HidKeycodes.KEY_F2),
            NexusKeySpec("F3", null, HidKeycodes.KEY_F3),
            NexusKeySpec("F4", null, HidKeycodes.KEY_F4),
            NexusKeySpec("F5", null, HidKeycodes.KEY_F5),
            NexusKeySpec("F6", null, HidKeycodes.KEY_F6),
            NexusKeySpec("F7", null, HidKeycodes.KEY_F7),
            NexusKeySpec("F8", null, HidKeycodes.KEY_F8),
            NexusKeySpec("F9", null, HidKeycodes.KEY_F9),
            NexusKeySpec("F10", null, HidKeycodes.KEY_F10),
            NexusKeySpec("F11", null, HidKeycodes.KEY_F11),
            NexusKeySpec("F12", null, HidKeycodes.KEY_F12),
            NexusKeySpec("Home", null, HidKeycodes.KEY_HOME, 1.05f, LaptopKeyRole.MODIFIER),
            NexusKeySpec("End", null, HidKeycodes.KEY_END, 1.0f, LaptopKeyRole.MODIFIER),
            NexusKeySpec("PgUp", null, HidKeycodes.KEY_PAGE_UP, 1.05f, LaptopKeyRole.MODIFIER),
            NexusKeySpec("PgDn", null, HidKeycodes.KEY_PAGE_DOWN, 1.05f, LaptopKeyRole.MODIFIER),
            NexusKeySpec("Del", null, HidKeycodes.KEY_DELETE, 1.1f, LaptopKeyRole.MODIFIER)
        )
    }

    val row1Normal = remember {
        listOf(
            NexusKeySpec("`", "~", HidKeycodes.KEY_GRAVE, 0.9f),
            NexusKeySpec("1", "!", HidKeycodes.KEY_1),
            NexusKeySpec("2", "@", HidKeycodes.KEY_2),
            NexusKeySpec("3", "#", HidKeycodes.KEY_3),
            NexusKeySpec("4", "$", HidKeycodes.KEY_4),
            NexusKeySpec("5", "%", HidKeycodes.KEY_5),
            NexusKeySpec("6", "^", HidKeycodes.KEY_6),
            NexusKeySpec("7", "&", HidKeycodes.KEY_7),
            NexusKeySpec("8", "*", HidKeycodes.KEY_8),
            NexusKeySpec("9", "(", HidKeycodes.KEY_9),
            NexusKeySpec("0", ")", HidKeycodes.KEY_0),
            NexusKeySpec("-", "_", HidKeycodes.KEY_MINUS),
            NexusKeySpec("=", "+", HidKeycodes.KEY_EQUAL),
            NexusKeySpec("⌫", null, HidKeycodes.KEY_BACKSPACE, 1.55f, LaptopKeyRole.MODIFIER)
        )
    }

    val row1Fn = remember {
        listOf(
            NexusKeySpec("`", "~", HidKeycodes.KEY_GRAVE),
            NexusKeySpec("F1", null, HidKeycodes.KEY_F1),
            NexusKeySpec("F2", null, HidKeycodes.KEY_F2),
            NexusKeySpec("F3", null, HidKeycodes.KEY_F3),
            NexusKeySpec("F4", null, HidKeycodes.KEY_F4),
            NexusKeySpec("F5", null, HidKeycodes.KEY_F5),
            NexusKeySpec("F6", null, HidKeycodes.KEY_F6),
            NexusKeySpec("F7", null, HidKeycodes.KEY_F7),
            NexusKeySpec("F8", null, HidKeycodes.KEY_F8),
            NexusKeySpec("F9", null, HidKeycodes.KEY_F9),
            NexusKeySpec("F10", null, HidKeycodes.KEY_F10),
            NexusKeySpec("F11", null, HidKeycodes.KEY_F11),
            NexusKeySpec("F12", null, HidKeycodes.KEY_F12),
            NexusKeySpec("Del", null, HidKeycodes.KEY_DELETE, 1.4f, LaptopKeyRole.MODIFIER)
        )
    }

    val row2 = remember {
        listOf(
            NexusKeySpec("Tab", null, HidKeycodes.KEY_TAB, 1.35f, LaptopKeyRole.MODIFIER),
            NexusKeySpec("q", "Q", HidKeycodes.KEY_Q),
            NexusKeySpec("w", "W", HidKeycodes.KEY_W),
            NexusKeySpec("e", "E", HidKeycodes.KEY_E),
            NexusKeySpec("r", "R", HidKeycodes.KEY_R),
            NexusKeySpec("t", "T", HidKeycodes.KEY_T),
            NexusKeySpec("y", "Y", HidKeycodes.KEY_Y),
            NexusKeySpec("u", "U", HidKeycodes.KEY_U),
            NexusKeySpec("i", "I", HidKeycodes.KEY_I),
            NexusKeySpec("o", "O", HidKeycodes.KEY_O),
            NexusKeySpec("p", "P", HidKeycodes.KEY_P),
            NexusKeySpec("[", "{", HidKeycodes.KEY_LEFT_BRACKET),
            NexusKeySpec("]", "}", HidKeycodes.KEY_RIGHT_BRACKET),
            NexusKeySpec("\\", "|", HidKeycodes.KEY_BACKSLASH, 1.15f)
        )
    }

    val row3 = remember {
        listOf(
            NexusKeySpec("a", "A", HidKeycodes.KEY_A),
            NexusKeySpec("s", "S", HidKeycodes.KEY_S),
            NexusKeySpec("d", "D", HidKeycodes.KEY_D),
            NexusKeySpec("f", "F", HidKeycodes.KEY_F),
            NexusKeySpec("g", "G", HidKeycodes.KEY_G),
            NexusKeySpec("h", "H", HidKeycodes.KEY_H),
            NexusKeySpec("j", "J", HidKeycodes.KEY_J),
            NexusKeySpec("k", "K", HidKeycodes.KEY_K),
            NexusKeySpec("l", "L", HidKeycodes.KEY_L),
            NexusKeySpec(";", ":", HidKeycodes.KEY_SEMICOLON),
            NexusKeySpec("'", "\"", HidKeycodes.KEY_APOSTROPHE),
            NexusKeySpec("Enter", null, HidKeycodes.KEY_ENTER, 1.75f, LaptopKeyRole.ACCENT, isWideThock = true)
        )
    }

    val row4 = remember {
        listOf(
            NexusKeySpec("z", "Z", HidKeycodes.KEY_Z),
            NexusKeySpec("x", "X", HidKeycodes.KEY_X),
            NexusKeySpec("c", "C", HidKeycodes.KEY_C),
            NexusKeySpec("v", "V", HidKeycodes.KEY_V),
            NexusKeySpec("b", "B", HidKeycodes.KEY_B),
            NexusKeySpec("n", "N", HidKeycodes.KEY_N),
            NexusKeySpec("m", "M", HidKeycodes.KEY_M),
            NexusKeySpec(",", "<", HidKeycodes.KEY_COMMA),
            NexusKeySpec(".", ">", HidKeycodes.KEY_PERIOD),
            NexusKeySpec("/", "?", HidKeycodes.KEY_SLASH)
        )
    }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        // Row 0: Laptop Top Function & Navigation Strip
        Row(modifier = Modifier.fillMaxWidth().weight(0.78f), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            row0Func.forEach { k ->
                NexusMechKey(k.label, k.role, soundPlayer, hapticEnabled, Modifier.weight(k.weight).fillMaxHeight(), fontSizeSp = 8) {
                    onKeyEvent(k.code, it)
                }
            }
        }

        // Row 1
        Row(modifier = Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            val keys = if (fnActive) row1Fn else row1Normal
            keys.forEach { k ->
                val text = if (!fnActive && shiftHeld && k.shiftLabel != null) k.shiftLabel else k.label
                NexusMechKey(text, k.role, soundPlayer, hapticEnabled, Modifier.weight(k.weight).fillMaxHeight(), k.isWideThock) {
                    onKeyEvent(k.code, it)
                }
            }
        }

        // Row 2
        Row(modifier = Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            row2.forEach { k ->
                val text = if (shiftVisual && k.shiftLabel != null) k.shiftLabel else k.label
                NexusMechKey(text, k.role, soundPlayer, hapticEnabled, Modifier.weight(k.weight).fillMaxHeight()) {
                    onKeyEvent(k.code, it)
                }
            }
        }

        // Row 3
        Row(modifier = Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            NexusToggleKey("Caps", capsActive, soundPlayer, hapticEnabled, Modifier.weight(1.5f).fillMaxHeight(), onToggleCaps)
            row3.forEach { k ->
                val text = if (shiftVisual && k.shiftLabel != null) k.shiftLabel else k.label
                NexusMechKey(text, k.role, soundPlayer, hapticEnabled, Modifier.weight(k.weight).fillMaxHeight(), k.isWideThock) {
                    onKeyEvent(k.code, it)
                }
            }
        }

        // Row 4
        Row(modifier = Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            NexusMechKey("Shift", LaptopKeyRole.MODIFIER, soundPlayer, hapticEnabled, Modifier.weight(1.7f).fillMaxHeight(), onStateChange = onShiftChanged)
            row4.forEach { k ->
                val text = if (shiftVisual && k.shiftLabel != null) k.shiftLabel else k.label
                NexusMechKey(text, k.role, soundPlayer, hapticEnabled, Modifier.weight(k.weight).fillMaxHeight()) {
                    onKeyEvent(k.code, it)
                }
            }
            NexusMechKey("▲", LaptopKeyRole.ACCENT, soundPlayer, hapticEnabled, Modifier.weight(1f).fillMaxHeight()) {
                onKeyEvent(HidKeycodes.KEY_UP, it)
            }
            NexusMechKey("Shift", LaptopKeyRole.MODIFIER, soundPlayer, hapticEnabled, Modifier.weight(1.25f).fillMaxHeight(), onStateChange = onShiftChanged)
        }

        // Row 5
        Row(modifier = Modifier.fillMaxWidth().weight(1.05f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            NexusMechKey("Ctrl", LaptopKeyRole.MODIFIER, soundPlayer, hapticEnabled, Modifier.weight(1.2f).fillMaxHeight(), onStateChange = onCtrlChanged)
            NexusMechKey("Win", LaptopKeyRole.MODIFIER, soundPlayer, hapticEnabled, Modifier.weight(1.1f).fillMaxHeight(), onStateChange = onWinChanged)
            NexusMechKey("Alt", LaptopKeyRole.MODIFIER, soundPlayer, hapticEnabled, Modifier.weight(1.1f).fillMaxHeight(), onStateChange = onAltChanged)
            SpacebarCursorKey(
                soundPlayer = soundPlayer,
                hapticEnabled = hapticEnabled,
                spacebarCursorEnabled = spacebarCursorEnabled,
                modifier = Modifier.weight(4.6f).fillMaxHeight(),
                onSpaceKey = { onKeyEvent(HidKeycodes.KEY_SPACE, it) },
                onCursorStep = onSpacebarCursorStep
            )
            NexusToggleKey("Fn", fnActive, soundPlayer, hapticEnabled, Modifier.weight(1f).fillMaxHeight(), onToggleFn)
            NexusMechKey("◀", LaptopKeyRole.ACCENT, soundPlayer, hapticEnabled, Modifier.weight(1f).fillMaxHeight()) {
                onKeyEvent(HidKeycodes.KEY_LEFT, it)
            }
            NexusMechKey("▼", LaptopKeyRole.ACCENT, soundPlayer, hapticEnabled, Modifier.weight(1f).fillMaxHeight()) {
                onKeyEvent(HidKeycodes.KEY_DOWN, it)
            }
            NexusMechKey("▶", LaptopKeyRole.ACCENT, soundPlayer, hapticEnabled, Modifier.weight(1f).fillMaxHeight()) {
                onKeyEvent(HidKeycodes.KEY_RIGHT, it)
            }
        }
    }
}

@Composable
private fun FunctionKeyboardBody(
    onKeyEvent: (Byte, Boolean) -> Unit,
    soundPlayer: MechanicalSoundPlayer,
    hapticEnabled: Boolean
) {
    val rows = remember {
        listOf(
            listOf(
                NexusKeySpec("F1", null, HidKeycodes.KEY_F1),
                NexusKeySpec("F2", null, HidKeycodes.KEY_F2),
                NexusKeySpec("F3", null, HidKeycodes.KEY_F3),
                NexusKeySpec("F4", null, HidKeycodes.KEY_F4),
                NexusKeySpec("F5", null, HidKeycodes.KEY_F5),
                NexusKeySpec("F6", null, HidKeycodes.KEY_F6)
            ),
            listOf(
                NexusKeySpec("F7", null, HidKeycodes.KEY_F7),
                NexusKeySpec("F8", null, HidKeycodes.KEY_F8),
                NexusKeySpec("F9", null, HidKeycodes.KEY_F9),
                NexusKeySpec("F10", null, HidKeycodes.KEY_F10),
                NexusKeySpec("F11", null, HidKeycodes.KEY_F11),
                NexusKeySpec("F12", null, HidKeycodes.KEY_F12)
            ),
            listOf(
                NexusKeySpec("PrtSc", null, HidKeycodes.KEY_PRINT_SCREEN, role = LaptopKeyRole.MODIFIER),
                NexusKeySpec("Pause", null, HidKeycodes.KEY_PAUSE, role = LaptopKeyRole.MODIFIER),
                NexusKeySpec("Insert", null, HidKeycodes.KEY_INSERT, role = LaptopKeyRole.MODIFIER),
                NexusKeySpec("Delete", null, HidKeycodes.KEY_DELETE, role = LaptopKeyRole.MODIFIER),
                NexusKeySpec("Home", null, HidKeycodes.KEY_HOME, role = LaptopKeyRole.MODIFIER),
                NexusKeySpec("End", null, HidKeycodes.KEY_END, role = LaptopKeyRole.MODIFIER)
            ),
            listOf(
                NexusKeySpec("PgUp", null, HidKeycodes.KEY_PAGE_UP, role = LaptopKeyRole.MODIFIER),
                NexusKeySpec("PgDn", null, HidKeycodes.KEY_PAGE_DOWN, role = LaptopKeyRole.MODIFIER),
                NexusKeySpec("◀", null, HidKeycodes.KEY_LEFT, role = LaptopKeyRole.ACCENT),
                NexusKeySpec("▲", null, HidKeycodes.KEY_UP, role = LaptopKeyRole.ACCENT),
                NexusKeySpec("▼", null, HidKeycodes.KEY_DOWN, role = LaptopKeyRole.ACCENT),
                NexusKeySpec("▶", null, HidKeycodes.KEY_RIGHT, role = LaptopKeyRole.ACCENT)
            )
        )
    }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        rows.forEach { row ->
            Row(modifier = Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                row.forEach { k ->
                    NexusMechKey(k.label, k.role, soundPlayer, hapticEnabled, Modifier.weight(1f).fillMaxHeight()) {
                        onKeyEvent(k.code, it)
                    }
                }
            }
        }
    }
}

@Composable
private fun NumpadBody(
    onKeyEvent: (Byte, Boolean) -> Unit,
    soundPlayer: MechanicalSoundPlayer,
    hapticEnabled: Boolean
) {
    val rows = remember {
        listOf(
            listOf(
                NexusKeySpec("Num", null, HidKeycodes.KEY_NUM_LOCK, role = LaptopKeyRole.MODIFIER),
                NexusKeySpec("/", null, HidKeycodes.KEY_KP_DIVIDE, role = LaptopKeyRole.MODIFIER),
                NexusKeySpec("*", null, HidKeycodes.KEY_KP_MULTIPLY, role = LaptopKeyRole.MODIFIER),
                NexusKeySpec("-", null, HidKeycodes.KEY_KP_MINUS, role = LaptopKeyRole.MODIFIER)
            ),
            listOf(
                NexusKeySpec("7", null, HidKeycodes.KEY_KP_7),
                NexusKeySpec("8", null, HidKeycodes.KEY_KP_8),
                NexusKeySpec("9", null, HidKeycodes.KEY_KP_9),
                NexusKeySpec("+", null, HidKeycodes.KEY_KP_PLUS, role = LaptopKeyRole.MODIFIER)
            ),
            listOf(
                NexusKeySpec("4", null, HidKeycodes.KEY_KP_4),
                NexusKeySpec("5", null, HidKeycodes.KEY_KP_5),
                NexusKeySpec("6", null, HidKeycodes.KEY_KP_6),
                NexusKeySpec("⌫", null, HidKeycodes.KEY_BACKSPACE, role = LaptopKeyRole.MODIFIER)
            ),
            listOf(
                NexusKeySpec("1", null, HidKeycodes.KEY_KP_1),
                NexusKeySpec("2", null, HidKeycodes.KEY_KP_2),
                NexusKeySpec("3", null, HidKeycodes.KEY_KP_3),
                NexusKeySpec("Enter", null, HidKeycodes.KEY_KP_ENTER, role = LaptopKeyRole.ACCENT, isWideThock = true)
            ),
            listOf(
                NexusKeySpec("0", null, HidKeycodes.KEY_KP_0, weight = 2.1f),
                NexusKeySpec(".", null, HidKeycodes.KEY_KP_DOT, weight = 1f),
                NexusKeySpec("Esc", null, HidKeycodes.KEY_ESC, weight = 1f, role = LaptopKeyRole.ACCENT)
            )
        )
    }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        rows.forEach { row ->
            Row(modifier = Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                row.forEach { k ->
                    NexusMechKey(k.label, k.role, soundPlayer, hapticEnabled, Modifier.weight(k.weight).fillMaxHeight(), k.isWideThock) {
                        onKeyEvent(k.code, it)
                    }
                }
            }
        }
    }
}

@Composable
private fun SpacebarCursorKey(
    soundPlayer: MechanicalSoundPlayer,
    hapticEnabled: Boolean,
    spacebarCursorEnabled: Boolean,
    modifier: Modifier = Modifier,
    onSpaceKey: (Boolean) -> Unit,
    onCursorStep: (Int) -> Unit
) {
    val view = LocalView.current
    var pressed by remember { mutableStateOf(false) }
    var cursorModeActive by remember { mutableStateOf(false) }
    val controller = remember { SpacebarCursorController(stepThresholdPx = 22f) }

    val surfaceColor = when {
        cursorModeActive -> LaptopKeyboardColors.ModifierSurfacePressed
        pressed -> LaptopKeyboardColors.NormalSurfacePressed
        else -> LaptopKeyboardColors.NormalSurface
    }
    val textColor = if (cursorModeActive) LaptopKeyboardColors.ModifierText else LaptopKeyboardColors.NormalText

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(5.dp))
            .background(LaptopKeyboardColors.NormalBezel)
            .padding(bottom = if (pressed) 1.dp else 3.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(surfaceColor)
            .border(1.dp, LaptopKeyboardColors.NormalBorder, RoundedCornerShape(4.dp))
            .pointerInput(hapticEnabled, spacebarCursorEnabled) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    cursorModeActive = false
                    controller.reset()
                    soundPlayer.playKeyDown(true)
                    if (hapticEnabled) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_PRESS)

                    val downTime = System.currentTimeMillis()
                    var lastX = down.position.x

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break

                        val dx = change.position.x - lastX
                        lastX = change.position.x
                        val heldMs = System.currentTimeMillis() - downTime

                        if (spacebarCursorEnabled && !cursorModeActive && heldMs >= 320L) {
                            cursorModeActive = true
                            if (hapticEnabled) view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        }
                        if (cursorModeActive) {
                            val steps = controller.onHorizontalDrag(dx)
                            if (steps != 0) onCursorStep(steps)
                        }
                        change.consume()
                    }

                    if (!cursorModeActive) {
                        onSpaceKey(true)
                        onSpaceKey(false)
                    }
                    pressed = false
                    cursorModeActive = false
                    controller.reset()
                    soundPlayer.playKeyUp()
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = if (cursorModeActive) "◀  CURSOR  ▶" else "Space",
            color = textColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun NexusMechKey(
    label: String,
    role: LaptopKeyRole,
    soundPlayer: MechanicalSoundPlayer,
    hapticEnabled: Boolean,
    modifier: Modifier = Modifier,
    isWideThock: Boolean = false,
    fontSizeSp: Int? = null,
    onStateChange: (Boolean) -> Unit
) {
    val view = LocalView.current
    var pressed by remember { mutableStateOf(false) }

    val baseSurface = when (role) {
        LaptopKeyRole.NORMAL -> LaptopKeyboardColors.NormalSurface
        LaptopKeyRole.MODIFIER -> LaptopKeyboardColors.ModifierSurface
        LaptopKeyRole.ACCENT -> LaptopKeyboardColors.AccentSurface
    }
    val pressedSurface = when (role) {
        LaptopKeyRole.NORMAL -> LaptopKeyboardColors.NormalSurfacePressed
        LaptopKeyRole.MODIFIER -> LaptopKeyboardColors.ModifierSurfacePressed
        LaptopKeyRole.ACCENT -> LaptopKeyboardColors.AccentSurfacePressed
    }
    val bezelColor = when (role) {
        LaptopKeyRole.NORMAL -> LaptopKeyboardColors.NormalBezel
        LaptopKeyRole.MODIFIER -> LaptopKeyboardColors.ModifierBezel
        LaptopKeyRole.ACCENT -> LaptopKeyboardColors.AccentBezel
    }
    val textColor = when (role) {
        LaptopKeyRole.NORMAL -> LaptopKeyboardColors.NormalText
        LaptopKeyRole.MODIFIER -> LaptopKeyboardColors.ModifierText
        LaptopKeyRole.ACCENT -> LaptopKeyboardColors.AccentText
    }
    val borderColor = when (role) {
        LaptopKeyRole.NORMAL -> LaptopKeyboardColors.NormalBorder
        LaptopKeyRole.MODIFIER -> LaptopKeyboardColors.ModifierBorder
        LaptopKeyRole.ACCENT -> LaptopKeyboardColors.AccentBorder
    }

    val bg by animateColorAsState(if (pressed) pressedSurface else baseSurface, label = "nkBg")

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(5.dp))
            .background(bezelColor)
            .padding(bottom = if (pressed) 1.dp else 3.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(bg)
            .border(1.dp, borderColor, RoundedCornerShape(4.dp))
            .pointerInput(hapticEnabled) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    soundPlayer.playKeyDown(isWideThock)
                    if (hapticEnabled) {
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_PRESS)
                    }
                    onStateChange(true)
                    waitForUpOrCancellation()
                    pressed = false
                    soundPlayer.playKeyUp()
                    if (hapticEnabled) {
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_RELEASE)
                    }
                    onStateChange(false)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = (fontSizeSp ?: if (label.length > 2) 10 else 13).sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Clip
        )
    }
}

@Composable
private fun NexusToggleKey(
    label: String,
    active: Boolean,
    soundPlayer: MechanicalSoundPlayer,
    hapticEnabled: Boolean,
    modifier: Modifier = Modifier,
    onToggle: () -> Unit
) {
    val view = LocalView.current
    val surface = if (active) LaptopKeyboardColors.AccentSurface else LaptopKeyboardColors.ModifierSurface
    val textColor = if (active) LaptopKeyboardColors.AccentText else LaptopKeyboardColors.ModifierText
    val borderColor = if (active) LaptopKeyboardColors.AccentBorder else LaptopKeyboardColors.ModifierBorder

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(5.dp))
            .background(LaptopKeyboardColors.ModifierBezel)
            .padding(bottom = if (active) 1.dp else 3.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(surface)
            .border(1.dp, borderColor, RoundedCornerShape(4.dp))
            .clickable {
                soundPlayer.playKeyDown(false)
                if (hapticEnabled) {
                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_PRESS)
                }
                onToggle()
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}
