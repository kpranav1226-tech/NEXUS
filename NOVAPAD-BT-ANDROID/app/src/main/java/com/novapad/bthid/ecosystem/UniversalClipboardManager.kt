package com.novapad.bthid.ecosystem

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

data class ClipboardEntry(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val sourceDeviceName: String,
    val direction: String, // "SENT" or "RECEIVED"
    val timestampMs: Long = System.currentTimeMillis()
)

/**
 * User-controlled Universal Clipboard manager.
 * Respects Android background clipboard restrictions: never silently reads clipboard in the background.
 */
class UniversalClipboardManager(private val context: Context) {

    private val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager

    private val _syncEnabled = MutableStateFlow(true)
    val syncEnabled: StateFlow<Boolean> = _syncEnabled.asStateFlow()

    private val _history = MutableStateFlow<List<ClipboardEntry>>(emptyList())
    val history: StateFlow<List<ClipboardEntry>> = _history.asStateFlow()

    fun setSyncEnabled(enabled: Boolean) {
        _syncEnabled.value = enabled
    }

    fun readForegroundClipboardText(): String? {
        if (!_syncEnabled.value) return null
        val clip = clipboard?.primaryClip ?: return null
        if (clip.itemCount == 0) return null
        return clip.getItemAt(0).coerceToText(context)?.toString()?.takeIf { it.isNotBlank() }
    }

    fun recordSent(text: String, targetName: String) {
        val clipped = text.take(MAX_CLIPBOARD_CHARS)
        _history.value = (listOf(
            ClipboardEntry(text = clipped, sourceDeviceName = "This Device -> $targetName", direction = "SENT")
        ) + _history.value).take(MAX_HISTORY)
    }

    fun applyReceivedClipboard(text: String, sourceDeviceName: String): Boolean {
        if (!_syncEnabled.value || text.isBlank()) return false
        val clipped = text.take(MAX_CLIPBOARD_CHARS)
        clipboard?.setPrimaryClip(ClipData.newPlainText("NEXUS Clipboard", clipped))
        _history.value = (listOf(
            ClipboardEntry(text = clipped, sourceDeviceName = sourceDeviceName, direction = "RECEIVED")
        ) + _history.value).take(MAX_HISTORY)
        return true
    }

    fun clearHistory() {
        _history.value = emptyList()
    }

    companion object {
        private const val MAX_HISTORY = 50
        private const val MAX_CLIPBOARD_CHARS = 32_768
    }
}
