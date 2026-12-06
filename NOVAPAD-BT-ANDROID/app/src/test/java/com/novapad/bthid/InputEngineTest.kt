package com.novapad.bthid

import com.novapad.bthid.bluetooth.HidDescriptors
import com.novapad.bthid.bluetooth.HidKeycodes
import com.novapad.bthid.core.input.InputEngine
import org.junit.Assert.*
import org.junit.Test

class InputEngineTest {

    @Test
    fun `radial deadzone returns zero inside inner deadzone`() {
        val (x, y) = InputEngine.processAnalogStick(0.05f, -0.04f, innerDeadzone = 0.08f)
        assertEquals(0f, x, 0.0001f)
        assertEquals(0f, y, 0.0001f)
    }

    @Test
    fun `radial deadzone rescales smoothly outside inner deadzone`() {
        val (x, y) = InputEngine.processAnalogStick(1.0f, 0.0f, innerDeadzone = 0.08f, outerDeadzone = 0.02f)
        assertEquals(1.0f, x, 0.01f)
        assertEquals(0.0f, y, 0.0001f)
    }

    @Test
    fun `exponential curve softens mid-range deflection`() {
        val (linX, _) = InputEngine.processAnalogStick(0.5f, 0f, innerDeadzone = 0.08f, exponential = false)
        val (expX, _) = InputEngine.processAnalogStick(0.5f, 0f, innerDeadzone = 0.08f, exponential = true)
        assertTrue("Expected exponential ($expX) < linear ($linX)", expX < linX)
    }

    @Test
    fun `invertY flips Y axis`() {
        val (_, y) = InputEngine.processAnalogStick(0f, 0.8f, invertY = true)
        assertTrue(y < -0.5f)
    }

    @Test
    fun `normalizedToHidByte maps range accurately`() {
        assertEquals(0, InputEngine.normalizedToHidByte(-1.0f))
        assertEquals(127, InputEngine.normalizedToHidByte(0.0f))
        assertEquals(255, InputEngine.normalizedToHidByte(1.0f))
    }

    @Test
    fun `hidKeycodes maps uppercase and symbols with shift`() {
        val upperA = HidKeycodes.charToHid('A')
        assertNotNull(upperA)
        assertEquals(HidKeycodes.MOD_LEFT_SHIFT, upperA!!.first)
        assertEquals(HidKeycodes.KEY_A, upperA.second)

        val bang = HidKeycodes.charToHid('!')
        assertNotNull(bang)
        assertEquals(HidKeycodes.MOD_LEFT_SHIFT, bang!!.first)
        assertEquals(HidKeycodes.KEY_1, bang.second)
    }

    @Test
    fun `hid descriptors end with End Collection`() {
        assertEquals(0xC0.toByte(), HidDescriptors.GAMEPAD_PS5_DESCRIPTOR.last())
        assertEquals(0xC0.toByte(), HidDescriptors.MOUSE_AND_KEYBOARD_DESCRIPTOR.last())
    }
}
