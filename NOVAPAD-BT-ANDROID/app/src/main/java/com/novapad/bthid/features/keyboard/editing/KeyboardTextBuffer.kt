package com.novapad.bthid.features.keyboard.editing

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.novapad.bthid.bluetooth.HidKeycodes

/**
 * Single source of truth for NEXUS Keyboard text editing, cursor position,
 * selection range, and undo/redo history.
 */
class KeyboardTextBuffer {

    var value: TextFieldValue = TextFieldValue("")
        private set

    private val undoStack = ArrayDeque<TextFieldValue>()
    private val redoStack = ArrayDeque<TextFieldValue>()

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()
    val hasSelection: Boolean get() = !value.selection.collapsed

    fun onValueChange(newValue: TextFieldValue) {
        if (newValue.text != value.text) {
            pushUndo()
        }
        value = newValue
    }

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
                HidKeycodes.KEY_A -> selectAll()
                HidKeycodes.KEY_LEFT -> moveWordLeft(extendSelection = shiftHeld)
                HidKeycodes.KEY_RIGHT -> moveWordRight(extendSelection = shiftHeld)
            }
            return
        }
        if (altHeld || winHeld) return

        when (keyCode) {
            HidKeycodes.KEY_BACKSPACE -> backspace()
            HidKeycodes.KEY_DELETE -> forwardDelete()
            HidKeycodes.KEY_LEFT -> moveCursorHorizontal(-1, extendSelection = shiftHeld)
            HidKeycodes.KEY_RIGHT -> moveCursorHorizontal(1, extendSelection = shiftHeld)
            HidKeycodes.KEY_UP -> moveCursorVertical(-1, extendSelection = shiftHeld)
            HidKeycodes.KEY_DOWN -> moveCursorVertical(1, extendSelection = shiftHeld)
            HidKeycodes.KEY_HOME -> moveHome(extendSelection = shiftHeld)
            HidKeycodes.KEY_END -> moveEnd(extendSelection = shiftHeld)
            HidKeycodes.KEY_ENTER, HidKeycodes.KEY_KP_ENTER -> replaceSelection("\n")
            HidKeycodes.KEY_TAB -> replaceSelection("  ")
            HidKeycodes.KEY_SPACE -> replaceSelection(" ")
            else -> {
                val ch = hidToChar(keyCode, shiftHeld, capsActive)
                if (ch != null) {
                    replaceSelection(ch.toString())
                }
            }
        }
    }

    fun insertText(str: String) {
        if (str.isEmpty()) return
        replaceSelection(str)
    }

    fun replaceSelection(replacement: String) {
        pushUndo()
        val text = value.text
        val min = value.selection.min.coerceIn(0, text.length)
        val max = value.selection.max.coerceIn(0, text.length)
        val nextText = text.substring(0, min) + replacement + text.substring(max)
        val nextCursor = min + replacement.length
        value = TextFieldValue(nextText, TextRange(nextCursor))
    }

    fun selectedText(): String {
        if (value.selection.collapsed) return ""
        val min = value.selection.min.coerceIn(0, value.text.length)
        val max = value.selection.max.coerceIn(0, value.text.length)
        return value.text.substring(min, max)
    }

    fun cutSelection(): String {
        val sel = selectedText()
        if (sel.isNotEmpty()) {
            replaceSelection("")
        }
        return sel
    }

    fun selectAll() {
        value = value.copy(selection = TextRange(0, value.text.length))
    }

    fun clear() {
        if (value.text.isEmpty()) return
        pushUndo()
        value = TextFieldValue("", TextRange(0))
    }

    fun undo(): Boolean {
        if (undoStack.isEmpty()) return false
        redoStack.addLast(value)
        if (redoStack.size > 60) redoStack.removeFirst()
        value = undoStack.removeLast()
        return true
    }

    fun redo(): Boolean {
        if (redoStack.isEmpty()) return false
        undoStack.addLast(value)
        if (undoStack.size > 60) undoStack.removeFirst()
        value = redoStack.removeLast()
        return true
    }

    fun moveCursorHorizontal(delta: Int, extendSelection: Boolean = false) {
        val len = value.text.length
        val target = (value.selection.end + delta).coerceIn(0, len)
        value = if (extendSelection) {
            value.copy(selection = TextRange(value.selection.start, target))
        } else {
            val base = if (!value.selection.collapsed && delta < 0) value.selection.min
            else if (!value.selection.collapsed && delta > 0) value.selection.max
            else target
            value.copy(selection = TextRange(base))
        }
    }

    private fun moveWordLeft(extendSelection: Boolean) {
        val text = value.text
        var pos = value.selection.end.coerceIn(0, text.length)
        while (pos > 0 && text[pos - 1].isWhitespace()) pos--
        while (pos > 0 && !text[pos - 1].isWhitespace()) pos--
        value = if (extendSelection) {
            value.copy(selection = TextRange(value.selection.start, pos))
        } else {
            value.copy(selection = TextRange(pos))
        }
    }

    private fun moveWordRight(extendSelection: Boolean) {
        val text = value.text
        var pos = value.selection.end.coerceIn(0, text.length)
        while (pos < text.length && !text[pos].isWhitespace()) pos++
        while (pos < text.length && text[pos].isWhitespace()) pos++
        value = if (extendSelection) {
            value.copy(selection = TextRange(value.selection.start, pos))
        } else {
            value.copy(selection = TextRange(pos))
        }
    }

    private fun moveHome(extendSelection: Boolean) {
        val text = value.text
        val cur = value.selection.end.coerceIn(0, text.length)
        val lineStart = if (cur == 0) 0 else (text.lastIndexOf('\n', cur - 1).let { if (it < 0) 0 else it + 1 })
        value = if (extendSelection) {
            value.copy(selection = TextRange(value.selection.start, lineStart))
        } else {
            value.copy(selection = TextRange(lineStart))
        }
    }

    private fun moveEnd(extendSelection: Boolean) {
        val text = value.text
        val cur = value.selection.end.coerceIn(0, text.length)
        val lineEnd = text.indexOf('\n', cur).let { if (it < 0) text.length else it }
        value = if (extendSelection) {
            value.copy(selection = TextRange(value.selection.start, lineEnd))
        } else {
            value.copy(selection = TextRange(lineEnd))
        }
    }

    private fun moveCursorVertical(dir: Int, extendSelection: Boolean) {
        val text = value.text
        val cur = value.selection.end.coerceIn(0, text.length)
        val curLineStart = if (cur == 0) 0 else (text.lastIndexOf('\n', cur - 1).let { if (it < 0) 0 else it + 1 })
        val col = cur - curLineStart

        val target = if (dir < 0) {
            if (curLineStart == 0) 0 else {
                val prevLineEnd = curLineStart - 1
                val prevLineStart = if (prevLineEnd == 0) 0 else (text.lastIndexOf('\n', prevLineEnd - 1).let { if (it < 0) 0 else it + 1 })
                prevLineStart + col.coerceAtMost(prevLineEnd - prevLineStart)
            }
        } else {
            val curLineEnd = text.indexOf('\n', cur)
            if (curLineEnd < 0) text.length else {
                val nextLineStart = curLineEnd + 1
                val nextLineEnd = text.indexOf('\n', nextLineStart).let { if (it < 0) text.length else it }
                nextLineStart + col.coerceAtMost(nextLineEnd - nextLineStart)
            }
        }
        value = if (extendSelection) {
            value.copy(selection = TextRange(value.selection.start, target))
        } else {
            value.copy(selection = TextRange(target))
        }
    }

    private fun backspace() {
        val text = value.text
        if (!value.selection.collapsed) {
            replaceSelection("")
            return
        }
        val cur = value.selection.start.coerceIn(0, text.length)
        if (cur <= 0) return
        pushUndo()
        value = TextFieldValue(text.removeRange(cur - 1, cur), TextRange(cur - 1))
    }

    private fun forwardDelete() {
        val text = value.text
        if (!value.selection.collapsed) {
            replaceSelection("")
            return
        }
        val cur = value.selection.start.coerceIn(0, text.length)
        if (cur >= text.length) return
        pushUndo()
        value = TextFieldValue(text.removeRange(cur, cur + 1), TextRange(cur))
    }

    private fun pushUndo() {
        undoStack.addLast(value)
        if (undoStack.size > 60) undoStack.removeFirst()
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
