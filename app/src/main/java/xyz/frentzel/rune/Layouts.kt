/*
 * Copyright (C) 2010 The Android Open Source Project
 * Copyright (C) HeliBoard contributors
 * Copyright (C) 2026 Rune Board contributors
 * SPDX-License-Identifier: Apache-2.0 AND GPL-3.0-only
 */
package xyz.frentzel.rune

import java.util.Locale

enum class Page { LETTERS, SYMBOLS, MORE_SYMBOLS }

enum class Shift {
    OFF,

    /** The user pressed Shift. */
    ONCE,

    /** Automatic capitals. */
    AUTO,
    LOCKED,
}

/** The keys of every page, row by row: the iPhone's letters and symbols, and HeliBoard's number and phone pads. */
object Layouts {
    /** Shift and Delete: a key and a half, less the space that sets them off from the letters. */
    private const val WIDE = 0.15f
    private const val SET_OFF = 0.02f

    /** The keys beside the space bar. */
    private const val SIDE = 0.25f

    /** The five signs between Shift and Delete on the symbol pages. */
    private const val SIGN = 0.14f

    /** Number pads: three wide columns, and a narrow one for the functions. */
    private const val PAD_FUNCTION = 0.17f
    private const val PAD_KEY = (1f - PAD_FUNCTION) / 3

    private val letters = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")

    /** The iPhone's, with the likeliest first: it opens under the finger. */
    private val accents = mapOf(
        'e' to "éèêëēėę", 'y' to "ÿ", 'u' to "úûüùū", 'i' to "íîïīìį", 'o' to "óôöòœøōõ", 'a' to "àáâäæãåā",
        's' to "ßśš", 'l' to "ł", 'z' to "žźż", 'c' to "çćč", 'n' to "ñń",
    )

    private val domains = Popups(
        listOf(".com", ".us", ".gov", ".edu", ".org", ".net").map { PopupKey(Code.TEXT, it, it) },
        words = true,
    )

    fun rows(field: Field, page: Page, shift: Shift): List<List<KeySpec>> = when (field.kind) {
        Field.Kind.PHONE -> if (page == Page.LETTERS) phone(field) else phoneSymbols(field)
        Field.Kind.NUMBER, Field.Kind.DATE, Field.Kind.TIME, Field.Kind.DATETIME -> number(field)
        Field.Kind.TEXT, Field.Kind.URL, Field.Kind.EMAIL -> when (page) {
            Page.LETTERS -> letters(field, shift)
            Page.SYMBOLS -> symbols(field)
            Page.MORE_SYMBOLS -> moreSymbols(field)
        }
    }

    private fun letters(field: Field, shift: Shift): List<List<KeySpec>> {
        val upper = shift != Shift.OFF
        val (top, middle, bottom) = letters.map { row ->
            row.map { letter ->
                val offered = accents[letter]?.map { popup(if (upper) capital(it) else it.toString()) }
                character(if (upper) capital(letter) else letter.toString(), offered?.let { Popups(it) })
            }
        }
        val shiftIcon = when (shift) {
            Shift.OFF -> R.drawable.key_shift
            Shift.ONCE, Shift.AUTO -> R.drawable.key_shifted
            Shift.LOCKED -> R.drawable.key_shift_locked
        }
        val capsLock = Popups(listOf(PopupKey(Code.CAPS_LOCK)), instant = true)
        val shiftKey = KeySpec(Code.SHIFT, icon = shiftIcon, width = WIDE, blankAfter = SET_OFF, cap = Cap.FUNCTION, popups = capsLock)
        val extra = when (field.kind) {
            Field.Kind.EMAIL -> listOf(punctuation("@"), punctuation(".", domains))
            Field.Kind.URL -> listOf(punctuation("/"), punctuation(".", domains))
            else -> emptyList()
        }
        return listOf(top, middle, listOf(shiftKey) + bottom + delete(), bottomRow(field, ".?123", extra))
    }

