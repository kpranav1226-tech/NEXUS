package com.novapad.bthid.features.keyboard.editing

/**
 * Tracks horizontal finger drag on the Spacebar when Spacebar Cursor Mode is active,
 * emitting discrete cursor step counts (-1 left, +1 right) per [stepThresholdPx].
 */
class SpacebarCursorController(
    private val stepThresholdPx: Float = 24f
) {
    private var accumulatedDx = 0f

    fun onHorizontalDrag(dx: Float): Int {
        accumulatedDx += dx
        val steps = (accumulatedDx / stepThresholdPx).toInt()
        if (steps != 0) {
            accumulatedDx -= steps * stepThresholdPx
        }
        return steps
    }

    fun reset() {
        accumulatedDx = 0f
    }
}
