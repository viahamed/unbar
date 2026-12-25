package com.breakthebarriers.unbar.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Filled-button text: white/black only, split at the exact
 * contrast-optimal relative luminance L = 0.179 — defaults and
 * custom colours alike, never navy/brown.
 */
class PaletteOnFillTest {

    @Test
    fun thresholdIsContrastOptimal() {
        // Greys either side of L = 0.179.
        val below = Color(0xFF757575) // L ~ 0.178
        val above = Color(0xFF767676) // L ~ 0.181
        assertTrue(below.luminance() < 0.179f)
        assertTrue(above.luminance() > 0.179f)
        assertEquals(Color.White, UnbarPalette.readableOn(below))
        assertEquals(Color.Black, UnbarPalette.readableOn(above))
        assertEquals(Color.White, UnbarPalette.readableOn(Color.Black))
        assertEquals(Color.Black, UnbarPalette.readableOn(Color.White))
    }

    @Test
    fun defaultOnColoursAreWhiteOrBlack() {
        // Main light L~0.106 -> white; main dark L~0.332 and both
        // default oranges L~0.37/0.42 -> black.
        assertEquals(Color.White, onFill(UnbarPalette.DefaultMainLight))
        assertEquals(Color.Black, onFill(UnbarPalette.DefaultMainDark))
        assertEquals(Color.Black, onFill(UnbarPalette.DefaultAccentLight))
        assertEquals(Color.Black, onFill(UnbarPalette.DefaultAccentDark))
    }
}
