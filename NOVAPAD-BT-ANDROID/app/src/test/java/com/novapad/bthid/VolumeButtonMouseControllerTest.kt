package com.novapad.bthid

import com.novapad.bthid.features.airmouse.data.AirMouseSettingsData
import com.novapad.bthid.features.airmouse.data.VolumeButtonAction
import com.novapad.bthid.features.airmouse.domain.VolumeButtonMouseController
import com.novapad.bthid.features.airmouse.domain.VolumeButtonMouseController.*
import org.junit.Assert.*
import org.junit.Test

class VolumeButtonMouseControllerTest {

    @Test
    fun `volume up and down trigger left and right clicks and ignore key repeat`() {
        val ctrl = VolumeButtonMouseController()
        val settings = AirMouseSettingsData(
            volumeButtonsEnabled = true,
            restoreNormalVolume = false,
            volumeHoldToDrag = false,
            volumeUpAction = VolumeButtonAction.LEFT_CLICK,
            volumeDownAction = VolumeButtonAction.RIGHT_CLICK
        )

        val (c1, out1) = ctrl.handleKeyEvent(PhysicalKey.VOLUME_UP, KeyActionType.DOWN, 0, false, true, settings)
        assertTrue(c1)
        assertEquals(listOf(Output.ClickTap(0)), out1)

        // Key repeat must be consumed without firing duplicate click
        val (cRepeat, outRepeat) = ctrl.handleKeyEvent(PhysicalKey.VOLUME_UP, KeyActionType.DOWN, 1, false, true, settings)
        assertTrue(cRepeat)
        assertTrue(outRepeat.isEmpty())

        ctrl.handleKeyEvent(PhysicalKey.VOLUME_UP, KeyActionType.UP, 0, false, true, settings)

        val (c2, out2) = ctrl.handleKeyEvent(PhysicalKey.VOLUME_DOWN, KeyActionType.DOWN, 0, false, true, settings)
        assertTrue(c2)
        assertEquals(listOf(Output.ClickTap(1)), out2)
    }

    @Test
    fun `hold-to-drag keeps button down until release or releaseAll`() {
        val ctrl = VolumeButtonMouseController()
        val dragSettings = AirMouseSettingsData(volumeButtonsEnabled = true, volumeHoldToDrag = true)

        val (cDown, outDown) = ctrl.handleKeyEvent(PhysicalKey.VOLUME_UP, KeyActionType.DOWN, 0, false, true, dragSettings)
        assertTrue(cDown)
        assertEquals(listOf(Output.MouseButton(0, true)), outDown)
        assertTrue(ctrl.hasHeldKeys())

        val (cUp, outUp) = ctrl.handleKeyEvent(PhysicalKey.VOLUME_UP, KeyActionType.UP, 0, false, true, dragSettings)
        assertTrue(cUp)
        assertEquals(listOf(Output.MouseButton(0, false)), outUp)
        assertFalse(ctrl.hasHeldKeys())
    }

    @Test
    fun `normal volume is preserved when inactive or restoreNormalVolume is true`() {
        val ctrl = VolumeButtonMouseController()
        val normalVol = AirMouseSettingsData(volumeButtonsEnabled = true, restoreNormalVolume = true)

        val (c1, out1) = ctrl.handleKeyEvent(PhysicalKey.VOLUME_UP, KeyActionType.DOWN, 0, false, true, normalVol)
        assertFalse(c1)
        assertTrue(out1.isEmpty())

        val (c2, out2) = ctrl.handleKeyEvent(PhysicalKey.VOLUME_UP, KeyActionType.DOWN, 0, false, false, AirMouseSettingsData())
        assertFalse(c2)
        assertTrue(out2.isEmpty())
    }
}
