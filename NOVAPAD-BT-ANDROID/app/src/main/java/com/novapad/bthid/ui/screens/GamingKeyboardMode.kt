package com.novapad.bthid.ui.screens

import android.content.res.Configuration
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.changedToDownIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novapad.bthid.audio.MechanicalSoundPlayer
import com.novapad.bthid.bluetooth.BluetoothHidController
import com.novapad.bthid.bluetooth.HidConnectionState
import com.novapad.bthid.bluetooth.HidKeycodes
import com.novapad.bthid.core.input.GamingKeyboardInputEngine
import com.novapad.bthid.features.protools.*
import com.novapad.bthid.ui.components.LaptopKeyRole
import com.novapad.bthid.ui.components.LaptopKeyboardColors
import com.novapad.bthid.ui.theme.*
import kotlinx.coroutines.launch

private data class GamingKeyDef(
    val id: String,
    val defaultLabel: String,
    val defaultCode: Byte,
    val isModifier: Boolean = false,
    val isWideThock: Boolean = false,
    val isMovementAccent: Boolean = false,
    val isDangerAccent: Boolean = false
)

private data class ResolvedGamingKey(
    val def: GamingKeyDef,
    val label: String,
    val binding: GamingKeyboardInputEngine.KeyBinding,
    val macroId: String?,
    val visible: Boolean
)

private val PRESET_REMAP_KEYS = listOf(
    Triple("W", HidKeycodes.KEY_W, false),
    Triple("A", HidKeycodes.KEY_A, false),
    Triple("S", HidKeycodes.KEY_S, false),
    Triple("D", HidKeycodes.KEY_D, false),
    Triple("Q", HidKeycodes.KEY_Q, false),
    Triple("E", HidKeycodes.KEY_E, false),
    Triple("R", HidKeycodes.KEY_R, false),
    Triple("F", HidKeycodes.KEY_F, false),
    Triple("G", HidKeycodes.KEY_G, false),
    Triple("C", HidKeycodes.KEY_C, false),
    Triple("V", HidKeycodes.KEY_V, false),
    Triple("X", HidKeycodes.KEY_X, false),
    Triple("Z", HidKeycodes.KEY_Z, false),
    Triple("Space", HidKeycodes.KEY_SPACE, false),
    Triple("Shift", HidKeycodes.MOD_LEFT_SHIFT, true),
    Triple("Ctrl", HidKeycodes.MOD_LEFT_CTRL, true),
    Triple("Alt", HidKeycodes.MOD_LEFT_ALT, true),
    Triple("Tab", HidKeycodes.KEY_TAB, false),
    Triple("Esc", HidKeycodes.KEY_ESC, false),
    Triple("Enter", HidKeycodes.KEY_ENTER, false),
    Triple("Caps", HidKeycodes.KEY_CAPS_LOCK, false),
    Triple("Back", HidKeycodes.KEY_BACKSPACE, false)
)

private val GAMING_COLOR_PRESETS = listOf(
    0xFF39FF14L,
    0xFF00E5FFL,
    0xFFFFB020L,
    0xFFFF4545L,
    0xFFBB86FCL
)

