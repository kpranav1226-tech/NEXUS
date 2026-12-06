package com.novapad.android.storage

import android.content.Context
import android.content.SharedPreferences

class PreferencesManager(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("novapad_prefs", Context.MODE_PRIVATE)

    var lastConnectedIp: String
        get() = prefs.getString("last_ip", "") ?: ""
        set(value) = prefs.edit().putString("last_ip", value).apply()

    var lastConnectedPcName: String
        get() = prefs.getString("last_pc_name", "") ?: ""
        set(value) = prefs.edit().putString("last_pc_name", value).apply()

    var gyroSensitivity: Float
        get() = prefs.getFloat("gyro_sensitivity", 1.0f)
        set(value) = prefs.edit().putFloat("gyro_sensitivity", value).apply()

    var gyroDeadzone: Float
        get() = prefs.getFloat("gyro_deadzone", 0.05f)
        set(value) = prefs.edit().putFloat("gyro_deadzone", value).apply()

    var targetUpdateRate: Int
        get() = prefs.getInt("update_rate", 100)
        set(value) = prefs.edit().putInt("update_rate", value).apply()

    var hapticFeedbackEnabled: Boolean
        get() = prefs.getBoolean("haptic_feedback", true)
        set(value) = prefs.edit().putBoolean("haptic_feedback", value).apply()
}
