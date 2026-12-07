package com.novapad.bthid

import com.novapad.bthid.features.mouse.gestures.*
import com.novapad.bthid.features.mouse.gestures.TouchpadGestureEngine.OutputEvent
import com.novapad.bthid.features.mouse.gestures.TouchpadGestureEngine.PointerPoint
import org.junit.Assert.*
import org.junit.Test

class TouchpadGestureEngineTest {

    private val settings = GestureSettingsData(
        gesturesEnabled = true,
        hostOs = HostOsProfile.WINDOWS,
        swipeThresholdPx = 80f,
        tapMaxDurationMs = 230L
    )

    @Test
    fun `two-finger tap triggers TWO_FINGER_TAP without firing one-finger tap`() {
        val engine = TouchpadGestureEngine()
        engine.onFrame(listOf(PointerPoint(1, 100f, 100f), PointerPoint(2, 160f, 100f)), 100L, settings, true, false, 1f)
        val release = engine.onFrame(emptyList(), 180L, settings, true, false, 1f)
        assertEquals(listOf(OutputEvent.TriggerGesture(GestureType.TWO_FINGER_TAP)), release)
    }

    @Test
    fun `three-finger swipe up triggers THREE_FINGER_SWIPE_UP once and suppresses tap`() {
        val engine = TouchpadGestureEngine()
        engine.onFrame(
            listOf(PointerPoint(1, 100f, 300f), PointerPoint(2, 150f, 300f), PointerPoint(3, 200f, 300f)),
            100L, settings, true, false, 1f
        )
        val swipe = engine.onFrame(
            listOf(PointerPoint(1, 100f, 180f), PointerPoint(2, 150f, 180f), PointerPoint(3, 200f, 180f)),
            150L, settings, true, false, 1f
        )
        assertEquals(listOf(OutputEvent.TriggerGesture(GestureType.THREE_FINGER_SWIPE_UP)), swipe)

        // Lifting fingers after swipe must NOT fire a 3-finger tap
        val release = engine.onFrame(emptyList(), 200L, settings, true, false, 1f)
        assertTrue(release.isEmpty())
    }

    @Test
    fun `two-finger pinch outward triggers PINCH_OUT without scrolling`() {
        val engine = TouchpadGestureEngine()
        engine.onFrame(listOf(PointerPoint(1, 100f, 200f), PointerPoint(2, 200f, 200f)), 100L, settings, true, false, 1f)
        val pinch = engine.onFrame(listOf(PointerPoint(1, 60f, 200f), PointerPoint(2, 240f, 200f)), 140L, settings, true, false, 1f)
        assertTrue(pinch.any { it == OutputEvent.TriggerGesture(GestureType.PINCH_OUT) })
        assertFalse(pinch.any { it is OutputEvent.Scroll })
    }

    @Test
    fun `gesture cancellation resets state and does not trigger tap`() {
        val engine = TouchpadGestureEngine()
        engine.onFrame(listOf(PointerPoint(1, 100f, 100f), PointerPoint(2, 160f, 100f)), 100L, settings, true, false, 1f)
        val cancelled = engine.onFrame(emptyList(), 150L, settings, true, false, 1f, isCancelled = true)
        assertTrue(cancelled.isEmpty())
        assertEquals(GestureState.CANCELLED, engine.state)
    }
}
