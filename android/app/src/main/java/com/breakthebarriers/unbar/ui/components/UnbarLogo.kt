package com.breakthebarriers.unbar.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.breakthebarriers.unbar.R

/**
 * The approved Unbar wordmark lockup, as the approved PNGs — never
 * redrawn in code. The old version drew a fake logo (blue square +
 * horizontal stripes + plain "Un"/"bar" text), which did not match
 * the approved wordmark at all.
 *
 * - Full lockup (wordmark + "by Break The Barriers" tagline) when
 * showTagline is true (Splash, About).
 * - Wordmark only when showTagline is false (top-app-bar header).
 * - Light PNG on light theme, dark PNG on dark theme.
 * iconSize is the logo height; the width follows the PNG aspect.
 *
 * [themed] (the Home header logo): the two layers follow the theme —
 * main (light blue in the dark theme) + accent — and custom colours.
 * Without it (About, Splash) the logo stays the brand blue/orange
 * even with custom colours: the one brand exception.
 */
@Composable
fun UnbarLogo(
    modifier: Modifier = Modifier,
    isDark: Boolean = false,
    showTagline: Boolean = true,
    iconSize: Dp = 44.dp,
    compact: Boolean = false,
    themed: Boolean = false
) {
    val resId = when {
        showTagline && isDark -> R.drawable.unbar_logo_dark
        showTagline && !isDark -> R.drawable.unbar_logo_light
        !showTagline && isDark -> R.drawable.unbar_wordmark_dark
        else -> R.drawable.unbar_wordmark_light
    }
 // Full lockup 853.15x367.58 (aspect 2.32, an older build larger tagline); wordmark 1730x481 (aspect 3.60).
    val aspect = if (showTagline) 2.32f else 3.60f
    if (themed) {
        Icon(
            imageVector = brandVectorResource(resId, themedMain = true),
            contentDescription = stringResource(R.string.app_name),
            tint = Color.Unspecified,
            modifier = modifier
                .height(iconSize)
                .aspectRatio(aspect)
        )
    } else {
        Image(
            painter = painterResource(resId),
            contentDescription = stringResource(R.string.app_name),
            modifier = modifier
                .height(iconSize)
                .aspectRatio(aspect),
            contentScale = ContentScale.Fit
        )
    }
}