    /** One capital: Java makes two letters of ß. */
    private fun capital(letter: Char) = if (letter == 'ß') "ẞ" else letter.toString().uppercase(Locale.US)

    private fun symbols(field: Field) = listOf(
        listOf("1¹½⅓¼⅛", "2²⅔", "3³¾⅜", "4⁴", "5⁵⅝", "6⁶", "7⁷⅞", "8⁸", "9⁹", "0°⁰ⁿ∅′″").map(::symbol),
        listOf(symbol("-–—⁻·"), symbol("/\\÷"), symbol(":"), symbol(";"), symbol("(⁽<{[", fixed = true), symbol(")⁾>}]", fixed = true),
            symbol("$€£¥¢₱"), symbol("&§¶©®™"), symbol("@"), symbol("\"„“”«»", fixed = true)),
        signs("#+="),
        bottomRow(field, "ABC"),
    )

    private fun moreSymbols(field: Field) = listOf(
        listOf("[", "]", "{", "}", "#", "%‰℅", "^↑↓←→", "*×†‡★", "+±⁺", "=≠≈∞⁼").map(::symbol),
        listOf("_", "\\", "|", "~√πΠ∆", "<‹≤«", ">›≥»", "€", "£", "¥", "•♪♥♠♦♣").map(::symbol),
        signs("123"),
        bottomRow(field, "ABC"),
    )

    /** The third row of both symbol pages. The apostrophe has the backtick, as on the iPhone. */
    private fun signs(switch: String) =
        listOf(KeySpec(Code.SHIFT, switch, width = WIDE, blankAfter = SET_OFF, cap = Cap.FUNCTION)) +
            listOf(".…", ",", "?¿", "!¡", "'`’‘‚‹›").map { symbol(it, width = SIGN) } + delete()

    private fun bottomRow(field: Field, switch: String, extra: List<KeySpec> = emptyList()) =
        listOf(KeySpec(Code.SYMBOLS, switch, width = SIDE, cap = Cap.FUNCTION), KeySpec(Code.SPACE, width = KeySpec.FILL, cap = Cap.SPACE)) +
            extra + enter(field, SIDE)

    private fun number(field: Field): List<List<KeySpec>> {
        val meridiem = Popups(listOf("AM", "PM").map { PopupKey(Code.TEXT, it, it) }, words = true)
        val (left, right) = when (field.kind) {
            Field.Kind.DATE -> pad(".") to pad("/")
            Field.Kind.TIME -> pad(".", meridiem) to pad(":")
            Field.Kind.DATETIME -> pad(".", meridiem) to
                KeySpec('/'.code, "/ :", width = PAD_KEY, popups = Popups(listOf(popup(":")), instant = true))
            else -> pad(",") to pad(".")
        }
        return pad(
            field,
            "123".map { pad(it.toString()) }, "456".map { pad(it.toString()) }, "789".map { pad(it.toString()) },
            listOf(left, pad("0"), right),
            minus = KeySpec('-'.code, "-", hint = "+", width = PAD_FUNCTION, cap = Cap.FUNCTION, popups = Popups(listOf(popup("+"))), size = TextSize.LARGE),
        )
    }

    private fun phone(field: Field) = pad(
        field,
        listOf(dial('1', null), dial('2', "ABC"), dial('3', "DEF")),
        listOf(dial('4', "GHI"), dial('5', "JKL"), dial('6', "MNO")),
        listOf(dial('7', "PQRS"), dial('8', "TUV"), dial('9', "WXYZ")),
        listOf(
            KeySpec(Code.SYMBOLS, "＊＃", width = PAD_KEY, size = TextSize.LETTER),
            KeySpec('0'.code, "0 +", width = PAD_KEY, popups = Popups(listOf(popup("+")), instant = true), size = TextSize.LARGE, hintBeside = true),
            pad("."),
        ),
    )

