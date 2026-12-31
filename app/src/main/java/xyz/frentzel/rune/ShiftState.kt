/*
 * Copyright (C) 2010 The Android Open Source Project
 * Copyright (C) HeliBoard contributors
 * Copyright (C) 2026 Rune Board contributors
 * SPDX-License-Identifier: Apache-2.0 AND GPL-3.0-only
 */
package xyz.frentzel.rune

import android.view.ViewConfiguration

/**
 * Which page is shown and how Shift stands. Shift and the symbols key work three ways: tapped, held
 * while other keys are typed, and slid from onto another key; the last two go back when let go.
 */
class ShiftState(
    private val show: (Page, Shift) -> Unit,
    /** Whether the next letter should be a capital by itself. Asks the app, so only when it matters. */
    private val capitals: () -> Boolean,
    private val suppressShiftLongPress: () -> Unit,
    private val now: () -> Long,
) {
    private enum class Held { NO, YES, WITH_OTHERS }

    var page = Page.LETTERS
        private set
    var shift = Shift.OFF
        private set
    private var shownShift: Shift? = null
    private var shiftKey = Held.NO
    private var symbolsKey = Held.NO
    private var previousPage = Page.LETTERS
    private var previousShift: Shift? = null
    private var shiftSlide = false
    private var pageSlide = false
    private var typedSymbol = false
    private var shiftTappedAt = 0L
    private var doubleTap = false

    /** Shift was pressed since the last key that typed something. */
    private var chosen = false

    fun start() {
        shiftKey = Held.NO
        symbolsKey = Held.NO
        previousPage = Page.LETTERS
        previousShift = null
        shiftSlide = false
        pageSlide = false
        shiftTappedAt = 0
        doubleTap = false
        chosen = false
        shift = Shift.OFF
        open(Page.LETTERS)
    }

    fun onPress(code: Int, fingers: Int, allCapitals: Boolean) {
        if (code != Code.SHIFT) shiftTappedAt = 0
        when (code) {
            Code.SHIFT -> pressShift()
            Code.CAPS_LOCK -> Unit
            Code.SYMBOLS -> {
                switchTo(if (page == Page.LETTERS) Page.SYMBOLS else Page.LETTERS)
                symbolsKey = Held.YES
            }
            else -> {
                if (shiftKey == Held.YES) shiftKey = Held.WITH_OTHERS
                if (symbolsKey == Held.YES) symbolsKey = Held.WITH_OTHERS
                // The capital goes to the key pressed first; this one came before that was let go.
                if (page == Page.LETTERS && (shift == Shift.ONCE || shift == Shift.AUTO) && shiftKey == Held.NO && !allCapitals &&
                    (fingers > 2 || fingers == 2 && symbolsKey != Held.WITH_OTHERS)
                ) display(Shift.OFF)
            }
        }
    }

    fun onRelease(code: Int, sliding: Boolean) {
        when (code) {
            Code.SHIFT -> releaseShift(sliding)
            Code.CAPS_LOCK -> {
                shiftKey = Held.NO
                setShift(if (shift == Shift.LOCKED) Shift.OFF else Shift.LOCKED)
            }
            Code.SYMBOLS -> {
                if (symbolsKey == Held.WITH_OTHERS) open(previousPage)
                if (sliding) pageSlide = true
                symbolsKey = Held.NO
            }
        }
    }

    /** After a key typed something. */
    fun onInput(code: Int) {
        chosen = false
        // A space after a symbol goes back to letters, and so does an apostrophe: "don't" goes on with one.
        if (page != Page.LETTERS) {
            if (code == '\''.code || typedSymbol && (code == Code.SPACE || code == Code.ENTER)) {
                // Also where letting go of a key would go back to.
                previousPage = Page.LETTERS
                open(Page.LETTERS)
            } else if (code > Code.SPACE || code == Code.TEXT) typedSymbol = true
        }
        update()
    }

    /** The cursor moved. The app's report of the last key can arrive after a tap on Shift; the tap wins. */
    fun onCursorMoved() {
        if (!chosen) update()
    }

    private fun update() {
        if (page != Page.LETTERS || shiftKey != Held.NO || shift == Shift.LOCKED) return
        setShift(if (capitals()) Shift.AUTO else Shift.OFF)
    }

    fun onSlideEnd() {
        if (shiftSlide) {
            shiftSlide = false
            restoreShift()
            previousShift = null
        } else if (pageSlide) {
            pageSlide = false
            open(previousPage)
        }
    }

    /** Android took the touches away: go back to before Shift or the symbols key was held or slid from. */
    fun onCancel() {
        val turnedPage = symbolsKey != Held.NO || pageSlide || shiftKey != Held.NO && page != Page.LETTERS
        val before = previousShift.takeIf { shiftKey != Held.NO || shiftSlide }
        shiftKey = Held.NO
        symbolsKey = Held.NO
        previousShift = null
        shiftSlide = false
        pageSlide = false
        shiftTappedAt = 0
        doubleTap = false
        if (turnedPage) return open(previousPage)
        setShift(before ?: shift)
        if (shift != Shift.ONCE) {
            chosen = false
            update()
        }
    }

    private fun pressShift() {
        shiftKey = Held.YES
        chosen = true
        when (page) {
            Page.SYMBOLS -> return switchTo(Page.MORE_SYMBOLS)
            Page.MORE_SYMBOLS -> return switchTo(Page.SYMBOLS)
            Page.LETTERS -> Unit
        }
        val time = now()
        doubleTap = shiftTappedAt != 0L && time - shiftTappedAt < ViewConfiguration.getDoubleTapTimeout()
        shiftTappedAt = 0
        if (doubleTap) {
            setShift(Shift.LOCKED)
            suppressShiftLongPress()
            return
        }
        previousShift = shift
        if (shift == Shift.LOCKED) suppressShiftLongPress() else shiftTappedAt = time
        setShift(if (shift == Shift.OFF) Shift.ONCE else Shift.OFF)
    }

    private fun releaseShift(sliding: Boolean) {
        val withOthers = shiftKey == Held.WITH_OTHERS
        shiftKey = Held.NO
        if (page != Page.LETTERS) {
            if (withOthers) open(previousPage)
            if (sliding) pageSlide = true
        } else if (doubleTap) {
            doubleTap = false
        } else if (withOthers) {
            if (shift == Shift.OFF) restoreShift() else if (shift != Shift.LOCKED) setShift(Shift.OFF)
            update()
        } else if (sliding) {
            shiftSlide = true
        }
        if (!sliding) previousShift = null
    }

    private fun restoreShift() {
        previousShift?.takeIf { it != Shift.AUTO }?.let(::setShift)
    }

    private fun switchTo(next: Page) {
        previousPage = page
        open(next)
    }

    private fun open(next: Page) {
        page = next
        typedSymbol = false
        shownShift = shift
        show(page, shift)
        update()
    }

    private fun setShift(next: Shift) {
        if (page != Page.LETTERS) return
        shift = next
        display(next)
    }

    private fun display(next: Shift) {
        if (shownShift == next) return
        shownShift = next
        show(page, next)
    }
}
