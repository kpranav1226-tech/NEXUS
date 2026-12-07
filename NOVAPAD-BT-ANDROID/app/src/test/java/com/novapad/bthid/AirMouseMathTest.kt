package com.novapad.bthid

import android.view.Surface
import com.novapad.bthid.features.airmouse.data.MotionFilter
import com.novapad.bthid.features.airmouse.data.Quaternion
import com.novapad.bthid.features.airmouse.data.TiltGestureState
import com.novapad.bthid.features.airmouse.domain.CursorMovementMapper
import com.novapad.bthid.features.airmouse.domain.TiltClickGestureDetector
import org.junit.Assert.*
import org.junit.Test

class AirMouseMathTest {

    @Test
    fun `relativeRotation from identical quaternions is identity and produces zero tilt`() {
        val neutral = MotionFilter.normalizeQuaternion(Quaternion(0.92f, 0.25f, -0.18f, 0.23f))
        val qRel = MotionFilter.relativeRotation(neutral, neutral)
        val (horiz, vert) = MotionFilter.extractRelativeTilt(qRel)
        assertEquals(0f, horiz, 0.001f)
        assertEquals(0f, vert, 0.001f)
    }

    @Test
    fun `deadZone zeroes out stationary jitter and rescales outside threshold`() {
        val (zx, zy) = MotionFilter.applyDeadZone(0.02f, -0.02f, deadZone = 0.05f)
        assertEquals(0f, zx, 0.0001f)
        assertEquals(0f, zy, 0.0001f)

        val (mx, my) = MotionFilter.applyDeadZone(0.5f, 0f, deadZone = 0.05f)
        assertTrue(mx > 0.4f)
        assertEquals(0f, my, 0.0001f)
    }

    @Test
    fun `display rotation remaps axes correctly`() {
        val (x90, y90) = MotionFilter.remapForDisplayRotation(10f, 5f, Surface.ROTATION_90)
        assertEquals(-5f, x90, 0.001f)
        assertEquals(10f, y90, 0.001f)

        val (x270, y270) = MotionFilter.remapForDisplayRotation(10f, 5f, Surface.ROTATION_270)
        assertEquals(5f, x270, 0.001f)
        assertEquals(-10f, y270, 0.001f)
    }

    @Test
    fun `cursorMovementMapper accumulates subpixel deltas and splits large steps`() {
        val mapper = CursorMovementMapper()
        assertTrue(mapper.mapToReports(0.3f, 0.3f).isEmpty())
        val second = mapper.mapToReports(0.3f, 0.3f)
        assertEquals(listOf(1 to 1), second)

        val large = mapper.mapToReports(200f, -150f)
        assertEquals(2, large.size)
        assertEquals(127 to -127, large[0])
        assertEquals(73 to -23, large[1])

        mapper.reset()
        assertTrue(mapper.mapToReports(0.2f, 0.2f).isEmpty())
    }

    @Test
    fun `dpiMultiplier scales monotonically from 400 to 3200 DPI`() {
        val low = MotionFilter.dpiMultiplier(400)
        val normal = MotionFilter.dpiMultiplier(1200)
        val high = MotionFilter.dpiMultiplier(3200)
        assertEquals(1.0f, normal, 0.001f)
        assertTrue(low < normal)
        assertTrue(high > normal)
        assertEquals(low, MotionFilter.dpiMultiplier(100), 0.001f)
        assertEquals(high, MotionFilter.dpiMultiplier(5000), 0.001f)
    }

    @Test
    fun `tiltClickGestureDetector fires once per full tilt and re-arms only at neutral`() {
        val detector = TiltClickGestureDetector()

        // Small tilt does not trigger
        val small = detector.update(rollDeg = -25f, nowMs = 100L, enabled = true)
        assertEquals(TiltGestureState.NEUTRAL, small.state)
        assertNull(small.triggeredSide)
        assertFalse(small.suppressCursor)

        // Cross left threshold -> LEFT_CANDIDATE (suppresses cursor)
        val cand = detector.update(rollDeg = -75f, nowMs = 200L, enabled = true, holdDurationMs = 240L)
        assertEquals(TiltGestureState.LEFT_CANDIDATE, cand.state)
        assertNull(cand.triggeredSide)
        assertTrue(cand.suppressCursor)

        // Hold past 240ms -> fires LEFT once, enters WAIT_FOR_NEUTRAL
        val confirmed = detector.update(rollDeg = -76f, nowMs = 460L, enabled = true, holdDurationMs = 240L)
        assertEquals(TiltClickGestureDetector.TiltSide.LEFT, confirmed.triggeredSide)
        assertEquals(TiltGestureState.CONFIRMED, confirmed.state)

        // Continuing to hold tilted does NOT trigger another click
        val heldAgain = detector.update(rollDeg = -80f, nowMs = 900L, enabled = true, holdDurationMs = 240L)
        assertNull(heldAgain.triggeredSide)
        assertEquals(TiltGestureState.WAIT_FOR_NEUTRAL, heldAgain.state)

        // Returning to neutral re-arms
        val rearmed = detector.update(rollDeg = 5f, nowMs = 1200L, enabled = true)
        assertEquals(TiltGestureState.NEUTRAL, rearmed.state)
        assertFalse(rearmed.suppressCursor)

        // Full right tilt -> triggers RIGHT once
        detector.update(rollDeg = 75f, nowMs = 1300L, enabled = true, holdDurationMs = 240L)
        val rightConfirmed = detector.update(rollDeg = 76f, nowMs = 1560L, enabled = true, holdDurationMs = 240L)
        assertEquals(TiltClickGestureDetector.TiltSide.RIGHT, rightConfirmed.triggeredSide)
    }
}
