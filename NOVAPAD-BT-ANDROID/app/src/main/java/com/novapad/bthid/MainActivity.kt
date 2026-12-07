package com.novapad.bthid

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.novapad.bthid.audio.MechanicalSoundPlayer
import com.novapad.bthid.bluetooth.BluetoothHidController
import com.novapad.bthid.model.NexusSettings
import com.novapad.bthid.model.OrientationMode
import com.novapad.bthid.ui.screens.NexusRoot
import com.novapad.bthid.ui.theme.NovaPadBtTheme

class MainActivity : ComponentActivity() {

    private lateinit var hidController: BluetoothHidController
    private lateinit var soundPlayer: MechanicalSoundPlayer
    private lateinit var settings: NexusSettings
    private var hasBtPermissions by mutableStateOf(false)
    private var volumeKeyInterceptor: ((KeyEvent) -> Boolean)? = null
    private var focusLostCallback: (() -> Unit)? = null

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        hasBtPermissions = grants.values.all { it }
        if (hasBtPermissions) {
            hidController.initialize()
        }
    }

    private val discoverableLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { _ ->
        hidController.refreshBondedDevices()
    }

    private val enableBtLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { _ ->
        if (hidController.isBluetoothEnabled) {
            hidController.initialize()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        settings = NexusSettings(applicationContext)
        applyOrientation(settings.orientationMode)

        hidController = BluetoothHidController(applicationContext)
        soundPlayer = MechanicalSoundPlayer(applicationContext).apply {
            enabled = settings.mechSoundEnabled
        }

        hasBtPermissions = checkBtPermissions()
        if (hasBtPermissions) {
            hidController.initialize()
        } else {
            requestBtPermissions()
        }

        setContent {
            NovaPadBtTheme(themeMode = settings.themeMode) {
                NexusRoot(
                    hidController = hidController,
                    soundPlayer = soundPlayer,
                    settings = settings,
                    hasPermissions = hasBtPermissions,
                    onRequestPermissions = { requestBtPermissions() },
                    onMakeDiscoverable = { makeDiscoverable() },
                    onEnableBluetooth = {
                        enableBtLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                    },
                    onOrientationChanged = { applyOrientation(it) },
                    onRegisterVolumeKeyInterceptor = { handler, onFocusLost ->
                        volumeKeyInterceptor = handler
                        focusLostCallback = onFocusLost
                    }
                )
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_VOLUME_UP || event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            if (volumeKeyInterceptor?.invoke(event) == true) {
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun applyOrientation(mode: OrientationMode) {
        requestedOrientation = when (mode) {
            OrientationMode.AUTO -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            OrientationMode.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            OrientationMode.LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
    }

    private fun checkBtPermissions(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_ADVERTISE) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun requestBtPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.BLUETOOTH_CONNECT,
                    Manifest.permission.BLUETOOTH_ADVERTISE,
                    Manifest.permission.BLUETOOTH_SCAN
                )
            )
        }
    }

    private fun makeDiscoverable() {
        val intent = Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE).apply {
            putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 300)
        }
        discoverableLauncher.launch(intent)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            focusLostCallback?.invoke()
        }
    }

    override fun onPause() {
        super.onPause()
        hidController.emergencyReleaseAll()
    }

    override fun onDestroy() {
        super.onDestroy()
        hidController.cleanup()
        soundPlayer.release()
    }
}
