package com.novapad.bthid.features.airmouse.domain

import kotlin.math.roundToInt

/**
 * Converts processed floating-point cursor deltas into valid signed [-127, 127] HID mouse steps.
 * Maintains a sub-pixel accumulator so slow movements remain smooth and splits oversized deltas.
 */
class CursorMovementMapper {

    private var accX = 0f
    private var accY = 0f

    /**
     * Feeds a processed delta pair and returns zero or more (dx, dy) integer HID reports.
     */
    @Synchronized
    fun mapToReports(deltaX: Float, deltaY: Float): List<Pair<Int, Int>> {
        accX += deltaX
        accY += deltaY

        var intX = accX.roundToInt()
        var intY = accY.roundToInt()

        if (intX == 0 && intY == 0) {
            return emptyList()
        }

        accX -= intX
        accY -= intY

        val reports = mutableListOf<Pair<Int, Int>>()
        while (intX != 0 || intY != 0) {
            val stepX = intX.coerceIn(-127, 127)
            val stepY = intY.coerceIn(-127, 127)
            reports.add(stepX to stepY)
            intX -= stepX
            intY -= stepY
        }
        return reports
    }

    /**
     * Clears any residual sub-pixel accumulation (e.g., on stop, pause, recenter, or BT disconnect).
     */
    @Synchronized
    fun reset() {
        accX = 0f
        accY = 0f
    }
}
