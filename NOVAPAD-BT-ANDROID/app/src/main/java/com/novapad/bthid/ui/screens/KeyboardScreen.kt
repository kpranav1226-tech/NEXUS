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
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.outlined.Bolt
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novapad.bthid.audio.MechanicalSoundPlayer
import com.novapad.bthid.bluetooth.BluetoothHidController
import com.novapad.bthid.bluetooth.HidKeycodes
import com.novapad.bthid.model.MacroAction
import com.novapad.bthid.model.NexusSettings
import com.novapad.bthid.ui.theme.*
import kotlinx.coroutines.launch

enum class KeyboardModeTab(val label: String) {
    STANDARD("Standard"),
    FUNCTION("Function"),
    NUMPAD("Numpad"),
    MACROS("Macros")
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

    val shiftVisual = shiftHeld || capsActive

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NexusBackground)
            .padding(horizontal = if (isLandscape) 10.dp else 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // ── Top Bar: Mode Pills (Standard / Function / Numpad / Macros) + Toolbar ──
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (!isLandscape) {
                    IconButton(onClick = onBack, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = NexusTextPrimary)
                    }
                }
                Row(
                    modifier = Modifier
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
                    onClick = { hidController.sendKeyTap(HidKeycodes.KEY_Z, HidKeycodes.MOD_LEFT_CTRL) },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.Undo, "Undo", tint = NexusTextSecondary, modifier = Modifier.size(17.dp))
                }
                IconButton(
                    onClick = { hidController.sendKeyTap(HidKeycodes.KEY_Y, HidKeycodes.MOD_LEFT_CTRL) },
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

        // ── Active Keyboard Mode Body ─────────────────────────────────────
        Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
            when (activeTab) {
                KeyboardModeTab.STANDARD -> StandardQwertyBody(
                    hidController = hidController,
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
                    }
                )
                KeyboardModeTab.FUNCTION -> FunctionKeyboardBody(
                    hidController = hidController,
                    soundPlayer = soundPlayer,
                    hapticEnabled = settings.hapticEnabled
                )
                KeyboardModeTab.NUMPAD -> NumpadBody(
                    hidController = hidController,
                    soundPlayer = soundPlayer,
                    hapticEnabled = settings.hapticEnabled
                )
                KeyboardModeTab.MACROS -> MacrosBody(
                    macros = settings.macros,
                    soundPlayer = soundPlayer,
                    onRunMacro = { macro ->
                        soundPlayer.playKeyDown(false)
                        hidController.sendKeyTap(macro.keyCode, macro.modifier)
                    }
                )
            }
        }
    }
}

