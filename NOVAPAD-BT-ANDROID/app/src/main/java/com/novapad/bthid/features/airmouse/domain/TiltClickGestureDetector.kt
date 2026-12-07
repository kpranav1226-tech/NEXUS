package com.novapad.bthid.features.airmouse.domain

import com.novapad.bthid.features.airmouse.data.TiltGestureState
import kotlin.math.abs

/**
 * Pure-Kotlin 7-state Tilt-to-Click gesture detector.
 *
 * State machine:
 *   NEUTRAL -> LEFT_CANDIDATE / RIGHT_CANDIDATE -> CONFIRMED -> CLICK_DOWN -> CLICK_UP -> WAIT_FOR_NEUTRAL
 *
 * Guarantees:
 * - Exactly one click per confirmed full tilt.
 * - No repeated clicks while phone remains tilted.
 * - Requires returning within [neutralRearmDeg] of calibrated neutral before re-arming.
 * - Suppresses cursor movement when crossing the tilt-click threshold.
 */
class TiltClickGestureDetector {

    enum class TiltSide { LEFT, RIGHT }

    data class GestureResult(
        val state: TiltGestureState,
        val triggeredSide: TiltSide? = null,
        val suppressCursor: Boolean = false
    )

    var state: TiltGestureState = TiltGestureState.NEUTRAL
        private set

    private var candidateStartMs: Long = 0L

    @Synchronized
    fun update(
        rollDeg: Float,
        nowMs: Long,
        enabled: Boolean,
        leftThresholdDeg: Float = 70f,
        rightThresholdDeg: Float = 70f,
        neutralRearmDeg: Float = 15f,
        holdDurationMs: Long = 240L
    ): GestureResult {
        if (!enabled) {
            state = TiltGestureState.NEUTRAL
            return GestureResult(state, null, suppressCursor = false)
        }

        return when (state) {
            TiltGestureState.NEUTRAL -> {
                when {
                    rollDeg <= -leftThresholdDeg -> {
                        state = TiltGestureState.LEFT_CANDIDATE
                        candidateStartMs = nowMs
                        GestureResult(state, null, suppressCursor = true)
                    }
                    rollDeg >= rightThresholdDeg -> {
                        state = TiltGestureState.RIGHT_CANDIDATE
                        candidateStartMs = nowMs
                        GestureResult(state, null, suppressCursor = true)
                    }
                    else -> GestureResult(state, null, suppressCursor = false)
                }
            }

            TiltGestureState.LEFT_CANDIDATE -> {
                if (rollDeg > -(leftThresholdDeg - 8f)) {
                    state = TiltGestureState.NEUTRAL
                    GestureResult(state, null, suppressCursor = false)
                } else if (nowMs - candidateStartMs >= holdDurationMs) {
                    state = TiltGestureState.WAIT_FOR_NEUTRAL
                    GestureResult(TiltGestureState.CONFIRMED, TiltSide.LEFT, suppressCursor = true)
                } else {
                    GestureResult(state, null, suppressCursor = true)
                }
            }

            TiltGestureState.RIGHT_CANDIDATE -> {
                if (rollDeg < (rightThresholdDeg - 8f)) {
                    state = TiltGestureState.NEUTRAL
                    GestureResult(state, null, suppressCursor = false)
                } else if (nowMs - candidateStartMs >= holdDurationMs) {
                    state = TiltGestureState.WAIT_FOR_NEUTRAL
                    GestureResult(TiltGestureState.CONFIRMED, TiltSide.RIGHT, suppressCursor = true)
                } else {
                    GestureResult(state, null, suppressCursor = true)
                }
            }

            TiltGestureState.CONFIRMED,
            TiltGestureState.CLICK_DOWN,
            TiltGestureState.CLICK_UP,
            TiltGestureState.WAIT_FOR_NEUTRAL -> {
                if (abs(rollDeg) <= neutralRearmDeg) {
                    state = TiltGestureState.NEUTRAL
                    GestureResult(state, null, suppressCursor = false)
                } else {
                    state = TiltGestureState.WAIT_FOR_NEUTRAL
                    GestureResult(state, null, suppressCursor = abs(rollDeg) > leftThresholdDeg.coerceAtMost(rightThresholdDeg) * 0.7f)
                }
            }
        }
    }

    @Synchronized
    fun reset() {
        state = TiltGestureState.NEUTRAL
        candidateStartMs = 0L
    }
}
