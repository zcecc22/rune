// SPDX-License-Identifier: GPL-3.0-only
package xyz.frentzel.rune

/**
 * The words and commands this user types, with how often, the longest unused first. Only [Aim] uses
 * them. [saved] is null while the saved ones can't be read.
 */
class OwnWords(saved: String? = "") {
    /** False if saving these would replace words that couldn't be read. */
    val complete = saved != null

    private val uses = LinkedHashMap<String, Int>()

    init {
        for (line in saved.orEmpty().lines()) {
            val (word, count) = line.split(' ').takeIf { it.size == 2 } ?: continue
            if (isWord(word)) uses[word] = count.toIntOrNull()?.coerceIn(1, MOST_USES) ?: continue
        }
    }

    /** What [OwnWords] reads again. */
    override fun toString() = uses.entries.joinToString("\n") { "${it.key} ${it.value}" }

    /**
     * Takes the words from [text], which was typed without a space. Text with digits, or capitals after a
     * small letter or another capital, may be a password: nothing in it counts.
     */
    fun learn(text: String) {
        val parts = text.replace("'", "").split(NEITHER_LETTER_NOR_DIGIT)
        if (parts.any { part -> part.drop(1).any { it !in 'a'..'z' } || part.take(1).any { !it.isLetter() } }) return
        for (part in parts) {
            val word = part.lowercase()
            if (!isWord(word)) continue
            // Last again: it is the latest used.
            uses[word] = minOf((uses.remove(word) ?: 0) + 1, MOST_USES)
            if (uses.size > MOST) uses.remove(uses.keys.first())
        }
    }

    /** How often each letter came after [start], in words typed often enough to be meant. Empty if none was. */
    fun next(start: String): Map<Char, Int> {
        val next = HashMap<Char, Int>()
        for ((word, count) in uses) {
            if (count >= MEANT && word.length > start.length && word.startsWith(start)) next.merge(word[start.length], count, Int::plus)
        }
        return next
    }

    private companion object {
        const val MOST = 1000
        const val MOST_USES = 1000

        /** Fewer uses may be a typo. */
        const val MEANT = 3
        val NEITHER_LETTER_NOR_DIGIT = Regex("[^\\p{L}\\p{N}]+")

        fun isWord(word: String) = word.length in 2..20 && word.all { it in 'a'..'z' }
    }
}
