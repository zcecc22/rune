// SPDX-License-Identifier: GPL-3.0-only
package xyz.frentzel.rune

import kotlin.math.abs
import kotlin.math.ln

/**
 * Decides which letter a tap between two letters means. It moves the borders between letters in a row,
 * which look the same as ever: by where this user's thumbs land, learned as they type, and a little
 * toward the letter likelier to come next. The middle half of a key always types that key, and nothing
 * already typed ever changes.
 *
 * Lengths are in keys. [middle] is how far right of a letter's centre taps land in the middle of the
 * keyboard, and [edges] how much is added at its right edge and taken away at its left. Below zero,
 * thumbs fall short of the outer letters.
 */
class Aim(middle: Float = 0f, edges: Float = START, val own: OwnWords = OwnWords(), private val words: () -> Words? = { null }) {
    var middle = middle.takeIf { it.isFinite() }?.coerceIn(-FARTHEST, FARTHEST) ?: 0f
        private set
    var edges = edges.takeIf { it.isFinite() }?.coerceIn(-FARTHEST, FARTHEST) ?: START
        private set

    /** False in a password: its letters say nothing about the next, and nothing may be learned. */
    var leans = true

    /** False where the app doesn't want keyboards to learn. */
    var learns = true

    private class Tap(val key: Key, val x: Int, val width: Int)

    /** The last tap. It counts once the next key shows that it was meant. */
    private var last: Tap? = null

    /** The last tap, just deleted: the next letter may say what was meant. */
    private var deleted: Tap? = null

    /** Everything typed since the last space, or null when the cursor may be inside a word. */
    private var typed: String? = ""

    /** Another text field. */
    fun start() {
        last = null
        deleted = null
        typed = ""
    }

    /** The cursor may be anywhere, until the next space. */
    fun onCursorMoved() {
        start()
        typed = null
    }

    /** The key meant by a tap. [held] is the letter another finger is still on: it comes first. */
    fun keyAt(keyboard: Keyboard, x: Int, y: Int, held: Key?): Key? {
        val key = keyboard.keyAt(x, y) ?: return null
        if (key.letter == null) return key
        val rightHalf = x >= key.centre
        val index = keyboard.keys.indexOf(key)
        val other = keyboard.keys.getOrNull(if (rightHalf) index + 1 else index - 1)?.takeIf { it.letter != null && it.y == key.y } ?: return key
        val (left, right) = if (rightHalf) key to other else other to key
        val border = (left.centre + right.centre) / 2
        val moved = offset(border, keyboard.metrics.width) - lean(left, right, held)
        return if (x >= border + moved.coerceIn(-MOST, MOST) * (right.centre - left.centre)) right else left
    }

    /** [key] typed [text], by a tap at [x] on a keyboard [width] wide, or by sliding there if [x] is null. */
    fun onTyped(key: Key, text: String, x: Int?, width: Int) {
        last?.let { learn(it, it.key) }
        last = null
        // The wrong letter, deleted, and the one beside it: that tap was meant for this one.
        deleted?.let {
            if (key.letter != null && it.width == width && it.key.y == key.y && abs(it.key.centre - key.centre) < 1.5f * key.width) learn(it, key)
        }
        deleted = null
        if (key.letter != null && x != null) last = Tap(key, x, width)
        add(text)
    }

    /** A long press typed [text]. */
    fun onPopup(text: String) {
        last = null
        deleted = null
        add(text)
    }

    /** Delete, once. */
    fun onDeleted() {
        deleted = last
        last = null
        typed = typed?.takeIf { it.isNotEmpty() }?.dropLast(1)
    }

    private fun add(text: String) {
        if (text.last().isWhitespace()) {
            typed?.let { if (learns && leans) own.learn(it) }
            typed = ""
        } else {
            typed = typed?.plus(text)?.takeIf { it.length <= LONGEST }
        }
    }

    private fun offset(x: Float, width: Int) = middle + edges * (2 * x / width - 1)

    /** How far the border moves left, for the right letter. */
    private fun lean(left: Key, right: Key, held: Key?): Float {
        val words = words() ?: return 0f
        val typed = typed?.plus(held?.letter ?: "")
        if (!leans || typed == null) return 0f
        val word = typed.replace("'", "").takeLastWhile { it.isLetterOrDigit() }.lowercase()
        if (word.any { it !in 'a'..'z' }) return 0f

        val mine = own.next(word)
        val count = mine.values.sum()
        val trust = count / (count + DOUBT)
        fun chance(letter: Char) = if (count == 0) words.chance(word, letter)
        else trust * (mine[letter] ?: 0) / count + (1 - trust) * words.chance(word, letter)

        val likelier = ln(chance(checkNotNull(right.letter)) / chance(checkNotNull(left.letter)))
        val most = MOST_LEAN + trust * MORE_LEAN
        return (likelier * LEAN).coerceIn(-most, most).toFloat()
    }

    private fun learn(tap: Tap, meant: Key) {
        if (!learns || !leans) return
        val side = 2 * meant.centre / tap.width - 1
        val landed = ((tap.x - meant.centre) / (tap.width * meant.spec.width)).coerceIn(-1f, 1f)
        val wrong = landed - offset(meant.centre, tap.width)
        middle = (middle + RATE * wrong).coerceIn(-FARTHEST, FARTHEST)
        edges = (edges + 2 * RATE * wrong * side).coerceIn(-FARTHEST, FARTHEST)
    }

    companion object {
        /** Thumbs fall a little short, until this user's show otherwise. */
        const val START = -0.1f

        /** The most a border moves. */
        private const val MOST = 0.25f
        private const val FARTHEST = 0.35f

        /** For each step of the natural logarithm that one letter is likelier than the other. */
        private const val LEAN = 0.02

        /** The most the English words count for, and how much more the user's own do. */
        private const val MOST_LEAN = 0.1
        private const val MORE_LEAN = 0.1

        /** This many uses of the user's own words count as much as all of English. */
        private const val DOUBT = 3.0

        /** How much each tap counts: the last fifty or so do. */
        private const val RATE = 0.02f

        /** No word is this long. */
        private const val LONGEST = 64
    }
}
