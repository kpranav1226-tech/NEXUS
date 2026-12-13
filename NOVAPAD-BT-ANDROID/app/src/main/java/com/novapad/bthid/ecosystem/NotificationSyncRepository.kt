package com.novapad.bthid.ecosystem

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class SyncedNotification(
    val key: String,
    val packageName: String,
    val appLabel: String,
    val title: String,
    val text: String,
    val timestampMs: Long
)

/**
 * Opt-in, filterable, bounded repository for notifications captured by [NexusNotificationListenerService].
 * Never collects notifications unless the user grants Notification Listener access AND enables sync.
 */
object NotificationSyncRepository {
    private const val MAX_NOTIFICATIONS = 50

    private val _syncEnabled = MutableStateFlow(false)
    val syncEnabled: StateFlow<Boolean> = _syncEnabled.asStateFlow()

    private val _blockedPackages = MutableStateFlow<Set<String>>(emptySet())
    val blockedPackages: StateFlow<Set<String>> = _blockedPackages.asStateFlow()

    private val _notifications = MutableStateFlow<List<SyncedNotification>>(emptyList())
    val notifications: StateFlow<List<SyncedNotification>> = _notifications.asStateFlow()

    private var dismissHandler: ((String) -> Unit)? = null

    fun setSyncEnabled(enabled: Boolean) {
        _syncEnabled.value = enabled
    }

    fun togglePackageFilter(packageName: String) {
        val current = _blockedPackages.value.toMutableSet()
        if (!current.add(packageName)) current.remove(packageName)
        _blockedPackages.value = current
    }

    fun hasListenerPermission(context: Context): Boolean {
        val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
            ?: return false
        val cn = ComponentName(context, NexusNotificationListenerService::class.java).flattenToString()
        return flat.split(":").any { it.equals(cn, ignoreCase = true) }
    }

    internal fun registerDismissHandler(handler: ((String) -> Unit)?) {
        dismissHandler = handler
    }

    internal fun onNotificationPosted(item: SyncedNotification) {
        if (!_syncEnabled.value) return
        if (_blockedPackages.value.contains(item.packageName)) return
        _notifications.value = (listOf(item) + _notifications.value.filterNot { it.key == item.key })
            .take(MAX_NOTIFICATIONS)
    }

    internal fun onNotificationRemoved(key: String) {
        _notifications.value = _notifications.value.filterNot { it.key == key }
    }

    fun dismiss(key: String) {
        dismissHandler?.invoke(key)
        onNotificationRemoved(key)
    }

    fun clearHistory() {
        _notifications.value = emptyList()
    }
}
