package com.novapad.bthid

import com.novapad.bthid.bluetooth.HidKeycodes
import com.novapad.bthid.core.input.GamingKeyboardInputEngine
import com.novapad.bthid.core.input.GamingKeyboardInputEngine.KeyBinding
import org.junit.Assert.*
import org.junit.Test

class GamingKeyboardInputEngineTest {

    private val keyW = KeyBinding("gk_w", HidKeycodes.KEY_W)
    private val keyA = KeyBinding("gk_a", HidKeycodes.KEY_A)
    private val keyS = KeyBinding("gk_s", HidKeycodes.KEY_S)
    private val keyD = KeyBinding("gk_d", HidKeycodes.KEY_D)
    private val keyUp = KeyBinding("gk_up", HidKeycodes.KEY_UP)
    private val keyDown = KeyBinding("gk_down", HidKeycodes.KEY_DOWN)
    private val keyLeft = KeyBinding("gk_left", HidKeycodes.KEY_LEFT)
    private val keyRight = KeyBinding("gk_right", HidKeycodes.KEY_RIGHT)
    private val keySpace = KeyBinding("gk_space", HidKeycodes.KEY_SPACE)
    private val keyE = KeyBinding("gk_e", HidKeycodes.KEY_E)
    private val keyShift = KeyBinding("gk_shift", HidKeycodes.MOD_LEFT_SHIFT, isModifier = true)
    private val keyCtrl = KeyBinding("gk_ctrl", HidKeycodes.MOD_LEFT_CTRL, isModifier = true)
    private val keyAlt = KeyBinding("gk_alt", HidKeycodes.MOD_LEFT_ALT, isModifier = true)

    @Test
    fun `wasd and arrow keys work independently`() {
        val engine = GamingKeyboardInputEngine()
        for (k in listOf(keyW, keyA, keyS, keyD, keyUp, keyDown, keyLeft, keyRight)) {
            val down = engine.onPointerDown(1L, k)
            assertNotNull(down)
            assertEquals(listOf(k.code), down!!.keys)
            val up = engine.onPointerUpOrCancel(1L)
            assertNotNull(up)
            assertTrue(up!!.keys.isEmpty())
        }
    }

    @Test
    fun `all four diagonal wasd combinations register simultaneously`() {
        val engine = GamingKeyboardInputEngine()
        val diagonals = listOf(
            keyW to keyA,
            keyW to keyD,
            keyS to keyA,
            keyS to keyD
        )
        for ((first, second) in diagonals) {
            engine.onPointerDown(1L, first)
            val both = engine.onPointerDown(2L, second)
            assertNotNull(both)
            assertEquals(setOf(first.code, second.code), both!!.keys.toSet())

            // Releasing second finger keeps first finger active
            val afterSecondUp = engine.onPointerUpOrCancel(2L)
            assertNotNull(afterSecondUp)
            assertEquals(listOf(first.code), afterSecondUp!!.keys)

            // Releasing first finger clears state
            val afterFirstUp = engine.onPointerUpOrCancel(1L)
            assertNotNull(afterFirstUp)
            assertTrue(afterFirstUp!!.keys.isEmpty())
        }
    }

    @Test
    fun `simultaneous wasd and arrow keys plus space and modifiers`() {
        val engine = GamingKeyboardInputEngine()

        // W + D + Shift + Space + Up
        engine.onPointerDown(1L, keyW)
        engine.onPointerDown(2L, keyD)
        engine.onPointerDown(3L, keyShift)
        engine.onPointerDown(4L, keySpace)
        val snap = engine.onPointerDown(5L, keyUp)

        assertNotNull(snap)
        assertEquals(HidKeycodes.MOD_LEFT_SHIFT, snap!!.modifiers)
        assertEquals(
            setOf(HidKeycodes.KEY_W, HidKeycodes.KEY_D, HidKeycodes.KEY_SPACE, HidKeycodes.KEY_UP),
            snap.keys.toSet()
        )
    }

    @Test
    fun `multiple modifier combinations combine bitmasks cleanly`() {
        val engine = GamingKeyboardInputEngine()
        engine.onPointerDown(1L, keyShift)
        engine.onPointerDown(2L, keyCtrl)
        engine.onPointerDown(3L, keyAlt)
        val snap = engine.onPointerDown(4L, keyW)

        val expectedMod = (HidKeycodes.MOD_LEFT_SHIFT.toInt() or
            HidKeycodes.MOD_LEFT_CTRL.toInt() or
            HidKeycodes.MOD_LEFT_ALT.toInt()).toByte()

        assertNotNull(snap)
        assertEquals(expectedMod, snap!!.modifiers)
        assertEquals(listOf(HidKeycodes.KEY_W), snap.keys)
    }

    @Test
    fun `supports six simultaneous non-modifier key contacts`() {
        val engine = GamingKeyboardInputEngine()
        val sixKeys = listOf(keyW, keyD, keySpace, keyE, keyUp, keyRight)
        var lastSnap: GamingKeyboardInputEngine.HidKeyboardSnapshot? = null
        sixKeys.forEachIndexed { idx, binding ->
            lastSnap = engine.onPointerDown(idx.toLong() + 10L, binding)
        }
        assertNotNull(lastSnap)
        assertEquals(6, lastSnap!!.keys.size)
        assertEquals(sixKeys.map { it.code }.toSet(), lastSnap!!.keys.toSet())
        assertEquals(6, engine.activePointerCount())
    }

    @Test
    fun `holding same pointer does not emit duplicate key-down reports`() {
        val engine = GamingKeyboardInputEngine()
        val first = engine.onPointerDown(1L, keyW)
        assertNotNull(first)
        val repeat = engine.onPointerDown(1L, keyW)
        assertNull("Holding key should not emit duplicate report", repeat)
    }

    @Test
    fun `global releaseAll clears all active keys and modifiers`() {
        val engine = GamingKeyboardInputEngine()
        engine.onPointerDown(1L, keyW)
        engine.onPointerDown(2L, keyA)
        engine.onPointerDown(3L, keyShift)
        engine.onPointerDown(4L, keySpace)

        val cleared = engine.releaseAll()
        assertNotNull(cleared)
        assertEquals(0.toByte(), cleared!!.modifiers)
        assertTrue(cleared.keys.isEmpty())
        assertEquals(0, engine.activePointerCount())
        assertTrue(engine.pressedKeyIds().isEmpty())
        assertNull("Subsequent releaseAll when already empty returns null", engine.releaseAll())
    }
}
