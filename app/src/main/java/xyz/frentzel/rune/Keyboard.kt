/*
 * Copyright (C) 2010 The Android Open Source Project
 * Copyright (C) HeliBoard contributors
 * Copyright (C) 2026 Rune Board contributors
 * SPDX-License-Identifier: Apache-2.0 AND GPL-3.0-only
 */
package xyz.frentzel.rune

import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.Rect
import kotlin.math.roundToInt

/**
 * The keyboard's sizes in pixels, from HeliBoard v4.2's rounded theme at its default settings. They
 * are frozen: Caret's Key Row draws its keys to continue these rows (`LayoutsTest` compares
 * the letters with a recording of HeliBoard). Fractions round where HeliBoard rounds.
 */
class Metrics(res: Resources, val width: Int) {
    val height: Int
    private val top: Int
    private val bottom: Int

    /** Between two rows of keys. */
    val gap: Int
    private val verticalGap: Float
    private val horizontalGap: Float
    private val rowHeight: Float

    /** From the lowest keys' lower edge to the keyboard's. */
    val below: Int
    private val landscape = res.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    init {
        val screen = res.displayMetrics
        val default = minOf(
            res.getDimension(R.dimen.keyboard_height),
            res.getFraction(R.fraction.keyboard_max_height, screen.heightPixels, screen.heightPixels),
        )
        // Below zero it is a fraction of the screen's width.
        val least = res.getFraction(R.fraction.keyboard_min_height, screen.heightPixels, screen.heightPixels)
            .let { if (it < 0) -res.getFraction(R.fraction.keyboard_min_height, screen.widthPixels, screen.widthPixels) else it }
        height = maxOf(default, least).toInt()
        top = res.getFraction(R.fraction.keyboard_top_padding, height, height).toInt()
        bottom = res.getFraction(R.fraction.keyboard_bottom_padding, height, height).toInt()
        verticalGap = res.getFraction(R.fraction.key_vertical_gap, 1, 1)
        gap = (verticalGap * height).toInt()
        horizontalGap = res.getFraction(R.fraction.key_horizontal_gap, 1, 1) * width
        rowHeight = (height - top - bottom + gap) * (1f / ROWS)
        below = height - (top + (ROWS - 1) * rowHeight).roundToInt() - (rowHeight - gap).toInt()
    }

    /** Number and phone [pad]s leave a tenth free on both sides in landscape. */
    fun place(rows: List<List<KeySpec>>, pad: Boolean): List<Key> = buildList {
        val left = if (pad && landscape) (width * 0.1f).toInt() else 0
        val width = width - 2 * left
        var y = top.toFloat()
        for (row in rows) {
            val taken = row.fold(0f) { sum, key -> sum + key.width }
            val fills = row.any { it.width == KeySpec.FILL }
            // A short row is centred. A full one can miss 1 by a rounding error, and must start at 0.
            var x = left + if (fills || taken > 0.99f) 0f else (1f - taken) / 2 * width
            row.forEachIndexed { i, spec ->
                val space = (if (spec.width == KeySpec.FILL) 1f - taken else spec.width) * width
                // The first and last key can be touched up to the edge.
                val touch = Rect(
                    if (i == 0) left else x.roundToInt(), y.roundToInt(),
                    if (i == row.lastIndex) left + width else (x + space).roundToInt() + 1, (y + rowHeight).roundToInt(),
                )
                val drawn = space - (spec.blankBefore + spec.blankAfter) * width - horizontalGap
                add(Key(spec, (x + spec.blankBefore * width + horizontalGap / 2).roundToInt(), y.roundToInt(), drawn.roundToInt(), (rowHeight - gap).toInt(), touch))
                x += space
            }
            y += rowHeight
        }
    }

    private companion object {
        const val ROWS = 4
    }
}

/** One page of keys, placed. */
class Keyboard(val metrics: Metrics, field: Field, val page: Page, val shift: Shift) {
    val keys = metrics.place(Layouts.rows(field, page, shift), field.isPad)

    /** Shift, as shown here, holds capitals: on the symbol pages its key does something else. */
    val locksCapitals get() = page == Page.LETTERS && shift == Shift.LOCKED

    /** What text sizes are a fraction of. */
    val textUnit = keys.first().let { minOf(2 * it.spec.width * metrics.width, it.height.toFloat()) }.toInt()

    fun keyAt(x: Int, y: Int): Key? = keys.filter { it.touch.contains(x, y) }.minByOrNull { it.squaredDistanceTo(x, y) }
}
