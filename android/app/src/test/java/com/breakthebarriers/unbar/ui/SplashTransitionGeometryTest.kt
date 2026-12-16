package com.breakthebarriers.unbar.ui

import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SplashTransitionGeometryTest {
    @Test
    fun logoLandsExactlyOnHeader() {
        // 360x800dp window at density 1 for arithmetic: splash icon
        // canvas 288 centred, header logo 97.44x42 at (16, 60).
        val header = Rect(16f, 60f, 113.44f, 102f)
        val landing = SplashTransitionGeometry.landing(
            iconLeft = 36f, iconTop = 256f,
            iconWidth = 288f, iconHeight = 288f,
            header = header
        )!!
        assertEquals(42f / 64f, landing.scale, 0.0001f)
        // Logo centre starts at (180, 256+114.02); must end at header centre.
        assertEquals(header.center.x, 180f + landing.translationX, 0.01f)
        assertEquals(header.center.y, 370.02f + landing.translationY, 0.01f)
        assertEquals(144f, landing.pivotX, 0.01f)
        assertEquals(114.02f, landing.pivotY, 0.01f)
    }

    @Test
    fun invalidGeometryFallsBack() {
        assertNull(
            SplashTransitionGeometry.landing(0f, 0f, 0f, 288f, Rect(0f, 0f, 10f, 10f))
        )
    }

    @Test
    fun contentAlphaIsDelayedAndClamped() {
        assertEquals(0f, SplashTransitionGeometry.contentAlpha(0f), 0.0001f)
        assertEquals(0f, SplashTransitionGeometry.contentAlpha(0.15f), 0.0001f)
        assertEquals(1f, SplashTransitionGeometry.contentAlpha(1f), 0.0001f)
    }

    @Test
    fun measuredLogoLandsExactlyOnHeader() {
        // Renderer drew the lockup 1.5x larger than the canvas
        // assumption (96x222.72 at an offset) - must still land.
        val header = Rect(16f, 60f, 113.44f, 102f)
        val logo = Rect(68.64f, 350f, 291.36f, 446f)
        val landing = SplashTransitionGeometry.landingFromLogo(
            logo, iconLeft = 36f, iconTop = 256f, header = header
        )!!
        assertEquals(42f / 96f, landing.scale, 0.0001f)
        assertEquals(header.center.x, logo.center.x + landing.translationX, 0.01f)
        assertEquals(header.center.y, logo.center.y + landing.translationY, 0.01f)
        assertEquals(logo.center.x - 36f, landing.pivotX, 0.01f)
        assertEquals(logo.center.y - 256f, landing.pivotY, 0.01f)
    }

    @Test
    fun measuredLogoInvalidFallsBack() {
        assertNull(
            SplashTransitionGeometry.landingFromLogo(
                Rect(0f, 0f, 0f, 0f), 0f, 0f, Rect(0f, 0f, 10f, 10f)
            )
        )
    }

    @Test
    fun bodyEntrySettlesAtFullScale() {
        assertEquals(0.97f, SplashTransitionGeometry.entryScale(0f), 1e-4f)
        assertEquals(1f, SplashTransitionGeometry.entryScale(1f), 1e-4f)
        assertEquals(1f, SplashTransitionGeometry.entryScale(1.5f), 1e-4f)
    }
}
