/*
 * Copyright (C) 2010 The Android Open Source Project
 * Copyright (C) HeliBoard contributors
 * Copyright (C) 2026 Rune Board contributors
 * SPDX-License-Identifier: Apache-2.0 AND GPL-3.0-only
 */
package xyz.frentzel.rune

import android.graphics.Rect

/**
 * The panel a long press opens above [parent]: its size, its place on the keyboard and the key the
 * finger is on. The first key opens over the finger, so holding and letting go types it.
 */
class PopupPanel(
    val parent: Key,
    keyboard: Keyboard,
    sizes: Sizes,
    /** Where the panel's lower edge goes, in the keyboard's coordinates. */
    bottom: Int,
    textWidth: (String) -> Float,
) {
    class Sizes(val slide: Float, val lift: Float, val padding: Float)

    class Cell(val key: PopupKey, val bounds: Rect)

    val popups = checkNotNull(parent.spec.popups)
    val cells: List<Cell>
    val bounds: Rect
    var selected: Cell? = null
        private set

    private val reach = sizes.slide * sizes.slide
    private val lift = sizes.lift.toInt()

    init {
        val metrics = keyboard.metrics
        val least = metrics.width / 10
        val padding = sizes.padding + if (popups.words) least * 0.2f else 0f
        val keyWidth = popups.keys.mapNotNull { it.label }.filter { it.codePointCount(0, it.length) > 1 }
            .maxOfOrNull { (textWidth(it) + padding).toInt() }?.coerceAtLeast(least) ?: least
        val rowHeight = parent.height + metrics.gap
        val middle = parent.x + parent.width / 2
        val grid = PopupGrid(popups, (metrics.width / keyWidth).coerceAtLeast(1), middle / keyWidth, (metrics.width - middle) / keyWidth)

        val width = grid.columns * keyWidth
        val height = grid.rows * rowHeight - metrics.gap / 2
        val left = (middle - grid.left * keyWidth - keyWidth / 2).coerceIn(0, (metrics.width - width).coerceAtLeast(0))
        bounds = Rect(left, bottom - height, left + width, bottom)
        cells = popups.keys.mapIndexed { i, key ->
            val x = bounds.left + grid.halfColumn(i) * keyWidth / 2
            val y = bounds.top + (grid.rows - 1 - i / grid.columns) * rowHeight
            Cell(key, Rect(x, y, x + keyWidth, y + rowHeight - metrics.gap / 2))
        }
    }

    /** Follows the finger; false once it has left the panel. */
    fun select(x: Int, y: Int): Boolean {
        // Aims above the finger, which would otherwise cover what it is choosing.
        val aim = y - lift
        val limit = if (y < bounds.top) reach * 2 else reach
        selected = cells.minByOrNull { it.squaredDistanceTo(x, aim) }?.takeIf { it.squaredDistanceTo(x, aim) < limit }
        return selected != null
    }

    private fun Cell.squaredDistanceTo(x: Int, y: Int): Int {
        val dx = x - x.coerceIn(bounds.left, bounds.right)
        val dy = y - y.coerceIn(bounds.top, bounds.bottom)
        return dx * dx + dy * dy
    }
}

/**
 * Which column each popup key goes in, as HeliBoard's `PopupKeysKeyboard` decides it. Keys fill
 * rows from the bottom up; [roomLeft] and [roomRight] are the columns that fit beside the finger.
 */
internal class PopupGrid(popups: Popups, fits: Int, roomLeft: Int, roomRight: Int) {
    private val count = popups.keys.size
    private val fixedOrder = popups.fixedOrder
    val columns: Int
    val rows: Int

    /** Columns left of the one over the finger. */
    val left: Int
    private val right: Int
    private val inTopRow: Int

    /** A top row that can't be centred moves half a column left. */
    private val topShift: Int

    init {
        val most = minOf(count, popups.columns, fits)
        rows = (count + most - 1) / most
        var chosen = most
        // Fewer columns, if that fills the top row better.
        if (!popups.fixedColumns) while ((chosen - count % chosen) % chosen >= rows) chosen--
        columns = chosen
        inTopRow = if (count % columns == 0) columns else count % columns

        val halfLeft = (columns - 1) / 2
        val halfRight = columns - halfLeft
        var l: Int
        var r: Int
        if (halfLeft > roomLeft) {
            l = roomLeft
            r = columns - l
        } else if (halfRight > roomRight + 1) {
            r = roomRight + 1
            l = columns - r
        } else {
            l = halfLeft
            r = halfRight
        }
        // Not against the keyboard's edge if the other side has room.
        if (roomLeft == l && l > 0) {
            l--
            r++
        }
        if (roomRight == r - 1 && r > 1) {
            l++
            r--
        }
        left = l
        right = r
        val centred = if (fixedOrder) inTopRow % 2 == 1 || inTopRow == columns else inTopRow == 1 || columns % 2 == inTopRow % 2
        topShift = if (rows == 1 || centred || left == 0 || right == 1) 0 else -1
    }

    /** The left edge of key [n], in half columns from the panel's. */
    fun halfColumn(n: Int): Int {
        val top = rows > 1 && n / columns == rows - 1
        val column = if (fixedOrder) fixedColumn(n % columns, top) else automaticColumn(n % columns, top)
        return 2 * (column + left) + if (top) topShift else 0
    }

    private fun fixedColumn(column: Int, top: Boolean): Int {
        if (!top) return column - left
        val rightSide = inTopRow / 2
        val leftSide = inTopRow - (rightSide + 1)
        val roomLeft = left + topShift
        val roomRight = right - 1
        return column - leftSide + when {
            roomRight < rightSide -> roomRight - rightSide
            roomLeft < leftSide -> leftSide - roomLeft
            else -> 0
        }
    }

    /** Right and left in turn, starting over the finger. */
    private fun automaticColumn(column: Int, top: Boolean): Int {
        val roomLeft = if (top) left + topShift else left
        val order = buildList {
            add(0)
            for (i in 1..columns) {
                if (i < right) add(i)
                if (i <= roomLeft) add(-i)
            }
        }
        return order[column]
    }
}
