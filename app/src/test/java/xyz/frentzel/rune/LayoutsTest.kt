// SPDX-License-Identifier: GPL-3.0-only
package xyz.frentzel.rune

import android.text.InputType
import android.view.inputmethod.EditorInfo
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/**
 * The letters' places and the pads against a recording of HeliBoard v4.2, as Caret's Key Row counts on these
 * sizes; the letter and symbol pages against the iPhone's.
 */
@RunWith(RobolectricTestRunner::class)
class LayoutsTest {
    private val devices = mapOf(
        "port" to "w411dp-h914dp-port-420dpi",
        "land" to "w914dp-h411dp-land-420dpi",
        "small" to "w360dp-h640dp-port-xhdpi",
    )

    private val icons = mapOf(
        0 to "-", R.drawable.key_delete to "delete", R.drawable.key_done to "done", R.drawable.key_enter to "enter",
        R.drawable.key_go to "go", R.drawable.key_next to "next", R.drawable.key_previous to "previous",
        R.drawable.key_search to "search", R.drawable.key_send to "send", R.drawable.key_shift to "shift",
        R.drawable.key_shifted to "shifted", R.drawable.key_shift_locked to "shift_locked", R.drawable.key_space to "space",
    )

    @Test
    fun `letters and pads are where HeliBoard has them`() {
        val recorded = checkNotNull(javaClass.getResource("/heliboard-keys.txt")).readText()
            .split("## ").drop(1).map { it.trim().lines() }
        assertEquals(12, recorded.size)
        for (lines in recorded) {
            val (device, case, size) = lines.first().split(" ")
            RuntimeEnvironment.setQualifiers("en-rUS-${devices[device]}")
            val metrics = Metrics(RuntimeEnvironment.getApplication().resources, size.substringBefore("x").toInt())
            assertEquals("$device $case", size, "${metrics.width}x${metrics.height}")
            val keyboard = keyboard(metrics, case)
            if (case == "text/ALPHABET") {
                val places = lines.drop(1).map { it.split("\t") }.map { listOf(it[1]) + it.subList(4, 9) }
                assertEquals("$device $case", places, keyboard.keys.filter { it.spec.cap == Cap.LETTER }.map { listOf(it.spec.label) + describe(it).split("\t").subList(4, 9) })
            } else {
                assertEquals("$device $case", lines.drop(1).joinToString("\n"), keyboard.keys.joinToString("\n", transform = ::describe))
            }
        }
    }

    private fun rows(field: Field, page: Page, shift: Shift = Shift.OFF) = Layouts.rows(field, page, shift).map { row ->
        row.joinToString(" ") {
            it.label ?: when (it.code) {
                Code.SHIFT -> "shift"
                Code.DELETE -> "delete"
                Code.SPACE -> "space"
                else -> "enter"
            }
        }
    }

    @Test
    fun `the pages are the iPhone's`() {
        val text = field(InputType.TYPE_CLASS_TEXT)
        assertEquals(
            listOf("Q W E R T Y U I O P", "A S D F G H J K L", "shift Z X C V B N M delete", ".?123 space enter"),
            rows(text, Page.LETTERS, Shift.AUTO),
        )
        assertEquals(
            listOf("1 2 3 4 5 6 7 8 9 0", "- / : ; ( ) $ & @ \"", "#+= . , ? ! ' delete", "ABC space enter"),
            rows(text, Page.SYMBOLS),
        )
        assertEquals(
            listOf("[ ] { } # % ^ * + =", "_ \\ | ~ < > € £ ¥ •", "123 . , ? ! ' delete", "ABC space enter"),
            rows(text, Page.MORE_SYMBOLS),
        )
    }

    @Test
    fun `address fields keep their signs beside the space bar`() {
        assertEquals(".?123 space @ . enter", rows(field(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS), Page.LETTERS).last())
        assertEquals(".?123 space / . enter", rows(field(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI), Page.LETTERS).last())
    }

