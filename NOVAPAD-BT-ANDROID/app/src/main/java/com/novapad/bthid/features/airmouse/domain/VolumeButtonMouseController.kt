package com.novapad.bthid.features.airmouse.domain

import com.novapad.bthid.features.airmouse.data.AirMouseSettingsData
import com.novapad.bthid.features.airmouse.data.VolumeButtonAction

/**
 * Pure-Kotlin state machine for physical Volume Up / Volume Down mouse clicking & drag.
 *
 * - Ignores key-repeat events (`repeatCount > 0` or already-held key).
 * - Preserves normal Android volume when Air Mouse is inactive, disabled, or `restoreNormalVolume` is true.
 * - Releases all held mouse buttons on cancel, focus loss, or lifecycle pause.
 */
class VolumeButtonMouseController {

    enum class PhysicalKey { VOLUME_UP, VOLUME_DOWN }
    enum class KeyActionType { DOWN, UP }

    sealed class Output {
        data class MouseButton(val buttonIndex: Int, val pressed: Boolean) : Output()
        data class ClickTap(val buttonIndex: Int) : Output()
        data class SpecialAction(val action: VolumeButtonAction) : Output()
    }

    private val heldKeys = mutableSetOf<PhysicalKey>()
    private val heldButtons = mutableMapOf<PhysicalKey, Int>()

    @Synchronized
    fun handleKeyEvent(
        key: PhysicalKey,
        action: KeyActionType,
        repeatCount: Int,
        isCanceled: Boolean,
        isAirMouseActive: Boolean,
        settings: AirMouseSettingsData
    ): Pair<Boolean, List<Output>> {
        if (!isAirMouseActive || !settings.volumeButtonsEnabled || settings.restoreNormalVolume) {
            val cleanup = releaseAll()
            return false to cleanup
        }

        val mapped = when (key) {
            PhysicalKey.VOLUME_UP -> settings.volumeUpAction
            PhysicalKey.VOLUME_DOWN -> settings.volumeDownAction
        }
        if (mapped == VolumeButtonAction.NONE) return false to emptyList()
        val btnIdx = mapped.mouseButtonIndex

        if (isCanceled || action == KeyActionType.UP) {
            heldKeys.remove(key)
            val releasedBtn = heldButtons.remove(key)
            val outs = if (releasedBtn != null) listOf(Output.MouseButton(releasedBtn, false)) else emptyList()
            return true to outs
        }

        // KeyActionType.DOWN
        if (repeatCount > 0 || key in heldKeys) {
            // Consume repeat events without firing duplicate clicks
            return true to emptyList()
        }

        heldKeys.add(key)
        if (btnIdx == null) {
            return true to listOf(Output.SpecialAction(mapped))
        }
        return if (settings.volumeHoldToDrag) {
            heldButtons[key] = btnIdx
            true to listOf(Output.MouseButton(btnIdx, true))
        } else {
            true to listOf(Output.ClickTap(btnIdx))
        }
    }

    @Synchronized
    fun releaseAll(): List<Output> {
        val outs = heldButtons.values.map { Output.MouseButton(it, false) }
        heldKeys.clear()
        heldButtons.clear()
        return outs
    }

    @Synchronized
    fun hasHeldKeys(): Boolean = heldKeys.isNotEmpty() || heldButtons.isNotEmpty()
}
