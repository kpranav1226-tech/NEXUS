package com.novapad.bthid.ui.screens

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.snapshots.SnapshotStateList

enum class RootBackAction {
    SHOW_EXIT_PROMPT,
    EXIT_APP
}

/**
 * Single source of truth for NEXUS in-app navigation history and root double-back-to-exit timing.
 *
 * - Child screens push onto the stack so Back always returns to the actual previous destination.
 * - Bottom hub tab switches keep a clean non-duplicated hub stack ([HOME] or [HOME, tab]).
 * - Popping back from any child screen cleans up safely without dropping persistent connections.
 */
class NexusBackStackController(
    initialRoute: NexusRoute = NexusRoute.HOME
) {
    private val _stack: SnapshotStateList<NexusRoute> = mutableStateListOf(initialRoute)
    val stack: List<NexusRoute> get() = _stack

    private var lastRootBackPressMs: Long? = null

    val currentRoute: NexusRoute
        get() = _stack.lastOrNull() ?: NexusRoute.HOME

    val canPop: Boolean
        get() = _stack.size > 1

    fun push(target: NexusRoute) {
        lastRootBackPressMs = null
        val current = currentRoute
        if (target == current) return
        if (current == NexusRoute.ONBOARDING &&
            (target == NexusRoute.HOME || target == NexusRoute.TARGET_SELECTION)
        ) {
            _stack.clear()
            _stack.add(target)
            return
        }
        _stack.add(target)
    }

    fun replaceRoot(target: NexusRoute) {
        lastRootBackPressMs = null
        _stack.clear()
        _stack.add(target)
    }

    fun selectHubTab(tab: NexusRoute) {
        lastRootBackPressMs = null
        if (tab == NexusRoute.HOME) {
            _stack.clear()
            _stack.add(NexusRoute.HOME)
            return
        }
        if (tab in HUB_ROUTES) {
            if (_stack.size == 2 && _stack[0] == NexusRoute.HOME && _stack[1] == tab) {
                return
            }
            _stack.clear()
            _stack.add(NexusRoute.HOME)
            _stack.add(tab)
        } else {
            push(tab)
        }
    }

    fun pop(): NexusRoute? {
        lastRootBackPressMs = null
        if (_stack.size <= 1) return null
        _stack.removeAt(_stack.lastIndex)
        return currentRoute
    }

    fun handleRootBackPress(
        nowMs: Long,
        exitWindowMs: Long = DEFAULT_EXIT_WINDOW_MS
    ): RootBackAction {
        val previous = lastRootBackPressMs
        return if (previous != null && (nowMs - previous) in 0L..exitWindowMs) {
            lastRootBackPressMs = null
            RootBackAction.EXIT_APP
        } else {
            lastRootBackPressMs = nowMs
            RootBackAction.SHOW_EXIT_PROMPT
        }
    }

    fun resetExitPrompt() {
        lastRootBackPressMs = null
    }

    fun restoreStack(routes: List<NexusRoute>) {
        if (routes.isEmpty()) return
        _stack.clear()
        _stack.addAll(routes)
        lastRootBackPressMs = null
    }

    companion object {
        const val DEFAULT_EXIT_WINDOW_MS = 2000L

        val HUB_ROUTES: Set<NexusRoute> = setOf(
            NexusRoute.HOME,
            NexusRoute.PC_MONITOR,
            NexusRoute.CONTROL_HUB,
            NexusRoute.TOOLS_DIR,
            NexusRoute.SETTINGS
        )
    }
}
