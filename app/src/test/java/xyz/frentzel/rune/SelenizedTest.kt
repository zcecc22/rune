// SPDX-License-Identifier: GPL-3.0-only
package xyz.frentzel.rune

import android.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class SelenizedTest {
    @Test
    fun `the XML copies agree`() {
        val context = RuntimeEnvironment.getApplication()
        mapOf(
            R.color.bg_0 to Selenized.BG_0, R.color.bg_1 to Selenized.BG_1, R.color.dim_0 to Selenized.DIM_0,
            R.color.fg_0 to Selenized.FG_0, R.color.fg_1 to Selenized.FG_1, R.color.cyan to Selenized.CYAN,
        ).forEach { (id, color) -> assertEquals(context.resources.getResourceEntryName(id), color, context.getColor(id)) }
    }

    @Test
    fun `text can be read`() {
        // WCAG AA is 4.5 for text and 3 for large text.
        for (ground in listOf(Selenized.BG_0, Selenized.BG_2)) assertTrue(contrast(Selenized.FG_1, ground) >= 4.5)
        assertTrue(contrast(Selenized.BG_0, Selenized.CYAN) >= 4.5)
        assertTrue(contrast(Selenized.FG_0, Selenized.BG_1) >= 4.5)
        // Selenized has no quieter colour that does better: the hints are bold, and repeat what a long press shows.
        assertTrue(contrast(Selenized.FG_0, Selenized.BG_2) >= 3)
    }

    private fun contrast(a: Int, b: Int): Float {
        val (dark, light) = listOf(Color.luminance(a), Color.luminance(b)).sorted()
        return (light + 0.05f) / (dark + 0.05f)
    }
}
