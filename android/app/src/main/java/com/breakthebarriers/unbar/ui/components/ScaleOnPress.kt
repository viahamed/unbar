package com.breakthebarriers.unbar.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer

// (1.0.5-beta13) Press feedback is scale-only: the pressed element
// shrinks to 0.95 and springs back. No ripple, no colour change —
// the grey press box was removed in beta2 (PlainClickable) and this
// keeps that choice while giving the press a feel again. One shared
// interaction source drives both the scale and the click, so the
// feedback and the action can never disagree.
// The spring is deliberately STIFF (StiffnessHigh): the earlier
// medium-low bouncy spring needed ~150ms to reach the target, so a
// normal 50-100ms tap only shrank the element ~2-4% — invisible,
// which is why the feedback "did not work in most places". The stiff
// spring reaches 0.95 in ~30-40ms, so even a quick tap visibly
// shrinks; the near-critical damping keeps the return clean.
fun Modifier.scaleOnPress(
    enabled: Boolean = true,
    pressedScale: Float = 0.95f,
    onClick: () -> Unit
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(
            stiffness = Spring.StiffnessHigh,
            dampingRatio = 0.8f
        ),
        label = "pressScale"
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            onClick = onClick
        )
}

// (1.0.5-beta13) Scale-only observer: watches an interaction source
// owned by the clickable/button itself and scales the element while
// it is pressed. No click handling here — for M3 Button/IconButton/
// Switch and for rows whose clickable lives elsewhere, so the press
// state is never duplicated and the feedback can target one child
// (a chevron, a switch) while the row owns the tap.
fun Modifier.pressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.95f
): Modifier = composed {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        // Stiff spring, same reason as scaleOnPress above: a lazy
        // bouncy spring is invisible on a quick tap.
        animationSpec = spring(
            stiffness = Spring.StiffnessHigh,
            dampingRatio = 0.8f
        ),
        label = "pressScale"
    )
    graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
