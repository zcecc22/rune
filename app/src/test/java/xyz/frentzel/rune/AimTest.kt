// SPDX-License-Identifier: GPL-3.0-only
package xyz.frentzel.rune

import android.text.InputType
import android.view.MotionEvent
import android.view.inputmethod.EditorInfo
import java.io.File
import java.util.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** Simulated thumbs on the real touch handling, and what [Aim] makes of them. */
@RunWith(RobolectricTestRunner::class)
class AimTest {
    private val app = RuntimeEnvironment.getApplication()
    private val words = Words.load(app.assets)
    private val english = letters(File("../LICENSE").readText()).take(12_000)
    private val shell = letters(COMMANDS).repeat(25)

    private fun letters(text: String) = text.lowercase().replace(Regex("[^a-z]+"), " ").trim() + " "

    /** Where thumbs land beside a key, in keys: [short] of the outer keys, and [spread] around that. */
    private class Thumbs(val short: Float, val spread: Float, val right: Float = 0f)

    private inner class Typist(override val aim: Aim?) : TouchTarget, KeyListener {
        override val keyboard = Keyboard(Metrics(app.resources, 1078), Field(EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT }), Page.LETTERS, Shift.OFF)
        val typed = StringBuilder()
        private val touches = Touches(this, this, 21f)

        override fun showPressed(key: Key) = Unit
        override fun showReleased(key: Key) = Unit
        override fun openPopups(key: Key): PopupPanel? = null
        override fun popupsChanged() = Unit
        override fun closePopups() = Unit
        override fun onPress(code: Int, repeat: Int, fingers: Int) = Unit
        override fun onInput(code: Int, text: String?, repeat: Int) {
            if (code == Code.DELETE) typed.setLength(typed.length - 1) else typed.append(code.toChar())
        }
        override fun onRelease(code: Int, sliding: Boolean) = Unit
        override fun onSlideEnd() = Unit
        override fun onCancel() = Unit
        override fun onLongPress() = Unit
        override fun onPickKeyboard() = Unit

        fun key(letter: Char) = keyboard.keys.first { it.code == if (letter == '<') Code.DELETE else letter.code }

