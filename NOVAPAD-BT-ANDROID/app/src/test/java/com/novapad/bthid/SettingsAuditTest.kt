package com.novapad.bthid

import com.novapad.bthid.core.input.InputEngine
import com.novapad.bthid.features.airmouse.data.AirMouseSettingsData
import com.novapad.bthid.features.airmouse.data.DpiPreset
import com.novapad.bthid.features.airmouse.data.TiltClickAction
import org.junit.Assert.*
import org.junit.Test

class SettingsAuditTest {

    @Test
    fun `processMouseDelta applies acceleration only when enabled`() {
        val noAccel = InputEngine.processMouseDelta(30f, speed = 1.5f, accelerationEnabled = false)
        val withAccel = InputEngine.processMouseDelta(30f, speed = 1.5f, accelerationEnabled = true)

        assertEquals(45f, noAccel, 0.001f)
        assertTrue("Expected acceleration ($withAccel) > linear ($noAccel)", withAccel > noAccel)
    }

    @Test
    fun `airMouseSettingsData has valid defaults and tilt click actions`() {
        val defaults = AirMouseSettingsData()
        assertEquals(1200, defaults.dpi)
        assertEquals(70f, defaults.leftTiltThresholdDeg, 0.01f)
        assertEquals(70f, defaults.rightTiltThresholdDeg, 0.01f)
        assertEquals(TiltClickAction.LEFT_CLICK, defaults.leftTiltAction)
        assertEquals(TiltClickAction.RIGHT_CLICK, defaults.rightTiltAction)
        assertFalse(defaults.screenLockEnabled)
        assertEquals(6, DpiPreset.entries.size)
    }
}
