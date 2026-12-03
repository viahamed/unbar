package com.breakthebarriers.unbar.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed

// (1.0.5) Clickable with no grey press box (no ripple). Used on list rows
// (Network test, Per-app routing, Check for update, About links, app list)
// and on copy icons, whose own change (screen opens, tick, colour) is the
// feedback. Same choice as the expand headers in TutorialAccordion.
fun Modifier.plainClickable(
    enabled: Boolean = true,
    onClick: () -> Unit
): Modifier = composed {
    clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null,
        enabled = enabled,
        onClick = onClick
    )
}
