package com.breakthebarriers.unbar.ui

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class EdgeFadeTest {
    @Test
    fun model3Values() {
        assertEquals(0.82f, EdgeFade.BAR_ALPHA, 0.0001f)
        assertEquals(96.dp, EdgeFade.TAIL)
    }

    @Test
    fun tailFadesFromBarAlphaToClear() {
        assertEquals(0.82f, EdgeFade.tailAlpha(0f), 0.0001f)
        assertEquals(0.41f, EdgeFade.tailAlpha(0.5f), 0.0001f)
        assertEquals(0f, EdgeFade.tailAlpha(1f), 0.0001f)
        assertEquals(0.82f, EdgeFade.tailAlpha(-1f), 0.0001f)
        assertEquals(0f, EdgeFade.tailAlpha(2f), 0.0001f)
    }
}
