/*
 * Copyright (C) 2010 The Android Open Source Project
 * Copyright (C) HeliBoard contributors
 * Copyright (C) 2026 Rune Board contributors
 * SPDX-License-Identifier: Apache-2.0 AND GPL-3.0-only
 */
package xyz.frentzel.rune

import android.graphics.Rect

/** What a key sends when it isn't a character. The numbers are HeliBoard's. */
object Code {
    const val ENTER = '\n'.code
    const val SPACE = ' '.code
    const val DELETE = -7
    const val SHIFT = -11
    const val CAPS_LOCK = -13

    /** The key says what it types in `text`. */
    const val TEXT = -902

    /** Switches between letters and symbols. */
    const val SYMBOLS = -10001
    const val NEXT = -10006
    const val PREVIOUS = -10007
}

/** How a key looks. */
enum class Cap { LETTER, FUNCTION, ENTER, SPACE }

enum class TextSize { LETTER, LABEL, LARGE }

/** A key in the panel a long press opens. */
class PopupKey(val code: Int, val label: String? = null, val text: String? = null, val icon: Int = 0)

/**
 * What a long press offers. The panel has at most [columns] columns, or exactly that many with
 * [fixedColumns]; its first key opens under the finger and the rest go right and left in turn, or
 * from left to right with [fixedOrder].
 */
class Popups(
    val keys: List<PopupKey>,
    val columns: Int = 5,
    val fixedColumns: Boolean = false,
    val fixedOrder: Boolean = false,
    /** The keys hold words, not letters. */
    val words: Boolean = false,
    /** No panel: holding the key types the first one straight away. */
    val instant: Boolean = false,
)

/** A key before it has a place. [width] is a fraction of the keyboard's; [FILL] takes what is left. */
class KeySpec(
    val code: Int,
    val label: String? = null,
    val text: String? = null,
    val icon: Int = 0,
    val hint: String? = null,
    val width: Float = 0.1f,
    /** How much of [width] stays empty beside the key. It can be touched all the same. */
    val blankBefore: Float = 0f,
    val blankAfter: Float = 0f,
    val cap: Cap = Cap.LETTER,
    val popups: Popups? = null,
    val size: TextSize = if (label != null && label.codePointCount(0, label.length) > 1) TextSize.LABEL else TextSize.LETTER,
    /** Phone keys: the label left of the middle, the hint beside it. */
    val hintBeside: Boolean = false,
    /** Shows itself enlarged above the finger. */
    val preview: Boolean = false,
) {
    val isModifier get() = code == Code.SHIFT || code == Code.SYMBOLS
    val repeats get() = code == Code.DELETE
    val hasLongPress get() = popups != null || code == Code.SPACE

    companion object {
        const val FILL = 0f
    }
}

/** A key on the keyboard: where it is drawn, and [touch], which reaches the keys around it. */
class Key(val spec: KeySpec, val x: Int, val y: Int, val width: Int, val height: Int, val touch: Rect) {
    val code get() = spec.code
    val centre get() = x + width / 2f

    /** From a to z, or null for any other key. */
    val letter = code.takeIf { it in 'A'.code..'Z'.code || it in 'a'.code..'z'.code }?.toChar()?.lowercaseChar()

    fun squaredDistanceTo(px: Int, py: Int): Int {
        val dx = px - px.coerceIn(x, x + width)
        val dy = py - py.coerceIn(y, y + height)
        return dx * dx + dy * dy
    }
}
