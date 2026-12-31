// SPDX-License-Identifier: GPL-3.0-only
package xyz.frentzel.rune

/**
 * Selenized Dark (https://github.com/jan-warchol/selenized), the app's only palette. Every colour
 * drawn from code comes from here; `res/values/colors.xml` repeats the few that Android reads from
 * XML, and `SelenizedTest` compares the two.
 */
object Selenized {
    const val BG_0 = 0xFF103C48.toInt()
    const val BG_1 = 0xFF184956.toInt()
    const val BG_2 = 0xFF2D5B69.toInt()
    const val DIM_0 = 0xFF72898F.toInt()
    const val FG_0 = 0xFFADBCBC.toInt()
    const val FG_1 = 0xFFCAD8D9.toInt()
    const val CYAN = 0xFF41C7B9.toInt()
    const val BR_CYAN = 0xFF53D6C7.toInt()
}