@Composable
fun GamingKeyboardBody(
    hidController: BluetoothHidController,
    soundPlayer: MechanicalSoundPlayer,
    proToolsRepo: ProToolsRepository,
    macroEngine: MacroEngine,
    globalHapticEnabled: Boolean,
    onOpenLayoutStudio: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val connectionState by hidController.connectionState.collectAsState()

    val profile = proToolsRepo.activeGamingProfile()
    val accentColor = Color(profile.accentColorHex)
    val effectiveHaptic = globalHapticEnabled && profile.hapticEnabled

    val engine = remember { GamingKeyboardInputEngine() }
    var pressedKeyIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var activePointerCount by remember { mutableIntStateOf(0) }

    var isCustomizing by remember { mutableStateOf(false) }
    var editingKey by remember { mutableStateOf<ResolvedGamingKey?>(null) }
    var showAddShortcutDialog by remember { mutableStateOf(false) }

    val keyBounds = remember { mutableStateMapOf<String, Rect>() }
    var containerTopLeft by remember { mutableStateOf(Offset.Zero) }

    fun forceGlobalRelease() {
        val snap = engine.releaseAll(force = true)
        if (snap != null) {
            hidController.sendKeyboardSnapshot(snap.modifiers, snap.keys)
        } else {
            hidController.releaseAllKeys()
        }
        pressedKeyIds = emptySet()
        activePointerCount = 0
    }

    // Input safety: release all keys on orientation change, screen close, or BT disconnect
    DisposableEffect(isLandscape, profile.id) {
        onDispose {
            forceGlobalRelease()
        }
    }

    LaunchedEffect(connectionState) {
        if (connectionState != HidConnectionState.CONNECTED) {
            forceGlobalRelease()
        }
    }

    // Core Gaming Keys
    val keyDefs = remember {
        mapOf(
            "gk_w" to GamingKeyDef("gk_w", "W", HidKeycodes.KEY_W, isMovementAccent = true),
            "gk_a" to GamingKeyDef("gk_a", "A", HidKeycodes.KEY_A, isMovementAccent = true),
            "gk_s" to GamingKeyDef("gk_s", "S", HidKeycodes.KEY_S, isMovementAccent = true),
            "gk_d" to GamingKeyDef("gk_d", "D", HidKeycodes.KEY_D, isMovementAccent = true),
            "gk_up" to GamingKeyDef("gk_up", "▲", HidKeycodes.KEY_UP, isMovementAccent = true),
            "gk_left" to GamingKeyDef("gk_left", "◀", HidKeycodes.KEY_LEFT, isMovementAccent = true),
            "gk_down" to GamingKeyDef("gk_down", "▼", HidKeycodes.KEY_DOWN, isMovementAccent = true),
            "gk_right" to GamingKeyDef("gk_right", "▶", HidKeycodes.KEY_RIGHT, isMovementAccent = true),
            "gk_space" to GamingKeyDef("gk_space", "SPACE", HidKeycodes.KEY_SPACE, isWideThock = true),
            "gk_shift" to GamingKeyDef("gk_shift", "SHIFT", HidKeycodes.MOD_LEFT_SHIFT, isModifier = true),
            "gk_ctrl" to GamingKeyDef("gk_ctrl", "CTRL", HidKeycodes.MOD_LEFT_CTRL, isModifier = true),
            "gk_alt" to GamingKeyDef("gk_alt", "ALT", HidKeycodes.MOD_LEFT_ALT, isModifier = true),
            "gk_tab" to GamingKeyDef("gk_tab", "TAB", HidKeycodes.KEY_TAB),
            "gk_esc" to GamingKeyDef("gk_esc", "ESC", HidKeycodes.KEY_ESC, isDangerAccent = true),
            "gk_enter" to GamingKeyDef("gk_enter", "ENTER", HidKeycodes.KEY_ENTER, isWideThock = true),
            "gk_caps" to GamingKeyDef("gk_caps", "CAPS", HidKeycodes.KEY_CAPS_LOCK),
            "gk_back" to GamingKeyDef("gk_back", "⌫", HidKeycodes.KEY_BACKSPACE),
            "gk_q" to GamingKeyDef("gk_q", "Q", HidKeycodes.KEY_Q),
            "gk_e" to GamingKeyDef("gk_e", "E", HidKeycodes.KEY_E),
            "gk_r" to GamingKeyDef("gk_r", "R", HidKeycodes.KEY_R),
            "gk_f" to GamingKeyDef("gk_f", "F", HidKeycodes.KEY_F),
            "gk_g" to GamingKeyDef("gk_g", "G", HidKeycodes.KEY_G),
            "gk_1" to GamingKeyDef("gk_1", "1", HidKeycodes.KEY_1),
            "gk_2" to GamingKeyDef("gk_2", "2", HidKeycodes.KEY_2),
            "gk_3" to GamingKeyDef("gk_3", "3", HidKeycodes.KEY_3),
            "gk_4" to GamingKeyDef("gk_4", "4", HidKeycodes.KEY_4),
            "gk_5" to GamingKeyDef("gk_5", "5", HidKeycodes.KEY_5),
            "gk_6" to GamingKeyDef("gk_6", "6", HidKeycodes.KEY_6),
            "gk_7" to GamingKeyDef("gk_7", "7", HidKeycodes.KEY_7),
            "gk_8" to GamingKeyDef("gk_8", "8", HidKeycodes.KEY_8),
            "gk_9" to GamingKeyDef("gk_9", "9", HidKeycodes.KEY_9),
            "gk_f1" to GamingKeyDef("gk_f1", "F1", HidKeycodes.KEY_F1),
            "gk_f2" to GamingKeyDef("gk_f2", "F2", HidKeycodes.KEY_F2),
            "gk_f3" to GamingKeyDef("gk_f3", "F3", HidKeycodes.KEY_F3),
            "gk_f4" to GamingKeyDef("gk_f4", "F4", HidKeycodes.KEY_F4)
        )
    }

    fun resolveKey(id: String): ResolvedGamingKey {
        val def = keyDefs.getValue(id)
        val override = profile.keyAssignments[id]
        val hidden = id in profile.hiddenKeyIds
        val label = override?.label ?: def.defaultLabel
        val code = override?.keyCode ?: def.defaultCode
        val isMod = override?.isModifier ?: def.isModifier
        return ResolvedGamingKey(
            def = def,
            label = label,
            binding = GamingKeyboardInputEngine.KeyBinding(id, code, isMod),
            macroId = override?.macroId,
            visible = !hidden
        )
    }

    val resolvedById = remember(profile) {
        val map = mutableMapOf<String, ResolvedGamingKey>()
        keyDefs.keys.forEach { map[it] = resolveKey(it) }
        profile.customShortcuts.forEach { sc ->
            val def = GamingKeyDef(sc.id, sc.label, sc.keyCode, sc.isModifier)
            map[sc.id] = ResolvedGamingKey(
                def = def,
                label = sc.label,
                binding = GamingKeyboardInputEngine.KeyBinding(sc.id, sc.keyCode, sc.isModifier),
                macroId = sc.macroId,
                visible = sc.id !in profile.hiddenKeyIds
            )
        }
        map.toMap()
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        // ── Gaming Mode Toolbar: Profiles + Quick Toggles + Customize ─────
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            proToolsRepo.gamingProfiles.forEach { gp ->
                val selected = gp.id == profile.id
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) accentColor.copy(alpha = 0.20f) else NexusSurface)
                        .border(1.dp, if (selected) accentColor else NexusBorder, RoundedCornerShape(8.dp))
                        .clickable {
                            forceGlobalRelease()
                            proToolsRepo.selectGamingProfile(gp.id)
                        }
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = gp.name,
                        color = if (selected) accentColor else NexusTextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Optional 1-9 & Fn Row toggles
            GamingChipToggle("1–9", profile.showNumberRow, accentColor) {
                proToolsRepo.updateGamingProfile(profile.copy(showNumberRow = !profile.showNumberRow))
            }
            GamingChipToggle("F1–F4", profile.showFunctionRow, accentColor) {
                proToolsRepo.updateGamingProfile(profile.copy(showFunctionRow = !profile.showFunctionRow))
            }
            GamingChipToggle("Customize", isCustomizing, NexusWarning) {
                forceGlobalRelease()
                isCustomizing = !isCustomizing
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(NexusSurface)
                    .border(1.dp, NexusBorder, RoundedCornerShape(8.dp))
                    .clickable {
                        forceGlobalRelease()
                        onOpenLayoutStudio()
                    }
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text("Studio", color = NexusTextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }

            if (activePointerCount > 0) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(NexusError.copy(alpha = 0.2f))
                        .border(1.dp, NexusError, RoundedCornerShape(8.dp))
                        .clickable { forceGlobalRelease() }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text("${activePointerCount}x Active · Reset", color = NexusError, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // ── Optional Customization Bar ────────────────────────────────────
        if (isCustomizing) {
            GamingCustomizationPanel(
                profile = profile,
                accentColor = accentColor,
                onUpdate = { proToolsRepo.updateGamingProfile(it) },
                onAddShortcut = { showAddShortcutDialog = true },
                onRestoreDefaults = {
                    proToolsRepo.restoreDefaultGamingProfile(profile.id)
                }
            )
        }

        // ── Multi-Touch Gaming Surface ────────────────────────────────────
        val spacing = profile.keySpacingDp.dp
        val keyHeightScale = profile.keyScale

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .onGloballyPositioned { coords ->
                    containerTopLeft = coords.positionInRoot()
                }
                .pointerInput(isCustomizing, profile.id, resolvedById) {
                    if (isCustomizing) return@pointerInput
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            var snapshotToEmit: GamingKeyboardInputEngine.HidKeyboardSnapshot? = null
                            val isCancelEvent = event.type == PointerEventType.Exit

                            for (change in event.changes) {
                                val pid = change.id.value
                                if (!isCancelEvent && change.pressed) {
                                    if (change.changedToDownIgnoreConsumed() || !engine.hasPointer(pid)) {
                                        val hit = findHitKey(change.position, keyBounds, resolvedById)
                                        if (hit != null) {
                                            if (hit.macroId != null) {
                                                if (change.changedToDownIgnoreConsumed()) {
                                                    val macro = proToolsRepo.macroSequences.firstOrNull { it.id == hit.macroId }
                                                    if (macro != null) {
                                                        soundPlayer.playKeyDown(false)
                                                        if (effectiveHaptic) {
                                                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_PRESS)
                                                        }
                                                        scope.launch { macroEngine.execute(macro) }
                                                    }
                                                }
                                            } else {
                                                val snap = engine.onPointerDown(pid, hit.binding)
                                                if (snap != null) {
                                                    snapshotToEmit = snap
                                                    soundPlayer.playKeyDown(hit.def.isWideThock)
                                                    if (effectiveHaptic) {
                                                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_PRESS)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    change.consume()
                                } else {
                                    val snap = engine.onPointerUpOrCancel(pid)
                                    if (snap != null) {
                                        snapshotToEmit = snap
                                        soundPlayer.playKeyUp()
                                        if (effectiveHaptic) {
                                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_RELEASE)
                                        }
                                    }
                                    change.consume()
                                }
                            }

                            if (isCancelEvent) {
                                val snap = engine.releaseAll()
                                if (snap != null) snapshotToEmit = snap
                            }

                            snapshotToEmit?.let { snap ->
                                hidController.sendKeyboardSnapshot(snap.modifiers, snap.keys)
                            }
                            val nextPressed = engine.pressedKeyIds()
                            if (nextPressed != pressedKeyIds) {
                                pressedKeyIds = nextPressed
                            }
                            activePointerCount = engine.activePointerCount()
                        }
                    }
                }
        ) {
            val renderKey: @Composable (String, Modifier) -> Unit = { id, mod ->
                val resolved = resolvedById[id]
                if (resolved != null && (resolved.visible || isCustomizing)) {
                    GamingKeyCap(
                        key = resolved,
                        isPressed = resolved.def.id in pressedKeyIds,
                        isCustomizing = isCustomizing,
                        accentColor = accentColor,
                        opacity = profile.keyOpacity,
                        modifier = mod.onGloballyPositioned { coords ->
                            keyBounds[id] = coords.boundsInRoot().translate(-containerTopLeft.x, -containerTopLeft.y)
                        },
                        onCustomizeClick = { editingKey = resolved }
                    )
                } else {
                    Spacer(modifier = mod)
                }
            }

            if (isLandscape) {
                LandscapeGamingLayout(
                    profile = profile,
                    spacing = spacing,
                    keyScale = keyHeightScale,
                    renderKey = renderKey
                )
            } else {
                PortraitGamingLayout(
                    profile = profile,
                    spacing = spacing,
                    keyScale = keyHeightScale,
                    renderKey = renderKey
                )
            }
        }
    }

    // ── Key Reassignment / Visibility / Macro Dialog ──────────────────────
    val targetEdit = editingKey
    if (targetEdit != null) {
        GamingKeyEditorDialog(
            key = targetEdit,
            isHidden = targetEdit.def.id in profile.hiddenKeyIds,
            macros = proToolsRepo.macroSequences,
            onDismiss = { editingKey = null },
            onToggleHidden = {
                val nextHidden = profile.hiddenKeyIds.toMutableSet()
                if (targetEdit.def.id in nextHidden) nextHidden.remove(targetEdit.def.id)
                else nextHidden.add(targetEdit.def.id)
                proToolsRepo.updateGamingProfile(profile.copy(hiddenKeyIds = nextHidden))
                editingKey = null
            },
            onAssignKey = { label, code, isMod ->
                val nextAssign = profile.keyAssignments.toMutableMap()
                nextAssign[targetEdit.def.id] = GamingKeyAssignment(label, code, isMod, macroId = null)
                proToolsRepo.updateGamingProfile(profile.copy(keyAssignments = nextAssign))
                editingKey = null
            },
            onAssignMacro = { macro ->
                val nextAssign = profile.keyAssignments.toMutableMap()
                nextAssign[targetEdit.def.id] = GamingKeyAssignment(
                    label = macro.name.take(6),
                    keyCode = HidKeycodes.KEY_SPACE,
                    isModifier = false,
                    macroId = macro.id
                )
                proToolsRepo.updateGamingProfile(profile.copy(keyAssignments = nextAssign))
                editingKey = null
            }
        )
    }

    if (showAddShortcutDialog) {
        AddGamingShortcutDialog(
            onDismiss = { showAddShortcutDialog = false },
            onAdd = { label, code, isMod ->
                val next = profile.customShortcuts + GamingShortcutKey(
                    label = label,
                    keyCode = code,
                    isModifier = isMod
                )
                proToolsRepo.updateGamingProfile(profile.copy(customShortcuts = next))
                showAddShortcutDialog = false
            }
        )
    }
}

