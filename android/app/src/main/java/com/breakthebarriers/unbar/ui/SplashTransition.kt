package com.breakthebarriers.unbar.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect

/**
 * Shared state for the one-shot splash -> Home transition (model 2):
 * the system-splash logo shrinks/moves onto the exact Home header
 * logo while the Home content fades in. The header logo itself stays
 * invisible until the splash logo lands on it, so the lockup is
 * never drawn twice and never jumps.
 */
class SplashTransitionState(active: Boolean) {
    var contentAlpha by mutableFloatStateOf(if (active) 0f else 1f)
    var headerLogoAlpha by mutableFloatStateOf(if (active) 0f else 1f)
    var headerLogoBounds by mutableStateOf<Rect?>(null)
    var finished by mutableStateOf(!active)
        private set

    fun finish() {
        contentAlpha = 1f
        headerLogoAlpha = 1f
        finished = true
    }
}

/** Where the splash icon view must end up for its inner logo to land
 *  exactly on the header logo. */
data class SplashLanding(
    val scale: Float,
    val translationX: Float,
    val translationY: Float,
    val pivotX: Float,
    val pivotY: Float
)

object SplashTransitionGeometry {
    // splash_icon_*.xml: one 288dp canvas; the approved lockup is
    // 148.48x64dp, centred horizontally and 30dp above canvas centre
    // (translateY 82.02 + 64/2 = 114.02 of 288).
    const val CANVAS = 288f
    const val LOGO_HEIGHT = 64f
    const val LOGO_CENTER_Y_FRACTION = 114.02f / CANVAS
    const val DURATION_MS = 550L
    const val REDUCED_MOTION_DURATION_MS = 180L

    fun landing(
        iconLeft: Float,
        iconTop: Float,
        iconWidth: Float,
        iconHeight: Float,
        header: Rect
    ): SplashLanding? {
        if (iconWidth <= 0f || iconHeight <= 0f || header.height <= 0f) return null
        val pivotX = iconWidth / 2f
        val pivotY = iconHeight * LOGO_CENTER_Y_FRACTION
        val logoCenterX = iconLeft + pivotX
        val logoCenterY = iconTop + pivotY
        // The lockup occupies LOGO_HEIGHT/CANVAS of the icon view's
        // height; scale so that becomes the header logo height.
        val currentLogoHeight = iconHeight * (LOGO_HEIGHT / CANVAS)
        return SplashLanding(
            scale = header.height / currentLogoHeight,
            translationX = header.center.x - logoCenterX,
            translationY = header.center.y - logoCenterY,
            pivotX = pivotX,
            pivotY = pivotY
        )
    }

    /** Content starts fading slightly after the logo starts moving. */
    fun contentAlpha(fraction: Float): Float =
        ((fraction - 0.15f) / 0.85f).coerceIn(0f, 1f)
}
