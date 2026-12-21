package com.breakthebarriers.unbar.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Edge fade (1.0.7): both edges are see-through. Each is one
 * smoothstep curve (zero slope at both ends, so no seam line); the
 * content stays visible, washed out, behind the header capsules, the
 * bottom capsule and the system bars. No blur.
 */
internal object EdgeFade {
    /**
     * (1.0.7) Top edge, see-through like the bottom: the logo and the
     * actions sit in their own opaque capsules, so the bar behind them
     * no longer needs a flat 82% band. One smoothstep fade from
     * [TOP_MAX_ALPHA] at the very top (behind the status bar) to clear
     * [TOP_TAIL] below the header.
     */
    const val TOP_MAX_ALPHA = 0.55f
    val TOP_TAIL = 40.dp
    val BOTTOM_TAIL = 96.dp

    /** Smoothstep easing: zero slope at both ends, so no seam line. */
    fun smooth(fraction: Float): Float {
        val f = fraction.coerceIn(0f, 1f)
        return f * f * (3f - 2f * f)
    }

    /** Top fade alpha: [TOP_MAX_ALPHA] at the screen top, clear at the tail end. */
    fun topAlpha(fraction: Float): Float = TOP_MAX_ALPHA * (1f - smooth(fraction))

    /**
     * (1.0.7) Bottom edge: see-through like the top-level screens of
     * modern apps. The content stays visible behind the capsule and
     * the navigation bar, only washed out: the fade never goes past
     * [BOTTOM_MAX_ALPHA] (was a flat 82% band under the nav bar).
     */
    const val BOTTOM_MAX_ALPHA = 0.45f

    /** Bottom fade alpha: clear at the top, [BOTTOM_MAX_ALPHA] at the very bottom. */
    fun bottomTailAlpha(fraction: Float): Float = BOTTOM_MAX_ALPHA * smooth(fraction)

    /**
     * (1.0.7) Gradient stops that follow the curve closely. With only 5
     * stops the gradient is linear between them, and each kink shows as
     * a faint line (Mach band); 33 stops leave no visible edge.
     */
    const val STOPS = 33

    fun stops(color: Color, alpha: (Float) -> Float): Array<Pair<Float, Color>> =
        Array(STOPS) { i ->
            val f = i / (STOPS - 1f)
            f to color.copy(alpha = alpha(f))
        }
}
