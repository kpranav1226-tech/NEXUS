package com.novapad.bthid

import com.novapad.bthid.features.airmouse.data.AirMouseProfileId
import com.novapad.bthid.features.airmouse.data.AirMouseSettingsData
import com.novapad.bthid.features.airmouse.data.MotionFilter
import com.novapad.bthid.features.airmouse.data.VolumeButtonAction
import com.novapad.bthid.features.airmouse.domain.VolumeButtonMouseController
import com.novapad.bthid.features.airmouse.domain.VolumeButtonMouseController.*
import org.junit.Assert.*
import org.junit.Test

class AirMouseProUpgradeTest {

    @Test
    fun `stabilizeMotion dampens micro tremor more than fast swings`() {
        val micro = MotionFilter.stabilizeMotion(previous = 0f, current = 1.0f, stabilization = 0.7f)
        val fast = MotionFilter.stabilizeMotion(previous = 0f, current = 20.0f, stabilization = 0.7f)
        assertTrue("Micro tremor should be dampened ($micro)", micro < 0.5f)
        assertTrue("Fast swing should pass mostly unattenuated ($fast)", fast > 14f)
    }

    @Test
    fun `volumeButtonMouseController supports scroll and presentation special actions`() {
        val ctrl = VolumeButtonMouseController()
        val presSettings = AirMouseSettingsData(
            volumeButtonsEnabled = true,
            restoreNormalVolume = false,
            volumeUpAction = VolumeButtonAction.NEXT_SLIDE,
            volumeDownAction = VolumeButtonAction.PREV_SLIDE
        )

        val (c1, o1) = ctrl.handleKeyEvent(PhysicalKey.VOLUME_UP, KeyActionType.DOWN, 0, false, true, presSettings)
        assertTrue(c1)
        assertEquals(listOf(Output.SpecialAction(VolumeButtonAction.NEXT_SLIDE)), o1)

        ctrl.handleKeyEvent(PhysicalKey.VOLUME_UP, KeyActionType.UP, 0, false, true, presSettings)

        val (c2, o2) = ctrl.handleKeyEvent(PhysicalKey.VOLUME_DOWN, KeyActionType.DOWN, 0, false, true, presSettings)
        assertTrue(c2)
        assertEquals(listOf(Output.SpecialAction(VolumeButtonAction.PREV_SLIDE)), o2)
    }

    @Test
    fun `all five air mouse profiles and default safety bounds exist`() {
        assertEquals(5, AirMouseProfileId.entries.size)
        val defaults = AirMouseSettingsData()
        assertEquals(0.35f, defaults.precisionModeScale, 0.001f)
        assertEquals(15, defaults.dragLockTimeoutSec)
        assertTrue(defaults.smartAccelerationEnabled)
    }
}
