// SPDX-License-Identifier: GPL-3.0-only
package xyz.frentzel.rune

import android.graphics.Insets
import android.os.UserManager
import android.text.InputType
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.MotionEvent.PointerCoords
import android.view.MotionEvent.PointerProperties
import android.view.RoundedCorner
import android.view.View.MeasureSpec
import android.view.WindowInsets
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
import org.robolectric.Shadows.shadowOf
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
        val masked = if (down.size == 1 || action == MotionEvent.ACTION_MOVE || action == MotionEvent.ACTION_CANCEL) action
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
        tap("t", "e", "h", "space", "space", "i", ".?123", ".")
        assertEquals("teh  i.", text)
        assertEquals(-1, android.view.inputmethod.BaseInputConnection.getComposingSpanStart(edit.text))
    }

    @Test
    fun `capitals start a sentence`() {
        open(sentences)
        assertEquals(Shift.AUTO, shift)
        tap("H", "i", ".?123", ".", "space")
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
        tap(".?123", "1", "space")
        assertEquals(Page.LETTERS, page)
        tap(".?123", "space")
        assertEquals(Page.SYMBOLS, page)
        tap("ABC", "a")
        assertEquals("1  a", text)
    }

    @Test
    fun `sliding from the symbols key types one symbol`() {
        open()
        press(".?123")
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
        assertEquals("ñ", text)
        press("s")
        pass(400)
        lift()
        press("e")
        pass(400)
        val e = key("e")
        move(e.x + e.width * 1.5f, view.keyboardTop + e.y + e.height / 2f)
        lift()
        assertEquals("ñßè", text)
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

    /** Android takes the touch away, for its back gesture say. */
    private fun takeAway() {
        send(MotionEvent.ACTION_CANCEL, down.first().first)
        down.clear()
    }

    @Test
    fun `a touch on shift that Android takes away leaves nothing behind`() {
        open()
        press("shift")
        takeAway()
        assertEquals(Shift.OFF, shift)
        tap("a", "b", "shift", "C", "d")
        assertEquals("abCd", text)
    }

    @Test
    fun `caps lock survives a touch that Android takes away`() {
        open()
        tap("shift", "shift")
        press("shift")
        takeAway()
        assertEquals(Shift.LOCKED, shift)
    }

    @Test
    fun `a touch on the symbols key that Android takes away goes back`() {
        open()
        press(".?123")
        takeAway()
        assertEquals(Page.LETTERS, page)
    }

    @Test
    fun `sliding from shift off the keys and lifting doesn't spoil the next slide`() {
        open()
        press("shift")
        move(500f, 10f)
        lift()
        assertEquals(Shift.OFF, shift)
        press(".?123")
        val at = key("@")
        move(at.x + 10f, view.keyboardTop + at.y + 10f)
        lift()
        assertEquals("@", text)
        assertEquals(Page.LETTERS, page)
    }

    @Test
    fun `leaving the popups ends a slide from the symbols key`() {
        open()
        press(".?123")
        val one = key("1")
        move(one.x + 10f, view.keyboardTop + one.y + 10f)
        pass(1000)
        move(1000f, 1190f)
        lift()
        assertEquals("", text)
        assertEquals(Page.LETTERS, page)
    }

    @Test
    fun `with caps lock a slide between symbols still goes back`() {
        open()
        tap("shift", "shift", ".?123")
        press("shift")
        val tilde = key("~")
        move(tilde.x + 10f, view.keyboardTop + tilde.y + 10f)
        lift()
        assertEquals("~", text)
        assertEquals(Page.SYMBOLS, page)
    }

    @Test
    fun `a finger that came down beside open popups types nothing`() {
        open()
        press("a", 0)
        press("b", 1)
        lift(1)
        lift(0)
        press("n", 0)
        pass(400)
        press("q", 1)
        lift(0)
        move(20f, view.keyboardTop + 40f, 1)
        lift(1)
        assertEquals("abñ", text)
    }

    @Test
    fun `popups opened from the edge of a wide key wait for the finger`() {
        RuntimeEnvironment.setQualifiers("en-rUS-w914dp-h411dp-land-420dpi")
        val wide = Robolectric.setupService(RuneService::class.java)
        val field = Field(EditorInfo().apply { inputType = InputType.TYPE_CLASS_PHONE })
        val keyboard = Keyboard(Metrics(wide.resources, 2400), field, Page.LETTERS, Shift.OFF)
        val two = keyboard.keys.first { it.spec.label == "2" }
        val typed = mutableListOf<String?>()
        val listener = object : KeyListener {
            override fun onPress(code: Int, repeat: Int, fingers: Int) = Unit
            override fun onInput(code: Int, text: String?, repeat: Int) { typed += text }
            override fun onRelease(code: Int, sliding: Boolean) = Unit
            override fun onSlideEnd() = Unit
            override fun onCancel() = Unit
            override fun onLongPress() = Unit
            override fun onPickKeyboard() = Unit
        }
        val sizes = PopupPanel.Sizes(wide.resources.getDimension(R.dimen.popup_slide), wide.resources.getDimension(R.dimen.popup_lift), wide.resources.getDimension(R.dimen.popup_padding))
        val target = object : TouchTarget {
            override val keyboard = keyboard
            override val aim = null
            override fun showPressed(key: Key) = Unit
            override fun showReleased(key: Key) = Unit
            override fun openPopups(key: Key) = PopupPanel(key, keyboard, sizes, key.y - keyboard.metrics.gap) { 60f }
            override fun popupsChanged() = Unit
            override fun closePopups() = Unit
        }
        val touches = Touches(target, listener, 21f)
        fun touch(action: Int, x: Int, y: Int) = touches.onTouch(MotionEvent.obtain(0, 0, action, x.toFloat(), y.toFloat(), 0), 0, 0)
        val y = two.y + two.height - 1
        touch(MotionEvent.ACTION_DOWN, two.x + 1, y)
        pass(400)
        touch(MotionEvent.ACTION_MOVE, two.x + 3, y)
        touch(MotionEvent.ACTION_MOVE, two.x + two.width / 2, two.y)
        touch(MotionEvent.ACTION_UP, two.x + two.width / 2, two.y)
        assertEquals(listOf<String?>("ABC"), typed)
    }

    @Test
    fun `a palm that Android rejects types nothing`() {
        open()
        press("a", 0)
        press("b", 1)
        val properties = down.map { PointerProperties().apply { id = it.first } }.toTypedArray()
        val places = down.map { PointerCoords().apply { x = it.second; y = it.third } }.toTypedArray()
        val up = MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT)
        view.dispatchTouchEvent(MotionEvent.obtain(0, 0, up, 2, properties, places, 0, 0, 1f, 1f, 0, 0, 0, MotionEvent.FLAG_CANCELED))
        down.removeAll { it.first == 1 }
        lift(0)
        assertEquals("a", text)
    }

    @Test
    fun `an apostrophe goes back to letters`() {
        open()
        tap("d", "o", "n", ".?123", "'", "t")
        assertEquals("don't", text)
        tap(".?123")
        press("#+=")
        val at = key("'")
        move(at.x + 10f, view.keyboardTop + at.y + 10f)
        lift()
        assertEquals("don't'", text)
        assertEquals(Page.LETTERS, page)
    }

    @Test
    fun `a backtick stays on the symbols`() {
        open()
        tap(".?123")
        press("'")
        pass(400)
        lift()
        assertEquals("`", text)
        assertEquals(Page.SYMBOLS, page)
    }

    @Test
    fun `only the gesture handle has room under the keys`() {
        open()
        val buttons = WindowInsets.Type.captionBar()
        val handle = WindowInsets.Type.navigationBars()
        val insets = WindowInsets.Builder()
            .setInsetsIgnoringVisibility(handle, Insets.of(0, 0, 0, 63))
            .setInsets(handle, Insets.NONE)
            .setVisible(handle, false)
            .setInsetsIgnoringVisibility(buttons, Insets.of(0, 0, 0, 126))
            .setInsets(buttons, Insets.NONE)
            .setVisible(buttons, false)
            .build()
        view.onApplyWindowInsets(insets)
        assertEquals(63, view.paddingBottom)
    }

    @Test
    fun `the lowest keys end above the screen's curve`() {
        open()
        fun lowest(radius: Int): Int {
            val insets = WindowInsets.Builder().setInsets(WindowInsets.Type.navigationBars(), Insets.of(0, 0, 0, 63))
            for (corner in listOf(RoundedCorner.POSITION_BOTTOM_LEFT, RoundedCorner.POSITION_BOTTOM_RIGHT)) {
                insets.setRoundedCorner(corner, RoundedCorner(corner, radius, radius, view.height - radius))
            }
            view.onApplyWindowInsets(insets.build())
            return view.keyboardTop + view.keyboard.keys.maxOf { it.y + it.height }
        }
        val square = lowest(0)
        assertTrue(square <= view.height - 63)
        assertEquals("a small curve ends below the keys anyway", square, lowest(40))
        assertEquals(view.height - 150, lowest(150))
        tap("g")
        assertEquals("g", text)
    }

    private val settings = Settings(RuntimeEnvironment.getApplication())
    private fun learned() = settings.aim(false) { null }

    /** Types [word] and a space three times, a little right of each letter, and closes the keyboard. */
    private fun typeThrice(word: String, type: Int, options: Int = EditorInfo.IME_ACTION_DONE): Aim {
        open(type, options)
        repeat(3) {
            for (letter in word) {
                val key = view.keyboard.keys.first { it.letter == letter }
                down += Triple(0, key.centre + key.width * 0.2f, view.keyboardTop + key.y + key.height / 2f)
                send(MotionEvent.ACTION_DOWN, 0)
                lift()
            }
            tap("space")
        }
        service.onFinishInputView(true)
        return learned()
    }

    @Test
    fun `learns in a terminal like Caret's`() {
        // Compose's KeyboardType.PasswordVisible.
        val aim = typeThrice("kubectl", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD)
        assertEquals("kubectl 3", aim.own.toString())
        assertTrue(aim.middle > 0.02f)
    }

    @Test
    fun `learns nothing in passwords or where the app forbids it`() {
        val hidden = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        val web = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
        for (aim in listOf(
            typeThrice("kubectl", hidden),
            typeThrice("kubectl", web),
            typeThrice("kubectl", InputType.TYPE_CLASS_TEXT, EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING),
        )) {
            assertEquals("", aim.own.toString())
            assertEquals(0f, aim.middle)
            assertEquals(Aim.START, aim.edges)
        }
    }

    @Test
    fun `turning it off forgets everything, also what the open keyboard knows`() {
        typeThrice("kubectl", InputType.TYPE_CLASS_TEXT)
        open()
        tap("o", "k", "space")
        settings[Settings.Switch.ADAPT] = false
        settings[Settings.Switch.ADAPT] = true
        service.onFinishInputView(true)
        assertEquals("", learned().own.toString())
        assertEquals(0f, learned().middle)
        settings[Settings.Switch.ADAPT] = false
        open()
        assertEquals(null, view.aim)
        tap("o", "k")
        assertEquals("ok", text)
    }

    @Test
    fun `a new view keeps what was learned`() {
        open()
        repeat(3) { tap("l", "s", "space") }
        service.onCreateInputView()
        assertEquals("ls 3", learned().own.toString())
    }

    @Test
    fun `a jump of the cursor ends the word`() {
        open()
        tap("k", "u", "b")
        pass(1000)
        service.onUpdateSelection(3, 3, 1, 1, -1, -1)
        tap("e", "space", "l", "s", "space")
        service.onUpdateSelection(1, 1, 5, 5, -1, -1)
        tap("o", "k", "space")
        service.onFinishInputView(true)
        assertEquals("ls 1\nok 1", learned().own.toString())
    }

    @Test
    fun `a thumb may roll on a letter but slides from the symbols key are exact`() {
        open()
        press("g")
        val g = key("g")
        val h = key("h")
        move(g.x + g.width * 1.35f, view.keyboardTop + g.y + 40f)
        lift()
        assertEquals("g", text)
        press("g")
        move(h.x + h.width / 2f, view.keyboardTop + h.y + 40f)
        lift()
        assertEquals("gh", text)
        press(".?123")
        val one = key("1")
        val two = key("2")
        move(one.x + one.width / 2f, view.keyboardTop + one.y + 40f)
        move(two.x + two.width * 0.3f, view.keyboardTop + two.y + 40f)
        lift()
        assertEquals("gh2", text)
    }

    @Test
    fun `random touches and aims leave nothing held`() {
        val random = java.util.Random(5)
        val words = Words.load(RuntimeEnvironment.getApplication().assets)
        repeat(300) { round ->
            open(if (round % 3 == 0) InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD else InputType.TYPE_CLASS_TEXT)
            view.aim = Aim(random.nextFloat() - 0.5f, random.nextFloat() - 0.5f, OwnWords("kubectl 9\nls 40")) { words }
            repeat(40) {
                val pointer = random.nextInt(3)
                val x = random.nextInt(1078).toFloat()
                val y = view.keyboardTop + random.nextInt(view.height - view.keyboardTop).toFloat()
                when {
                    down.none { it.first == pointer } -> {
                        down += Triple(pointer, x, y)
                        send(MotionEvent.ACTION_DOWN, pointer)
                    }
                    random.nextInt(3) == 0 -> move(x, y, pointer)
                    random.nextInt(30) == 0 -> {
                        send(MotionEvent.ACTION_CANCEL, pointer)
                        down.clear()
                    }
                    else -> lift(pointer)
                }
                if (random.nextInt(6) == 0) pass(350)
                if (random.nextInt(20) == 0) service.onUpdateSelection(5, 5, random.nextInt(9), 9, -1, -1)
            }
            while (down.isNotEmpty()) lift(down.first().first)
            pass(500)
            open()
            tap("o", "k")
            assertEquals("round $round", "ok", text)
            assertEquals(Shift.OFF, shift)
        }
    }

    @Test
    fun `opening before the first unlock doesn't lose the words`() {
        typeThrice("kubectl", InputType.TYPE_CLASS_TEXT)
        val users = shadowOf(RuntimeEnvironment.getApplication().getSystemService(UserManager::class.java))
        users.setUserUnlocked(false)
        open()
        tap("o", "k", "space")
        users.setUserUnlocked(true)
        service.onFinishInputView(true)
        assertEquals("kubectl 3", learned().own.toString())
    }

    @Test
    fun `a field the app empties starts a new word`() {
        open()
        tap("h", "i")
        pass(1000)
        service.onUpdateSelection(2, 2, 0, 0, -1, -1)
        tap("l", "s", "space")
        service.onFinishInputView(true)
        assertEquals("ls 1", learned().own.toString())
    }

    /** The app starts the same field again, with [before] in it. */
    private fun restart(type: Int, before: String, options: Int = EditorInfo.IME_ACTION_DONE) = service.onStartInputView(EditorInfo().apply {
        inputType = type
        imeOptions = options
        initialSelStart = before.length
        initialSelEnd = before.length
        setInitialSurroundingText(before)
    }, true)

    @Test
    fun `a field the app starts again empty starts a new word`() {
        open()
        tap("h", "i")
        pass(1000)
        restart(InputType.TYPE_CLASS_TEXT, "")
        tap("l", "s", "space")
        service.onFinishInputView(true)
        assertEquals("ls 1", learned().own.toString())
    }

    @Test
    fun `an app that starts the field again after each key doesn't end the word`() {
        open()
        var typed = ""
        for (letter in "kubectl") {
            tap(letter.toString())
            typed += letter
            restart(InputType.TYPE_CLASS_TEXT, typed)
        }
        tap("space")
        service.onFinishInputView(true)
        assertEquals("kubectl 1", learned().own.toString())
    }

    @Test
    fun `a password shown halfway isn't learned`() {
        for (wait in listOf(0L, 1000L)) for (shown in listOf(InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD, InputType.TYPE_TEXT_VARIATION_NORMAL)) {
            open(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD)
            tap("h", "u", "n")
            pass(wait)
            restart(InputType.TYPE_CLASS_TEXT or shown, "hun")
            tap("t", "e", "r", "enter")
            service.onFinishInputView(true)
            assertEquals("", learned().own.toString())
        }
    }

    @Test
    fun `what was typed where the app forbids learning isn't learned later`() {
        open(options = EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING)
        tap("h", "u", "n")
        restart(InputType.TYPE_CLASS_TEXT, "hun")
        tap("t", "space", "o", "k", "space")
        service.onFinishInputView(true)
        assertEquals("ok 1", learned().own.toString())
    }

    @Test
    fun `opening inside a word doesn't learn the rest of it`() {
        for ((before, expected) in listOf("kub" to "", "a " to "ectl 1")) {
            open()
            service.onStartInputView(EditorInfo().apply {
                inputType = InputType.TYPE_CLASS_TEXT
                initialSelStart = before.length
                initialSelEnd = before.length
                setInitialSurroundingText(before)
            }, false)
            tap("e", "c", "t", "l", "space")
            service.onFinishInputView(true)
            assertEquals(expected, learned().own.toString())
        }
    }

    @Test
    fun `a quick tap on Send starts a new word`() {
        for (startsAgain in listOf(true, false)) {
            settings[Settings.Switch.ADAPT] = false
            settings[Settings.Switch.ADAPT] = true
            open()
            tap("h", "i")
            if (startsAgain) restart(InputType.TYPE_CLASS_TEXT, "") else service.onUpdateSelection(2, 2, 0, 0, -1, -1)
            tap("l", "s", "space")
            service.onFinishInputView(true)
            assertEquals("ls 1", learned().own.toString())
        }
    }
}
