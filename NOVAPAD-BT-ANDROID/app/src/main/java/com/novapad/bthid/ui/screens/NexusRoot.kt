package com.novapad.bthid.ui.screens

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.novapad.bthid.audio.MechanicalSoundPlayer
import com.novapad.bthid.bluetooth.BluetoothHidController
import com.novapad.bthid.bluetooth.HidProfileMode
import com.novapad.bthid.features.airmouse.data.AirMouseSettingsRepository
import com.novapad.bthid.features.airmouse.domain.AirMouseEngine
import com.novapad.bthid.features.airmouse.ui.AirMouseCalibrationScreen
import com.novapad.bthid.features.airmouse.ui.AirMouseDiagnosticsScreen
import com.novapad.bthid.features.airmouse.ui.AirMouseScreen
import com.novapad.bthid.features.airmouse.ui.AirMouseSettingsScreen
import com.novapad.bthid.features.mouse.gestures.GestureSettingsRepository
import com.novapad.bthid.features.mouse.gestures.TouchpadGestureSettingsScreen
import com.novapad.bthid.features.navigation.AdaptiveNavigationContainer
import com.novapad.bthid.features.navigation.NavPanelId
import com.novapad.bthid.features.navigation.NavigationLayoutCustomizerScreen
import com.novapad.bthid.features.navigation.NavigationLayoutRepository
import com.novapad.bthid.features.navigation.NavigationLayoutSettings
import com.novapad.bthid.features.protools.*
import com.novapad.bthid.model.NexusSettings
import com.novapad.bthid.model.OrientationMode
import com.novapad.bthid.ui.theme.*

enum class NexusRoute {
    ONBOARDING,
    HOME,
    DEVICES,
    PROFILES,
    SETTINGS,
    MOUSE,
    KEYBOARD,
    GAMEPAD,
    MOUSE_SETTINGS,
    KEYBOARD_SETTINGS,
    GAMEPAD_SETTINGS,
    DIAGNOSTICS,
    PRO_TOOLS,
    LAYOUT_STUDIO,
    CALIBRATION_LAB,
    MACRO_STUDIO,
    CONNECTION_DOCTOR,
    AIR_MOUSE,
    AIR_MOUSE_SETTINGS,
    AIR_MOUSE_CALIBRATION,
    AIR_MOUSE_DIAGNOSTICS,
    NAVIGATION_LAYOUT,
    TOUCHPAD_GESTURES,
    PC_MONITOR,
    CONNECTIONS,
    CONNECTION_DIAGNOSTICS
}

