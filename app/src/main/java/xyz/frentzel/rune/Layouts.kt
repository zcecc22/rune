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

/** The keys of every page, row by row: HeliBoard's QWERTY and symbols, for US English. */
object Layouts {
    private const val NUMBERS = "1234567890"
    private const val SHIFTED_NUMBERS = "!@#$%^&*()"
    private const val WIDE = 0.15f

    /** Number pads: three wide columns, and a narrow one for the functions. */
    private const val PAD_FUNCTION = 0.17f
    private const val PAD_KEY = (1f - PAD_FUNCTION) / 3

    /** Letters of the top, middle and bottom row, with the symbol each one offers on a long press. */
    private val letters = listOf("qwertyuiop" to "%\\|=[]<>{}", "asdfghjkl" to "@#\$_&-+()", "zxcvbnm" to "*\"':;!?")

    private val accents = mapOf(
        'e' to "éèêëē", 'u' to "úûüùū", 'i' to "íîïīì", 'o' to "óôöòœøōõ", 'a' to "àáâäæãåā",
        's' to "ß", 'c' to "ç", 'n' to "ñ",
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
        val numbers = if (shift == Shift.ONCE || shift == Shift.LOCKED) SHIFTED_NUMBERS else NUMBERS
        val (top, middle, bottom) = letters.mapIndexed { row, (keys, symbols) ->
            keys.mapIndexed { i, letter ->
                val label = if (upper) capital(letter) else letter.toString()
                val hint = if (row == 0) numbers[i] else symbols[i]
                val offered = (if (row == 0) "$hint${symbols[i]}" else "$hint").map { it.toString() } +
                    accents[letter].orEmpty().map { if (upper) capital(it) else it.toString() }
                character(label, Popups(offered.map(::popup)), hint = hint.toString())
            }
        }
        val shiftIcon = when (shift) {
            Shift.OFF -> R.drawable.key_shift
            Shift.ONCE, Shift.AUTO -> R.drawable.key_shifted
            Shift.LOCKED -> R.drawable.key_shift_locked
        }
        val capsLock = Popups(listOf(PopupKey(Code.CAPS_LOCK)), instant = true)
        val shiftKey = KeySpec(Code.SHIFT, icon = shiftIcon, width = WIDE, cap = Cap.FUNCTION, popups = capsLock)
        val left = when (field.kind) {
            Field.Kind.EMAIL -> punctuation("@", Popups(listOf(popup(","))))
            Field.Kind.URL -> punctuation("/", Popups(listOf(popup(","))))
            else -> punctuation(",")
        }
        val period = when (field.kind) {
            Field.Kind.EMAIL, Field.Kind.URL -> domains
            else -> Popups(",?!#)(/;'@:-\"+%&".map { popup(it.toString()) }, columns = 8, fixedColumns = true)
        }
        return listOf(
            top, middle, listOf(shiftKey) + bottom + delete(WIDE),
            bottomRow(field, "?123", left, punctuation(".", period)),
        )
    }

    /** One capital: Java makes two letters of ß. */
    private fun capital(letter: Char) = if (letter == 'ß') "ẞ" else letter.toString().uppercase(Locale.US)

    private fun symbols(field: Field) = listOf(
        listOf("1¹½⅓¼⅛%", "2²⅔\\", "3³¾⅜|", "4⁴=", "5⁵⅝[", "6⁶]", "7⁷⅞<", "8⁸>", "9⁹{", "0⁰ⁿ∅}").map(::symbol),
        listOf(symbol("@"), symbol("#"), symbol("$£¢€¥₱"), symbol("_%‰"), symbol("&"), symbol("-–⁻—·"), symbol("+±⁺"),
            symbol("(⁽<{[", fixed = true), symbol(")⁾>}]", fixed = true), symbol("/")),
        listOf(function(Code.SHIFT, "= \\ <", WIDE)) +
            listOf(symbol("*†‡★"), symbol("\"„“”«»", fixed = true), symbol("'‚‘’‹›", fixed = true),
                symbol(":"), symbol(";"), symbol("!¡"), symbol("?¿")) +
            delete(WIDE),
        bottomRow(field, "ABC", punctuation(","), punctuation(".", Popups(listOf(popup("…"))))),
    )

    private fun moreSymbols(field: Field) = listOf(
        listOf("~", "`", "|", "•♪♥♠♦♣", "√", "πΠ", "÷", "×", "¶§", "∆").map(::symbol),
        listOf("£", "¢", "€", "¥", "^↑↓←→", "°′″", "=≠⁼≈∞", "{", "}").map(::symbol),
        listOf(function(Code.SHIFT, "?123", WIDE)) +
            listOf("\\", "©", "®", "™", "%℅", "[", "]").map(::symbol) +
            delete(WIDE),
        bottomRow(
            field, "ABC",
            punctuation("<", Popups("‹≤«".map { popup(it.toString()) })),
            punctuation(">", Popups("›≥»…".map { popup(it.toString()) })),
        ),
    )

    private fun bottomRow(field: Field, switch: String, left: KeySpec, right: KeySpec) = listOf(
        function(Code.SYMBOLS, switch, WIDE), left,
        KeySpec(Code.SPACE, width = KeySpec.FILL, cap = Cap.SPACE), right, enter(field, WIDE),
    )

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
        third + delete(PAD_FUNCTION),
        fourth + enter(field, PAD_FUNCTION),
    )

    private fun pad(label: String, popups: Popups? = null, size: TextSize = TextSize.LARGE) =
        KeySpec(label.codePointAt(0), label, width = PAD_KEY, popups = popups, size = size)

    private fun dial(digit: Char, letters: String?) = KeySpec(
        digit.code, digit.toString(), hint = letters, width = PAD_KEY, size = TextSize.LARGE, hintBeside = true,
        popups = letters?.let { Popups(listOf(PopupKey(Code.TEXT, it, it))) },
    )

    private fun popup(label: String) = PopupKey(label.codePointAt(0), label)

    private fun character(label: String, popups: Popups?, hint: String? = null) =
        KeySpec(label.codePointAt(0), label, hint = hint, popups = popups, preview = true)

    /** A key for the first character, which offers the others. */
    private fun symbol(characters: String) = symbol(characters, fixed = false)

    private fun symbol(characters: String, fixed: Boolean): KeySpec {
        val offered = characters.drop(1).map { popup(it.toString()) }
        val popups = when {
            offered.isEmpty() -> null
            fixed -> Popups(offered, columns = offered.size, fixedColumns = true, fixedOrder = true)
            else -> Popups(offered)
        }
        return character(characters.take(1), popups)
    }

    private fun punctuation(label: String, popups: Popups? = null) =
        KeySpec(label.codePointAt(0), label, cap = Cap.FUNCTION, popups = popups, preview = true)

    private fun function(code: Int, label: String, width: Float) = KeySpec(code, label, width = width, cap = Cap.FUNCTION)

    private fun delete(width: Float) = KeySpec(Code.DELETE, icon = R.drawable.key_delete, width = width, cap = Cap.FUNCTION)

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