    @Test
    fun `every row fills the keyboard and every printable ASCII character can be typed`() {
        val text = field(InputType.TYPE_CLASS_TEXT)
        val pages = listOf(Page.LETTERS to Shift.OFF, Page.LETTERS to Shift.ONCE, Page.SYMBOLS to Shift.OFF, Page.MORE_SYMBOLS to Shift.OFF)
            .map { (page, shift) -> Layouts.rows(text, page, shift) }
        for (row in pages.flatten().filterNot { row -> row.size == 9 && row.all { it.cap == Cap.LETTER } || row.any { it.width == KeySpec.FILL } }) {
            assertEquals(1f, row.map { it.width }.sum(), 0.001f)
        }
        val typed = pages.flatten().flatten().flatMap { listOf(it.code) + it.popups?.keys.orEmpty().map { popup -> popup.code } }.toSet()
        assertEquals(emptyList<Char>(), (' '..'~').filterNot { it.code in typed })
    }

    /** The numbers in Caret's `KeyRowTest`, on the same phone. */
    @Test
    fun `the keys continue Caret's Key Row`() {
        fun metrics(qualifiers: String, width: Int, height: Int): Metrics {
            RuntimeEnvironment.setQualifiers(qualifiers)
            val resources = RuntimeEnvironment.getApplication().resources
            // Whole dp can't say 1080 pixels.
            resources.displayMetrics.widthPixels = width
            resources.displayMetrics.heightPixels = height
            return Metrics(resources, width)
        }
        val upright = metrics("en-rUS-w411dp-h923dp-port-420dpi", 1080, 2424)
        val keys = upright.place(Layouts.rows(field(InputType.TYPE_CLASS_TEXT), Page.LETTERS, Shift.OFF), pad = false)
        assertEquals(138, keys[0].height)
        assertEquals(96, keys[0].width)
        assertEquals(6, keys[0].x)
        assertEquals(161, keys[10].y - keys[0].y)
        val sideways = metrics("en-rUS-w923dp-h411dp-land-420dpi", 2424, 1080)
            .place(Layouts.rows(field(InputType.TYPE_CLASS_TEXT), Page.LETTERS, Shift.OFF), pad = false)
        assertEquals(101, sideways[0].height)
        assertEquals(124, sideways[10].y - sideways[0].y)
    }

    private fun describe(key: Key): String {
        val popups = key.spec.popups?.keys?.joinToString(" ") {
            it.label ?: when (it.code) {
                Code.NEXT -> "<next>"
                Code.PREVIOUS -> "<previous>"
                else -> "<${it.code}>"
            }
        }
        return listOf(
            key.code, key.spec.label ?: "-", icons[key.spec.icon], key.spec.hint ?: "-", key.x, key.y, key.width, key.height,
            key.touch.run { "$left,$top,$right,$bottom" }, key.spec.cap, popups ?: "-",
        ).joinToString("\t")
    }

    private fun keyboard(metrics: Metrics, case: String): Keyboard {
        val text = InputType.TYPE_CLASS_TEXT
        val date = InputType.TYPE_CLASS_DATETIME
        var page = Page.LETTERS
        val field = when (case) {
            "text/ALPHABET" -> field(text)
            "number" -> field(InputType.TYPE_CLASS_NUMBER, EditorInfo.IME_ACTION_DONE)
            "numberpw" -> field(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD, EditorInfo.IME_ACTION_DONE)
            "date" -> field(date or InputType.TYPE_DATETIME_VARIATION_DATE, EditorInfo.IME_ACTION_DONE)
            "time" -> field(date or InputType.TYPE_DATETIME_VARIATION_TIME, EditorInfo.IME_ACTION_DONE)
            "datetime" -> field(date, EditorInfo.IME_ACTION_DONE)
            "phone" -> field(InputType.TYPE_CLASS_PHONE, EditorInfo.IME_ACTION_DONE)
            "phonesym" -> field(InputType.TYPE_CLASS_PHONE, EditorInfo.IME_ACTION_DONE).also { page = Page.SYMBOLS }
            else -> error(case)
        }
        return Keyboard(metrics, field, page, Shift.OFF)
    }
}

internal fun field(type: Int, options: Int = 0, label: String? = null) = Field(EditorInfo().apply {
    inputType = type
    imeOptions = options
    actionLabel = label
})
