package com.breakthebarriers.unbar.ui

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EdgeFadeTest {
    @Test
    fun values() {
        assertEquals(0.82f, EdgeFade.BAR_ALPHA, 0.0001f)
        assertEquals(28.dp, EdgeFade.TOP_TAIL)
        assertEquals(96.dp, EdgeFade.BOTTOM_TAIL)
    }

    @Test
    fun smoothCurveHasNoSeamSlopeAtEnds() {
        // Near-zero change in the first/last steps = no visible line
        // where the bottom fade starts or meets the flat fill.
        assertTrue(EdgeFade.bottomTailAlpha(0.02f) < 0.001f)
        assertTrue(EdgeFade.BAR_ALPHA - EdgeFade.bottomTailAlpha(0.98f) < 0.001f)
        assertEquals(0.41f, EdgeFade.bottomTailAlpha(0.5f), 0.0001f)
        assertEquals(0.82f, EdgeFade.topTailAlpha(0f), 0.0001f)
        assertEquals(0f, EdgeFade.topTailAlpha(1f), 0.0001f)
    }
}
