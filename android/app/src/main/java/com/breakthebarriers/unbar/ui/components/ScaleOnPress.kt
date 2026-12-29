package com.breakthebarriers.unbar.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role

// Press feedback is scale-only: the pressed element
// shrinks to 0.95 and springs back. No ripple, no colour change —
// the grey press box was removed in an older build (PlainClickable) and this
// keeps that choice while giving the press a feel again.
// The feedback NO LONGER observes the
// InteractionSource. On the device the scale never fired anywhere
// although every tap works: a tap firing proves Press IS emitted to
// the source (a click requires it), the spring reaches 0.95 in
// ~30-40ms and the graphicsLayer pattern is canonical — yet
// collectIsPressedAsState never yielded pressed=true. The break is
// in the InteractionSource -> State observation, so the feedback now
// observes the raw pointer events instead (see pressObserver). The
// stiff spring is kept: it is what makes a quick tap visible.

// One spring for every press in the app (Hamed 2026-12-28):
// chips, switches and buttons shrink to 0.95, chevrons and
// icon-only controls to 0.85, texts never scale. Every
// pressScale/scaleOnPress shares this exact spec so the feel is
// identical everywhere.
internal val PressSpringSpec = spring<Float>(
    stiffness = Spring.StiffnessHigh,
    dampingRatio = 0.8f
)

// Observes the raw press state of this element and mirrors it into
// [pressed]. It NEVER consumes a pointer event, so a clickable or
// toggleable on the same element (or on a parent) still owns the tap:
// the observer reads the Initial pass, which is dispatched before
// any node can consume the event. Multi-touch safe: it counts
// concurrent downs and only clears when every pointer is up.
internal fun Modifier.pressObserver(pressed: MutableState<Boolean>): Modifier =
    pointerInput(Unit) {
        awaitPointerEventScope {
            var downCount = 0
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                for (change in event.changes) {
                    if (change.changedToDown()) downCount++
 // Up-or-canceled, in this Compose version (UI 1.7):
 // neither changedToUpOrCanceled() nor isCanceled
 // exists here — verified against the UI 1.7
 // sources. changedToUpIgnoreConsumed() is
 // previousPressed && !pressed, which covers both
 // a lift and a cancel, and the consumed check is
 // irrelevant for an observer that never consumes.
                    else if (change.changedToUpIgnoreConsumed()) downCount--
                }
                if (downCount < 0) downCount = 0
                pressed.value = downCount > 0
            }
        }
    }

// Scale-only press feedback with its own tap
// handling: the element shrinks while pressed and springs back.
// The press is observed with pressObserver (raw pointer events),
// not with the InteractionSource — see the note at the top.
fun Modifier.scaleOnPress(
    enabled: Boolean = true,
    pressedScale: Float = 0.95f,
    role: Role? = Role.Button,
    onClick: () -> Unit
): Modifier = composed {
    val pressed = remember { mutableStateOf(false) }
 // The clickable needs an interaction source whenever indication
 // is passed explicitly (this Compose version has no no-source
 // clickable overload with indication). The source is only for
 // the ripple contract — the scale itself is observed with
 // pressObserver, and the theme already provides NoIndication.
    val interactionSource = remember { MutableInteractionSource() }
    val scale by animateFloatAsState(
        targetValue = if (pressed.value && enabled) pressedScale else 1f,
        animationSpec = PressSpringSpec,
        label = "pressScale"
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .pressObserver(pressed)
        .clickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            role = role,
            onClick = onClick
        )
}

// Scale-only observer for an element whose tap is
// owned elsewhere (an M3 Button/IconButton, a switch, a filter
// chip): the element scales while IT is pressed. The press is
// observed with pressObserver on this element; the passed
// [interactionSource] is still observed as a fallback (a press the
// source reports also scales), so the parameter stays meaningful.
// A disabled element never scales: pass its enabled state.
fun Modifier.pressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.95f,
    enabled: Boolean = true
): Modifier = composed {
    val pressedPointer = remember { mutableStateOf(false) }
    val pressedSource by interactionSource.collectIsPressedAsState()
    val pressed = pressedPointer.value || pressedSource
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) pressedScale else 1f,
        animationSpec = PressSpringSpec,
        label = "pressScale"
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .pressObserver(pressedPointer)
}

// Scale-only observer for a CHILD of a clickable row
// (a chevron, a copy icon): the child scales while the ROW is
// pressed. A pointerInput on the child would only fire when the tap
// lands exactly on the child, so the row owns the observation
// instead — the row applies pressObserver to [pressState] (via
// plainClickable's pressState parameter) and the child reads the
// same state here. A disabled row never scales its child: pass its
// enabled state.
fun Modifier.pressScale(
    pressState: MutableState<Boolean>,
    pressedScale: Float = 0.95f,
    enabled: Boolean = true
): Modifier = composed {
    val scale by animateFloatAsState(
        targetValue = if (pressState.value && enabled) pressedScale else 1f,
        animationSpec = PressSpringSpec,
        label = "pressScale"
    )
    graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
