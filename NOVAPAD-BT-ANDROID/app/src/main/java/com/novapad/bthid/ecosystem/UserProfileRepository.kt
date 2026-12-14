package com.novapad.bthid.ecosystem

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking

private val Context.userProfileDataStore by preferencesDataStore(name = "nexus_user_profile")

data class NexusUserProfile(
    val userName: String = "",
    val onboardingCompleted: Boolean = false,
    val selectedDeviceCategory: String? = null
)

/**
 * Persistent user profile backed by Android DataStore Preferences.
 * Survives app restarts and updates; never resets on disconnect or category switching.
 */
class UserProfileRepository(private val context: Context) {

    val profileFlow: Flow<NexusUserProfile> = context.userProfileDataStore.data.map { prefs ->
        NexusUserProfile(
            userName = prefs[KEY_USER_NAME].orEmpty(),
            onboardingCompleted = prefs[KEY_ONBOARDING_COMPLETED] ?: false,
            selectedDeviceCategory = prefs[KEY_SELECTED_CATEGORY]
        )
    }

    fun readInitialBlocking(): NexusUserProfile = runBlocking {
        profileFlow.first()
    }

    suspend fun completeOnboarding(rawName: String) {
        val (validName, _) = validateName(rawName)
        val finalName = validName ?: return
        context.userProfileDataStore.edit { prefs ->
            prefs[KEY_USER_NAME] = finalName
            prefs[KEY_ONBOARDING_COMPLETED] = true
        }
    }

    suspend fun updateUserName(rawName: String) {
        val (validName, _) = validateName(rawName)
        val finalName = validName ?: return
        context.userProfileDataStore.edit { prefs ->
            prefs[KEY_USER_NAME] = finalName
        }
    }

    suspend fun setSelectedDeviceCategory(category: TargetDeviceType) {
        context.userProfileDataStore.edit { prefs ->
            prefs[KEY_SELECTED_CATEGORY] = category.name
        }
    }

    suspend fun resetOnboarding() {
        context.userProfileDataStore.edit { prefs ->
            prefs[KEY_ONBOARDING_COMPLETED] = false
            prefs.remove(KEY_USER_NAME)
            prefs.remove(KEY_SELECTED_CATEGORY)
        }
    }

    companion object {
        const val MAX_NAME_LENGTH = 40
        private val KEY_USER_NAME = stringPreferencesKey("user_name")
        private val KEY_ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        private val KEY_SELECTED_CATEGORY = stringPreferencesKey("selected_device_category")

        fun validateName(raw: String): Pair<String?, String?> {
            val trimmed = raw.trim().replace(Regex("\\s+"), " ")
            return when {
                trimmed.isEmpty() -> null to "Please enter your name to continue."
                trimmed.length > MAX_NAME_LENGTH -> null to "Name must be $MAX_NAME_LENGTH characters or fewer."
                else -> trimmed to null
            }
        }
    }
}
