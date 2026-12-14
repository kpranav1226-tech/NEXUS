package com.novapad.bthid.ecosystem.mobile

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.projection.MediaProjectionManager
import android.provider.Settings
import android.util.Base64
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novapad.bthid.bluetooth.BluetoothHidController
import com.novapad.bthid.bluetooth.HidConnectionState
import com.novapad.bthid.bluetooth.HidKeycodes
import kotlinx.coroutines.launch
import com.novapad.bthid.ecosystem.NexusEcosystemCoordinator
import com.novapad.bthid.ecosystem.TransferDirection
import com.novapad.bthid.ecosystem.TransferState
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
fun MobileRemoteControlScreen(
    hidController: BluetoothHidController,
    coordinator: NexusEcosystemCoordinator,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val btState by hidController.connectionState.collectAsState()
    val eco by coordinator.uiState.collectAsState()
    var selectedMode by remember { mutableIntStateOf(0) } // 0=Touchpad, 1=Navigation, 2=Keyboard
    var textInput by remember { mutableStateOf("") }
    var showAccessibilityDisclosure by remember { mutableStateOf(false) }

    if (showAccessibilityDisclosure) {
        AccessibilityDisclosureDialog(
            onDismiss = { showAccessibilityDisclosure = false },
            onAccept = {
                showAccessibilityDisclosure = false
                context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MobileColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        NexusTopBar(
            title = "Remote Control",
            onBack = onBack,
            trailingIcon = Icons.Outlined.MoreVert,
            onTrailingClick = onOpenSettings
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            NexusSegmentedControl(
                options = listOf("Touchpad", "Navigation", "Keyboard", "Air Mouse"),
                selectedIndex = selectedMode,
                onSelect = { selectedMode = it }
            )

            when (selectedMode) {
                0 -> {
                    // Touchpad surface
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(RoundedCornerShape(18.dp))
                            .background(MobileColors.Card)
                            .border(1.dp, MobileColors.Border, RoundedCornerShape(18.dp))
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onTap = {
                                        if (btState == HidConnectionState.CONNECTED) {
                                            hidController.tapMouseButton(0)
                                        } else {
                                            coordinator.sendPeerPointerClick(0.5f, 0.5f)
                                        }
                                    },
                                    onDoubleTap = { hidController.doubleTapMouseButton(0) }
                                )
                            }
                            .pointerInput(Unit) {
                                detectDragGestures { change, dragAmount ->
                                    change.consume()
                                    val dx = dragAmount.x.roundToInt().coerceIn(-45, 45)
                                    val dy = dragAmount.y.roundToInt().coerceIn(-45, 45)
                                    if (btState == HidConnectionState.CONNECTED && (dx != 0 || dy != 0)) {
                                        hidController.moveMouse(dx, dy)
                                    } else if (dx != 0 || dy != 0) {
                                        coordinator.sendPeerPointerMove(dx / 45f, dy / 45f)
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                Icons.Outlined.TouchApp,
                                contentDescription = "Touchpad",
                                tint = MobileColors.Cyan,
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(Modifier.height(10.dp))
                            Text("Swipe to move", color = MobileColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Tap for click • Double tap to open",
                                color = MobileColors.TextSecondary,
                                fontSize = 12.sp
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                when {
                                    eco.lastInputError != null -> eco.lastInputError!!
                                    btState == HidConnectionState.CONNECTED -> "HID Connected"
                                    eco.activeTarget != null -> "Wi-Fi Peer Touchpad Ready"
                                    else -> "Connect Bluetooth HID or Wi-Fi Peer"
                                },
                                color = when {
                                    eco.lastInputError != null -> MobileColors.Warning
                                    btState == HidConnectionState.CONNECTED || eco.activeTarget != null -> MobileColors.Connected
                                    else -> MobileColors.TextSecondary
                                },
                                fontSize = 11.sp
                            )
                        }
                    }

                    // Bottom 3 mouse button tiles matching reference
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        RemoteMouseButtonTile(
                            label = "Left",
                            icon = Icons.Outlined.Mouse,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                if (btState == HidConnectionState.CONNECTED) {
                                    hidController.tapMouseButton(0)
                                } else {
                                    coordinator.sendPeerPointerClick(0.5f, 0.5f)
                                }
                            }
                        )
                        RemoteMouseButtonTile(
                            label = "Middle",
                            icon = Icons.Outlined.UnfoldMore,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                if (btState == HidConnectionState.CONNECTED) {
                                    hidController.tapMouseButton(2)
                                } else {
                                    coordinator.sendPeerPointerClick(0.5f, 0.5f)
                                }
                            }
                        )
                        RemoteMouseButtonTile(
                            label = "Right",
                            icon = Icons.Outlined.Mouse,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                if (btState == HidConnectionState.CONNECTED) {
                                    hidController.tapMouseButton(1)
                                } else {
                                    coordinator.sendPeerPointerClick(0.5f, 0.5f)
                                }
                            }
                        )
                    }
                }

                1 -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(RoundedCornerShape(18.dp))
                            .background(MobileColors.Card)
                            .border(1.dp, MobileColors.Border, RoundedCornerShape(18.dp))
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Text(
                            "Android Navigation Controls",
                            color = MobileColors.TextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                        Text(
                            "System Back/Home/Recents on another Android phone require Bluetooth HID keyboard/consumer support or an authorized target-side service. Ordinary apps cannot inject unrestricted system touches.",
                            color = MobileColors.TextSecondary,
                            fontSize = 12.sp,
                            lineHeight = 17.sp
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            NexusSecondaryButton(
                                text = "Back",
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    if (btState == HidConnectionState.CONNECTED) {
                                        hidController.setKey(HidKeycodes.KEY_ESC, true)
                                        hidController.setKey(HidKeycodes.KEY_ESC, false)
                                    } else {
                                        coordinator.sendPeerNavAction("BACK") { err ->
                                            Toast.makeText(context, err, Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            )
                            NexusSecondaryButton(
                                text = "Home",
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    if (btState == HidConnectionState.CONNECTED) {
                                        hidController.setKey(HidKeycodes.KEY_HOME, true)
                                        hidController.setKey(HidKeycodes.KEY_HOME, false)
                                    } else {
                                        coordinator.sendPeerNavAction("HOME") { err ->
                                            Toast.makeText(context, err, Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            )
                            NexusSecondaryButton(
                                text = "Recents",
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    if (btState == HidConnectionState.CONNECTED) {
                                        hidController.setModifier(HidKeycodes.MOD_LEFT_ALT, true)
                                        hidController.setKey(HidKeycodes.KEY_TAB, true)
                                        hidController.setKey(HidKeycodes.KEY_TAB, false)
                                        hidController.setModifier(HidKeycodes.MOD_LEFT_ALT, false)
                                    } else {
                                        coordinator.sendPeerNavAction("RECENTS") { err ->
                                            Toast.makeText(context, err, Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            )
                        }
                        if (!eco.peerAccessibilityEnabled && eco.activeTarget != null) {
                            NexusSecondaryButton(
                                text = "Open Accessibility Settings",
                                icon = Icons.Outlined.AccessibilityNew,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = { showAccessibilityDisclosure = true }
                            )
                        }
                    }
                }

                2 -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(RoundedCornerShape(18.dp))
                            .background(MobileColors.Card)
                            .border(1.dp, MobileColors.Border, RoundedCornerShape(18.dp))
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            "Remote Keyboard",
                            color = MobileColors.TextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                        NexusConnectionIndicator(
                            connected = btState == HidConnectionState.CONNECTED || eco.activeTarget != null,
                            label = if (btState == HidConnectionState.CONNECTED) "HID Keyboard Ready" else "Target: ${eco.activeTarget?.displayName ?: "Not connected"}"
                        )
                        OutlinedTextField(
                            value = textInput,
                            onValueChange = { textInput = it },
                            label = { Text("Type text to send") },
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 3
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NexusSecondaryButton(
                                text = "Backspace",
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    if (btState == HidConnectionState.CONNECTED) {
                                        hidController.setKey(HidKeycodes.KEY_BACKSPACE, true)
                                        hidController.setKey(HidKeycodes.KEY_BACKSPACE, false)
                                    } else {
                                        coordinator.sendPeerKeyboardInput("", specialKey = "BACKSPACE")
                                    }
                                }
                            )
                            NexusSecondaryButton(
                                text = "Tab",
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    if (btState == HidConnectionState.CONNECTED) {
                                        hidController.setKey(HidKeycodes.KEY_TAB, true)
                                        hidController.setKey(HidKeycodes.KEY_TAB, false)
                                    } else {
                                        coordinator.sendPeerKeyboardInput("\t")
                                    }
                                }
                            )
                            NexusSecondaryButton(
                                text = "Enter",
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    if (btState == HidConnectionState.CONNECTED) {
                                        hidController.setKey(HidKeycodes.KEY_ENTER, true)
                                        hidController.setKey(HidKeycodes.KEY_ENTER, false)
                                    } else {
                                        coordinator.sendPeerKeyboardInput("\n")
                                    }
                                }
                            )
                        }
                        NexusPrimaryButton(
                            text = "Send Text",
                            icon = Icons.Outlined.Send,
                            enabled = textInput.isNotEmpty(),
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                val toSend = textInput
                                if (btState == HidConnectionState.CONNECTED) {
                                    textInput = ""
                                    scope.launch { hidController.typeText(toSend) }
                                } else if (eco.activeTarget != null) {
                                    coordinator.sendPeerKeyboardInput(toSend) { ok, err ->
                                        if (ok) {
                                            textInput = ""
                                        } else {
                                            Toast.makeText(context, err ?: "No focused input field", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                } else {
                                    Toast.makeText(context, "Connect Bluetooth HID or an Android Peer", Toast.LENGTH_SHORT).show()
                                }
                            }
                        )
                    }
                }

                else -> {
                    var airActive by remember { mutableStateOf(false) }
                    var precisionMode by remember { mutableStateOf(false) }
                    var airSensitivity by remember { mutableFloatStateOf(1.0f) }

                    DisposableEffect(airActive, precisionMode, airSensitivity) {
                        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
                        val gyro = sm?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
                        var lastSentMs = 0L
                        val listener = object : SensorEventListener {
                            override fun onSensorChanged(event: SensorEvent) {
                                val now = System.currentTimeMillis()
                                if (now - lastSentMs < 35L) return
                                val dx = -event.values[2]
                                val dy = -event.values[0]
                                if (kotlin.math.abs(dx) < 0.04f && kotlin.math.abs(dy) < 0.04f) return
                                lastSentMs = now
                                val mult = (if (precisionMode) 0.45f else 1.0f) * airSensitivity
                                if (btState == HidConnectionState.CONNECTED) {
                                    hidController.moveMouse((dx * 22f * mult).roundToInt(), (dy * 22f * mult).roundToInt())
                                } else {
                                    coordinator.sendPeerPointerMove((dx * mult).coerceIn(-1f, 1f), (dy * mult).coerceIn(-1f, 1f))
                                }
                            }
                            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
                        }
                        if (airActive && gyro != null) {
                            sm.registerListener(listener, gyro, SensorManager.SENSOR_DELAY_GAME)
                        }
                        onDispose {
                            sm?.unregisterListener(listener)
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(RoundedCornerShape(18.dp))
                            .background(MobileColors.Card)
                            .border(1.dp, MobileColors.Border, RoundedCornerShape(18.dp))
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Air Mouse (Wi-Fi & Bluetooth)", color = MobileColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(
                            if (airActive) "Gyroscope tracking active" else "Paused — tap Start Air Mouse",
                            color = if (airActive) MobileColors.Connected else MobileColors.TextSecondary,
                            fontSize = 12.sp
                        )
                        Text("Sensitivity: ${"%.1f".format(airSensitivity)}x", color = MobileColors.TextPrimary, fontSize = 12.sp)
                        Slider(value = airSensitivity, onValueChange = { airSensitivity = it }, valueRange = 0.4f..2.5f)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text("Precision Mode", color = MobileColors.TextPrimary, fontSize = 13.sp)
                            Switch(checked = precisionMode, onCheckedChange = { precisionMode = it })
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            NexusSecondaryButton(
                                text = "Backspace",
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    if (btState == HidConnectionState.CONNECTED) {
                                        hidController.setKey(HidKeycodes.KEY_BACKSPACE, true)
                                        hidController.setKey(HidKeycodes.KEY_BACKSPACE, false)
                                    } else {
                                        coordinator.sendPeerKeyboardInput("", specialKey = "BACKSPACE")
                                    }
                                }
                            )
                            NexusSecondaryButton(
                                text = "Tab",
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    if (btState == HidConnectionState.CONNECTED) {
                                        hidController.setKey(HidKeycodes.KEY_TAB, true)
                                        hidController.setKey(HidKeycodes.KEY_TAB, false)
                                    } else {
                                        coordinator.sendPeerKeyboardInput("\t")
                                    }
                                }
                            )
                            NexusSecondaryButton(
                                text = "Enter",
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    if (btState == HidConnectionState.CONNECTED) {
                                        hidController.setKey(HidKeycodes.KEY_ENTER, true)
                                        hidController.setKey(HidKeycodes.KEY_ENTER, false)
                                    } else {
                                        coordinator.sendPeerKeyboardInput("\n")
                                    }
                                }
                            )
                        }
                        NexusPrimaryButton(
                                text = if (airActive) "Pause" else "Start Air Mouse",
                                modifier = Modifier.weight(1f),
                                onClick = { airActive = !airActive }
                            )
                            NexusSecondaryButton(
                                text = "Emergency Stop",
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    airActive = false
                                    hidController.emergencyReleaseAll()
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RemoteMouseButtonTile(
    label: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(64.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MobileColors.Card)
            .border(1.dp, MobileColors.Border, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, contentDescription = label, tint = MobileColors.Cyan, modifier = Modifier.size(20.dp))
            Spacer(Modifier.height(2.dp))
            Text(label, color = MobileColors.TextSecondary, fontSize = 11.sp)
        }
    }
}

@Composable
fun MobileGamepadScreen(
    hidController: BluetoothHidController,
    coordinator: NexusEcosystemCoordinator,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var selectedLayout by remember { mutableStateOf("Standard Gamepad") }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var sensitivity by remember { mutableFloatStateOf(1.0f) }
    var deadZone by remember { mutableFloatStateOf(0.10f) }

    var buttonsMask by remember { mutableIntStateOf(0) }
    var leftX by remember { mutableFloatStateOf(0f) }
    var leftY by remember { mutableFloatStateOf(0f) }
    var rightX by remember { mutableFloatStateOf(0f) }
    var rightY by remember { mutableFloatStateOf(0f) }

    fun pushGamepad() {
        hidController.setGamepadLeftStick(
            (leftX * sensitivity).coerceIn(-1f, 1f),
            (leftY * sensitivity).coerceIn(-1f, 1f)
        )
        hidController.setGamepadRightStick(
            (rightX * sensitivity).coerceIn(-1f, 1f),
            (rightY * sensitivity).coerceIn(-1f, 1f)
        )
        for (idx in 0..7) {
            hidController.setGamepadButton(idx, (buttonsMask and (1 shl idx)) != 0)
        }
        hidController.setGamepadDpad(
            up = (buttonsMask and (1 shl 8)) != 0,
            down = (buttonsMask and (1 shl 9)) != 0,
            left = (buttonsMask and (1 shl 10)) != 0,
            right = (buttonsMask and (1 shl 11)) != 0
        )
        coordinator.sendPeerGamepadInput(
            buttonsMask = buttonsMask,
            lx = (leftX * sensitivity).coerceIn(-1f, 1f),
            ly = (leftY * sensitivity).coerceIn(-1f, 1f),
            rx = (rightX * sensitivity).coerceIn(-1f, 1f),
            ry = (rightY * sensitivity).coerceIn(-1f, 1f)
        )
    }

    if (showSettingsDialog) {
        NexusDialog(
            title = "Gamepad Tuning",
            onDismiss = { showSettingsDialog = false },
            confirmText = "Apply",
            onConfirm = { showSettingsDialog = false }
        ) {
            Text("Sensitivity: ${"%.1f".format(sensitivity)}x", color = MobileColors.TextPrimary, fontSize = 13.sp)
            Slider(value = sensitivity, onValueChange = { sensitivity = it }, valueRange = 0.5f..2.0f)
            Text("Dead Zone: ${(deadZone * 100).toInt()}%", color = MobileColors.TextPrimary, fontSize = 13.sp)
            Slider(value = deadZone, onValueChange = { deadZone = it }, valueRange = 0.0f..0.35f)
            Text(
                "Note: Android game support depends on target Bluetooth HID Gamepad profile & game input handling.",
                color = MobileColors.TextSecondary,
                fontSize = 11.sp
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MobileColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
    ) {
        NexusTopBar(
            title = "Gamepad",
            onBack = onBack,
            trailingIcon = Icons.Outlined.MoreVert,
            onTrailingClick = { showSettingsDialog = true }
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Layout selector
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MobileColors.Card)
                    .border(1.dp, MobileColors.Border, RoundedCornerShape(12.dp))
                    .clickable {
                        val layouts = listOf("Standard Gamepad", "FPS Layout", "Racing Layout", "Flight Layout")
                        val nextIdx = (layouts.indexOf(selectedLayout) + 1) % layouts.size
                        selectedLayout = layouts[nextIdx]
                    }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(selectedLayout, color = MobileColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Icon(Icons.Outlined.KeyboardArrowDown, contentDescription = null, tint = MobileColors.TextSecondary)
            }

            // Quick toolbar icons
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GamepadToolChip(Icons.Outlined.SportsEsports, "HID", Modifier.weight(1f)) {
                    Toast.makeText(context, "Layout: $selectedLayout", Toast.LENGTH_SHORT).show()
                }
                GamepadToolChip(Icons.Outlined.Tune, "Tune", Modifier.weight(1f)) {
                    showSettingsDialog = true
                }
                GamepadToolChip(Icons.Outlined.PowerSettingsNew, "Release", Modifier.weight(1f)) {
                    buttonsMask = 0; leftX = 0f; leftY = 0f; rightX = 0f; rightY = 0f
                    hidController.emergencyReleaseAll()
                }
            }

            // Bumpers & Triggers + Central NEXUS Logo
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ShoulderButton("L2") { buttonsMask = buttonsMask xor (1 shl 6); pushGamepad() }
                    ShoulderButton("L1") { buttonsMask = buttonsMask xor (1 shl 4); pushGamepad() }
                }
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(MobileColors.Card)
                        .border(1.5.dp, MobileColors.Cyan.copy(alpha = 0.7f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    NexusInfinityLogo(modifier = Modifier.size(34.dp, 20.dp), strokeWidthDp = 3.5.dp)
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ShoulderButton("R2") { buttonsMask = buttonsMask xor (1 shl 7); pushGamepad() }
                    ShoulderButton("R1") { buttonsMask = buttonsMask xor (1 shl 5); pushGamepad() }
                }
            }

            // D-Pad + ABXY
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // D-pad
                Box(modifier = Modifier.size(130.dp), contentAlignment = Alignment.Center) {
                    DpadCell("▲", Alignment.TopCenter) { buttonsMask = buttonsMask xor (1 shl 8); pushGamepad() }
                    DpadCell("▼", Alignment.BottomCenter) { buttonsMask = buttonsMask xor (1 shl 9); pushGamepad() }
                    DpadCell("◀", Alignment.CenterStart) { buttonsMask = buttonsMask xor (1 shl 10); pushGamepad() }
                    DpadCell("▶", Alignment.CenterEnd) { buttonsMask = buttonsMask xor (1 shl 11); pushGamepad() }
                }

                // A B X Y
                Box(modifier = Modifier.size(130.dp), contentAlignment = Alignment.Center) {
                    FaceButton("Y", Color(0xFFFACC15), Alignment.TopCenter) { buttonsMask = buttonsMask xor (1 shl 3); pushGamepad() }
                    FaceButton("A", MobileColors.Connected, Alignment.BottomCenter) { buttonsMask = buttonsMask xor (1 shl 0); pushGamepad() }
                    FaceButton("X", MobileColors.Cyan, Alignment.CenterStart) { buttonsMask = buttonsMask xor (1 shl 2); pushGamepad() }
                    FaceButton("B", MobileColors.Error, Alignment.CenterEnd) { buttonsMask = buttonsMask xor (1 shl 1); pushGamepad() }
                }
            }

            // Dual Analog Sticks
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 18.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                AnalogStickPad(
                    label = "L",
                    onMove = { x, y ->
                        leftX = if (kotlin.math.abs(x) < deadZone) 0f else x
                        leftY = if (kotlin.math.abs(y) < deadZone) 0f else y
                        pushGamepad()
                    }
                )
                AnalogStickPad(
                    label = "R",
                    onMove = { x, y ->
                        rightX = if (kotlin.math.abs(x) < deadZone) 0f else x
                        rightY = if (kotlin.math.abs(y) < deadZone) 0f else y
                        pushGamepad()
                    }
                )
            }
        }
    }
}