@Composable
private fun LandscapeGamingLayout(
    profile: GamingKeyboardProfile,
    spacing: Dp,
    keyScale: Float,
    renderKey: @Composable (String, Modifier) -> Unit
) {
    val keyHeight = (46f * keyScale).coerceIn(34f, 64f).dp

    Row(
        modifier = Modifier.fillMaxSize(),
        horizontalArrangement = Arrangement.spacedBy(spacing * 1.5f)
    ) {
        // ── LEFT: WASD Cluster + Shift / Ctrl / Tab / Alt ─────────────────
        Column(
            modifier = Modifier.weight(1.1f).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(spacing, Alignment.CenterVertically)
        ) {
            Row(modifier = Modifier.fillMaxWidth().height(keyHeight), horizontalArrangement = Arrangement.spacedBy(spacing)) {
                renderKey("gk_tab", Modifier.weight(1f).fillMaxHeight())
                renderKey("gk_w", Modifier.weight(1.1f).fillMaxHeight())
                Spacer(Modifier.weight(1f))
            }
            Row(modifier = Modifier.fillMaxWidth().height(keyHeight), horizontalArrangement = Arrangement.spacedBy(spacing)) {
                renderKey("gk_a", Modifier.weight(1f).fillMaxHeight())
                renderKey("gk_s", Modifier.weight(1f).fillMaxHeight())
                renderKey("gk_d", Modifier.weight(1f).fillMaxHeight())
            }
            Row(modifier = Modifier.fillMaxWidth().height(keyHeight), horizontalArrangement = Arrangement.spacedBy(spacing)) {
                renderKey("gk_shift", Modifier.weight(1.2f).fillMaxHeight())
                renderKey("gk_ctrl", Modifier.weight(1f).fillMaxHeight())
                renderKey("gk_alt", Modifier.weight(0.9f).fillMaxHeight())
            }
        }

        // ── CENTRE: Optional Number/Fn Row + Action Shortcuts + Spacebar ───
        Column(
            modifier = Modifier.weight(1.4f).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(spacing, Alignment.Bottom)
        ) {
            if (profile.showNumberRow) {
                Row(
                    modifier = Modifier.fillMaxWidth().height((34f * keyScale).coerceIn(28f, 46f).dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    listOf("gk_1", "gk_2", "gk_3", "gk_4", "gk_5", "gk_6", "gk_7", "gk_8", "gk_9").forEach { id ->
                        renderKey(id, Modifier.weight(1f).fillMaxHeight())
                    }
                }
            }
            if (profile.showFunctionRow) {
                Row(
                    modifier = Modifier.fillMaxWidth().height((34f * keyScale).coerceIn(28f, 46f).dp),
                    horizontalArrangement = Arrangement.spacedBy(spacing)
                ) {
                    listOf("gk_f1", "gk_f2", "gk_f3", "gk_f4").forEach { id ->
                        renderKey(id, Modifier.weight(1f).fillMaxHeight())
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth().height(keyHeight), horizontalArrangement = Arrangement.spacedBy(spacing)) {
                renderKey("gk_q", Modifier.weight(1f).fillMaxHeight())
                renderKey("gk_e", Modifier.weight(1f).fillMaxHeight())
                renderKey("gk_r", Modifier.weight(1f).fillMaxHeight())
                renderKey("gk_f", Modifier.weight(1f).fillMaxHeight())
                renderKey("gk_g", Modifier.weight(1f).fillMaxHeight())
            }

            if (profile.customShortcuts.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth().height((38f * keyScale).coerceIn(30f, 50f).dp),
                    horizontalArrangement = Arrangement.spacedBy(spacing)
                ) {
                    profile.customShortcuts.take(4).forEach { sc ->
                        renderKey(sc.id, Modifier.weight(1f).fillMaxHeight())
                    }
                }
            }

            renderKey("gk_space", Modifier.fillMaxWidth().height((52f * keyScale).coerceIn(40f, 70f).dp))
        }

        // ── RIGHT: Esc / Caps / Back / Enter + Arrow Keys Cluster ─────────
        Column(
            modifier = Modifier.weight(1.1f).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(spacing, Alignment.CenterVertically)
        ) {
            Row(modifier = Modifier.fillMaxWidth().height(keyHeight), horizontalArrangement = Arrangement.spacedBy(spacing)) {
                renderKey("gk_esc", Modifier.weight(1f).fillMaxHeight())
                renderKey("gk_caps", Modifier.weight(1f).fillMaxHeight())
                renderKey("gk_back", Modifier.weight(1f).fillMaxHeight())
            }
            Row(modifier = Modifier.fillMaxWidth().height(keyHeight), horizontalArrangement = Arrangement.spacedBy(spacing)) {
                Spacer(Modifier.weight(1f))
                renderKey("gk_up", Modifier.weight(1f).fillMaxHeight())
                renderKey("gk_enter", Modifier.weight(1f).fillMaxHeight())
            }
            Row(modifier = Modifier.fillMaxWidth().height(keyHeight), horizontalArrangement = Arrangement.spacedBy(spacing)) {
                renderKey("gk_left", Modifier.weight(1f).fillMaxHeight())
                renderKey("gk_down", Modifier.weight(1f).fillMaxHeight())
                renderKey("gk_right", Modifier.weight(1f).fillMaxHeight())
            }
        }
    }
}

@Composable
private fun PortraitGamingLayout(
    profile: GamingKeyboardProfile,
    spacing: Dp,
    keyScale: Float,
    renderKey: @Composable (String, Modifier) -> Unit
) {
    val rowH = (44f * keyScale).coerceIn(34f, 58f).dp

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(spacing)
    ) {
        if (profile.showNumberRow) {
            Row(
                modifier = Modifier.fillMaxWidth().height((34f * keyScale).coerceIn(28f, 44f).dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                listOf("gk_1", "gk_2", "gk_3", "gk_4", "gk_5", "gk_6", "gk_7", "gk_8", "gk_9").forEach { id ->
                    renderKey(id, Modifier.weight(1f).fillMaxHeight())
                }
            }
        }
        if (profile.showFunctionRow) {
            Row(
                modifier = Modifier.fillMaxWidth().height((34f * keyScale).coerceIn(28f, 44f).dp),
                horizontalArrangement = Arrangement.spacedBy(spacing)
            ) {
                listOf("gk_f1", "gk_f2", "gk_f3", "gk_f4").forEach { id ->
                    renderKey(id, Modifier.weight(1f).fillMaxHeight())
                }
            }
        }

        // Top System & Utility Row
        Row(modifier = Modifier.fillMaxWidth().height(rowH), horizontalArrangement = Arrangement.spacedBy(spacing)) {
            renderKey("gk_esc", Modifier.weight(1f).fillMaxHeight())
            renderKey("gk_tab", Modifier.weight(1f).fillMaxHeight())
            renderKey("gk_caps", Modifier.weight(1f).fillMaxHeight())
            renderKey("gk_back", Modifier.weight(1f).fillMaxHeight())
            renderKey("gk_enter", Modifier.weight(1.2f).fillMaxHeight())
        }

        // Action Keys Row
        Row(modifier = Modifier.fillMaxWidth().height(rowH), horizontalArrangement = Arrangement.spacedBy(spacing)) {
            renderKey("gk_q", Modifier.weight(1f).fillMaxHeight())
            renderKey("gk_e", Modifier.weight(1f).fillMaxHeight())
            renderKey("gk_r", Modifier.weight(1f).fillMaxHeight())
            renderKey("gk_f", Modifier.weight(1f).fillMaxHeight())
            renderKey("gk_g", Modifier.weight(1f).fillMaxHeight())
        }

        // Modifiers + Custom Shortcuts Row
        Row(modifier = Modifier.fillMaxWidth().height(rowH), horizontalArrangement = Arrangement.spacedBy(spacing)) {
            renderKey("gk_shift", Modifier.weight(1.2f).fillMaxHeight())
            renderKey("gk_ctrl", Modifier.weight(1f).fillMaxHeight())
            renderKey("gk_alt", Modifier.weight(1f).fillMaxHeight())
            profile.customShortcuts.take(2).forEach { sc ->
                renderKey(sc.id, Modifier.weight(1f).fillMaxHeight())
            }
        }

        Spacer(Modifier.weight(1f))

        // Lower Thumb Zones: WASD on Left, Arrows on Right
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing * 2f)
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing)) {
                Row(modifier = Modifier.fillMaxWidth().height(rowH), horizontalArrangement = Arrangement.spacedBy(spacing)) {
                    Spacer(Modifier.weight(1f))
                    renderKey("gk_w", Modifier.weight(1f).fillMaxHeight())
                    Spacer(Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth().height(rowH), horizontalArrangement = Arrangement.spacedBy(spacing)) {
                    renderKey("gk_a", Modifier.weight(1f).fillMaxHeight())
                    renderKey("gk_s", Modifier.weight(1f).fillMaxHeight())
                    renderKey("gk_d", Modifier.weight(1f).fillMaxHeight())
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing)) {
                Row(modifier = Modifier.fillMaxWidth().height(rowH), horizontalArrangement = Arrangement.spacedBy(spacing)) {
                    Spacer(Modifier.weight(1f))
                    renderKey("gk_up", Modifier.weight(1f).fillMaxHeight())
                    Spacer(Modifier.weight(1f))
                }
                Row(modifier = Modifier.fillMaxWidth().height(rowH), horizontalArrangement = Arrangement.spacedBy(spacing)) {
                    renderKey("gk_left", Modifier.weight(1f).fillMaxHeight())
                    renderKey("gk_down", Modifier.weight(1f).fillMaxHeight())
                    renderKey("gk_right", Modifier.weight(1f).fillMaxHeight())
                }
            }
        }

        // Bottom Accessible Spacebar
        renderKey("gk_space", Modifier.fillMaxWidth().height((50f * keyScale).coerceIn(40f, 64f).dp))
    }
}