@Composable
fun NexusRoot(
    hidController: BluetoothHidController,
    soundPlayer: MechanicalSoundPlayer,
    settings: NexusSettings,
    hasPermissions: Boolean,
    onRequestPermissions: () -> Unit,
    onMakeDiscoverable: () -> Unit,
    onEnableBluetooth: () -> Unit,
    onOrientationChanged: (OrientationMode) -> Unit,
    onRegisterVolumeKeyInterceptor: (((android.view.KeyEvent) -> Boolean)?, (() -> Unit)?) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val proToolsRepo = remember { ProToolsRepository(context.applicationContext, settings) }
    val macroEngine = remember { MacroEngine(hidController) }
    val airMouseRepo = remember { AirMouseSettingsRepository(context.applicationContext) }
    val airMouseEngine = remember { AirMouseEngine(context.applicationContext, hidController, airMouseRepo) }
    val gestureRepo = remember { GestureSettingsRepository(context.applicationContext) }
    val navLayoutRepo = remember { NavigationLayoutRepository(context.applicationContext) }
    val navLayoutSettings by navLayoutRepo.settings.collectAsState()
    val pcMonitorRepo = remember { com.novapad.bthid.features.pcmonitor.PcMonitorRepository(context.applicationContext) }
    val pcMonitorClient = remember {
        val devId = android.provider.Settings.Secure.getString(
            context.contentResolver,
            android.provider.Settings.Secure.ANDROID_ID
        ) ?: "nexus-android"
        com.novapad.bthid.features.pcmonitor.PcMonitorClient(deviceId = devId)
    }
    val universalConnectionManager = remember {
        com.novapad.bthid.core.connections.UniversalConnectionManager(
            context = context.applicationContext,
            hidController = hidController,
            monitorRepo = pcMonitorRepo,
            monitorClient = pcMonitorClient
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            airMouseEngine.cleanup()
            pcMonitorClient.disconnect()
            universalConnectionManager.cleanup()
        }
    }

    var route by remember {
        mutableStateOf(if (settings.hasCompletedOnboarding) NexusRoute.HOME else NexusRoute.ONBOARDING)
    }
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    DisposableEffect(route) {
        if (route == NexusRoute.AIR_MOUSE) {
            onRegisterVolumeKeyInterceptor(
                { ev ->
                    val isUp = ev.keyCode == android.view.KeyEvent.KEYCODE_VOLUME_UP
                    val isDown = ev.action == android.view.KeyEvent.ACTION_DOWN
                    val isUpOrCancel = ev.action == android.view.KeyEvent.ACTION_UP || ev.isCanceled
                    if (!isDown && !isUpOrCancel) {
                        false
                    } else {
                        airMouseEngine.handleVolumeKeyEvent(
                            isVolumeUp = isUp,
                            isActionDown = isDown,
                            repeatCount = ev.repeatCount,
                            isCanceled = ev.isCanceled,
                            isAirMouseScreenOpen = true
                        )
                    }
                },
                { airMouseEngine.releaseVolumeButtons() }
            )
        } else {
            airMouseEngine.releaseVolumeButtons()
            onRegisterVolumeKeyInterceptor(null, null)
        }
        onDispose {
            airMouseEngine.releaseVolumeButtons()
            onRegisterVolumeKeyInterceptor(null, null)
        }
    }

    // Safety: Release any active inputs whenever orientation changes or screen leaves control surface
    DisposableEffect(isLandscape, route) {
        onDispose {
            hidController.emergencyReleaseAll()
        }
    }

    fun openMouse() {
        airMouseEngine.stop()
        hidController.setProfileMode(HidProfileMode.COMBO)
        route = NexusRoute.MOUSE
    }

    fun openAirMouse() {
        hidController.setProfileMode(HidProfileMode.COMBO)
        route = NexusRoute.AIR_MOUSE
    }

    fun openKeyboard() {
        airMouseEngine.stop()
        hidController.setProfileMode(HidProfileMode.COMBO)
        route = NexusRoute.KEYBOARD
    }

    fun openGamepad() {
        airMouseEngine.stop()
        hidController.setProfileMode(HidProfileMode.GAMEPAD)
        route = NexusRoute.GAMEPAD
    }

    val isHubRoute = route in setOf(NexusRoute.HOME, NexusRoute.DEVICES, NexusRoute.PROFILES, NexusRoute.SETTINGS)

    val activePanel = when (route) {
        NexusRoute.MOUSE -> NavPanelId.MOUSE
        NexusRoute.AIR_MOUSE -> NavPanelId.AIR_MOUSE
        NexusRoute.KEYBOARD -> NavPanelId.KEYBOARD
        NexusRoute.GAMEPAD -> NavPanelId.GAMEPAD
        else -> null
    }

    fun openPanel(panel: NavPanelId) {
        when (panel) {
            NavPanelId.MOUSE -> openMouse()
            NavPanelId.AIR_MOUSE -> openAirMouse()
            NavPanelId.KEYBOARD -> openKeyboard()
            NavPanelId.GAMEPAD -> openGamepad()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(NexusBackground)
            .systemBarsPadding()
    ) {
        AdaptiveNavigationContainer(
            layoutSettings = navLayoutSettings,
            isLandscape = isLandscape,
            isHubRoute = isHubRoute,
            activePanel = activePanel,
            isHomeActive = route == NexusRoute.HOME,
            onSelectPanel = ::openPanel,
            onHome = { route = NexusRoute.HOME },
            portraitHubBottomBar = {
                PortraitBottomBar(
                    currentRoute = route,
                    onSelect = { route = it }
                )
            }
        ) { contentModifier ->
            Box(modifier = contentModifier) {
                NexusScreenContent(
                    route = route,
                    hidController = hidController,
                    soundPlayer = soundPlayer,
                    settings = settings,
                    proToolsRepo = proToolsRepo,
                    macroEngine = macroEngine,
                    airMouseEngine = airMouseEngine,
                    gestureRepo = gestureRepo,
                    navLayoutRepo = navLayoutRepo,
                    navLayoutSettings = navLayoutSettings,
                    pcMonitorRepo = pcMonitorRepo,
                    pcMonitorClient = pcMonitorClient,
                    universalConnectionManager = universalConnectionManager,
                    hasPermissions = hasPermissions,
                    onRequestPermissions = onRequestPermissions,
                    onMakeDiscoverable = onMakeDiscoverable,
                    onEnableBluetooth = onEnableBluetooth,
                    onOrientationChanged = onOrientationChanged,
                    onNavigate = { route = it },
                    onOpenMouse = ::openMouse,
                    onOpenAirMouse = ::openAirMouse,
                    onOpenKeyboard = ::openKeyboard,
                    onOpenGamepad = ::openGamepad
                )
            }
        }
    }
}

@Composable
private fun NexusScreenContent(
    route: NexusRoute,
    hidController: BluetoothHidController,
    soundPlayer: MechanicalSoundPlayer,
    settings: NexusSettings,
    proToolsRepo: ProToolsRepository,
    macroEngine: MacroEngine,
    airMouseEngine: AirMouseEngine,
    gestureRepo: GestureSettingsRepository,
    navLayoutRepo: NavigationLayoutRepository,
    navLayoutSettings: NavigationLayoutSettings,
    pcMonitorRepo: com.novapad.bthid.features.pcmonitor.PcMonitorRepository,
    pcMonitorClient: com.novapad.bthid.features.pcmonitor.PcMonitorClient,
    universalConnectionManager: com.novapad.bthid.core.connections.UniversalConnectionManager,
    hasPermissions: Boolean,
    onRequestPermissions: () -> Unit,
    onMakeDiscoverable: () -> Unit,
    onEnableBluetooth: () -> Unit,
    onOrientationChanged: (OrientationMode) -> Unit,
    onNavigate: (NexusRoute) -> Unit,
    onOpenMouse: () -> Unit,
    onOpenAirMouse: () -> Unit,
    onOpenKeyboard: () -> Unit,
    onOpenGamepad: () -> Unit
) {
    when (route) {
        NexusRoute.ONBOARDING -> OnboardingScreen(
            hasPermissions = hasPermissions,
            onRequestPermissions = onRequestPermissions,
            onFinish = {
                settings.hasCompletedOnboarding = true
                settings.save()
                onNavigate(NexusRoute.HOME)
            }
        )
        NexusRoute.HOME -> HomeScreen(
            hidController = hidController,
            hasPermissions = hasPermissions,
            navPanelOrder = navLayoutSettings.order,
            onRequestPermissions = onRequestPermissions,
            onOpenMouse = onOpenMouse,
            onOpenAirMouse = onOpenAirMouse,
            onOpenKeyboard = onOpenKeyboard,
            onOpenGamepad = onOpenGamepad,
            onOpenDevices = { onNavigate(NexusRoute.DEVICES) },
            onOpenProfiles = { onNavigate(NexusRoute.MACRO_STUDIO) },
            onOpenProTools = { onNavigate(NexusRoute.PRO_TOOLS) },
            onOpenPcMonitor = { onNavigate(NexusRoute.PC_MONITOR) },
            onOpenSettings = { onNavigate(NexusRoute.SETTINGS) }
        )
        NexusRoute.DEVICES -> DevicesScreen(
            hidController = hidController,
            hasPermissions = hasPermissions,
            onRequestPermissions = onRequestPermissions,
            onMakeDiscoverable = onMakeDiscoverable,
            onEnableBluetooth = onEnableBluetooth
        )
        NexusRoute.PROFILES -> ProfilesMacrosScreen(
            settings = settings,
            hidController = hidController,
            onRunMacro = { macro ->
                hidController.setProfileMode(HidProfileMode.COMBO)
                hidController.sendKeyTap(macro.keyCode, macro.modifier)
            }
        )
        NexusRoute.SETTINGS -> SettingsScreen(
            settings = settings,
            soundPlayer = soundPlayer,
            onOpenDevices = { onNavigate(NexusRoute.DEVICES) },
            onOpenConnections = { onNavigate(NexusRoute.CONNECTIONS) },
            onOpenConnectionDiagnostics = { onNavigate(NexusRoute.CONNECTION_DIAGNOSTICS) },
            onOpenMouseSettings = { onNavigate(NexusRoute.MOUSE_SETTINGS) },
            onOpenKeyboardSettings = { onNavigate(NexusRoute.KEYBOARD_SETTINGS) },
            onOpenGamepadSettings = { onNavigate(NexusRoute.GAMEPAD_SETTINGS) },
            onOpenNavigationLayout = { onNavigate(NexusRoute.NAVIGATION_LAYOUT) },
            onOrientationChanged = onOrientationChanged
        )
        NexusRoute.MOUSE -> MouseScreen(
            hidController = hidController,
            settings = settings,
            gestureRepo = gestureRepo,
            onBack = { onNavigate(NexusRoute.HOME) },
            onOpenMouseSettings = { onNavigate(NexusRoute.MOUSE_SETTINGS) },
            onOpenGestureSettings = { onNavigate(NexusRoute.TOUCHPAD_GESTURES) }
        )
        NexusRoute.KEYBOARD -> KeyboardScreen(
            hidController = hidController,
            soundPlayer = soundPlayer,
            settings = settings,
            proToolsRepo = proToolsRepo,
            macroEngine = macroEngine,
            onOpenLayoutStudio = { onNavigate(NexusRoute.LAYOUT_STUDIO) },
            onBack = { onNavigate(NexusRoute.HOME) }
        )
        NexusRoute.GAMEPAD -> GamepadScreen(
            hidController = hidController,
            settings = settings,
            onBack = { onNavigate(NexusRoute.HOME) },
            onOpenGamepadSettings = { onNavigate(NexusRoute.GAMEPAD_SETTINGS) }
        )
        NexusRoute.MOUSE_SETTINGS -> SubSettingsScreen("Mouse Settings", onBack = { onNavigate(NexusRoute.SETTINGS) }) {
            SettingsSliderCard("Pointer Speed", "${String.format("%.1f", settings.pointerSpeed)}x", settings.pointerSpeed, 0.5f..3.0f) {
                settings.pointerSpeed = it; settings.save()
            }
            SettingsSliderCard("Scroll Speed", "${String.format("%.1f", settings.scrollSpeed)}x", settings.scrollSpeed, 0.5f..3.0f) {
                settings.scrollSpeed = it; settings.save()
            }
            SettingsToggleCard("Pointer Acceleration", settings.pointerAcceleration) { settings.pointerAcceleration = it; settings.save() }
            SettingsToggleCard("Tap to Click", settings.tapToClick) { settings.tapToClick = it; settings.save() }
            SettingsToggleCard("Natural Scrolling", settings.naturalScrolling) { settings.naturalScrolling = it; settings.save() }
            SettingsToggleCard("Left-Handed Mode", settings.leftHandedMouse) { settings.leftHandedMouse = it; settings.save() }
            androidx.compose.material3.OutlinedButton(
                onClick = { onNavigate(NexusRoute.TOUCHPAD_GESTURES) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Gesture Controls & OS Profiles", color = NexusPrimary, fontWeight = FontWeight.Bold)
            }
            androidx.compose.material3.OutlinedButton(
                onClick = { settings.resetMouseDefaults() },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Reset Mouse Defaults", color = NexusWarning, fontWeight = FontWeight.Bold)
            }
        }
        NexusRoute.KEYBOARD_SETTINGS -> SubSettingsScreen("Keyboard Settings", onBack = { onNavigate(NexusRoute.SETTINGS) }) {
            SettingsToggleCard("Mechanical Switch Sound", settings.mechSoundEnabled) {
                settings.mechSoundEnabled = it
                soundPlayer.enabled = it
                settings.save()
            }
            SettingsToggleCard("Haptic Key Feedback", settings.hapticEnabled) {
                settings.hapticEnabled = it; settings.save()
            }
            SettingsToggleCard("Spacebar Cursor Mode (Long-Press)", settings.spacebarCursorEnabled) {
                settings.spacebarCursorEnabled = it; settings.save()
            }
            SettingsToggleCard("Compose & Send Mode", settings.composeAndSendMode) {
                settings.composeAndSendMode = it; settings.save()
            }
        }
        NexusRoute.GAMEPAD_SETTINGS -> SubSettingsScreen("PS5 Controller Settings", onBack = { onNavigate(NexusRoute.SETTINGS) }) {
            SettingsSliderCard("Analog Sensitivity", "${String.format("%.1f", settings.gamepadSensitivity)}x", settings.gamepadSensitivity, 0.5f..2.0f) {
                settings.gamepadSensitivity = it; settings.save()
            }
            SettingsSliderCard("Stick Deadzone", "${(settings.gamepadDeadzone * 100).toInt()}%", settings.gamepadDeadzone, 0.0f..0.25f) {
                settings.gamepadDeadzone = it; settings.save()
            }
            SettingsToggleCard("Exponential Response Curve", settings.gamepadExponential) { settings.gamepadExponential = it; settings.save() }
            SettingsToggleCard("Precision Aim Mode", settings.gamepadPrecision) { settings.gamepadPrecision = it; settings.save() }
            SettingsToggleCard("Vibration Feedback", settings.gamepadVibration) {
                settings.gamepadVibration = it; settings.save()
            }
            SettingsToggleCard("Invert Right Stick Y-Axis", settings.invertRightY) {
                settings.invertRightY = it; settings.save()
            }
            androidx.compose.material3.OutlinedButton(
                onClick = { settings.resetGamepadDefaults() },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Reset Controller Defaults", color = NexusWarning, fontWeight = FontWeight.Bold)
            }
            androidx.compose.material3.OutlinedButton(
                onClick = { onNavigate(NexusRoute.DIAGNOSTICS) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Open Input Diagnostics", color = NexusPrimary, fontWeight = FontWeight.Bold)
            }
        }
        NexusRoute.DIAGNOSTICS -> DiagnosticsScreen(
            hidController = hidController,
            onBack = { onNavigate(NexusRoute.SETTINGS) }
        )
        NexusRoute.PRO_TOOLS -> ProToolsDashboardScreen(
            hidController = hidController,
            repo = proToolsRepo,
            onBack = { onNavigate(NexusRoute.HOME) },
            onOpenSettings = { onNavigate(NexusRoute.SETTINGS) },
            onOpenLayoutStudio = { onNavigate(NexusRoute.LAYOUT_STUDIO) },
            onOpenCalibrationLab = { onNavigate(NexusRoute.CALIBRATION_LAB) },
            onOpenMacroStudio = { onNavigate(NexusRoute.MACRO_STUDIO) },
            onOpenConnectionDoctor = { onNavigate(NexusRoute.CONNECTION_DOCTOR) }
        )
        NexusRoute.LAYOUT_STUDIO -> LayoutStudioScreen(
            repo = proToolsRepo,
            onBack = { onNavigate(NexusRoute.PRO_TOOLS) }
        )
        NexusRoute.CALIBRATION_LAB -> CalibrationLabScreen(
            settings = settings,
            repo = proToolsRepo,
            onBack = { onNavigate(NexusRoute.PRO_TOOLS) }
        )
        NexusRoute.MACRO_STUDIO -> MacroStudioScreen(
            repo = proToolsRepo,
            macroEngine = macroEngine,
            onBack = { onNavigate(NexusRoute.PRO_TOOLS) }
        )
        NexusRoute.CONNECTION_DOCTOR -> ConnectionDoctorScreen(
            hidController = hidController,
            repo = proToolsRepo,
            hasPermissions = hasPermissions,
            onRequestPermissions = onRequestPermissions,
            onEnableBluetooth = onEnableBluetooth,
            onMakeDiscoverable = onMakeDiscoverable,
            onBack = { onNavigate(NexusRoute.PRO_TOOLS) }
        )
        NexusRoute.AIR_MOUSE -> AirMouseScreen(
            engine = airMouseEngine,
            hidController = hidController,
            onBack = { onNavigate(NexusRoute.HOME) },
            onOpenTouchMouse = onOpenMouse,
            onOpenSettings = { onNavigate(NexusRoute.AIR_MOUSE_SETTINGS) },
            onOpenCalibration = { onNavigate(NexusRoute.AIR_MOUSE_CALIBRATION) },
            onOpenDiagnostics = { onNavigate(NexusRoute.AIR_MOUSE_DIAGNOSTICS) }
        )
        NexusRoute.AIR_MOUSE_SETTINGS -> AirMouseSettingsScreen(
            engine = airMouseEngine,
            onOpenCalibration = { onNavigate(NexusRoute.AIR_MOUSE_CALIBRATION) },
            onBack = { onNavigate(NexusRoute.AIR_MOUSE) }
        )
        NexusRoute.AIR_MOUSE_CALIBRATION -> AirMouseCalibrationScreen(
            engine = airMouseEngine,
            onBack = { onNavigate(NexusRoute.AIR_MOUSE) }
        )
        NexusRoute.AIR_MOUSE_DIAGNOSTICS -> AirMouseDiagnosticsScreen(
            engine = airMouseEngine,
            hidController = hidController,
            onBack = { onNavigate(NexusRoute.AIR_MOUSE) }
        )
        NexusRoute.NAVIGATION_LAYOUT -> NavigationLayoutCustomizerScreen(
            repo = navLayoutRepo,
            onBack = { onNavigate(NexusRoute.SETTINGS) }
        )
        NexusRoute.TOUCHPAD_GESTURES -> TouchpadGestureSettingsScreen(
            repo = gestureRepo,
            hidController = hidController,
            onBack = { onNavigate(NexusRoute.MOUSE) }
        )
        NexusRoute.PC_MONITOR -> com.novapad.bthid.features.pcmonitor.PcMonitorRootScreen(
            repository = pcMonitorRepo,
            client = pcMonitorClient,
            onBack = { onNavigate(NexusRoute.HOME) }
        )
        NexusRoute.CONNECTIONS -> com.novapad.bthid.features.connections.ConnectionDashboardScreen(
            manager = universalConnectionManager,
            onOpenBluetoothDevices = { onNavigate(NexusRoute.DEVICES) },
            onOpenPcMonitor = { onNavigate(NexusRoute.PC_MONITOR) },
            onOpenDiagnostics = { onNavigate(NexusRoute.CONNECTION_DIAGNOSTICS) },
            onBack = { onNavigate(NexusRoute.HOME) }
        )
        NexusRoute.CONNECTION_DIAGNOSTICS -> com.novapad.bthid.features.connections.ConnectionDiagnosticsScreen(
            manager = universalConnectionManager,
            onBack = { onNavigate(NexusRoute.CONNECTIONS) }
        )
    }
}

@Composable
private fun PortraitBottomBar(
    currentRoute: NexusRoute,
    onSelect: (NexusRoute) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(NexusSurface)
            .border(1.dp, NexusBorder, RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
            .padding(vertical = 8.dp, horizontal = 8.dp),
        horizontalArrangement = Arrangement.SpaceAround,
        verticalAlignment = Alignment.CenterVertically
    ) {
        BottomNavItem("Overview", Icons.Outlined.Home, currentRoute == NexusRoute.HOME) { onSelect(NexusRoute.HOME) }
        BottomNavItem("Control", Icons.Outlined.Mouse, currentRoute == NexusRoute.MOUSE) { onSelect(NexusRoute.MOUSE) }
        BottomNavItem("Monitor", Icons.Outlined.Computer, currentRoute == NexusRoute.PC_MONITOR) { onSelect(NexusRoute.PC_MONITOR) }
        BottomNavItem("Tools", Icons.Outlined.DashboardCustomize, currentRoute == NexusRoute.PRO_TOOLS) { onSelect(NexusRoute.PRO_TOOLS) }
        BottomNavItem("Settings", Icons.Outlined.Settings, currentRoute == NexusRoute.SETTINGS) { onSelect(NexusRoute.SETTINGS) }
    }
}

@Composable
private fun BottomNavItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) NexusPrimary else NexusTextSecondary,
            modifier = Modifier.size(21.dp)
        )
        Text(
            text = label,
            color = if (selected) NexusPrimary else NexusTextSecondary,
            fontSize = 10.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
        )
    }
}

@Composable
private fun LandscapeNavRail(
    currentRoute: NexusRoute,
    onMouse: () -> Unit,
    onAirMouse: () -> Unit,
    onKeyboard: () -> Unit,
    onGamepad: () -> Unit,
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
        RailIcon(Icons.Outlined.Mouse, "Touch Mouse", currentRoute == NexusRoute.MOUSE, onMouse)
        RailIcon(Icons.Outlined.ScreenRotation, "Air Mouse", currentRoute == NexusRoute.AIR_MOUSE, onAirMouse)
        RailIcon(Icons.Outlined.Keyboard, "Keyboard", currentRoute == NexusRoute.KEYBOARD, onKeyboard)
        RailIcon(Icons.Outlined.SportsEsports, "PS5 Controller", currentRoute == NexusRoute.GAMEPAD, onGamepad)
        RailIcon(Icons.Outlined.GridView, "Home", currentRoute == NexusRoute.HOME, onHome)
    }
}

@Composable
private fun RailIcon(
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
            .border(
                1.dp,
                if (selected) NexusPrimary else Color.Transparent,
                RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) NexusPrimary else NexusTextSecondary,
            modifier = Modifier.size(20.dp)
        )
    }
}
