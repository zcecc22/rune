// SPDX-License-Identifier: GPL-3.0-only
package xyz.frentzel.rune

import android.graphics.Bitmap
import android.graphics.Canvas
import android.text.InputType
import android.view.MotionEvent
import android.view.View.MeasureSpec
import android.view.inputmethod.EditorInfo
import java.io.File
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/** Draws the real keyboard; the pictures are in `app/build/screenshots`. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RenderTest {
    private val nothing = object : KeyListener {
        override fun onPress(code: Int, repeat: Int, fingers: Int) = Unit
        override fun onInput(code: Int, text: String?, repeat: Int) = Unit
        override fun onRelease(code: Int, sliding: Boolean) = Unit
        override fun onSlideEnd() = Unit
        override fun onCancel() = Unit
        override fun onLongPress() = Unit
        override fun onPickKeyboard() = Unit
    }

    private fun view(width: Int, height: Int, qualifiers: String): KeyboardView {
        RuntimeEnvironment.setQualifiers(qualifiers)
        return KeyboardView(RuntimeEnvironment.getApplication(), nothing).apply {
            measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY))
            layout(0, 0, width, height)
        }
    }

    private fun portrait() = view(1078, 1000, "en-rUS-w411dp-h914dp-port-420dpi")

    private fun KeyboardView.picture(name: String): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        draw(Canvas(bitmap))
        val file = File("build/screenshots/$name.png").apply { parentFile!!.mkdirs() }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return bitmap
    }

    private fun KeyboardView.hold(label: String) {
        val key = keyboard.keys.first { it.spec.label == label }
        val x = (key.x + key.width / 2).toFloat()
        val y = (keyboardTop + key.y + key.height / 2).toFloat()
        dispatchTouchEvent(MotionEvent.obtain(0, 0, MotionEvent.ACTION_DOWN, x, y, 0))
    }

    private val text = InputType.TYPE_CLASS_TEXT

    @Test
    fun `colours are Selenized and nothing is drawn above the keyboard`() {
        val view = portrait().apply { show(field(text), Page.LETTERS, Shift.OFF) }
        val picture = view.picture("letters")
        val top = view.keyboardTop
        fun Key.colour() = picture.getPixel(x + width / 2, top + y + 8)
        val keys = view.keyboard.keys
        assertEquals(0, picture.getPixel(500, top - 1))
        assertEquals(Selenized.BG_1, picture.getPixel(1, top + 1))
        assertEquals(Selenized.BG_2, keys.first { it.spec.label == "q" }.colour())
        assertEquals(Selenized.BG_2, keys.first { it.code == Code.SPACE }.colour())
        assertEquals(Selenized.BG_0, keys.first { it.code == Code.SHIFT }.colour())
        assertEquals(Selenized.CYAN, keys.first { it.code == Code.ENTER }.colour())
    }

    @Test
    fun `every page draws`() {
        portrait().run {
            show(field(text), Page.LETTERS, Shift.AUTO)
            picture("capitals")
            show(field(text, EditorInfo.IME_ACTION_SEARCH), Page.SYMBOLS, Shift.OFF)
            picture("symbols")
            show(field(text), Page.MORE_SYMBOLS, Shift.OFF)
            picture("more-symbols")
            show(field(text or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, EditorInfo.IME_ACTION_NEXT), Page.LETTERS, Shift.OFF)
            picture("email")
            show(field(InputType.TYPE_CLASS_NUMBER, EditorInfo.IME_ACTION_NEXT), Page.LETTERS, Shift.OFF)
            picture("number")
            show(field(InputType.TYPE_CLASS_PHONE, EditorInfo.IME_ACTION_DONE), Page.LETTERS, Shift.OFF)
            picture("phone")
        }
        view(2399, 1000, "en-rUS-w914dp-h411dp-land-420dpi").run {
            show(field(text), Page.LETTERS, Shift.OFF)
            picture("landscape")
        }
    }

    @Test
    fun `a long press opens the popups above the key`() {
        val view = portrait().apply { show(field(text), Page.LETTERS, Shift.OFF) }
        val before = view.picture("letters")
        view.hold("o")
        ShadowLooper.idleMainLooper(400, TimeUnit.MILLISECONDS)
        val after = view.picture("popups")
        val o = view.keyboard.keys.first { it.spec.label == "o" }
        val y = view.keyboardTop + o.y - 60
        assertNotEquals(before.getPixel(o.x, y), after.getPixel(o.x, y))
    }

    @Test
    fun `the preview covers the finger`() {
        portrait().run {
            show(field(text), Page.LETTERS, Shift.OFF)
            showsPreview = true
            hold("g")
            val g = keyboard.keys.first { it.spec.label == "g" }
            assertEquals(Selenized.BG_0, picture("preview").getPixel(g.x + 20, keyboardTop + g.y - 100))
        }
    }
}