private fun findHitKey(
    pos: Offset,
    bounds: Map<String, Rect>,
    resolvedById: Map<String, ResolvedGamingKey>
): ResolvedGamingKey? {
    for ((id, rect) in bounds) {
        if (rect.contains(pos)) {
            val key = resolvedById[id]
            if (key != null && key.visible) return key
        }
    }
    return null
}

@Composable
private fun GamingKeyCap(
    key: ResolvedGamingKey,
    isPressed: Boolean,
    isCustomizing: Boolean,
    accentColor: Color,
    opacity: Float,
    modifier: Modifier = Modifier,
    onCustomizeClick: () -> Unit
) {
    val role = when {
        key.def.id in setOf("gk_esc", "gk_enter", "gk_up", "gk_down", "gk_left", "gk_right") -> LaptopKeyRole.ACCENT
        key.binding.isModifier || key.def.id in setOf("gk_tab", "gk_caps", "gk_back") -> LaptopKeyRole.MODIFIER
        else -> LaptopKeyRole.NORMAL
    }
    val hiddenAlpha = if (!key.visible && isCustomizing) 0.30f else opacity
    val bgColor = when (role) {
        LaptopKeyRole.NORMAL -> if (isPressed) LaptopKeyboardColors.NormalSurfacePressed else LaptopKeyboardColors.NormalSurface
        LaptopKeyRole.MODIFIER -> if (isPressed) LaptopKeyboardColors.ModifierSurfacePressed else LaptopKeyboardColors.ModifierSurface
        LaptopKeyRole.ACCENT -> if (isPressed) LaptopKeyboardColors.AccentSurfacePressed else LaptopKeyboardColors.AccentSurface
    }
    val bezelColor = when (role) {
        LaptopKeyRole.NORMAL -> LaptopKeyboardColors.NormalBezel
        LaptopKeyRole.MODIFIER -> LaptopKeyboardColors.ModifierBezel
        LaptopKeyRole.ACCENT -> LaptopKeyboardColors.AccentBezel
    }
    val fgColor = when (role) {
        LaptopKeyRole.NORMAL -> LaptopKeyboardColors.NormalText
        LaptopKeyRole.MODIFIER -> LaptopKeyboardColors.ModifierText
        LaptopKeyRole.ACCENT -> LaptopKeyboardColors.AccentText
    }
    val borderColor = when {
        isCustomizing -> NexusWarning
        role == LaptopKeyRole.NORMAL -> LaptopKeyboardColors.NormalBorder
        role == LaptopKeyRole.MODIFIER -> LaptopKeyboardColors.ModifierBorder
        else -> LaptopKeyboardColors.AccentBorder
    }

    Box(
        modifier = modifier
            .alpha(hiddenAlpha)
            .clip(RoundedCornerShape(5.dp))
            .background(bezelColor)
            .padding(bottom = if (isPressed) 1.dp else 3.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(bgColor)
            .border(
                width = if (isCustomizing) 1.5.dp else 1.dp,
                color = borderColor,
                shape = RoundedCornerShape(4.dp)
            )
            .then(if (isCustomizing) Modifier.clickable { onCustomizeClick() } else Modifier),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = key.label,
                color = fgColor,
                fontSize = if (key.label.length > 3) 10.sp else 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Clip
            )
            if (key.macroId != null) {
                Text("MACRO", color = fgColor.copy(alpha = 0.7f), fontSize = 7.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun GamingChipToggle(
    label: String,
    active: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) accent.copy(alpha = 0.22f) else NexusSurface)
            .border(1.dp, if (active) accent else NexusBorder, RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = label,
            color = if (active) accent else NexusTextSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun GamingCustomizationPanel(
    profile: GamingKeyboardProfile,
    accentColor: Color,
    onUpdate: (GamingKeyboardProfile) -> Unit,
    onAddShortcut: () -> Unit,
    onRestoreDefaults: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(NexusSurface)
            .border(1.dp, NexusBorder, RoundedCornerShape(12.dp))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Tap any key below to remap, hide, or assign a Macro", color = NexusWarning, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "+ Shortcut",
                    color = accentColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { onAddShortcut() }.padding(horizontal = 4.dp)
                )
                Text(
                    "Reset",
                    color = NexusError,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { onRestoreDefaults() }.padding(horizontal = 4.dp)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Size ${String.format("%.2f", profile.keyScale)}x", color = NexusTextSecondary, fontSize = 10.sp)
                Slider(
                    value = profile.keyScale,
                    onValueChange = { onUpdate(profile.copy(keyScale = it)) },
                    valueRange = 0.75f..1.30f,
                    modifier = Modifier.height(24.dp),
                    colors = SliderDefaults.colors(thumbColor = accentColor, activeTrackColor = accentColor)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("Spacing ${profile.keySpacingDp.toInt()}dp", color = NexusTextSecondary, fontSize = 10.sp)
                Slider(
                    value = profile.keySpacingDp,
                    onValueChange = { onUpdate(profile.copy(keySpacingDp = it)) },
                    valueRange = 2f..10f,
                    modifier = Modifier.height(24.dp),
                    colors = SliderDefaults.colors(thumbColor = accentColor, activeTrackColor = accentColor)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("Opacity ${(profile.keyOpacity * 100).toInt()}%", color = NexusTextSecondary, fontSize = 10.sp)
                Slider(
                    value = profile.keyOpacity,
                    onValueChange = { onUpdate(profile.copy(keyOpacity = it)) },
                    valueRange = 0.45f..1.0f,
                    modifier = Modifier.height(24.dp),
                    colors = SliderDefaults.colors(thumbColor = accentColor, activeTrackColor = accentColor)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Key Accent:", color = NexusTextSecondary, fontSize = 10.sp)
            GAMING_COLOR_PRESETS.forEach { hex ->
                val c = Color(hex)
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(c)
                        .border(if (profile.accentColorHex == hex) 2.dp else 0.dp, Color.White, CircleShape)
                        .clickable { onUpdate(profile.copy(accentColorHex = hex)) }
                )
            }
            Spacer(Modifier.weight(1f))
            Text(
                text = if (profile.hapticEnabled) "Haptic: ON" else "Haptic: OFF",
                color = if (profile.hapticEnabled) accentColor else NexusTextSecondary,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { onUpdate(profile.copy(hapticEnabled = !profile.hapticEnabled)) }
            )
        }
    }
}

@Composable
private fun GamingKeyEditorDialog(
    key: ResolvedGamingKey,
    isHidden: Boolean,
    macros: List<MacroSequence>,
    onDismiss: () -> Unit,
    onToggleHidden: () -> Unit,
    onAssignKey: (String, Byte, Boolean) -> Unit,
    onAssignMacro: (MacroSequence) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NexusSurface,
        title = {
            Text("Edit Key: ${key.label}", color = NexusTextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onToggleHidden,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (isHidden) "Show This Key" else "Hide This Key", color = NexusWarning)
                }

                Text("REASSIGN KEY", color = NexusTextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                PRESET_REMAP_KEYS.chunked(4).forEach { chunk ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        chunk.forEach { (lbl, code, isMod) ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(NexusCard)
                                    .border(1.dp, NexusBorder, RoundedCornerShape(6.dp))
                                    .clickable { onAssignKey(lbl, code, isMod) }
                                    .padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(lbl, color = NexusTextPrimary, fontSize = 11.sp, maxLines = 1)
                            }
                        }
                    }
                }

                if (macros.isNotEmpty()) {
                    Text("ASSIGN MACRO", color = NexusTextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    macros.take(6).forEach { m ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(NexusCard)
                                .border(1.dp, NexusBorder, RoundedCornerShape(8.dp))
                                .clickable { onAssignMacro(m) }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text("${m.name} (${m.description})", color = NexusPrimary, fontSize = 11.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = NexusTextSecondary)
            }
        }
    )
}

@Composable
private fun AddGamingShortcutDialog(
    onDismiss: () -> Unit,
    onAdd: (String, Byte, Boolean) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NexusSurface,
        title = { Text("Add Custom Shortcut Key", color = NexusTextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PRESET_REMAP_KEYS.chunked(4).forEach { chunk ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        chunk.forEach { (lbl, code, isMod) ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(NexusCard)
                                    .border(1.dp, NexusBorder, RoundedCornerShape(6.dp))
                                    .clickable { onAdd(lbl, code, isMod) }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(lbl, color = NexusPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = NexusTextSecondary) }
        }
    )
}

@Composable
fun CustomKeyboardBody(
    hidController: BluetoothHidController,
    soundPlayer: MechanicalSoundPlayer,
    proToolsRepo: ProToolsRepository,
    macroEngine: MacroEngine,
    hapticEnabled: Boolean,
    onOpenLayoutStudio: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val profile = proToolsRepo.activeGamingProfile()

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Custom Shortcuts & Macro Deck (${profile.name})",
                color = NexusTextSecondary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            OutlinedButton(
                onClick = onOpenLayoutStudio,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Icon(Icons.Outlined.DashboardCustomize, null, tint = NexusPrimary, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("Open Layout Studio", color = NexusPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }

        LazyVerticalGrid(
            columns = GridCells.Adaptive(136.dp),
            modifier = Modifier.fillMaxWidth().weight(1f),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(profile.customShortcuts) { sc ->
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(NexusCard)
                        .border(1.dp, Color(profile.accentColorHex).copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                        .clickable {
                            soundPlayer.playKeyDown(false)
                            if (hapticEnabled) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_PRESS)
                            if (sc.isModifier) {
                                hidController.setModifier(sc.keyCode, true)
                                hidController.setModifier(sc.keyCode, false)
                            } else {
                                hidController.sendKeyTap(sc.keyCode)
                            }
                        }
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(sc.label, color = Color(profile.accentColorHex), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text("Custom Key", color = NexusTextSecondary, fontSize = 10.sp)
                }
            }

            items(proToolsRepo.macroSequences) { macro ->
                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(NexusCard)
                        .border(1.dp, NexusBorder, RoundedCornerShape(12.dp))
                        .clickable {
                            soundPlayer.playKeyDown(false)
                            if (hapticEnabled) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_PRESS)
                            scope.launch { macroEngine.execute(macro) }
                        }
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Outlined.Bolt, null, tint = NexusPrimary, modifier = Modifier.size(16.dp))
                        Text(macro.name, color = NexusTextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(macro.description, color = NexusPrimary, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
