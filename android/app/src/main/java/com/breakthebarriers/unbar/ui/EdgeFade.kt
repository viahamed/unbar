package com.breakthebarriers.unbar.ui

import androidx.compose.ui.unit.dp

/**
 * Edge fade: bars stay at a flat 82% for readability. The top tail is
 * only 28dp and starts at the actual header bottom, so it ends just
 * under the logo/title instead of covering the first card. The bottom
 * tail is longer, but uses a smoothstep curve whose slope is zero at
 * both ends; that removes the visible seam where the fade begins and
 * where it meets the flat safe-area fill. No blur.
 */
internal object EdgeFade {
    const val BAR_ALPHA = 0.82f
    val TOP_TAIL = 28.dp
    val BOTTOM_TAIL = 96.dp

    /** Smoothstep easing: zero slope at both ends, so no seam line. */
    fun smooth(fraction: Float): Float {
        val f = fraction.coerceIn(0f, 1f)
        return f * f * (3f - 2f * f)
    }

    /** Top tail alpha: 82% at the header bottom, clear 28dp below. */
    fun topTailAlpha(fraction: Float): Float = BAR_ALPHA * (1f - smooth(fraction))

    /** Bottom tail alpha: clear at the top, 82% at the safe area. */
    fun bottomTailAlpha(fraction: Float): Float = BAR_ALPHA * smooth(fraction)
}
