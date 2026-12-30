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

    @Test
    fun legibleOnReachesWcagAaAndKeepsGoodColours() {
        val light = Color.White
        val dark = Color(0xFF18212E)
        val picks = listOf(
            UnbarPalette.DefaultAccentLight, UnbarPalette.DefaultMainDark,
            Color(0xFFFFF59D), Color(0xFF0D1B2A), Color(0xFF7F7F7F), Color(0xFF00FF00)
        )
        for (fg in picks) {
            for (bg in listOf(light, dark)) {
                val out = legibleOn(fg, bg)
                assertTrue("$fg on $bg", UnbarPalette.contrast(out, bg) >= 4.5f)
            }
        }
        // Already readable: returned unchanged.
        assertEquals(UnbarPalette.DefaultMainLight, legibleOn(UnbarPalette.DefaultMainLight, light))
        assertEquals(UnbarPalette.DefaultAccentDark, legibleOn(UnbarPalette.DefaultAccentDark, dark))
    }

    @Test
    fun defaultBrandTextIsExactLogoColour() {
        // Owner rule: default palette = exact logo blue / logo orange,
        // never shifted to another shade, whatever the background.
        val light = Color.White
        val dark = Color(0xFF18212E)
        for (fg in listOf(
            UnbarPalette.DefaultMainLight, UnbarPalette.DefaultMainDark,
            UnbarPalette.DefaultAccentLight, UnbarPalette.DefaultAccentDark
        )) {
            for (bg in listOf(light, dark)) assertEquals(fg, brandText(fg, bg))
        }
    }
}
