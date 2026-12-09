package com.novapad.bthid.bluetooth

import com.novapad.bthid.features.mouse.gestures.GestureSettingsData
import com.novapad.bthid.features.mouse.gestures.GestureType
import com.novapad.bthid.features.mouse.gestures.TouchpadGestureEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BluetoothMouseReliabilityTest {

    @Test
    fun tapJitterDoesNotEmitCursorMovementOrFalseTapAfterMove() {
        val engine = TouchpadGestureEngine()
        val settings = GestureSettingsData()

        // Down -> tiny 2px jitter -> Up within 100ms: should emit ONE_FINGER_TAP, zero MoveCursor
        engine.onFrame(listOf(TouchpadGestureEngine.PointerPoint(1L, 100f, 100f)), 1000L, settings, true, false, 1f)
        val moveSmall = engine.onFrame(listOf(TouchpadGestureEngine.PointerPoint(1L, 102f, 101f)), 1030L, settings, true, false, 1f)
        assertTrue(moveSmall.none { it is TouchpadGestureEngine.OutputEvent.MoveCursor })

        val tapUp = engine.onFrame(emptyList(), 1080L, settings, true, false, 1f)
        assertTrue(tapUp.any { it is TouchpadGestureEngine.OutputEvent.TriggerGesture && it.gesture == GestureType.ONE_FINGER_TAP })
    }

    @Test
    fun realCursorMovementSuppressesTapOnRelease() {
        val engine = TouchpadGestureEngine()
        val settings = GestureSettingsData()

        engine.onFrame(listOf(TouchpadGestureEngine.PointerPoint(1L, 100f, 100f)), 2000L, settings, true, false, 1f)
        val moves = engine.onFrame(listOf(TouchpadGestureEngine.PointerPoint(1L, 120f, 100f)), 2040L, settings, true, false, 1f)
        assertTrue(moves.any { it is TouchpadGestureEngine.OutputEvent.MoveCursor })

        val up = engine.onFrame(emptyList(), 2080L, settings, true, false, 1f)
        assertTrue(up.none { it is TouchpadGestureEngine.OutputEvent.TriggerGesture })
    }

    @Test
    fun twoFingerScrollMovementSuppressesRightClickTap() {
        val engine = TouchpadGestureEngine()
        val settings = GestureSettingsData()

        engine.onFrame(
            listOf(
                TouchpadGestureEngine.PointerPoint(1L, 100f, 100f),
                TouchpadGestureEngine.PointerPoint(2L, 160f, 100f)
            ),
            3000L,
            settings,
            true,
            false,
            1f
        )
        engine.onFrame(
            listOf(
                TouchpadGestureEngine.PointerPoint(1L, 100f, 115f),
                TouchpadGestureEngine.PointerPoint(2L, 160f, 115f)
            ),
            3050L,
            settings,
            true,
            false,
            1f
        )
        val up = engine.onFrame(emptyList(), 3100L, settings, true, false, 1f)
        assertTrue(up.none { it is TouchpadGestureEngine.OutputEvent.TriggerGesture })
    }

    @Test
    fun comboDescriptorContainsExpectedMouseAndKeyboardReportIds() {
        val desc = HidDescriptors.MOUSE_AND_KEYBOARD_DESCRIPTOR
        // Mouse Report ID = 1, Keyboard Report ID = 2
        assertEquals(0x85.toByte(), desc[6])
        assertEquals(0x01.toByte(), desc[7])
        assertTrue(desc.size > 40)
    }
}
