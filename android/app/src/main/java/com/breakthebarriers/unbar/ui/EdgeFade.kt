package com.breakthebarriers.unbar.ui

import androidx.compose.ui.unit.dp

/**
 * Edge fade Model 3 (approved): the bar itself is a flat 82% of the
 * bar colour, then a 96dp tail fades from 82% to clear. No blur.
 * Used at the top (below the top bar) and bottom (above the
 * navigation-bar area, below the capsule) in light and dark.
 */
internal object EdgeFade {
    const val BAR_ALPHA = 0.82f
    val TAIL = 96.dp

    /** Alpha at [fraction] through the tail (0 at the bar, 1 at the end). */
    fun tailAlpha(fraction: Float): Float =
        BAR_ALPHA * (1f - fraction.coerceIn(0f, 1f))
}
