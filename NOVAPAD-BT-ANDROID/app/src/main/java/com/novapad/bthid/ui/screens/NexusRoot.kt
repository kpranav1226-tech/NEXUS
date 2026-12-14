package com.novapad.bthid.ui.screens

import android.app.Activity
import android.content.res.Configuration
import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import androidx.compose.runtime.saveable.rememberSaveable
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
import kotlinx.coroutines.launch

enum class NexusRoute {
    ONBOARDING,
    HOME,
    DEVICES,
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
    PC_MONITOR_SETTINGS,
    CONNECTIONS,
    CONNECTION_DIAGNOSTICS,
    CONTROL_HUB,
    TOOLS_DIR,
    MY_PC,
    AUTOMATION,
    THEME_STUDIO,
    ECOSYSTEM_DEVICES,
    TRANSFER_HUB,
    MEDIA_NOTIFICATIONS,
    SECURITY_AUDIT,
    TARGET_SELECTION,
    CATEGORY_WORKSPACE,
    MOBILE_DISCOVERY,
    MOBILE_CONNECTION_REQUEST,
    MOBILE_DASHBOARD,
    MOBILE_REMOTE_CONTROL,
    MOBILE_GAMEPAD,
    MOBILE_SCREEN_SHARE,
    MOBILE_FILE_TRANSFER,
    MOBILE_APPS_PERMISSIONS,
    MOBILE_TARGET_DASHBOARD,
    MOBILE_TRANSPORT_MANAGER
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
    val scope = rememberCoroutineScope()
    val userProfileRepo = remember { com.novapad.bthid.ecosystem.UserProfileRepository(context.applicationContext) }
    val initialProfile = remember { userProfileRepo.readInitialBlocking() }
    val userProfile by userProfileRepo.profileFlow.collectAsState(initial = initialProfile)
    val proToolsRepo = remember { ProToolsRepository(context.applicationContext, settings) }
    val macroEngine = remember { MacroEngine(hidController) }
    val airMouseRepo = remember { AirMouseSettingsRepository(context.applicationContext) }
    val airMouseEngine = remember { AirMouseEngine(context.applicationContext, hidController, airMouseRepo) }
    val gestureRepo = remember { GestureSettingsRepository(context.applicationContext) }
    val navLayoutRepo = remember { NavigationLayoutRepository(context.applicationContext) }
    val navLayoutSettings by navLayoutRepo.settings.collectAsState()
    val themeRepo = remember { ThemeRepository(context.applicationContext) }
    val themeState by themeRepo.stateFlow.collectAsState(initial = ThemeCustomizationState())
    LaunchedEffect(themeState) {
        NexusThemeRuntime.applyState(themeState)
    }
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
    val ecosystemCoordinator = remember {
        com.novapad.bthid.ecosystem.NexusEcosystemCoordinator(
            context = context.applicationContext,
            hidController = hidController,
            pcMonitorClient = pcMonitorClient,
            universalConnectionManager = universalConnectionManager
        ).apply {
            registerExternalStreamStopper { airMouseEngine.stop() }
        }
    }

    val startupDiscovery = remember {
        com.novapad.bthid.features.pcmonitor.PcMonitorDiscovery(context.applicationContext)
    }
    val monitorPrefs by pcMonitorRepo.preferencesFlow.collectAsState(
        initial = com.novapad.bthid.features.pcmonitor.PcMonitorPreferences()
    )
    val startupDiscoveryState by startupDiscovery.state.collectAsState()
    val monitorUiState by pcMonitorClient.uiState.collectAsState()
    var startupAutoConnectDone by remember { mutableStateOf(false) }

    LaunchedEffect(monitorPrefs.autoReconnect, monitorPrefs.pairedPcs) {
        if (monitorPrefs.autoReconnect &&
            monitorPrefs.pairedPcs.isNotEmpty() &&
            monitorUiState.connectionState == com.novapad.bthid.features.pcmonitor.MonitorConnectionState.DISCONNECTED
        ) {
            startupDiscovery.startScan(monitorPrefs.pairedPcs)
        }
    }

