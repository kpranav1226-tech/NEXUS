package com.novapad.bthid.core.input

import com.novapad.bthid.bluetooth.HidKeycodes

/**
 * Shared local text-editing state for NEXUS Live Typing Preview.
 * Updates immediately on every keystroke, backspace, forward delete,
 * cursor movement, paste, clear, undo, and redo.
 */
class LiveTypingPreviewState {

    data class Snapshot(val text: String, val cursorIndex: Int)

    var text: String = ""
        private set

    var cursorIndex: Int = 0
        private set

    private val undoStack = ArrayDeque<Snapshot>()
    private val redoStack = ArrayDeque<Snapshot>()

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    fun applyHidKeyDown(
        keyCode: Byte,
        shiftHeld: Boolean = false,
        capsActive: Boolean = false,
        ctrlHeld: Boolean = false,
        altHeld: Boolean = false,
        winHeld: Boolean = false
    ) {
        if (ctrlHeld) {
            when (keyCode) {
                HidKeycodes.KEY_Z -> undo()
                HidKeycodes.KEY_Y -> redo()
            }
            return
        }
        if (altHeld || winHeld) return

        when (keyCode) {
            HidKeycodes.KEY_BACKSPACE -> backspace()
            HidKeycodes.KEY_DELETE -> forwardDelete()
            HidKeycodes.KEY_LEFT -> moveLeft()
            HidKeycodes.KEY_RIGHT -> moveRight()
            HidKeycodes.KEY_HOME -> moveHome()
            HidKeycodes.KEY_END -> moveEnd()
            HidKeycodes.KEY_UP -> moveUp()
            HidKeycodes.KEY_DOWN -> moveDown()
            HidKeycodes.KEY_ENTER, HidKeycodes.KEY_KP_ENTER -> insertAtCursor("\n")
            HidKeycodes.KEY_TAB -> insertAtCursor("  ")
            HidKeycodes.KEY_SPACE -> insertAtCursor(" ")
            else -> {
                val ch = hidToChar(keyCode, shiftHeld, capsActive)
                if (ch != null) {
                    insertAtCursor(ch.toString())
                }
            }
        }
    }

    fun insertText(value: String) {
        if (value.isEmpty()) return
        insertAtCursor(value)
    }

    fun clear() {
        if (text.isEmpty()) return
        pushUndo()
        text = ""
        cursorIndex = 0
    }

    fun undo(): Boolean {
        if (undoStack.isEmpty()) return false
        redoStack.addLast(Snapshot(text, cursorIndex))
        if (redoStack.size > 50) redoStack.removeFirst()
        val prev = undoStack.removeLast()
        text = prev.text
        cursorIndex = prev.cursorIndex.coerceIn(0, text.length)
        return true
    }

    fun redo(): Boolean {
        if (redoStack.isEmpty()) return false
        undoStack.addLast(Snapshot(text, cursorIndex))
        if (undoStack.size > 50) undoStack.removeFirst()
        val next = redoStack.removeLast()
        text = next.text
        cursorIndex = next.cursorIndex.coerceIn(0, text.length)
        return true
    }

    private fun insertAtCursor(str: String) {
        pushUndo()
        val safeIdx = cursorIndex.coerceIn(0, text.length)
        text = text.substring(0, safeIdx) + str + text.substring(safeIdx)
        cursorIndex = safeIdx + str.length
    }

    private fun backspace() {
        if (cursorIndex <= 0 || text.isEmpty()) return
        pushUndo()
        val safeIdx = cursorIndex.coerceIn(1, text.length)
        text = text.removeRange(safeIdx - 1, safeIdx)
        cursorIndex = safeIdx - 1
    }

    private fun forwardDelete() {
        if (cursorIndex >= text.length || text.isEmpty()) return
        pushUndo()
        val safeIdx = cursorIndex.coerceIn(0, text.length - 1)
        text = text.removeRange(safeIdx, safeIdx + 1)
        cursorIndex = safeIdx.coerceIn(0, text.length)
    }

    private fun moveLeft() {
        if (cursorIndex > 0) cursorIndex -= 1
    }

    private fun moveRight() {
        if (cursorIndex < text.length) cursorIndex += 1
    }

    private fun moveHome() {
        val lineStart = text.lastIndexOf('\n', startIndex = (cursorIndex - 1).coerceAtLeast(0))
        cursorIndex = if (cursorIndex == 0 || lineStart < 0) 0 else lineStart + 1
    }

    private fun moveEnd() {
        val lineEnd = text.indexOf('\n', startIndex = cursorIndex)
        cursorIndex = if (lineEnd < 0) text.length else lineEnd
    }

