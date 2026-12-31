// SPDX-License-Identifier: GPL-3.0-only
package xyz.frentzel.rune

import android.text.InputType
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.MotionEvent.PointerCoords
import android.view.MotionEvent.PointerProperties
import android.view.View.MeasureSpec
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputConnectionWrapper
import android.widget.EditText
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/** Touches on the real keyboard, through the real service, into a real text field. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TypingTest {
    private val service = Robolectric.setupService(RuneService::class.java)
    private val edit = EditText(RuntimeEnvironment.getApplication())
    private val view = service.onCreateInputView() as KeyboardView

    /** What the app got besides text. */
    private val events = mutableListOf<String>()

    private val text get() = edit.text.toString()
    private val sentences = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES

    private fun open(type: Int = InputType.TYPE_CLASS_TEXT, options: Int = EditorInfo.IME_ACTION_DONE, before: String = "", emptyField: Boolean = false) {
        edit.inputType = InputType.TYPE_CLASS_TEXT
        edit.setText(before)
        edit.setSelection(before.length)
        val connection = object : InputConnectionWrapper(checkNotNull(edit.onCreateInputConnection(EditorInfo())), false) {
            override fun sendKeyEvent(event: KeyEvent): Boolean {
                if (event.action == KeyEvent.ACTION_DOWN) events += "key ${event.keyCode}"
                return true
            }

            override fun performEditorAction(action: Int): Boolean {
                events += "action $action"
                return true
            }

            override fun getTextBeforeCursor(n: Int, flags: Int) = if (emptyField) "" else super.getTextBeforeCursor(n, flags)
        }
        start(connection, EditorInfo().apply {
            inputType = type
            imeOptions = options
        })
        view.measure(MeasureSpec.makeMeasureSpec(1078, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(1200, MeasureSpec.EXACTLY))
        view.layout(0, 0, 1078, 1200)
    }

    private fun start(connection: InputConnection, info: EditorInfo) {
        service.onCreateInputMethodInterface().startInput(connection, info)
        service.onStartInputView(info, false)
    }

    private fun key(name: String): Key = view.keyboard.keys.first {
        when (name) {
            "shift" -> it.code == Code.SHIFT
            "delete" -> it.code == Code.DELETE
            "enter" -> it.code == Code.ENTER
            "space" -> it.code == Code.SPACE
            else -> it.spec.label == name
        }
    }

    private val down = mutableListOf<Triple<Int, Float, Float>>()

    private fun send(action: Int, pointer: Int) {
        val index = down.indexOfFirst { it.first == pointer }
        val masked = if (down.size == 1 || action == MotionEvent.ACTION_MOVE) action
        else (if (action == MotionEvent.ACTION_DOWN) MotionEvent.ACTION_POINTER_DOWN else MotionEvent.ACTION_POINTER_UP) or
            (index shl MotionEvent.ACTION_POINTER_INDEX_SHIFT)
        val properties = down.map { PointerProperties().apply { id = it.first } }.toTypedArray()
        val places = down.map { PointerCoords().apply { x = it.second; y = it.third } }.toTypedArray()
        view.dispatchTouchEvent(MotionEvent.obtain(0, 0, masked, down.size, properties, places, 0, 0, 1f, 1f, 0, 0, 0, 0))
    }

    private fun press(name: String, pointer: Int = 0) {
        val key = key(name)
        down += Triple(pointer, key.x + key.width / 2f, view.keyboardTop + key.y + key.height / 2f)
        send(MotionEvent.ACTION_DOWN, pointer)
    }

    private fun move(x: Float, y: Float, pointer: Int = 0) {
        down[down.indexOfFirst { it.first == pointer }] = Triple(pointer, x, y)
        send(MotionEvent.ACTION_MOVE, pointer)
    }

    private fun lift(pointer: Int = 0) {
        send(MotionEvent.ACTION_UP, pointer)
        down.removeAll { it.first == pointer }
    }

    private fun tap(vararg names: String) = names.forEach {
        press(it)
        lift()
    }

    private fun pass(milliseconds: Long) = ShadowLooper.idleMainLooper(milliseconds, TimeUnit.MILLISECONDS)

    private val page get() = view.keyboard.page
    private val shift get() = view.keyboard.shift

    @Test
    fun `types what is pressed and nothing else`() {
        open()
        tap("t", "e", "h", "space", "space", "i", ".")
        assertEquals("teh  i.", text)
        assertEquals(-1, android.view.inputmethod.BaseInputConnection.getComposingSpanStart(edit.text))
    }

    @Test
    fun `capitals start a sentence`() {
        open(sentences)
        assertEquals(Shift.AUTO, shift)
        tap("H", "i", ".", "space")
        assertEquals(Shift.AUTO, shift)
        tap("Y", "o")
        assertEquals("Hi. Yo", text)
    }

    @Test
    fun `no capitals where the app asks for none`() {
        open()
        assertEquals(Shift.OFF, shift)
    }

    @Test
    fun `an app that wants capitals gets them all`() {
        open(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS)
        tap("A", "B", "C")
        assertEquals("ABC", text)
    }

    @Test
    fun `shift is for one letter, twice for all`() {
        open()
        tap("shift", "A", "b")
        pass(1000)
        tap("shift", "shift")
        assertEquals(Shift.LOCKED, shift)
        tap("C", "D", "shift", "e")
        assertEquals("AbCDe", text)
    }

    @Test
    fun `holding shift locks it`() {
        open()
        press("shift")
        pass(500)
        lift()
        assertEquals(Shift.LOCKED, shift)
    }

    @Test
    fun `shift held while typing lets go afterwards`() {
        open()
        press("shift", 0)
        press("A", 1)
        lift(1)
        press("B", 1)
        lift(1)
        lift(0)
        tap("c")
        assertEquals("ABc", text)
    }

    @Test
    fun `a late report of the last letter doesn't undo shift`() {
        open(sentences, before = "a")
        tap("b", "shift")
        service.onUpdateSelection(1, 1, 2, 2, -1, -1)
        pass(500)
        assertEquals(Shift.ONCE, shift)
    }

    @Test
    fun `moving the cursor to a sentence's start capitalises`() {
        open(sentences, before = "a")
        assertEquals(Shift.OFF, shift)
        edit.setSelection(0)
        service.onUpdateSelection(1, 1, 0, 0, -1, -1)
        pass(500)
        assertEquals(Shift.AUTO, shift)
    }

    @Test
    fun `sliding from shift types one capital`() {
        open()
        press("shift")
        val a = key("A")
        move(a.x + 10f, view.keyboardTop + a.y + 10f)
        lift()
        tap("b")
        assertEquals("Ab", text)
    }

    @Test
    fun `space after a symbol goes back to letters`() {
        open()
        tap("?123", "1", "space")
        assertEquals(Page.LETTERS, page)
        tap("?123", "space")
        assertEquals(Page.SYMBOLS, page)
        tap("ABC", "a")
        assertEquals("1  a", text)
    }

    @Test
    fun `sliding from the symbols key types one symbol`() {
        open()
        press("?123")
        val at = key("@")
        move(at.x + 10f, view.keyboardTop + at.y + 10f)
        lift()
        assertEquals("@", text)
        assertEquals(Page.LETTERS, page)
    }

    @Test
    fun `two thumbs keep their order`() {
        open()
        press("a", 0)
        press("b", 1)
        lift(1)
        press("c", 1)
        lift(0)
        lift(1)
        assertEquals("abc", text)
    }

    @Test
    fun `a long press offers accents`() {
        open()
        press("n")
        pass(400)
        assertEquals("", text)
        lift()
        assertEquals("!", text)
        press("s")
        pass(400)
        val s = key("s")
        move(s.x + s.width * 1.5f, view.keyboardTop + s.y + s.height / 2f)
        lift()
        assertEquals("!ß", text)
    }

    @Test
    fun `leaving the popups types nothing`() {
        open()
        press("n")
        pass(400)
        move(20f, 1190f)
        lift()
        assertEquals("", text)
    }

    @Test
    fun `delete takes one character as the reader sees it`() {
        open(before = "ae\u0301\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67\uD83C\uDDEB\uD83C\uDDF7")
        tap("delete")
        assertEquals("ae\u0301\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67", text)
        tap("delete")
        assertEquals("ae\u0301", text)
        tap("delete")
        assertEquals("a", text)
    }

    @Test
    fun `delete takes the selection`() {
        open(before = "one two")
        edit.setSelection(0, 4)
        tap("delete")
        assertEquals("two", text)
    }

    @Test
    fun `delete in an empty field is a key press`() {
        open(emptyField = true)
        tap("delete")
        assertEquals(listOf("key ${KeyEvent.KEYCODE_DEL}"), events)
    }

    @Test
    fun `holding delete repeats`() {
        open(before = "a".repeat(50))
        press("delete")
        pass(400)
        assertEquals(49, text.length)
        pass(500)
        lift()
        assertEquals(39, text.length)
    }

    @Test
    fun `enter does what the field says`() {
        open(options = EditorInfo.IME_ACTION_SEARCH)
        tap("enter")
        assertEquals(listOf("action ${EditorInfo.IME_ACTION_SEARCH}"), events)
        open(options = EditorInfo.IME_FLAG_NO_ENTER_ACTION)
        tap("enter")
        assertEquals("\n", text)
        assertEquals(1, events.size)
    }

    @Test
    fun `a terminal gets key presses`() {
        open(InputType.TYPE_NULL, EditorInfo.IME_ACTION_UNSPECIFIED)
        tap("l", "s", "enter", "delete")
        assertEquals("ls", text)
        assertEquals(listOf("key ${KeyEvent.KEYCODE_ENTER}", "key ${KeyEvent.KEYCODE_DEL}"), events)
        assertEquals(Shift.OFF, shift)
    }

    @Test
    fun `phone letters come as a word`() {
        open(InputType.TYPE_CLASS_PHONE)
        press("2")
        pass(400)
        lift()
        press("0 +")
        pass(400)
        lift()
        assertEquals("ABC+", text)
    }

    @Test
    fun `closing the keyboard mid-touch types nothing`() {
        open()
        press("a")
        service.onFinishInputView(true)
        lift()
        pass(1000)
        assertTrue(text.isEmpty())
    }
}
