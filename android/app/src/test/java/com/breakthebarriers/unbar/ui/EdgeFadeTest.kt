package com.breakthebarriers.unbar.ui

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EdgeFadeTest {
    @Test
    fun values() {
        assertEquals(0.55f, EdgeFade.TOP_MAX_ALPHA, 0.0001f)
        assertEquals(40.dp, EdgeFade.TOP_TAIL)
        assertEquals(96.dp, EdgeFade.BOTTOM_TAIL)
    }

    @Test
    fun smoothCurveHasNoSeamSlopeAtEnds() {
        // Near-zero change in the first/last steps = no visible line
        // where the bottom fade starts or meets the flat fill.
        assertTrue(EdgeFade.bottomTailAlpha(0.02f) < 0.001f)
        assertTrue(EdgeFade.BOTTOM_MAX_ALPHA - EdgeFade.bottomTailAlpha(0.98f) < 0.001f)
        assertEquals(0.225f, EdgeFade.bottomTailAlpha(0.5f), 0.0001f)
        // (1.0.7) see-through top: one fade, max 55%, clear at the end.
        assertEquals(0.55f, EdgeFade.topAlpha(0f), 0.0001f)
        assertEquals(0f, EdgeFade.topAlpha(1f), 0.0001f)
        assertTrue(EdgeFade.TOP_MAX_ALPHA - EdgeFade.topAlpha(0.02f) < 0.001f)
    }

    @Test
    fun denseStopsFollowTheCurve() {
        val s = EdgeFade.stops(androidx.compose.ui.graphics.Color.White, EdgeFade::topAlpha)
        assertEquals(EdgeFade.STOPS, s.size)
        assertEquals(0f, s.first().first, 0.0001f)
        assertEquals(1f, s.last().first, 0.0001f)
        assertEquals(EdgeFade.TOP_MAX_ALPHA, s.first().second.alpha, 0.01f)
        assertEquals(0f, s.last().second.alpha, 0.01f)
    }
}