@Composable
private fun StandardQwertyBody(
    hidController: BluetoothHidController,
    soundPlayer: MechanicalSoundPlayer,
    hapticEnabled: Boolean,
    fnActive: Boolean,
    onToggleFn: () -> Unit,
    capsActive: Boolean,
    onToggleCaps: () -> Unit,
    shiftHeld: Boolean,
    shiftVisual: Boolean,
    onShiftChanged: (Boolean) -> Unit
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
                    hidController.setKey(k.code, it)
                }
            }
        }

        // Row 2
        Row(modifier = Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            row2.forEach { k ->
                val text = if (shiftVisual && k.shiftLabel != null) k.shiftLabel else k.label
                NexusMechKey(text, k.accent, soundPlayer, hapticEnabled, Modifier.weight(k.weight).fillMaxHeight()) {
                    hidController.setKey(k.code, it)
                }
            }
        }

        // Row 3
        Row(modifier = Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            NexusToggleKey("Caps", capsActive, NexusWarning, soundPlayer, hapticEnabled, Modifier.weight(1.4f).fillMaxHeight(), onToggleCaps)
            row3.forEach { k ->
                val text = if (shiftVisual && k.shiftLabel != null) k.shiftLabel else k.label
                NexusMechKey(text, k.accent, soundPlayer, hapticEnabled, Modifier.weight(k.weight).fillMaxHeight(), k.isWideThock) {
                    hidController.setKey(k.code, it)
                }
            }
        }

        // Row 4
        Row(modifier = Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            NexusMechKey("Shift", NexusPrimary, soundPlayer, hapticEnabled, Modifier.weight(1.6f).fillMaxHeight(), onStateChange = onShiftChanged)
            row4.forEach { k ->
                val text = if (shiftVisual && k.shiftLabel != null) k.shiftLabel else k.label
                NexusMechKey(text, k.accent, soundPlayer, hapticEnabled, Modifier.weight(k.weight).fillMaxHeight()) {
                    hidController.setKey(k.code, it)
                }
            }
            NexusMechKey("▲", NexusPrimary, soundPlayer, hapticEnabled, Modifier.weight(1f).fillMaxHeight()) {
                hidController.setKey(HidKeycodes.KEY_UP, it)
            }
            NexusMechKey("Shift", NexusPrimary, soundPlayer, hapticEnabled, Modifier.weight(1.2f).fillMaxHeight(), onStateChange = onShiftChanged)
        }

        // Row 5
        Row(modifier = Modifier.fillMaxWidth().weight(1.05f), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            NexusMechKey("Ctrl", NexusPrimary, soundPlayer, hapticEnabled, Modifier.weight(1.2f).fillMaxHeight()) {
                hidController.setModifier(HidKeycodes.MOD_LEFT_CTRL, it)
            }
            NexusMechKey("Win", NexusPrimary, soundPlayer, hapticEnabled, Modifier.weight(1.1f).fillMaxHeight()) {
                hidController.setModifier(HidKeycodes.MOD_LEFT_GUI, it)
            }
            NexusMechKey("Alt", NexusPrimary, soundPlayer, hapticEnabled, Modifier.weight(1.1f).fillMaxHeight()) {
                hidController.setModifier(HidKeycodes.MOD_LEFT_ALT, it)
            }
            NexusMechKey("Space", NexusPrimary, soundPlayer, hapticEnabled, Modifier.weight(4.6f).fillMaxHeight(), isWideThock = true) {
                hidController.setKey(HidKeycodes.KEY_SPACE, it)
            }
            NexusToggleKey("Fn", fnActive, NexusWarning, soundPlayer, hapticEnabled, Modifier.weight(1f).fillMaxHeight(), onToggleFn)
            NexusMechKey("◀", NexusPrimary, soundPlayer, hapticEnabled, Modifier.weight(1f).fillMaxHeight()) {
                hidController.setKey(HidKeycodes.KEY_LEFT, it)
            }
            NexusMechKey("▼", NexusPrimary, soundPlayer, hapticEnabled, Modifier.weight(1f).fillMaxHeight()) {
                hidController.setKey(HidKeycodes.KEY_DOWN, it)
            }
            NexusMechKey("▶", NexusPrimary, soundPlayer, hapticEnabled, Modifier.weight(1f).fillMaxHeight()) {
                hidController.setKey(HidKeycodes.KEY_RIGHT, it)
            }
        }
    }
}

@Composable
private fun FunctionKeyboardBody(
    hidController: BluetoothHidController,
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
                        hidController.setKey(k.code, it)
                    }
                }
            }
        }
    }
}

@Composable
private fun NumpadBody(
    hidController: BluetoothHidController,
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
                        hidController.setKey(k.code, it)
                    }
                }
            }
        }
    }
}

@Composable
private fun MacrosBody(
    macros: List<MacroAction>,
    soundPlayer: MechanicalSoundPlayer,
    onRunMacro: (MacroAction) -> Unit
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(140.dp),
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(macros) { macro ->
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(NexusCard)
                    .border(1.dp, NexusBorder, RoundedCornerShape(12.dp))
                    .clickable {
                        soundPlayer.playKeyDown(false)
                        onRunMacro(macro)
                    }
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Outlined.Bolt, null, tint = NexusPrimary, modifier = Modifier.size(16.dp))
                    Text(macro.name, color = NexusTextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
                Text(macro.shortcutLabel, color = NexusPrimary, fontSize = 11.sp, fontWeight = FontWeight.Medium)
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