    LaunchedEffect(startupDiscoveryState.discoveredPcs, monitorPrefs.pairedPcs, monitorPrefs.autoReconnect) {
        if (!startupAutoConnectDone &&
            monitorPrefs.autoReconnect &&
            monitorPrefs.pairedPcs.isNotEmpty() &&
            monitorUiState.connectionState == com.novapad.bthid.features.pcmonitor.MonitorConnectionState.DISCONNECTED
        ) {
            val matched = startupDiscoveryState.discoveredPcs.firstOrNull { d ->
                monitorPrefs.pairedPcs.any { p ->
                    (d.companionId.isNotBlank() && p.companionId == d.companionId) ||
                        (p.host == d.host && p.port == d.port)
                }
            }
            if (matched != null) {
                val trusted = monitorPrefs.pairedPcs.first { p ->
                    (matched.companionId.isNotBlank() && p.companionId == matched.companionId) ||
                        (p.host == matched.host && p.port == matched.port)
                }.copy(
                    host = matched.host,
                    port = matched.port,
                    hostname = matched.hostname,
                    os = matched.os
                )
                startupAutoConnectDone = true
                pcMonitorRepo.upsertPairedPc(trusted)
                pcMonitorClient.updateSettings(monitorPrefs)
                pcMonitorClient.connect(trusted)
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            startupDiscovery.stopScan()
            airMouseEngine.cleanup()
            pcMonitorClient.disconnect()
            ecosystemCoordinator.peerServer.stop()
            universalConnectionManager.cleanup()
        }
    }

    var startupSplashCompleted by rememberSaveable { mutableStateOf(false) }
    var selectedMobileCandidate by remember {
        mutableStateOf<com.novapad.bthid.ecosystem.mobile.MobileCandidateTarget?>(null)
    }

    val backStackController = remember {
        val startRoute = when {
            !initialProfile.onboardingCompleted -> NexusRoute.ONBOARDING
            initialProfile.selectedDeviceCategory == com.novapad.bthid.ecosystem.TargetDeviceType.MOBILE_PHONE.name ->
                NexusRoute.MOBILE_DASHBOARD
            initialProfile.selectedDeviceCategory == com.novapad.bthid.ecosystem.TargetDeviceType.LAPTOP_PC.name ->
                NexusRoute.HOME
            else -> NexusRoute.TARGET_SELECTION
        }
        NexusBackStackController(initialRoute = startRoute)
    }
    val route = backStackController.currentRoute
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    fun onRouteTransition(previous: NexusRoute, next: NexusRoute) {
        if (previous == NexusRoute.AIR_MOUSE && next != NexusRoute.AIR_MOUSE) {
            airMouseEngine.stop()
        }
        when (next) {
            NexusRoute.MOUSE, NexusRoute.AIR_MOUSE, NexusRoute.KEYBOARD -> {
                hidController.setProfileMode(HidProfileMode.COMBO)
            }
            NexusRoute.GAMEPAD -> {
                hidController.setProfileMode(HidProfileMode.GAMEPAD)
            }
            else -> Unit
        }
    }

    fun navigateTo(target: NexusRoute) {
        val prev = backStackController.currentRoute
        if (target == prev) return
        onRouteTransition(prev, target)
        backStackController.push(target)
    }

    fun selectHubTab(tab: NexusRoute) {
        val prev = backStackController.currentRoute
        if (targetIsSameHub(prev, tab)) return
        onRouteTransition(prev, tab)
        backStackController.selectHubTab(tab)
    }

    fun navigateBack() {
        val prev = backStackController.currentRoute
        val poppedTarget = backStackController.pop()
        if (poppedTarget != null) {
            onRouteTransition(prev, poppedTarget)
        } else {
            when (backStackController.handleRootBackPress(System.currentTimeMillis())) {
                RootBackAction.SHOW_EXIT_PROMPT -> {
                    Toast.makeText(
                        context,
                        "Press back again to exit NEXUS",
                        Toast.LENGTH_SHORT
                    ).show()
                }
                RootBackAction.EXIT_APP -> {
                    (context as? Activity)?.finish()
                }
            }
        }
    }

    BackHandler(enabled = startupSplashCompleted) {
        navigateBack()
    }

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

    fun openMouse() = navigateTo(NexusRoute.MOUSE)

    fun openAirMouse() = navigateTo(NexusRoute.AIR_MOUSE)

    fun openKeyboard() = navigateTo(NexusRoute.KEYBOARD)

    fun openGamepad() = navigateTo(NexusRoute.GAMEPAD)

    val isHubRoute = route in setOf(
        NexusRoute.HOME,
        NexusRoute.PC_MONITOR,
        NexusRoute.CONTROL_HUB,
        NexusRoute.TOOLS_DIR,
        NexusRoute.SETTINGS
    )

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
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(top = 6.dp)
    ) {
        AdaptiveNavigationContainer(
            layoutSettings = navLayoutSettings,
            isLandscape = isLandscape,
            isHubRoute = isHubRoute,
            activePanel = activePanel,
            isHomeActive = route == NexusRoute.HOME,
            showNavigation = route !in setOf(
                NexusRoute.ONBOARDING,
                NexusRoute.TARGET_SELECTION,
                NexusRoute.MOBILE_DISCOVERY,
                NexusRoute.MOBILE_CONNECTION_REQUEST,
                NexusRoute.MOBILE_DASHBOARD,
                NexusRoute.MOBILE_REMOTE_CONTROL,
                NexusRoute.MOBILE_GAMEPAD,
                NexusRoute.MOBILE_SCREEN_SHARE,
                NexusRoute.MOBILE_FILE_TRANSFER,
                NexusRoute.MOBILE_APPS_PERMISSIONS,
                NexusRoute.MOBILE_TARGET_DASHBOARD,
                NexusRoute.MOBILE_TRANSPORT_MANAGER
            ),
            onSelectPanel = ::openPanel,
            onHome = { selectHubTab(NexusRoute.HOME) },
            portraitHubBottomBar = {
                PortraitBottomBar(
                    currentRoute = route,
                    onSelect = ::selectHubTab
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
                    ecosystemCoordinator = ecosystemCoordinator,
                    userProfile = userProfile,
                    onCompleteOnboarding = { name ->
                        scope.launch {
                            userProfileRepo.completeOnboarding(name)
                            settings.hasCompletedOnboarding = true
                            settings.save()
                            navigateTo(NexusRoute.TARGET_SELECTION)
                        }
                    },
                    onSelectCategory = { cat ->
                        scope.launch { userProfileRepo.setSelectedDeviceCategory(cat) }
                        ecosystemCoordinator.selectTargetCategory(cat)
                        when (cat) {
                            com.novapad.bthid.ecosystem.TargetDeviceType.MOBILE_PHONE -> navigateTo(NexusRoute.MOBILE_DASHBOARD)
                            com.novapad.bthid.ecosystem.TargetDeviceType.LAPTOP_PC -> navigateTo(NexusRoute.HOME)
                        }
                    },
                    onUpdateUserName = { newName ->
                        scope.launch { userProfileRepo.updateUserName(newName) }
                    },
                    onResetOnboarding = {
                        scope.launch {
                            userProfileRepo.resetOnboarding()
                            settings.hasCompletedOnboarding = false
                            settings.save()
                            backStackController.replaceRoot(NexusRoute.ONBOARDING)
                        }
                    },
                    selectedMobileCandidate = selectedMobileCandidate,
                    onSelectMobileCandidate = { selectedMobileCandidate = it },
                    themeRepo = themeRepo,
                    hasPermissions = hasPermissions,
                    onRequestPermissions = onRequestPermissions,
                    onMakeDiscoverable = onMakeDiscoverable,
                    onEnableBluetooth = onEnableBluetooth,
                    onOrientationChanged = onOrientationChanged,
                    onNavigate = ::navigateTo,
                    onNavigateBack = ::navigateBack,
                    onOpenMouse = ::openMouse,
                    onOpenAirMouse = ::openAirMouse,
                    onOpenKeyboard = ::openKeyboard,
                    onOpenGamepad = ::openGamepad
                )
            }
        }

        if (!startupSplashCompleted) {
            NexusStartupSplashScreen(
                onFinished = { startupSplashCompleted = true }
            )
        }
    }
}

