package com.novapad.bthid.ui.screens

import android.content.res.Configuration
import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.outlined.ClearAll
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novapad.bthid.audio.MechanicalSoundPlayer
import com.novapad.bthid.bluetooth.BluetoothHidController
import com.novapad.bthid.bluetooth.HidKeycodes
import com.novapad.bthid.core.input.LiveTypingPreviewState
import com.novapad.bthid.features.protools.MacroEngine
import com.novapad.bthid.features.protools.ProToolsRepository
import com.novapad.bthid.model.NexusSettings
import com.novapad.bthid.ui.theme.*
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
    val accent: Color = NexusPrimary,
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

    val previewState = remember { LiveTypingPreviewState() }
    var previewRevision by remember { mutableIntStateOf(0) }

    val shiftVisual = shiftHeld || capsActive

    fun handleKey(code: Byte, pressed: Boolean) {
        hidController.setKey(code, pressed)
        if (pressed) {
            previewState.applyHidKeyDown(
                keyCode = code,
                shiftHeld = shiftHeld,
                capsActive = capsActive,
                ctrlHeld = ctrlHeld,
                altHeld = altHeld,
                winHeld = winHeld
            )
            previewRevision++
        }
    }

    // Safety: release any held keys on mode switch or when leaving keyboard screen
    DisposableEffect(activeTab) {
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
            .background(NexusBackground)
            .padding(horizontal = if (isLandscape) 10.dp else 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // ── Top Bar: 5 Mode Pills (Standard / Gaming / Function / Numpad / Custom) + Toolbar ──
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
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

            // Toolbar icons: Paste, Select All, Undo, Redo, Mech SFX
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = {
                        val txt = clipboard.getText()?.text
                        if (!txt.isNullOrEmpty()) {
                            previewState.insertText(txt)
                            previewRevision++
                            scope.launch { hidController.typeText(txt) }
                        }
                    },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.Outlined.ContentPaste, "Paste", tint = NexusTextSecondary, modifier = Modifier.size(17.dp))
                }
                IconButton(
                    onClick = { hidController.sendKeyTap(HidKeycodes.KEY_A, HidKeycodes.MOD_LEFT_CTRL) },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.Outlined.SelectAll, "Select All", tint = NexusTextSecondary, modifier = Modifier.size(17.dp))
                }
                IconButton(
                    onClick = {
                        previewState.undo()
                        previewRevision++
                        hidController.sendKeyTap(HidKeycodes.KEY_Z, HidKeycodes.MOD_LEFT_CTRL)
                    },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.Undo, "Undo", tint = NexusTextSecondary, modifier = Modifier.size(17.dp))
                }
                IconButton(
                    onClick = {
                        previewState.redo()
                        previewRevision++
                        hidController.sendKeyTap(HidKeycodes.KEY_Y, HidKeycodes.MOD_LEFT_CTRL)
                    },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.Redo, "Redo", tint = NexusTextSecondary, modifier = Modifier.size(17.dp))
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

        // ── Persistent Live Typing Preview (Always visible above keyboard) ──
        PersistentLiveTypingPreview(
            previewState = previewState,
            revision = previewRevision,
            isLandscape = isLandscape,
            onUndo = {
                previewState.undo()
                previewRevision++
                hidController.sendKeyTap(HidKeycodes.KEY_Z, HidKeycodes.MOD_LEFT_CTRL)
            },
            onRedo = {
                previewState.redo()
                previewRevision++
                hidController.sendKeyTap(HidKeycodes.KEY_Y, HidKeycodes.MOD_LEFT_CTRL)
            },
            onClear = {
                previewState.clear()
                previewRevision++
            }
        )

        // ── Active Keyboard Mode Body ─────────────────────────────────────
        Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
            when (activeTab) {
                KeyboardModeTab.STANDARD -> StandardQwertyBody(
                    onKeyEvent = ::handleKey,
                    soundPlayer = soundPlayer,
                    hapticEnabled = settings.hapticEnabled,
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

@Composable
private fun PersistentLiveTypingPreview(
    previewState: LiveTypingPreviewState,
    revision: Int,
    isLandscape: Boolean,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onClear: () -> Unit
) {
    val text = remember(revision) { previewState.text }
    val cursor = remember(revision) { previewState.cursorIndex.coerceIn(0, text.length) }
    val scrollState = rememberScrollState()

    LaunchedEffect(revision) {
        scrollState.animateScrollTo(scrollState.maxValue)
    }

    val annotated = remember(text, cursor) {
        buildAnnotatedString {
            if (text.isEmpty()) {
                withStyle(SpanStyle(color = NexusPrimary, fontWeight = FontWeight.Bold)) { append("|") }
                withStyle(SpanStyle(color = NexusTextSecondary.copy(alpha = 0.65f))) {
                    append(" Live typing preview — keys appear here as you type")
                }
            } else {
                append(text.substring(0, cursor))
                withStyle(SpanStyle(color = NexusPrimary, fontWeight = FontWeight.Bold)) { append("|") }
                if (cursor < text.length) {
                    append(text.substring(cursor))
                }
            }
        }
    }

    if (isLandscape) {
        // Compact landscape preview strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 34.dp, max = 46.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(NexusSurface)
                .border(1.dp, NexusBorder, RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(scrollState)
            ) {
                Text(
                    text = annotated,
                    color = NexusTextPrimary,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
            Text(
                text = "${text.length}c",
                color = NexusTextSecondary,
                fontSize = 10.sp
            )
            IconButton(onClick = onUndo, enabled = previewState.canUndo, modifier = Modifier.size(26.dp)) {
                Icon(Icons.AutoMirrored.Filled.Undo, "Undo Preview", tint = if (previewState.canUndo) NexusPrimary else NexusTextSecondary.copy(alpha = 0.35f), modifier = Modifier.size(15.dp))
            }
            IconButton(onClick = onRedo, enabled = previewState.canRedo, modifier = Modifier.size(26.dp)) {
                Icon(Icons.AutoMirrored.Filled.Redo, "Redo Preview", tint = if (previewState.canRedo) NexusPrimary else NexusTextSecondary.copy(alpha = 0.35f), modifier = Modifier.size(15.dp))
            }
            IconButton(onClick = onClear, enabled = text.isNotEmpty(), modifier = Modifier.size(26.dp)) {
                Icon(Icons.Outlined.ClearAll, "Clear Preview", tint = if (text.isNotEmpty()) NexusWarning else NexusTextSecondary.copy(alpha = 0.35f), modifier = Modifier.size(15.dp))
            }
        }
    } else {
        // Expandable portrait multiline preview
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(NexusSurface)
                .border(1.dp, NexusBorder, RoundedCornerShape(12.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "LIVE PREVIEW · LOCAL (${text.length} chars · pos $cursor)",
                    color = NexusPrimary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onUndo, enabled = previewState.canUndo, modifier = Modifier.size(26.dp)) {
                        Icon(Icons.AutoMirrored.Filled.Undo, "Undo Preview", tint = if (previewState.canUndo) NexusPrimary else NexusTextSecondary.copy(alpha = 0.35f), modifier = Modifier.size(15.dp))
                    }
                    IconButton(onClick = onRedo, enabled = previewState.canRedo, modifier = Modifier.size(26.dp)) {
                        Icon(Icons.AutoMirrored.Filled.Redo, "Redo Preview", tint = if (previewState.canRedo) NexusPrimary else NexusTextSecondary.copy(alpha = 0.35f), modifier = Modifier.size(15.dp))
                    }
                    IconButton(onClick = onClear, enabled = text.isNotEmpty(), modifier = Modifier.size(26.dp)) {
                        Icon(Icons.Outlined.ClearAll, "Clear Preview", tint = if (text.isNotEmpty()) NexusWarning else NexusTextSecondary.copy(alpha = 0.35f), modifier = Modifier.size(15.dp))
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 34.dp, max = 82.dp)
                    .verticalScroll(scrollState)
            ) {
                Text(
                    text = annotated,
                    color = NexusTextPrimary,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }
    }
}

@Composable
private fun StandardQwertyBody(
    onKeyEvent: (Byte, Boolean) -> Unit,
    soundPlayer: MechanicalSoundPlayer,
    hapticEnabled: Boolean,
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
    val row1Normal = remember {
        listOf(
            NexusKeySpec("Esc", null, HidKeycodes.KEY_ESC, 1f, NexusError),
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
            NexusKeySpec("⌫", null, HidKeycodes.KEY_BACKSPACE, 1.4f, NexusWarning)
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
            NexusKeySpec("DEL", null, HidKeycodes.KEY_DELETE, 1.4f, NexusError)
        )
    }

    val row2 = remember {
        listOf(
            NexusKeySpec("Tab", null, HidKeycodes.KEY_TAB, 1.3f, NexusTextSecondary),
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
            NexusKeySpec("\\", "|", HidKeycodes.KEY_BACKSLASH, 1.1f)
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
            NexusKeySpec("Enter", null, HidKeycodes.KEY_ENTER, 1.7f, NexusPrimary, isWideThock = true)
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

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        // Row 1
        Row(modifier = Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            val keys = if (fnActive) row1Fn else row1Normal
            keys.forEach { k ->
                val text = if (!fnActive && shiftHeld && k.shiftLabel != null) k.shiftLabel else k.label
                NexusMechKey(text, k.accent, soundPlayer, hapticEnabled, Modifier.weight(k.weight).fillMaxHeight(), k.isWideThock) {
                    onKeyEvent(k.code, it)
                }
            }
        }

        // Row 2
        Row(modifier = Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            row2.forEach { k ->
                val text = if (shiftVisual && k.shiftLabel != null) k.shiftLabel else k.label
                NexusMechKey(text, k.accent, soundPlayer, hapticEnabled, Modifier.weight(k.weight).fillMaxHeight()) {
                    onKeyEvent(k.code, it)
                }
            }
        }

        // Row 3
        Row(modifier = Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            NexusToggleKey("Caps", capsActive, NexusWarning, soundPlayer, hapticEnabled, Modifier.weight(1.4f).fillMaxHeight(), onToggleCaps)
            row3.forEach { k ->
                val text = if (shiftVisual && k.shiftLabel != null) k.shiftLabel else k.label
                NexusMechKey(text, k.accent, soundPlayer, hapticEnabled, Modifier.weight(k.weight).fillMaxHeight(), k.isWideThock) {
                    onKeyEvent(k.code, it)
                }
            }
        }

        // Row 4
        Row(modifier = Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            NexusMechKey("Shift", NexusPrimary, soundPlayer, hapticEnabled, Modifier.weight(1.6f).fillMaxHeight(), onStateChange = onShiftChanged)
            row4.forEach { k ->
                val text = if (shiftVisual && k.shiftLabel != null) k.shiftLabel else k.label
                NexusMechKey(text, k.accent, soundPlayer, hapticEnabled, Modifier.weight(k.weight).fillMaxHeight()) {
                    onKeyEvent(k.code, it)
                }
            }
            NexusMechKey("▲", NexusPrimary, soundPlayer, hapticEnabled, Modifier.weight(1f).fillMaxHeight()) {
                onKeyEvent(HidKeycodes.KEY_UP, it)
            }
            NexusMechKey("Shift", NexusPrimary, soundPlayer, hapticEnabled, Modifier.weight(1.2f).fillMaxHeight(), onStateChange = onShiftChanged)
        }

        // Row 5
        Row(modifier = Modifier.fillMaxWidth().weight(1.05f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            NexusMechKey("Ctrl", NexusPrimary, soundPlayer, hapticEnabled, Modifier.weight(1.2f).fillMaxHeight(), onStateChange = onCtrlChanged)
            NexusMechKey("Win", NexusPrimary, soundPlayer, hapticEnabled, Modifier.weight(1.1f).fillMaxHeight(), onStateChange = onWinChanged)
            NexusMechKey("Alt", NexusPrimary, soundPlayer, hapticEnabled, Modifier.weight(1.1f).fillMaxHeight(), onStateChange = onAltChanged)
            NexusMechKey("Space", NexusPrimary, soundPlayer, hapticEnabled, Modifier.weight(4.6f).fillMaxHeight(), isWideThock = true) {
                onKeyEvent(HidKeycodes.KEY_SPACE, it)
            }
            NexusToggleKey("Fn", fnActive, NexusWarning, soundPlayer, hapticEnabled, Modifier.weight(1f).fillMaxHeight(), onToggleFn)
            NexusMechKey("◀", NexusPrimary, soundPlayer, hapticEnabled, Modifier.weight(1f).fillMaxHeight()) {
                onKeyEvent(HidKeycodes.KEY_LEFT, it)
            }
            NexusMechKey("▼", NexusPrimary, soundPlayer, hapticEnabled, Modifier.weight(1f).fillMaxHeight()) {
                onKeyEvent(HidKeycodes.KEY_DOWN, it)
            }
            NexusMechKey("▶", NexusPrimary, soundPlayer, hapticEnabled, Modifier.weight(1f).fillMaxHeight()) {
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
                NexusKeySpec("PrtSc", null, HidKeycodes.KEY_PRINT_SCREEN, accent = NexusTextSecondary),
                NexusKeySpec("Pause", null, HidKeycodes.KEY_PAUSE, accent = NexusTextSecondary),
                NexusKeySpec("Insert", null, HidKeycodes.KEY_INSERT),
                NexusKeySpec("Delete", null, HidKeycodes.KEY_DELETE, accent = NexusError),
                NexusKeySpec("Home", null, HidKeycodes.KEY_HOME),
                NexusKeySpec("End", null, HidKeycodes.KEY_END)
            ),
            listOf(
                NexusKeySpec("PgUp", null, HidKeycodes.KEY_PAGE_UP),
                NexusKeySpec("PgDn", null, HidKeycodes.KEY_PAGE_DOWN),
                NexusKeySpec("◀", null, HidKeycodes.KEY_LEFT),
                NexusKeySpec("▲", null, HidKeycodes.KEY_UP),
                NexusKeySpec("▼", null, HidKeycodes.KEY_DOWN),
                NexusKeySpec("▶", null, HidKeycodes.KEY_RIGHT)
            )
        )
    }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        rows.forEach { row ->
            Row(modifier = Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { k ->
                    NexusMechKey(k.label, k.accent, soundPlayer, hapticEnabled, Modifier.weight(1f).fillMaxHeight()) {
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
                NexusKeySpec("Num", null, HidKeycodes.KEY_NUM_LOCK, accent = NexusWarning),
                NexusKeySpec("/", null, HidKeycodes.KEY_KP_DIVIDE),
                NexusKeySpec("*", null, HidKeycodes.KEY_KP_MULTIPLY),
                NexusKeySpec("-", null, HidKeycodes.KEY_KP_MINUS)
            ),
            listOf(
                NexusKeySpec("7", null, HidKeycodes.KEY_KP_7),
                NexusKeySpec("8", null, HidKeycodes.KEY_KP_8),
                NexusKeySpec("9", null, HidKeycodes.KEY_KP_9),
                NexusKeySpec("+", null, HidKeycodes.KEY_KP_PLUS, accent = NexusPrimary)
            ),
            listOf(
                NexusKeySpec("4", null, HidKeycodes.KEY_KP_4),
                NexusKeySpec("5", null, HidKeycodes.KEY_KP_5),
                NexusKeySpec("6", null, HidKeycodes.KEY_KP_6),
                NexusKeySpec("⌫", null, HidKeycodes.KEY_BACKSPACE, accent = NexusWarning)
            ),
            listOf(
                NexusKeySpec("1", null, HidKeycodes.KEY_KP_1),
                NexusKeySpec("2", null, HidKeycodes.KEY_KP_2),
                NexusKeySpec("3", null, HidKeycodes.KEY_KP_3),
                NexusKeySpec("Enter", null, HidKeycodes.KEY_KP_ENTER, accent = NexusPrimary, isWideThock = true)
            ),
            listOf(
                NexusKeySpec("0", null, HidKeycodes.KEY_KP_0, weight = 2.1f),
                NexusKeySpec(".", null, HidKeycodes.KEY_KP_DOT, weight = 1f),
                NexusKeySpec("Esc", null, HidKeycodes.KEY_ESC, weight = 1f, accent = NexusError)
            )
        )
    }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        rows.forEach { row ->
            Row(modifier = Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                row.forEach { k ->
                    NexusMechKey(k.label, k.accent, soundPlayer, hapticEnabled, Modifier.weight(k.weight).fillMaxHeight(), k.isWideThock) {
                        onKeyEvent(k.code, it)
                    }
                }
            }
        }
    }
}

@Composable
private fun NexusMechKey(
    label: String,
    accent: Color,
    soundPlayer: MechanicalSoundPlayer,
    hapticEnabled: Boolean,
    modifier: Modifier = Modifier,
    isWideThock: Boolean = false,
    onStateChange: (Boolean) -> Unit
) {
    val view = LocalView.current
    var pressed by remember { mutableStateOf(false) }

    val bg by animateColorAsState(if (pressed) accent else NexusCard, label = "nkBg")
    val fg by animateColorAsState(if (pressed) NexusBackground else NexusTextPrimary, label = "nkFg")

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(7.dp))
            .background(Color(0xFF030503))
            .padding(bottom = if (pressed) 1.dp else 3.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .border(1.dp, accent.copy(alpha = if (pressed) 1f else 0.35f), RoundedCornerShape(6.dp))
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
            color = fg,
            fontSize = if (label.length > 2) 10.sp else 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Clip
        )
    }
}

@Composable
private fun NexusToggleKey(
    label: String,
    active: Boolean,
    accent: Color,
    soundPlayer: MechanicalSoundPlayer,
    hapticEnabled: Boolean,
    modifier: Modifier = Modifier,
    onToggle: () -> Unit
) {
    val view = LocalView.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(7.dp))
            .background(Color(0xFF030503))
            .padding(bottom = if (active) 1.dp else 3.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (active) accent else NexusCard)
            .border(1.dp, if (active) accent else NexusBorder, RoundedCornerShape(6.dp))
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
            color = if (active) NexusBackground else NexusTextPrimary,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}