    private fun moveUp() {
        val curLineStart = text.lastIndexOf('\n', startIndex = (cursorIndex - 1).coerceAtLeast(0)).let {
            if (cursorIndex == 0 || it < 0) 0 else it + 1
        }
        if (curLineStart == 0) {
            cursorIndex = 0
            return
        }
        val col = cursorIndex - curLineStart
        val prevLineEnd = curLineStart - 1
        val prevLineStart = text.lastIndexOf('\n', startIndex = (prevLineEnd - 1).coerceAtLeast(0)).let {
            if (prevLineEnd == 0 || it < 0) 0 else it + 1
        }
        val prevLineLen = prevLineEnd - prevLineStart
        cursorIndex = prevLineStart + col.coerceAtMost(prevLineLen)
    }

    private fun moveDown() {
        val curLineStart = text.lastIndexOf('\n', startIndex = (cursorIndex - 1).coerceAtLeast(0)).let {
            if (cursorIndex == 0 || it < 0) 0 else it + 1
        }
        val curLineEnd = text.indexOf('\n', startIndex = cursorIndex)
        if (curLineEnd < 0) {
            cursorIndex = text.length
            return
        }
        val col = cursorIndex - curLineStart
        val nextLineStart = curLineEnd + 1
        val nextLineEnd = text.indexOf('\n', startIndex = nextLineStart).let { if (it < 0) text.length else it }
        val nextLineLen = nextLineEnd - nextLineStart
        cursorIndex = nextLineStart + col.coerceAtMost(nextLineLen)
    }

    private fun pushUndo() {
        undoStack.addLast(Snapshot(text, cursorIndex))
        if (undoStack.size > 50) undoStack.removeFirst()
        redoStack.clear()
    }

    private fun hidToChar(keyCode: Byte, shift: Boolean, caps: Boolean): Char? {
        val upperLetter = shift xor caps
        val codeInt = keyCode.toInt() and 0xFF
        if (codeInt in 0x04..0x1D) {
            val base = 'a' + (codeInt - 0x04)
            return if (upperLetter) base.uppercaseChar() else base
        }
        return when (keyCode) {
            HidKeycodes.KEY_1 -> if (shift) '!' else '1'
            HidKeycodes.KEY_2 -> if (shift) '@' else '2'
            HidKeycodes.KEY_3 -> if (shift) '#' else '3'
            HidKeycodes.KEY_4 -> if (shift) '$' else '4'
            HidKeycodes.KEY_5 -> if (shift) '%' else '5'
            HidKeycodes.KEY_6 -> if (shift) '^' else '6'
            HidKeycodes.KEY_7 -> if (shift) '&' else '7'
            HidKeycodes.KEY_8 -> if (shift) '*' else '8'
            HidKeycodes.KEY_9 -> if (shift) '(' else '9'
            HidKeycodes.KEY_0 -> if (shift) ')' else '0'
            HidKeycodes.KEY_MINUS -> if (shift) '_' else '-'
            HidKeycodes.KEY_EQUAL -> if (shift) '+' else '='
            HidKeycodes.KEY_LEFT_BRACKET -> if (shift) '{' else '['
            HidKeycodes.KEY_RIGHT_BRACKET -> if (shift) '}' else ']'
            HidKeycodes.KEY_BACKSLASH -> if (shift) '|' else '\\'
            HidKeycodes.KEY_SEMICOLON -> if (shift) ':' else ';'
            HidKeycodes.KEY_APOSTROPHE -> if (shift) '"' else '\''
            HidKeycodes.KEY_GRAVE -> if (shift) '~' else '`'
            HidKeycodes.KEY_COMMA -> if (shift) '<' else ','
            HidKeycodes.KEY_PERIOD -> if (shift) '>' else '.'
            HidKeycodes.KEY_SLASH -> if (shift) '?' else '/'
            HidKeycodes.KEY_KP_0 -> '0'
            HidKeycodes.KEY_KP_1 -> '1'
            HidKeycodes.KEY_KP_2 -> '2'
            HidKeycodes.KEY_KP_3 -> '3'
            HidKeycodes.KEY_KP_4 -> '4'
            HidKeycodes.KEY_KP_5 -> '5'
            HidKeycodes.KEY_KP_6 -> '6'
            HidKeycodes.KEY_KP_7 -> '7'
            HidKeycodes.KEY_KP_8 -> '8'
            HidKeycodes.KEY_KP_9 -> '9'
            HidKeycodes.KEY_KP_DOT -> '.'
            HidKeycodes.KEY_KP_DIVIDE -> '/'
            HidKeycodes.KEY_KP_MULTIPLY -> '*'
            HidKeycodes.KEY_KP_MINUS -> '-'
            HidKeycodes.KEY_KP_PLUS -> '+'
            else -> null
        }
    }
}