private fun targetIsSameHub(current: NexusRoute, target: NexusRoute): Boolean {
    return current == target && target in NexusBackStackController.HUB_ROUTES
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
    ecosystemCoordinator: com.novapad.bthid.ecosystem.NexusEcosystemCoordinator,
    userProfile: com.novapad.bthid.ecosystem.NexusUserProfile,
    onCompleteOnboarding: (String) -> Unit,
    onSelectCategory: (com.novapad.bthid.ecosystem.TargetDeviceType) -> Unit,
    onUpdateUserName: (String) -> Unit,
    onResetOnboarding: () -> Unit,
    selectedMobileCandidate: com.novapad.bthid.ecosystem.mobile.MobileCandidateTarget?,
    onSelectMobileCandidate: (com.novapad.bthid.ecosystem.mobile.MobileCandidateTarget) -> Unit,
    themeRepo: ThemeRepository,
    hasPermissions: Boolean,
    onRequestPermissions: () -> Unit,
    onMakeDiscoverable: () -> Unit,
    onEnableBluetooth: () -> Unit,
    onOrientationChanged: (OrientationMode) -> Unit,
    onNavigate: (NexusRoute) -> Unit,
    onNavigateBack: () -> Unit,
    onOpenMouse: () -> Unit,
    onOpenAirMouse: () -> Unit,
    onOpenKeyboard: () -> Unit,
    onOpenGamepad: () -> Unit
) {
    when (route) {
        NexusRoute.ONBOARDING -> com.novapad.bthid.ecosystem.mobile.WelcomeNameOnboardingScreen(
            onContinue = onCompleteOnboarding
        )
        NexusRoute.HOME -> HomeScreen(
            hidController = hidController,
            monitorClient = pcMonitorClient,
            userName = userProfile.userName.ifBlank { "User" },
            hasPermissions = hasPermissions,
            navPanelOrder = navLayoutSettings.order,
            onRequestPermissions = onRequestPermissions,
            onOpenControl = { onNavigate(NexusRoute.CONTROL_HUB) },
            onOpenMyPc = { onNavigate(NexusRoute.MY_PC) },
            onOpenAutomation = { onNavigate(NexusRoute.AUTOMATION) },
            onOpenTools = { onNavigate(NexusRoute.TOOLS_DIR) },
            onOpenMonitor = { onNavigate(NexusRoute.PC_MONITOR) },
            onOpenConnections = { onNavigate(NexusRoute.CONNECTIONS) },
            onOpenThemeStudio = { onNavigate(NexusRoute.THEME_STUDIO) }
        )
        NexusRoute.DEVICES -> DevicesScreen(
            hidController = hidController,
            hasPermissions = hasPermissions,
            onRequestPermissions = onRequestPermissions,
            onMakeDiscoverable = onMakeDiscoverable,
            onEnableBluetooth = onEnableBluetooth,
            onBack = onNavigateBack
        )
        NexusRoute.SETTINGS -> SettingsScreen(
            settings = settings,
            soundPlayer = soundPlayer,
            onOpenDevices = { onNavigate(NexusRoute.DEVICES) },
            onOpenConnections = { onNavigate(NexusRoute.CONNECTIONS) },
            onOpenConnectionDiagnostics = { onNavigate(NexusRoute.CONNECTION_DIAGNOSTICS) },
            onOpenThemeStudio = { onNavigate(NexusRoute.THEME_STUDIO) },
            onOpenMonitoring = { onNavigate(NexusRoute.PC_MONITOR_SETTINGS) },
            onOpenMouseSettings = { onNavigate(NexusRoute.MOUSE_SETTINGS) },
            onOpenAirMouseSettings = { onNavigate(NexusRoute.AIR_MOUSE_SETTINGS) },
            onOpenKeyboardSettings = { onNavigate(NexusRoute.KEYBOARD_SETTINGS) },
            onOpenGamepadSettings = { onNavigate(NexusRoute.GAMEPAD_SETTINGS) },
            onOpenNavigationLayout = { onNavigate(NexusRoute.NAVIGATION_LAYOUT) },
            onOrientationChanged = onOrientationChanged,
            userName = userProfile.userName,
            onboardingCompleted = userProfile.onboardingCompleted,
            onUpdateUserName = onUpdateUserName,
            onResetOnboarding = onResetOnboarding,
            onSwitchDeviceCategory = { onNavigate(NexusRoute.TARGET_SELECTION) }
        )
        NexusRoute.MOUSE -> MouseScreen(
            hidController = hidController,
            settings = settings,
            gestureRepo = gestureRepo,
            onBack = onNavigateBack,
            onOpenMouseSettings = { onNavigate(NexusRoute.MOUSE_SETTINGS) },
            onOpenGestureSettings = { onNavigate(NexusRoute.TOUCHPAD_GESTURES) },
            monitorClient = pcMonitorClient
        )
        NexusRoute.KEYBOARD -> KeyboardScreen(
            hidController = hidController,
            soundPlayer = soundPlayer,
            settings = settings,
            proToolsRepo = proToolsRepo,
            macroEngine = macroEngine,
            onOpenLayoutStudio = { onNavigate(NexusRoute.LAYOUT_STUDIO) },
            onBack = onNavigateBack
        )
        NexusRoute.GAMEPAD -> GamepadScreen(
            hidController = hidController,
            settings = settings,
            onBack = onNavigateBack,
            onOpenGamepadSettings = { onNavigate(NexusRoute.GAMEPAD_SETTINGS) }
        )
        NexusRoute.MOUSE_SETTINGS -> SubSettingsScreen("Mouse Settings", onBack = onNavigateBack) {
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
        NexusRoute.KEYBOARD_SETTINGS -> SubSettingsScreen("Keyboard Settings", onBack = onNavigateBack) {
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
        NexusRoute.GAMEPAD_SETTINGS -> SubSettingsScreen("PS5 Controller Settings", onBack = onNavigateBack) {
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
            onBack = onNavigateBack
        )
        NexusRoute.PRO_TOOLS -> ProToolsDashboardScreen(
            hidController = hidController,
            repo = proToolsRepo,
            onBack = onNavigateBack,
            onOpenSettings = { onNavigate(NexusRoute.SETTINGS) },
            onOpenLayoutStudio = { onNavigate(NexusRoute.LAYOUT_STUDIO) },
            onOpenCalibrationLab = { onNavigate(NexusRoute.CALIBRATION_LAB) },
            onOpenMacroStudio = { onNavigate(NexusRoute.MACRO_STUDIO) },
            onOpenConnectionDoctor = { onNavigate(NexusRoute.CONNECTION_DOCTOR) }
        )
        NexusRoute.LAYOUT_STUDIO -> LayoutStudioScreen(
            repo = proToolsRepo,
            onBack = onNavigateBack
        )
        NexusRoute.CALIBRATION_LAB -> CalibrationLabScreen(
            settings = settings,
            repo = proToolsRepo,
            onBack = onNavigateBack
        )
        NexusRoute.MACRO_STUDIO -> MacroStudioScreen(
            repo = proToolsRepo,
            macroEngine = macroEngine,
            onBack = onNavigateBack
        )
        NexusRoute.CONNECTION_DOCTOR -> ConnectionDoctorScreen(
            hidController = hidController,
            repo = proToolsRepo,
            hasPermissions = hasPermissions,
            onRequestPermissions = onRequestPermissions,
            onEnableBluetooth = onEnableBluetooth,
            onMakeDiscoverable = onMakeDiscoverable,
            onBack = onNavigateBack
        )
        NexusRoute.AIR_MOUSE -> AirMouseScreen(
            engine = airMouseEngine,
            hidController = hidController,
            onBack = onNavigateBack,
            onOpenTouchMouse = onOpenMouse,
            onOpenSettings = { onNavigate(NexusRoute.AIR_MOUSE_SETTINGS) },
            onOpenCalibration = { onNavigate(NexusRoute.AIR_MOUSE_CALIBRATION) },
            onOpenDiagnostics = { onNavigate(NexusRoute.AIR_MOUSE_DIAGNOSTICS) }
        )
        NexusRoute.AIR_MOUSE_SETTINGS -> AirMouseSettingsScreen(
            engine = airMouseEngine,
            onOpenCalibration = { onNavigate(NexusRoute.AIR_MOUSE_CALIBRATION) },
            onBack = onNavigateBack
        )
        NexusRoute.AIR_MOUSE_CALIBRATION -> AirMouseCalibrationScreen(
            engine = airMouseEngine,
            onBack = onNavigateBack
        )
        NexusRoute.AIR_MOUSE_DIAGNOSTICS -> AirMouseDiagnosticsScreen(
            engine = airMouseEngine,
            hidController = hidController,
            onBack = onNavigateBack
        )
        NexusRoute.NAVIGATION_LAYOUT -> NavigationLayoutCustomizerScreen(
            repo = navLayoutRepo,
            onBack = onNavigateBack
        )
        NexusRoute.TOUCHPAD_GESTURES -> TouchpadGestureSettingsScreen(
            repo = gestureRepo,
            hidController = hidController,
            onBack = onNavigateBack
        )
        NexusRoute.PC_MONITOR -> com.novapad.bthid.features.pcmonitor.PcMonitorRootScreen(
            repository = pcMonitorRepo,
            client = pcMonitorClient,
            onBack = onNavigateBack
        )
        NexusRoute.PC_MONITOR_SETTINGS -> com.novapad.bthid.features.pcmonitor.PcMonitorRootScreen(
            repository = pcMonitorRepo,
            client = pcMonitorClient,
            initialTab = com.novapad.bthid.features.pcmonitor.PcMonitorTab.SETTINGS,
            onBack = onNavigateBack
        )
        NexusRoute.CONNECTIONS -> com.novapad.bthid.features.connections.ConnectionDashboardScreen(
            manager = universalConnectionManager,
            onOpenBluetoothDevices = { onNavigate(NexusRoute.DEVICES) },
            onOpenPcMonitor = { onNavigate(NexusRoute.PC_MONITOR) },
            onOpenDiagnostics = { onNavigate(NexusRoute.CONNECTION_DIAGNOSTICS) },
            onBack = onNavigateBack
        )
        NexusRoute.CONNECTION_DIAGNOSTICS -> com.novapad.bthid.features.connections.ConnectionDiagnosticsScreen(
            manager = universalConnectionManager,
            onBack = onNavigateBack
        )
        NexusRoute.CONTROL_HUB -> ControlHubScreen(
            hidController = hidController,
            monitorClient = pcMonitorClient,
            onOpenTouchpad = onOpenMouse,
            onOpenKeyboard = onOpenKeyboard,
            onOpenAirMouse = onOpenAirMouse,
            onOpenGamepad = onOpenGamepad,
            onOpenMyPc = { onNavigate(NexusRoute.MY_PC) }
        )
        NexusRoute.TOOLS_DIR -> ToolsDirectoryScreen(
            onOpenMonitor = { onNavigate(NexusRoute.PC_MONITOR) },
            onOpenMyPc = { onNavigate(NexusRoute.MY_PC) },
            onOpenAutomation = { onNavigate(NexusRoute.AUTOMATION) },
            onOpenDiagnostics = { onNavigate(NexusRoute.CONNECTION_DIAGNOSTICS) },
            onOpenConnectionDoctor = { onNavigate(NexusRoute.CONNECTION_DOCTOR) },
            onOpenDevices = { onNavigate(NexusRoute.CONNECTIONS) },
            onOpenProTools = { onNavigate(NexusRoute.PRO_TOOLS) },
            onOpenMacros = { onNavigate(NexusRoute.MACRO_STUDIO) },
            onOpenEcosystemDevices = { onNavigate(NexusRoute.ECOSYSTEM_DEVICES) },
            onOpenTransferHub = { onNavigate(NexusRoute.TRANSFER_HUB) },
            onOpenMediaNotifications = { onNavigate(NexusRoute.MEDIA_NOTIFICATIONS) },
            onOpenSecurityAudit = { onNavigate(NexusRoute.SECURITY_AUDIT) }
        )
        NexusRoute.MY_PC -> MyPcScreen(
            monitorClient = pcMonitorClient,
            onOpenMonitor = { onNavigate(NexusRoute.PC_MONITOR) },
            onOpenConnections = { onNavigate(NexusRoute.CONNECTIONS) },
            onBack = onNavigateBack
        )
        NexusRoute.AUTOMATION -> AutomationScreen(
            hidController = hidController,
            onOpenMacroStudio = { onNavigate(NexusRoute.MACRO_STUDIO) },
            onBack = onNavigateBack
        )
        NexusRoute.THEME_STUDIO -> ThemeStudioScreen(
            themeRepo = themeRepo,
            onBack = onNavigateBack
        )
        NexusRoute.ECOSYSTEM_DEVICES -> com.novapad.bthid.ecosystem.EcosystemDevicesScreen(
            coordinator = ecosystemCoordinator,
            onBack = onNavigateBack,
            onOpenTransfer = { onNavigate(NexusRoute.TRANSFER_HUB) },
            onOpenMediaNotifications = { onNavigate(NexusRoute.MEDIA_NOTIFICATIONS) },
            onOpenSecurityAudit = { onNavigate(NexusRoute.SECURITY_AUDIT) },
            onOpenPcConnections = { onNavigate(NexusRoute.CONNECTIONS) }
        )
        NexusRoute.TRANSFER_HUB -> com.novapad.bthid.ecosystem.TransferAndClipboardScreen(
            coordinator = ecosystemCoordinator,
            onBack = onNavigateBack
        )
        NexusRoute.MEDIA_NOTIFICATIONS -> com.novapad.bthid.ecosystem.MediaAndNotificationsScreen(
            coordinator = ecosystemCoordinator,
            onBack = onNavigateBack
        )
        NexusRoute.SECURITY_AUDIT -> com.novapad.bthid.ecosystem.SecurityAuditScreen(
            coordinator = ecosystemCoordinator,
            onBack = onNavigateBack
        )
        NexusRoute.TARGET_SELECTION -> com.novapad.bthid.ecosystem.mobile.MobileDeviceSelectionScreen(
            onSelectMobilePhone = { onSelectCategory(com.novapad.bthid.ecosystem.TargetDeviceType.MOBILE_PHONE) },
            onSelectLaptopPc = { onSelectCategory(com.novapad.bthid.ecosystem.TargetDeviceType.LAPTOP_PC) }
        )
        NexusRoute.MOBILE_DISCOVERY -> com.novapad.bthid.ecosystem.mobile.MobileDeviceDiscoveryScreen(
            coordinator = ecosystemCoordinator,
            onBack = onNavigateBack,
            onSelectCandidate = { cand ->
                onSelectMobileCandidate(cand)
                onNavigate(NexusRoute.MOBILE_CONNECTION_REQUEST)
            }
        )
        NexusRoute.MOBILE_CONNECTION_REQUEST -> {
            val cand = selectedMobileCandidate ?: com.novapad.bthid.ecosystem.mobile.MobileCandidateTarget(
                deviceId = "unknown",
                displayName = "Android Device",
                model = "Android",
                androidVersion = "Android",
                host = ""
            )
            com.novapad.bthid.ecosystem.mobile.MobileConnectionRequestScreen(
                candidate = cand,
                coordinator = ecosystemCoordinator,
                onBack = onNavigateBack,
                onConnected = { onNavigate(NexusRoute.MOBILE_DASHBOARD) }
            )
        }
        NexusRoute.MOBILE_DASHBOARD -> com.novapad.bthid.ecosystem.mobile.MobileDashboardScreen(
            userName = userProfile.userName,
            coordinator = ecosystemCoordinator,
            onBack = onNavigateBack,
            onSwitchDevice = { onNavigate(NexusRoute.MOBILE_DISCOVERY) },
            onOpenRemoteControl = { onNavigate(NexusRoute.MOBILE_REMOTE_CONTROL) },
            onOpenGamepad = { onNavigate(NexusRoute.MOBILE_GAMEPAD) },
            onOpenScreenShare = { onNavigate(NexusRoute.MOBILE_SCREEN_SHARE) },
            onOpenFileTransfer = { onNavigate(NexusRoute.MOBILE_FILE_TRANSFER) },
            onOpenClipboard = { onNavigate(NexusRoute.TRANSFER_HUB) },
            onOpenMediaControl = { onNavigate(NexusRoute.MEDIA_NOTIFICATIONS) },
            onOpenDeviceInfo = { onNavigate(NexusRoute.MEDIA_NOTIFICATIONS) },
            onOpenTools = { onNavigate(NexusRoute.MOBILE_APPS_PERMISSIONS) },
            onOpenSettings = { onNavigate(NexusRoute.SETTINGS) }
        )
        NexusRoute.MOBILE_REMOTE_CONTROL -> com.novapad.bthid.ecosystem.mobile.MobileRemoteControlScreen(
            hidController = hidController,
            coordinator = ecosystemCoordinator,
            onBack = onNavigateBack,
            onOpenSettings = { onNavigate(NexusRoute.SETTINGS) }
        )
        NexusRoute.MOBILE_GAMEPAD -> com.novapad.bthid.ecosystem.mobile.MobileGamepadScreen(
            hidController = hidController,
            coordinator = ecosystemCoordinator,
            onBack = onNavigateBack
        )
        NexusRoute.MOBILE_SCREEN_SHARE -> com.novapad.bthid.ecosystem.mobile.MobileScreenShareScreen(
            coordinator = ecosystemCoordinator,
            onBack = onNavigateBack
        )
        NexusRoute.MOBILE_FILE_TRANSFER -> com.novapad.bthid.ecosystem.mobile.MobileFileTransferScreen(
            coordinator = ecosystemCoordinator,
            onBack = onNavigateBack,
            onOpenTransportManager = { onNavigate(NexusRoute.MOBILE_TRANSPORT_MANAGER) }
        )
        NexusRoute.MOBILE_APPS_PERMISSIONS -> com.novapad.bthid.ecosystem.mobile.MobileAppLauncherAndPermissionsScreen(
            coordinator = ecosystemCoordinator,
            onBack = onNavigateBack,
            onOpenTargetDashboard = { onNavigate(NexusRoute.MOBILE_TARGET_DASHBOARD) },
            onOpenTransportManager = { onNavigate(NexusRoute.MOBILE_TRANSPORT_MANAGER) }
        )
        NexusRoute.MOBILE_TARGET_DASHBOARD -> com.novapad.bthid.ecosystem.mobile.TargetSessionDashboardScreen(
            coordinator = ecosystemCoordinator,
            onBack = onNavigateBack
        )
        NexusRoute.MOBILE_TRANSPORT_MANAGER -> com.novapad.bthid.ecosystem.mobile.TransportManagerScreen(
            coordinator = ecosystemCoordinator,
            onBack = onNavigateBack
        )
        NexusRoute.CATEGORY_WORKSPACE -> {
            val ecoState by ecosystemCoordinator.uiState.collectAsState()
            val activeCat = ecoState.selectedCategory ?: com.novapad.bthid.ecosystem.TargetDeviceType.LAPTOP_PC
            com.novapad.bthid.ecosystem.CategoryWorkspaceScreen(
                category = activeCat,
                coordinator = ecosystemCoordinator,
                universalConnectionManager = universalConnectionManager,
                onBackToSelection = {
                    ecosystemCoordinator.clearTargetCategorySelection()
                    onNavigateBack()
                },
                onSwitchDevice = { onNavigate(NexusRoute.ECOSYSTEM_DEVICES) },
                onOpenQrPairing = { onNavigate(NexusRoute.PC_MONITOR) },
                onOpenBluetoothDevices = { onNavigate(NexusRoute.DEVICES) },
                onFeatureClick = { feature ->
                    when (feature) {
                        com.novapad.bthid.ecosystem.WorkspaceFeatureId.WIRELESS_MOUSE,
                        com.novapad.bthid.ecosystem.WorkspaceFeatureId.REMOTE_TOUCHPAD -> onOpenMouse()
                        com.novapad.bthid.ecosystem.WorkspaceFeatureId.WIRELESS_KEYBOARD,
                        com.novapad.bthid.ecosystem.WorkspaceFeatureId.REMOTE_KEYBOARD -> onOpenKeyboard()
                        com.novapad.bthid.ecosystem.WorkspaceFeatureId.GYROSCOPE_AIR_MOUSE -> onOpenAirMouse()
                        com.novapad.bthid.ecosystem.WorkspaceFeatureId.PC_GAMEPAD,
                        com.novapad.bthid.ecosystem.WorkspaceFeatureId.MOBILE_GAMEPAD -> onOpenGamepad()
                        com.novapad.bthid.ecosystem.WorkspaceFeatureId.PC_MONITOR -> onNavigate(NexusRoute.PC_MONITOR)
                        com.novapad.bthid.ecosystem.WorkspaceFeatureId.WINDOWS_TOOLS -> onNavigate(NexusRoute.MY_PC)
                        com.novapad.bthid.ecosystem.WorkspaceFeatureId.FILE_TRANSFER,
                        com.novapad.bthid.ecosystem.WorkspaceFeatureId.CLIPBOARD_SHARING -> onNavigate(NexusRoute.TRANSFER_HUB)
                        com.novapad.bthid.ecosystem.WorkspaceFeatureId.SCREEN_SHARING,
                        com.novapad.bthid.ecosystem.WorkspaceFeatureId.MEDIA_CONTROL,
                        com.novapad.bthid.ecosystem.WorkspaceFeatureId.DEVICE_INFORMATION,
                        com.novapad.bthid.ecosystem.WorkspaceFeatureId.REMOTE_PHONE_CONTROL -> onNavigate(NexusRoute.MEDIA_NOTIFICATIONS)
                        com.novapad.bthid.ecosystem.WorkspaceFeatureId.MACRO_STUDIO -> onNavigate(NexusRoute.MACRO_STUDIO)
                        com.novapad.bthid.ecosystem.WorkspaceFeatureId.LAYOUT_STUDIO -> onNavigate(NexusRoute.LAYOUT_STUDIO)
                        com.novapad.bthid.ecosystem.WorkspaceFeatureId.CONNECTION_MANAGEMENT -> onNavigate(NexusRoute.ECOSYSTEM_DEVICES)
                    }
                }
            )
        }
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
        BottomNavItem("Home", Icons.Outlined.Home, currentRoute == NexusRoute.HOME) { onSelect(NexusRoute.HOME) }
        BottomNavItem("Monitor", Icons.Outlined.Analytics, currentRoute == NexusRoute.PC_MONITOR) { onSelect(NexusRoute.PC_MONITOR) }
        BottomNavItem("Control", Icons.Outlined.SportsEsports, currentRoute == NexusRoute.CONTROL_HUB) { onSelect(NexusRoute.CONTROL_HUB) }
        BottomNavItem("Tools", Icons.Outlined.DashboardCustomize, currentRoute == NexusRoute.TOOLS_DIR) { onSelect(NexusRoute.TOOLS_DIR) }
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
