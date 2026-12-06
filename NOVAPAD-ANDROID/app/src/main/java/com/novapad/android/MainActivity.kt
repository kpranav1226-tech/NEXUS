package com.novapad.android

import android.content.pm.ActivityInfo
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.novapad.android.model.ControllerMode
import com.novapad.android.ui.gamepad.GamepadScreen
import com.novapad.android.ui.home.HomeScreen
import com.novapad.android.ui.keyboard.KeyboardScreen
import com.novapad.android.ui.racing.RacingScreen
import com.novapad.android.ui.settings.SettingsScreen
import com.novapad.android.ui.theme.NovaDarkBackground
import com.novapad.android.ui.theme.NovaPadTheme

enum class AppScreen {
    HOME,
    CONTROLLER,
    SETTINGS
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Lock to landscape for gaming controller
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE

        // Keep screen awake while gaming
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        // Enable edge-to-edge
        WindowCompat.setDecorFitsSystemWindows(window, false)

        val connectionManager = (application as NovaPadApplication).connectionManager

        setContent {
            NovaPadTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = NovaDarkBackground
                ) {
                    var currentScreen by remember { mutableStateOf(AppScreen.HOME) }
                    val currentMode by connectionManager.currentMode.collectAsState()

                    Crossfade(targetState = currentScreen, label = "screenTransition") { screen ->
                        when (screen) {
                            AppScreen.HOME -> {
                                HomeScreen(
                                    connectionManager = connectionManager,
                                    onNavigateToController = {
                                        currentScreen = AppScreen.CONTROLLER
                                    },
                                    onNavigateToSettings = {
                                        currentScreen = AppScreen.SETTINGS
                                    }
                                )
                            }
                            AppScreen.CONTROLLER -> {
                                when (currentMode) {
                                    ControllerMode.GAMEPAD,
                                    ControllerMode.CUSTOM -> {
                                        GamepadScreen(
                                            connectionManager = connectionManager,
                                            onNavigateBack = { currentScreen = AppScreen.HOME }
                                        )
                                    }
                                    ControllerMode.RACING -> {
                                        RacingScreen(
                                            connectionManager = connectionManager,
                                            onNavigateBack = { currentScreen = AppScreen.HOME }
                                        )
                                    }
                                    ControllerMode.KEYBOARD_MOUSE -> {
                                        KeyboardScreen(
                                            connectionManager = connectionManager,
                                            onNavigateBack = { currentScreen = AppScreen.HOME }
                                        )
                                    }
                                }
                            }
                            AppScreen.SETTINGS -> {
                                SettingsScreen(
                                    connectionManager = connectionManager,
                                    onNavigateBack = { currentScreen = AppScreen.HOME }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            hideSystemUI()
        }
    }

    private fun hideSystemUI() {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }
}
