package com.novapad.bthid

import com.novapad.bthid.bluetooth.HidKeycodes
import com.novapad.bthid.core.input.LiveTypingPreviewState
import org.junit.Assert.*
import org.junit.Test

class LiveTypingPreviewStateTest {

    @Test
    fun `typing sentence with shift, space, and punctuation updates preview immediately`() {
        val state = LiveTypingPreviewState()

        state.applyHidKeyDown(HidKeycodes.KEY_H, shiftHeld = true)
        state.applyHidKeyDown(HidKeycodes.KEY_I)
        state.applyHidKeyDown(HidKeycodes.KEY_1, shiftHeld = true) // '!'
        state.applyHidKeyDown(HidKeycodes.KEY_SPACE)
        state.applyHidKeyDown(HidKeycodes.KEY_O)
        state.applyHidKeyDown(HidKeycodes.KEY_K)

        assertEquals("Hi! ok", state.text)
        assertEquals(6, state.cursorIndex)
    }

    @Test
    fun `backspace, forward delete, and cursor movement edit at exact cursor position`() {
        val state = LiveTypingPreviewState()
        state.insertText("Helo World")
        assertEquals(10, state.cursorIndex)

        // Move left 7 times to position after "Hel"
        repeat(7) { state.applyHidKeyDown(HidKeycodes.KEY_LEFT) }
        assertEquals(3, state.cursorIndex)

        // Insert missing 'l' -> "Hello World", cursor at 4 (before 'o')
        state.applyHidKeyDown(HidKeycodes.KEY_L)
        assertEquals("Hello World", state.text)
        assertEquals(4, state.cursorIndex)

        // Move right past 'o' (cursor at 5), forward delete space, then backspace 'o'
        state.applyHidKeyDown(HidKeycodes.KEY_RIGHT)
        state.applyHidKeyDown(HidKeycodes.KEY_DELETE)
        assertEquals("HelloWorld", state.text)
        state.applyHidKeyDown(HidKeycodes.KEY_BACKSPACE)
        assertEquals("HellWorld", state.text)
    }

    @Test
    fun `multiline enter, up-down navigation, undo, redo, and clear work accurately`() {
        val state = LiveTypingPreviewState()
        state.insertText("Line1")
        state.applyHidKeyDown(HidKeycodes.KEY_ENTER)
        state.insertText("Line2")

        assertEquals("Line1\nLine2", state.text)
        assertEquals(11, state.cursorIndex)

        // Move up to Line1
        state.applyHidKeyDown(HidKeycodes.KEY_UP)
        assertEquals(5, state.cursorIndex)

        // Undo Line2 insert
        assertTrue(state.undo())
        assertEquals("Line1\n", state.text)

        // Redo Line2 insert
        assertTrue(state.redo())
        assertEquals("Line1\nLine2", state.text)

        // Clear
        state.clear()
        assertEquals("", state.text)
        assertEquals(0, state.cursorIndex)
    }
}
