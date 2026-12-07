package com.novapad.bthid.features.navigation

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

private val Context.navLayoutDataStore: DataStore<Preferences> by preferencesDataStore(name = "nexus_nav_layout_prefs")

class NavigationLayoutRepository(private val context: Context) {

    private object Keys {
        val ORDER = stringPreferencesKey("nav_panel_order")
        val PLACEMENT = stringPreferencesKey("nav_placement")
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _settings = MutableStateFlow(NavigationLayoutSettings())
    val settings: StateFlow<NavigationLayoutSettings> = _settings.asStateFlow()

    init {
        scope.launch {
            context.navLayoutDataStore.data.collect { prefs ->
                val rawOrder = prefs[Keys.ORDER]
                val parsedOrder = if (!rawOrder.isNullOrBlank()) {
                    rawOrder.split(",")
                        .mapNotNull { name -> runCatching { NavPanelId.valueOf(name.trim()) }.getOrNull() }
                        .let { NavigationDragDropController.validateOrder(it) }
                } else {
                    NavigationLayoutSettings.DEFAULT_ORDER
                }

                val placement = runCatching {
                    NavigationPlacement.valueOf(prefs[Keys.PLACEMENT] ?: NavigationPlacement.LEFT_RAIL.name)
                }.getOrDefault(NavigationPlacement.LEFT_RAIL)

                _settings.value = NavigationLayoutSettings(order = parsedOrder, placement = placement)
            }
        }
    }

    fun saveLayout(newSettings: NavigationLayoutSettings) {
        val validated = newSettings.copy(
            order = NavigationDragDropController.validateOrder(newSettings.order)
        )
        _settings.value = validated
        scope.launch {
            context.navLayoutDataStore.edit { prefs ->
                prefs[Keys.ORDER] = validated.order.joinToString(",") { it.name }
                prefs[Keys.PLACEMENT] = validated.placement.name
            }
        }
    }

    fun resetToDefault() {
        saveLayout(NavigationLayoutSettings())
    }
}