@Composable
private fun GamepadToolChip(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier = modifier
            .height(40.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MobileColors.Card)
            .border(1.dp, MobileColors.Border, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = label, tint = MobileColors.TextSecondary, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun ShoulderButton(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(72.dp, 36.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MobileColors.Card)
            .border(1.dp, MobileColors.Border, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = MobileColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
    }
}

@Composable
private fun BoxScope.DpadCell(symbol: String, alignment: Alignment, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .align(alignment)
            .size(42.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(MobileColors.Card)
            .border(1.dp, MobileColors.Border, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(symbol, color = MobileColors.TextPrimary, fontSize = 14.sp)
    }
}

@Composable
private fun BoxScope.FaceButton(letter: String, color: Color, alignment: Alignment, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .align(alignment)
            .size(42.dp)
            .clip(CircleShape)
            .background(MobileColors.Card)
            .border(1.5.dp, color.copy(alpha = 0.85f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(letter, color = color, fontWeight = FontWeight.Bold, fontSize = 15.sp)
    }
}

@Composable
private fun AnalogStickPad(label: String, onMove: (Float, Float) -> Unit) {
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    Box(
        modifier = Modifier
            .size(104.dp)
            .clip(CircleShape)
            .background(MobileColors.Card)
            .border(1.5.dp, MobileColors.Border, CircleShape)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragEnd = {
                        offsetX = 0f; offsetY = 0f; onMove(0f, 0f)
                    },
                    onDragCancel = {
                        offsetX = 0f; offsetY = 0f; onMove(0f, 0f)
                    }
                ) { change, drag ->
                    change.consume()
                    val maxR = 60f
                    offsetX = (offsetX + drag.x).coerceIn(-maxR, maxR)
                    offsetY = (offsetY + drag.y).coerceIn(-maxR, maxR)
                    onMove(offsetX / maxR, offsetY / maxR)
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
                .size(46.dp)
                .clip(CircleShape)
                .background(MobileColors.SecondaryCard)
                .border(1.dp, MobileColors.Cyan.copy(alpha = 0.6f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(label, color = MobileColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun MobileScreenShareScreen(
    coordinator: NexusEcosystemCoordinator,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val eco by coordinator.uiState.collectAsState()
    var isPaused by remember { mutableStateOf(false) }
    var showQualityDialog by remember { mutableStateOf(false) }
    var highQuality by remember { mutableStateOf(false) }

    if (showQualityDialog) {
        NexusDialog(
            title = "Screen Share Quality",
            onDismiss = { showQualityDialog = false },
            confirmText = "Apply",
            onConfirm = { showQualityDialog = false }
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text("High Quality (720p @ 10fps)", color = MobileColors.TextPrimary, fontSize = 13.sp)
                Switch(checked = highQuality, onCheckedChange = { highQuality = it })
            }
            Text(
                if (highQuality) "Next session will use 720x1280 @ 10fps" else "Standard 540x960 @ 6fps (low latency)",
                color = MobileColors.TextSecondary,
                fontSize = 11.sp
            )
        }
    }

    LaunchedEffect(eco.activeTarget, isPaused) {
        while (eco.activeTarget != null && !isPaused) {
            coordinator.pullPeerScreenFrame()
            delay(500L)
        }
    }

    val projectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK && res.data != null) {
            isPaused = false
            NexusScreenCaptureService.start(context, res.resultCode, res.data!!)
            coordinator.updateScreenShareConsent(granted = true, active = true)
        } else {
            coordinator.updateScreenShareConsent(granted = false, active = false)
            Toast.makeText(context, "Screen capture consent declined", Toast.LENGTH_SHORT).show()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MobileColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
    ) {
        NexusTopBar(title = "Screen Share", onBack = onBack, trailingIcon = Icons.Outlined.MoreVert, onTrailingClick = { showQualityDialog = true })

        // Preview Container matching reference
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(18.dp))
                .background(MobileColors.Card)
                .border(1.dp, MobileColors.Border, RoundedCornerShape(18.dp))
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            // Live Remote Frame OR Consent Phone Frame
            val decodedBmp = remember(eco.remoteScreenFrameBase64) {
                eco.remoteScreenFrameBase64?.let { b64 ->
                    runCatching {
                        val bytes = Base64.decode(b64, Base64.DEFAULT)
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                    }.getOrNull()
                }
            }
            if (decodedBmp != null) {
                Image(
                    bitmap = decodedBmp,
                    contentDescription = "Remote Screen Preview",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(16.dp))
                )
            } else {
                Column(
                modifier = Modifier
                    .width(200.dp)
                    .fillMaxHeight(0.86f)
                    .clip(RoundedCornerShape(24.dp))
                    .background(MobileColors.SecondaryCard)
                    .border(2.dp, if (eco.screenShareActive && !isPaused) MobileColors.Cyan else MobileColors.Border, RoundedCornerShape(24.dp))
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = if (eco.screenShareActive) Icons.Outlined.ScreenShare else Icons.Outlined.StopScreenShare,
                    contentDescription = null,
                    tint = if (eco.screenShareActive && !isPaused) MobileColors.Connected else MobileColors.Cyan,
                    modifier = Modifier.size(40.dp)
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = when {
                        eco.screenShareActive && isPaused -> "Sharing Paused"
                        eco.screenShareActive -> "Sharing Active"
                        else -> "Consent Required"
                    },
                    color = MobileColors.TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = eco.screenShareStatus,
                    color = MobileColors.TextSecondary,
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center
                )
                if (!eco.screenShareActive) {
                    Spacer(Modifier.height(16.dp))
                    NexusPrimaryButton(
                        text = "Start Share",
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
                            if (mpm != null) {
                                projectionLauncher.launch(mpm.createScreenCaptureIntent())
                            }
                        }
                    )
                }
            }
            }
        }

        Spacer(Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ScreenActionTile(
                icon = if (isPaused) Icons.Outlined.PlayArrow else Icons.Outlined.Pause,
                label = if (isPaused) "Resume" else "Pause",
                tint = MobileColors.TextPrimary,
                modifier = Modifier.weight(1f)
            ) {
                if (eco.screenShareActive) isPaused = !isPaused
            }
            ScreenActionTile(
                icon = Icons.Outlined.CameraAlt,
                label = "Screenshot",
                tint = MobileColors.Cyan,
                modifier = Modifier.weight(1f)
            ) {
                val b64 = eco.remoteScreenFrameBase64
                if (b64.isNullOrBlank()) {
                    Toast.makeText(context, "No active remote frame to capture yet", Toast.LENGTH_SHORT).show()
                } else {
                    val savedPath = runCatching {
                        val bytes = Base64.decode(b64, Base64.DEFAULT)
                        val dir = java.io.File(context.filesDir, "nexus_screenshots").apply { mkdirs() }
                        val outFile = java.io.File(dir, "nexus_shot_${System.currentTimeMillis()}.jpg")
                        outFile.writeBytes(bytes)
                        outFile.absolutePath
                    }.getOrNull()
                    Toast.makeText(
                        context,
                        if (savedPath != null) "Saved screenshot: $savedPath" else "Failed to save screenshot",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
            ScreenActionTile(
                icon = Icons.Outlined.StopCircle,
                label = "Stop",
                tint = MobileColors.Error,
                modifier = Modifier.weight(1f)
            ) {
                isPaused = false
                NexusScreenCaptureService.stop(context)
                coordinator.updateScreenShareConsent(granted = false, active = false)
            }
        }
    }
}

@Composable
private fun ScreenActionTile(
    icon: ImageVector,
    label: String,
    tint: Color,
    modifier: Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .height(68.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MobileColors.Card)
            .border(1.dp, MobileColors.Border, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(4.dp))
        Text(label, color = MobileColors.TextSecondary, fontSize = 12.sp)
    }
}

@Composable
fun MobileFileTransferScreen(
    coordinator: NexusEcosystemCoordinator,
    onBack: () -> Unit,
    onOpenTransportManager: () -> Unit = {}
) {
    val context = LocalContext.current
    val eco by coordinator.uiState.collectAsState()
    val jobs by coordinator.transferEngine.jobs.collectAsState()
    var modeIndex by remember { mutableIntStateOf(0) } // 0=Send, 1=Receive

    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            if (eco.activeTarget == null) {
                Toast.makeText(context, "Connect a target device first", Toast.LENGTH_SHORT).show()
            } else {
                coordinator.sendFilesToActiveTarget(uris)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MobileColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
    ) {
        NexusTopBar(title = "File Transfer", onBack = onBack, trailingIcon = Icons.Outlined.MoreVert, onTrailingClick = onOpenTransportManager)

        Spacer(Modifier.height(6.dp))
        NexusSegmentedControl(
            options = listOf("Send", "Receive"),
            selectedIndex = modeIndex,
            onSelect = { modeIndex = it }
        )

        Spacer(Modifier.height(14.dp))

        if (modeIndex == 0) {
            // 3x2 Category Grid matching reference
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TransferCategoryTile("Photos", Icons.Outlined.PhotoLibrary, MobileColors.Cyan, Modifier.weight(1f)) {
                    picker.launch(arrayOf("image/*"))
                }
                TransferCategoryTile("Videos", Icons.Outlined.VideoLibrary, MobileColors.Purple, Modifier.weight(1f)) {
                    picker.launch(arrayOf("video/*"))
                }
                TransferCategoryTile("Audio", Icons.Outlined.MusicNote, MobileColors.Error, Modifier.weight(1f)) {
                    picker.launch(arrayOf("audio/*"))
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TransferCategoryTile("Documents", Icons.Outlined.Description, MobileColors.ElectricBlue, Modifier.weight(1f)) {
                    picker.launch(arrayOf("application/pdf", "text/*"))
                }
                TransferCategoryTile("Apps", Icons.Outlined.Apps, MobileColors.Purple, Modifier.weight(1f)) {
                    picker.launch(arrayOf("*/*"))
                }
                TransferCategoryTile("Files", Icons.Outlined.Folder, MobileColors.Warning, Modifier.weight(1f)) {
                    picker.launch(arrayOf("*/*"))
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MobileColors.Card)
                    .border(1.dp, MobileColors.Border, RoundedCornerShape(14.dp))
                    .padding(14.dp)
            ) {
                Text("Receiving Folder", color = MobileColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Spacer(Modifier.height(4.dp))
                Text(
                    coordinator.transferEngine.receiveDirectory.absolutePath,
                    color = MobileColors.TextSecondary,
                    fontSize = 11.sp
                )
            }
        }

        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Recent Transfers", color = MobileColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            TextButton(onClick = { coordinator.transferEngine.clearCompletedHistory() }) {
                Text("Clear Done", color = MobileColors.Cyan, fontSize = 12.sp)
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (jobs.isEmpty()) {
                item {
                    NexusEmptyState(
                        title = "No transfers yet",
                        subtitle = "Select a category above to send files with SHA-256 verification."
                    )
                }
            } else {
                items(jobs, key = { it.jobId }) { job ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MobileColors.Card)
                            .border(1.dp, MobileColors.Border, RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Outlined.InsertDriveFile,
                            contentDescription = null,
                            tint = MobileColors.Cyan,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(job.fileName, color = MobileColors.TextPrimary, fontWeight = FontWeight.Medium, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val dirLabel = if (job.direction == TransferDirection.SEND) "Sent" else "Received"
                            Text(
                                "${job.totalBytes / 1024} KB • $dirLabel • ${job.state.name}",
                                color = MobileColors.TextSecondary,
                                fontSize = 11.sp
                            )
                        }
                        if (job.state == TransferState.COMPLETED) {
                            Icon(Icons.Outlined.Check, contentDescription = "Done", tint = MobileColors.Connected)
                        } else if (job.state == TransferState.TRANSFERRING) {
                            CircularProgressIndicator(
                                progress = { job.progress },
                                color = MobileColors.Cyan,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TransferCategoryTile(
    label: String,
    icon: ImageVector,
    color: Color,
    modifier: Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .height(92.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MobileColors.Card)
            .border(1.dp, MobileColors.Border, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(icon, contentDescription = label, tint = color, modifier = Modifier.size(28.dp))
        Spacer(Modifier.height(6.dp))
        Text(label, color = MobileColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}
