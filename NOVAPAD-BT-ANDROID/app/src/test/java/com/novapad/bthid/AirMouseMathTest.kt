package com.novapad.bthid

import android.view.Surface
import com.novapad.bthid.features.airmouse.data.MotionFilter
import com.novapad.bthid.features.airmouse.data.Quaternion
import com.novapad.bthid.features.airmouse.domain.CursorMovementMapper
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
}
