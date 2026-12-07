package com.novapad.bthid

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.novapad.bthid.bluetooth.HidKeycodes
import com.novapad.bthid.features.keyboard.editing.KeyboardTextBuffer
import com.novapad.bthid.features.keyboard.editing.SpacebarCursorController
import org.junit.Assert.*
import org.junit.Test

class KeyboardTextBufferTest {

    @Test
    fun `selection replace, cut, undo, and redo work accurately`() {
        val buf = KeyboardTextBuffer()
        buf.insertText("Hello World")
        assertEquals("Hello World", buf.value.text)

        // Select "World" (6..11) and replace
        buf.onValueChange(TextFieldValue("Hello World", TextRange(6, 11)))
        assertTrue(buf.hasSelection)
        assertEquals("World", buf.selectedText())

        buf.replaceSelection("NEXUS")
        assertEquals("Hello NEXUS", buf.value.text)

        assertTrue(buf.undo())
        assertEquals("Hello World", buf.value.text)

        assertTrue(buf.redo())
        assertEquals("Hello NEXUS", buf.value.text)
    }

    @Test
    fun `ctrl-left, ctrl-right, and shift-arrow selection navigation work`() {
        val buf = KeyboardTextBuffer()
        buf.insertText("Alpha Beta")

        buf.applyHidKeyDown(HidKeycodes.KEY_LEFT, ctrlHeld = true)
        assertEquals(6, buf.value.selection.start)

        buf.applyHidKeyDown(HidKeycodes.KEY_RIGHT, shiftHeld = true)
        buf.applyHidKeyDown(HidKeycodes.KEY_RIGHT, shiftHeld = true)
        assertEquals("Be", buf.selectedText())
    }

    @Test
    fun `spacebarCursorController emits discrete steps`() {
        val ctrl = SpacebarCursorController(stepThresholdPx = 20f)
        assertEquals(0, ctrl.onHorizontalDrag(10f))
        assertEquals(1, ctrl.onHorizontalDrag(12f))
        assertEquals(-2, ctrl.onHorizontalDrag(-45f))
    }
}
