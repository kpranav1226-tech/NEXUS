package com.novapad.bthid.features.mouse.gestures

import kotlin.math.abs
import kotlin.math.hypot

/**
 * Pure-Kotlin multi-finger touchpad gesture recognition engine.
 * Tracks 1..4 pointers independently, enforces strict gesture priorities,
 * and prevents conflicting or duplicate triggers.
 */
class TouchpadGestureEngine {

    data class PointerPoint(
        val id: Long,
        val x: Float,
        val y: Float
    )

    sealed class OutputEvent {
        data class MoveCursor(val dx: Float, val dy: Float) : OutputEvent()
        data class Scroll(val verticalSteps: Int, val horizontalSteps: Int = 0) : OutputEvent()
        data class TriggerGesture(val gesture: GestureType) : OutputEvent()
        data class DragStateChanged(val dragging: Boolean) : OutputEvent()
    }

    private data class TrackedPointer(
        val id: Long,
        val startX: Float,
        val startY: Float,
        var lastX: Float,
        var lastY: Float
    )

    var state: GestureState = GestureState.IDLE
        private set

    private val pointers = LinkedHashMap<Long, TrackedPointer>()
    private var maxPointerCount = 0
    private var gestureStartTimeMs = 0L
    private var totalMovedPx = 0f
    private var initialPinchSpan = 0f
    private var lastPinchTriggerScale = 1f
    private var lastTapReleaseTimeMs = 0L
    private var isDragging = false
    private var gestureTriggered = false
    private var scrollRemY = 0f
    private var scrollRemX = 0f

    var diagnostics: GestureDiagnosticSnapshot = GestureDiagnosticSnapshot()
        private set

    @Synchronized
    fun onFrame(
        pressedPointers: List<PointerPoint>,
        nowMs: Long,
        settings: GestureSettingsData,
        tapToClickEnabled: Boolean,
        naturalScrolling: Boolean,
        scrollSpeed: Float,
        isCancelled: Boolean = false
    ): List<OutputEvent> {
        if (isCancelled) {
            return cancelInternal()
        }

        val events = mutableListOf<OutputEvent>()

        if (pressedPointers.isEmpty()) {
            // All fingers lifted -> evaluate tap if not already triggered as swipe/pinch/drag
            val durationMs = (nowMs - gestureStartTimeMs).coerceAtLeast(0L)
            if (isDragging) {
                isDragging = false
                events.add(OutputEvent.DragStateChanged(false))
            } else if (!gestureTriggered && maxPointerCount > 0 && durationMs <= settings.tapMaxDurationMs && totalMovedPx < 22f) {
                val tapGesture = when (maxPointerCount) {
                    1 -> if (tapToClickEnabled) {
                        if (nowMs - lastTapReleaseTimeMs <= 260L) GestureType.ONE_FINGER_DOUBLE_TAP
                        else GestureType.ONE_FINGER_TAP
                    } else null
                    2 -> if (settings.gesturesEnabled) GestureType.TWO_FINGER_TAP else null
                    3 -> if (settings.gesturesEnabled) GestureType.THREE_FINGER_TAP else null
                    else -> if (settings.gesturesEnabled) GestureType.FOUR_FINGER_TAP else null
                }
                if (tapGesture != null) {
                    state = GestureState.GESTURE_CONFIRMED
                    events.add(OutputEvent.TriggerGesture(tapGesture))
                    diagnostics = diagnostics.copy(
                        state = GestureState.COMPLETED,
                        lastGestureLabel = tapGesture.label,
                        durationMs = durationMs
                    )
                }
                if (maxPointerCount == 1) {
                    lastTapReleaseTimeMs = if (tapGesture == GestureType.ONE_FINGER_DOUBLE_TAP) 0L else nowMs
                }
            }
            resetTracking()
            return events
        }

        // First touch down
        if (pointers.isEmpty()) {
            gestureStartTimeMs = nowMs
            maxPointerCount = pressedPointers.size
            totalMovedPx = 0f
            gestureTriggered = false
            scrollRemY = 0f
            scrollRemX = 0f
            state = GestureState.TRACKING
            for (pt in pressedPointers) {
                pointers[pt.id] = TrackedPointer(pt.id, pt.x, pt.y, pt.x, pt.y)
            }
            // Check 1-finger double-tap-and-hold drag initiation
            if (pressedPointers.size == 1 && (nowMs - lastTapReleaseTimeMs) <= 240L) {
                isDragging = true
                events.add(OutputEvent.DragStateChanged(true))
            }
            if (pressedPointers.size == 2) {
                initialPinchSpan = spanBetween(pressedPointers[0], pressedPointers[1])
                lastPinchTriggerScale = 1f
            }
            updateDiagnostics(pressedPointers.size, 0f, 1f, nowMs)
            return events
        }

        // Update tracked pointers & detect new fingers joining
        var newFingerJoined = false
        for (pt in pressedPointers) {
            val existing = pointers[pt.id]
            if (existing == null) {
                pointers[pt.id] = TrackedPointer(pt.id, pt.x, pt.y, pt.x, pt.y)
                newFingerJoined = true
            }
        }
        val activeIds = pressedPointers.map { it.id }.toSet()
        pointers.keys.retainAll(activeIds)

        if (pressedPointers.size > maxPointerCount) {
            maxPointerCount = pressedPointers.size
        }
        if (newFingerJoined && pressedPointers.size == 2) {
            initialPinchSpan = spanBetween(pressedPointers[0], pressedPointers[1])
            lastPinchTriggerScale = 1f
        }

        // Process movement based on maxPointerCount (conflict-free priority!)
        var avgDx = 0f
        var avgDy = 0f
        var totalFromStartX = 0f
        var totalFromStartY = 0f
        for (pt in pressedPointers) {
            val tr = pointers[pt.id] ?: continue
            avgDx += (pt.x - tr.lastX)
            avgDy += (pt.y - tr.lastY)
            totalFromStartX += (pt.x - tr.startX)
            totalFromStartY += (pt.y - tr.startY)
            tr.lastX = pt.x
            tr.lastY = pt.y
        }
        val count = pressedPointers.size.toFloat()
        avgDx /= count
        avgDy /= count
        totalFromStartX /= count
        totalFromStartY /= count
        totalMovedPx += hypot(avgDx, avgDy)

        val swipeDist = hypot(totalFromStartX, totalFromStartY)
        var pinchScale = 1f

        when {
            maxPointerCount == 1 && pressedPointers.size == 1 -> {
                if (totalMovedPx >= 12f) {
                    gestureTriggered = true
                }
                if ((avgDx != 0f || avgDy != 0f) && (totalMovedPx >= 5f || isDragging)) {
                    events.add(OutputEvent.MoveCursor(avgDx, avgDy))
                }
            }

            maxPointerCount == 2 && pressedPointers.size == 2 && settings.gesturesEnabled -> {
                if (swipeDist >= 12f) {
                    gestureTriggered = true
                }
                val curSpan = spanBetween(pressedPointers[0], pressedPointers[1])
                if (initialPinchSpan > 24f) {
                    pinchScale = curSpan / initialPinchSpan
                }
                val pinchDelta = abs(pinchScale - lastPinchTriggerScale) * settings.pinchSensitivity
                if (pinchDelta >= 0.24f) {
                    state = GestureState.PINCH_CANDIDATE
                    gestureTriggered = true
                    val g = if (pinchScale > lastPinchTriggerScale) GestureType.PINCH_OUT else GestureType.PINCH_IN
                    lastPinchTriggerScale = pinchScale
                    events.add(OutputEvent.TriggerGesture(g))
                    diagnostics = diagnostics.copy(lastGestureLabel = g.label)
                } else if (state != GestureState.PINCH_CANDIDATE) {
                    val dir = if (naturalScrolling) 1f else -1f
                    scrollRemY += (avgDy * dir * scrollSpeed * settings.scrollSensitivity) / 18f
                    scrollRemX += (avgDx * dir * scrollSpeed * settings.scrollSensitivity) / 22f
                    val stepY = scrollRemY.toInt()
                    val stepX = scrollRemX.toInt()
                    if (stepY != 0 || stepX != 0) {
                        scrollRemY -= stepY
                        scrollRemX -= stepX
                        gestureTriggered = true
                        events.add(OutputEvent.Scroll(stepY, stepX))
                    }
                }
            }

            (maxPointerCount == 3 || maxPointerCount == 4) && !gestureTriggered && settings.gesturesEnabled -> {
                state = GestureState.SWIPE_CANDIDATE
                if (swipeDist >= settings.swipeThresholdPx) {
                    gestureTriggered = true
                    state = GestureState.GESTURE_CONFIRMED
                    val g = classifySwipe(maxPointerCount, totalFromStartX, totalFromStartY)
                    events.add(OutputEvent.TriggerGesture(g))
                    diagnostics = diagnostics.copy(
                        state = GestureState.ACTION_EXECUTING,
                        lastGestureLabel = g.label
                    )
                }
            }
        }

        updateDiagnostics(pressedPointers.size, swipeDist, pinchScale, nowMs)
        return events
    }

