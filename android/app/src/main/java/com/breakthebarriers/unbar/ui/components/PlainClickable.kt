package com.breakthebarriers.unbar.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.composed

// (1.0.5) Clickable with no grey press box (no ripple). Used on list rows
// (Network test, Per-app routing, Check for update, About links, app list)
// and on copy icons, whose own change (screen opens, tick, colour) is the
// feedback. Same choice as the expand headers in TutorialAccordion.
// (1.0.5-beta13) An interaction source can be passed in so a child
// (chevron, copy icon) can scale on the row's press via pressScale;
// when omitted a fresh one is remembered, as before.
// (1.0.5-beta14) [pressState] is the press state a child scales on:
// when provided, the row observes the raw press with pressObserver
// (never consuming the tap) and mirrors it into the state, so a
// press anywhere on the row scales just the child — the approved
// design. It replaces the interaction-source sharing, which never
// fired on the device (see ScaleOnPress.kt).
fun Modifier.plainClickable(
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource? = null,
    pressState: MutableState<Boolean>? = null,
    role: Role? = Role.Button,
    onClick: () -> Unit
): Modifier = composed {
    val remembered = remember { MutableInteractionSource() }
    this
        .then(if (pressState != null) Modifier.pressObserver(pressState) else Modifier)
        .clickable(
            interactionSource = interactionSource ?: remembered,
            indication = null,
            enabled = enabled,
            role = role,
            onClick = onClick
        )
}