    /** `,` and `;` are what a dialler reads as a pause and a wait. */
    private fun phoneSymbols(field: Field) = pad(
        field,
        listOf("(", "/", ")").map { pad(it, size = TextSize.LETTER) },
        listOf(pad("N", size = TextSize.LETTER), KeySpec(','.code, "Pause", width = PAD_KEY), pad(",", size = TextSize.LETTER)),
        listOf(KeySpec('*'.code, "＊", width = PAD_KEY), KeySpec(';'.code, "Wait", width = PAD_KEY), pad("#", size = TextSize.LETTER)),
        listOf(KeySpec(Code.SYMBOLS, "123", width = PAD_KEY, size = TextSize.LETTER), pad("+", size = TextSize.LETTER), pad(".", size = TextSize.LETTER)),
    )

    private fun pad(
        field: Field,
        first: List<KeySpec>, second: List<KeySpec>, third: List<KeySpec>, fourth: List<KeySpec>,
        minus: KeySpec = KeySpec('-'.code, "-", width = PAD_FUNCTION, cap = Cap.FUNCTION, popups = Popups(listOf(popup("+"))), size = TextSize.LARGE),
    ) = listOf(
        first + minus,
        second + KeySpec(Code.SPACE, icon = R.drawable.key_space, width = PAD_FUNCTION, cap = Cap.FUNCTION),
        third + delete(PAD_FUNCTION, blank = 0f),
        fourth + enter(field, PAD_FUNCTION),
    )

    private fun pad(label: String, popups: Popups? = null, size: TextSize = TextSize.LARGE) =
        KeySpec(label.codePointAt(0), label, width = PAD_KEY, popups = popups, size = size)

    private fun dial(digit: Char, letters: String?) = KeySpec(
        digit.code, digit.toString(), hint = letters, width = PAD_KEY, size = TextSize.LARGE, hintBeside = true,
        popups = letters?.let { Popups(listOf(PopupKey(Code.TEXT, it, it))) },
    )

    private fun popup(label: String) = PopupKey(label.codePointAt(0), label)

    private fun character(label: String, popups: Popups?, width: Float = 0.1f) =
        KeySpec(label.codePointAt(0), label, width = width, popups = popups, preview = true)

    /** A key for the first character, which offers the others. */
    private fun symbol(characters: String) = symbol(characters, fixed = false)

    private fun symbol(characters: String, fixed: Boolean = false, width: Float = 0.1f): KeySpec {
        val offered = characters.drop(1).map { popup(it.toString()) }
        val popups = when {
            offered.isEmpty() -> null
            fixed -> Popups(offered, columns = offered.size, fixedColumns = true, fixedOrder = true)
            else -> Popups(offered)
        }
        return character(characters.take(1), popups, width)
    }

    private fun punctuation(label: String, popups: Popups? = null) =
        KeySpec(label.codePointAt(0), label, cap = Cap.FUNCTION, popups = popups, preview = true)

    private fun delete(width: Float = WIDE, blank: Float = SET_OFF) =
        KeySpec(Code.DELETE, icon = R.drawable.key_delete, width = width, blankBefore = blank, cap = Cap.FUNCTION)

    private fun enter(field: Field, width: Float): KeySpec {
        val previous = PopupKey(Code.PREVIOUS, icon = R.drawable.key_previous).takeIf { field.offersPrevious }
        val next = PopupKey(Code.NEXT, icon = R.drawable.key_next).takeIf { field.offersNext }
        val offered = listOfNotNull(previous, next)
        val popups = if (offered.isEmpty()) null else Popups(offered, columns = offered.size, fixedColumns = true, fixedOrder = true)
        val label = field.actionLabel
        return if (label != null) KeySpec(Code.ENTER, label, width = width, cap = Cap.ENTER, popups = popups, size = TextSize.LABEL)
        else KeySpec(Code.ENTER, icon = field.enterIcon, width = width, cap = Cap.ENTER, popups = popups)
    }
}
