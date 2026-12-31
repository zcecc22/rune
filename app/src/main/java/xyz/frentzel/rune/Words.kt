// SPDX-License-Identifier: GPL-3.0-only
package xyz.frentzel.rune

import android.content.res.AssetManager
import kotlin.math.pow

/**
 * How likely each letter is to come next in an English word. Only [Aim] asks: Rune suggests and
 * corrects nothing. [lines] are sorted words, each with a character for how common it is: see `tools/words.py`.
 */
class Words(lines: List<String>) {
    private val words = lines.map { it.dropLast(1) }

    /** How common all the words before each one are together. */
    private val before = DoubleArray(words.size + 1)

    /** How often a letter (a column) follows another, or starts a word (row 0). */
    private val pairs = Array(27) { DoubleArray(26) { 1e-9 } }

    init {
        lines.forEachIndexed { i, line ->
            val common = 1.15.pow(3 * (line.last() - '!') - 255)
            before[i + 1] = before[i] + common
            var row = 0
            for (letter in words[i]) {
                pairs[row][letter - 'a'] += common
                row = letter - 'a' + 1
            }
        }
        for (row in pairs) {
            val all = row.sum()
            for (i in row.indices) row[i] /= all
        }
    }

    /** How likely [letter] is after [start], the word so far. */
    fun chance(start: String, letter: Char): Double {
        val pair = pairs[if (start.isEmpty()) 0 else start.last() - 'a' + 1][letter - 'a']
        val all = common(start)
        return if (all > 0) KNOWN * common(start + letter) / all + (1 - KNOWN) * pair else pair
    }

    /** How common the words that begin with [start] are together. */
    private fun common(start: String) = before[place(start + AFTER_Z)] - before[place(start)]

    private fun place(word: String) = words.binarySearch(word).let { if (it < 0) -it - 1 else it }

    companion object {
        /** How often a word that begins like one of these is one of these. */
        private const val KNOWN = 0.9
        private const val AFTER_Z = '{'

        fun load(assets: AssetManager) = Words(assets.open("words").bufferedReader().use { it.readLines() })
    }
}