        /** Taps [beside] the middle of a key, in keys. */
        fun tap(letter: Char, beside: Float = 0f) {
            val key = key(letter)
            for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
                val event = MotionEvent.obtain(0, 0, action, key.centre + beside * 107.8f, key.y + key.height / 2f, 0)
                touches.onTouch(event, 0, 0)
                event.recycle()
            }
        }

        fun tapAll(text: String) = text.forEach { tap(it) }

        /** How many letters in a hundred come out wrong. Half of them are noticed, and typed again. */
        fun mistakes(text: String, thumbs: Thumbs): Double {
            val random = Random(1)
            var wrong = 0
            fun aimAt(letter: Char): Boolean {
                val side = key(letter).centre / 539f - 1
                tap(letter, if (letter == ' ') 0f else thumbs.right - thumbs.short * side + thumbs.spread * random.nextGaussian().toFloat())
                return typed.last() == letter
            }
            for (letter in text) {
                if (aimAt(letter)) continue
                wrong++
                if (random.nextBoolean()) {
                    tap('<')
                    aimAt(letter)
                }
            }
            return 100.0 * wrong / text.count { it != ' ' }
        }
    }

    private fun adapting() = Typist(Aim { words })

    @Test
    fun `makes fewer mistakes`() {
        val report = StringBuilder()
        fun compare(name: String, text: String, thumbs: Thumbs): Pair<Double, Double> {
            val typist = adapting()
            val pair = Typist(null).mistakes(text, thumbs) to typist.mistakes(text, thumbs)
            report.append("%s: %.2f%% -> %.2f%% (%.2f %.2f)\n".format(name, pair.first, pair.second, typist.aim?.middle, typist.aim?.edges))
            return pair
        }
        for ((name, thumbs) in mapOf(
            "short" to Thumbs(0.2f, 0.22f), "sloppy" to Thumbs(0.2f, 0.3f), "outward" to Thumbs(-0.2f, 0.2f),
            "to the left" to Thumbs(0f, 0.2f, right = -0.15f), "precise" to Thumbs(0f, 0.15f),
        )) {
            for ((language, text) in listOf("English" to english, "shell" to shell)) {
                val (before, after) = compare("$name, $language", text, thumbs)
                if (name == "precise") assertTrue("$report", after <= before + 0.2) else assertTrue("$report", after < before * 0.8)
            }
        }
    }

    @Test
    fun `the middle half of a letter types it whatever came before`() {
        for (aim in listOf(Aim(0.35f, 0.35f) { words }, Aim(-0.35f, -0.35f) { words }, Aim { words })) {
            val typist = Typist(aim)
            repeat(30) { typist.tapAll("zzz qqq ") }
            for (start in listOf("", "t", "q", "th", "qui", "zz", "kube")) for (letter in 'a'..'z') for (beside in listOf(-0.24f, 0.24f)) {
                typist.tapAll(" $start")
                typist.tap(letter, beside)
                assertEquals("$letter after $start", letter, typist.typed.last())
            }
        }
    }

    @Test
    fun `leans to the letter that makes a word`() {
        val typist = adapting()
        typist.tapAll("qui")
        // Between c and v, a little on v's side.
        typist.tap('v', -0.45f)
        assertEquals("quic", typist.typed.toString())
        typist.tapAll(" lo")
        typist.tap('v', -0.4f)
        assertEquals("quic lov", typist.typed.toString())
    }

    @Test
    fun `only letters beside each other share a border`() {
        val typist = Typist(Aim(0.35f, 0.35f) { words })
        for (key in typist.keyboard.keys.filter { it.letter == null }) for (x in listOf(key.x, key.x + key.width - 1)) {
            assertEquals(key, checkNotNull(typist.aim).keyAt(typist.keyboard, x, key.y + 5, null))
        }
        assertEquals('p', checkNotNull(typist.aim).keyAt(typist.keyboard, 1077, typist.key('p').y + 5, null)?.letter)
        assertEquals('q', checkNotNull(typist.aim).keyAt(typist.keyboard, 0, typist.key('q').y + 5, null)?.letter)
    }

    @Test
    fun `deleting a letter for the one beside it teaches what was meant`() {
        fun middle(second: String) = Aim(0f, 0f) { words }.also { aim ->
            Typist(aim).apply {
                repeat(20) {
                    // Low on y's side of t: typed as t, and nothing to the left of it was meant.
                    tap('t', 0.3f)
                    tapAll(second)
                }
            }
        }.middle
        // Meant as t the taps land right of it, and as y left of it.
        assertTrue(middle(" ") > 0.03f)
        assertTrue(middle("<y ") < -0.03f)
    }

    @Test
    fun `learning stays within its limits`() {
        val typist = Typist(Aim())
        repeat(3000) { typist.tap("qpalzm"[it % 6], if (it % 2 == 0) 0.49f else 0.4f) }
        val aim = checkNotNull(typist.aim)
        assertTrue(aim.middle in 0.1f..0.35f && aim.edges in -0.35f..0.35f)
        assertEquals(0f, Aim(Float.NaN, Float.POSITIVE_INFINITY).middle)
        assertEquals(Aim.START, Aim(Float.NaN, Float.POSITIVE_INFINITY).edges)
    }

    @Test
    fun `own words count from the third time`() {
        val own = OwnWords()
        repeat(2) { own.learn("kubectl") }
        assertEquals(emptyMap<Char, Int>(), own.next("kub"))
        own.learn("kubectl")
        assertEquals(mapOf('e' to 3), own.next("kub"))
        assertEquals(mapOf('e' to 3), OwnWords(own.toString()).next("kub"))
        assertEquals(emptyMap<Char, Int>(), own.next("kubectl"))
    }

    @Test
    fun `what may be a password teaches nothing`() {
        val own = OwnWords()
        for (text in listOf("hunter2", "abc-1x", "passWord", "PASSWORD", "correct-Horse-baTtery", "4ever", "é", "crème", "a", "", "-", "x".repeat(21))) own.learn(text)
        assertEquals("", own.toString())
        own.learn("/usr/local/bin")
        own.learn("Don't")
        assertEquals("usr 1\nlocal 1\nbin 1\ndont 1", own.toString())
    }

    @Test
    fun `the longest unused word goes first`() {
        val own = OwnWords()
        fun word(i: Int) = "w" + ('a' + i / 676) + ('a' + i / 26 % 26) + ('a' + i % 26)
        repeat(1000) { own.learn(word(it)) }
        own.learn(word(0))
        own.learn("last")
        val kept = own.toString().lines().map { it.substringBefore(' ') }
        assertEquals(1000, kept.size)
        assertTrue(word(0) in kept && "last" in kept && word(1) !in kept)
        assertEquals("ok 1000", OwnWords("bad\nBAD 3\nx y z\nno many\nok 99999").toString())
    }

    @Test
    fun `a word deleted or half typed isn't learned`() {
        val typist = adapting()
        typist.tapAll("gti<<it status<<<<<<ls cat")
        assertEquals("git 1\nls 1", checkNotNull(typist.aim).own.toString())
        // Deleting back into a word: Rune no longer knows how it began.
        typist.tapAll(" <<<<ing ok ")
        assertEquals("git 1\nls 1\ncat 1\nok 1", checkNotNull(typist.aim).own.toString())
    }

    @Test
    fun `the word list is whole`() {
        val lines = app.assets.open("words").bufferedReader().readLines()
        assertEquals(lines.map { it.dropLast(1) }.sorted().distinct(), lines.map { it.dropLast(1) })
        assertTrue(lines.all { it.matches(Regex("[a-z]+[!-~]")) })
        assertEquals(1.0, ('a'..'z').sumOf { words.chance("th", it) }, 0.1)
        assertTrue(words.chance("th", 'e') > 0.4)
        assertTrue(words.chance("xqz", 'e') > 0)
    }

    private companion object {
        const val COMMANDS = """ls -la cd projects git status git commit git push origin main grep -rn sudo systemctl restart nginx
            journalctl -xe docker ps docker compose up ssh root tail -f var log syslog vim etc fstab chmod chown www data tar xzf archive
            find name txt xargs rm rf tmp build make clean install apt update apt upgrade cat proc cpuinfo kubectl get pods python setup
            npm run dev curl https example com jq htop df du sh mkdir src cp mv ps aux kill rsync avz git rebase git checkout git log
            oneline awk sed sort uniq wc head less man bash export path echo env which tmux attach ip addr ping dig mount umount lsblk"""
    }
}
