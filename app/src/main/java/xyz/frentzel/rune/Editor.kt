// SPDX-License-Identifier: GPL-3.0-only
package xyz.frentzel.rune

import android.icu.text.BreakIterator
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection

/**
 * Writes to the text field. Text goes straight in, with no composing text, and nothing about it is
 * kept but whether the last key was a letter: the app is asked each time, so it can't disagree.
 */
class Editor(private val connection: () -> InputConnection?, private val sendKey: (Int) -> Unit) {
    var field = Field(EditorInfo())
        private set
    private var afterLetter = false

    fun start(field: Field) {
        this.field = field
        afterLetter = false
    }

    /** The cursor may be anywhere now. */
    fun onCursorMoved() {
        afterLetter = false
    }

    fun input(code: Int, text: String?) {
        when (code) {
            Code.DELETE -> delete()
            Code.ENTER -> enter()
            Code.NEXT -> connection()?.performEditorAction(EditorInfo.IME_ACTION_NEXT)
            Code.PREVIOUS -> connection()?.performEditorAction(EditorInfo.IME_ACTION_PREVIOUS)
            Code.TEXT -> if (text != null) type(text)
            else -> if (code >= Code.SPACE) type(String(Character.toChars(code)))
        }
    }

    /** Whether the next letter should be a capital: never right after a letter, so don't ask then. */
    fun capitals(): Boolean = when {
        field.allCapitals -> true
        !field.wantsCapitals || afterLetter -> false
        else -> connection()?.getCursorCapsMode(field.inputType) ?: 0 != 0
    }

    private fun type(text: String) {
        afterLetter = Character.isLetter(text.codePointBefore(text.length))
        // Apps without a text field often read digits only as key presses.
        if (field.wantsKeyEvents && text.length == 1 && text[0] in '0'..'9') sendKey(KeyEvent.KEYCODE_0 + (text[0] - '0'))
        else connection()?.commitText(text, 1)
    }

    private fun enter() {
        afterLetter = false
        val action = field.action
        when {
            field.wantsKeyEvents -> sendKey(KeyEvent.KEYCODE_ENTER)
            action != null -> connection()?.performEditorAction(action)
            else -> connection()?.commitText("\n", 1)
        }
    }

    private fun delete() {
        afterLetter = false
        val connection = connection() ?: return
        if (field.wantsKeyEvents) return sendKey(KeyEvent.KEYCODE_DEL)
        if (!connection.getSelectedText(0).isNullOrEmpty()) {
            connection.commitText("", 1)
            return
        }
        val before = connection.getTextBeforeCursor(LONGEST_CHARACTER, 0)
        // At the start of a field some apps still do something: join two paragraphs, say.
        if (before.isNullOrEmpty()) sendKey(KeyEvent.KEYCODE_DEL)
        else connection.deleteSurroundingText(lastCharacter(before.toString()), 0)
    }

    private companion object {
        /** An emoji of a family is 11 long, and skin tones or a flag's tags add to that. */
        const val LONGEST_CHARACTER = 64

        /** The length of what a reader sees as the last character, which may be several code points. */
        fun lastCharacter(text: String): Int {
            val characters = BreakIterator.getCharacterInstance()
            characters.setText(text)
            return text.length - characters.preceding(text.length)
        }
    }
}