    @Synchronized
    fun cancel(): List<OutputEvent> = cancelInternal()

    private fun cancelInternal(): List<OutputEvent> {
        val events = mutableListOf<OutputEvent>()
        if (isDragging) {
            isDragging = false
            events.add(OutputEvent.DragStateChanged(false))
        }
        resetTracking()
        state = GestureState.CANCELLED
        diagnostics = diagnostics.copy(state = GestureState.CANCELLED, fingerCount = 0)
        return events
    }

    private fun resetTracking() {
        pointers.clear()
        maxPointerCount = 0
        totalMovedPx = 0f
        initialPinchSpan = 0f
        lastPinchTriggerScale = 1f
        gestureTriggered = false
        scrollRemY = 0f
        scrollRemX = 0f
        state = GestureState.IDLE
    }

    private fun classifySwipe(fingers: Int, dx: Float, dy: Float): GestureType {
        val horizontal = abs(dx) >= abs(dy)
        return if (fingers == 3) {
            when {
                horizontal && dx > 0 -> GestureType.THREE_FINGER_SWIPE_RIGHT
                horizontal -> GestureType.THREE_FINGER_SWIPE_LEFT
                dy < 0 -> GestureType.THREE_FINGER_SWIPE_UP
                else -> GestureType.THREE_FINGER_SWIPE_DOWN
            }
        } else {
            when {
                horizontal && dx > 0 -> GestureType.FOUR_FINGER_SWIPE_RIGHT
                horizontal -> GestureType.FOUR_FINGER_SWIPE_LEFT
                dy < 0 -> GestureType.FOUR_FINGER_SWIPE_UP
                else -> GestureType.FOUR_FINGER_SWIPE_DOWN
            }
        }
    }

    private fun spanBetween(a: PointerPoint, b: PointerPoint): Float = hypot(a.x - b.x, a.y - b.y)

    private fun updateDiagnostics(fingerCount: Int, swipeDist: Float, pinchScale: Float, nowMs: Long) {
        diagnostics = diagnostics.copy(
            state = state,
            fingerCount = fingerCount,
            swipeDistancePx = swipeDist,
            pinchScale = pinchScale,
            durationMs = (nowMs - gestureStartTimeMs).coerceAtLeast(0L)
        )
    }
}
