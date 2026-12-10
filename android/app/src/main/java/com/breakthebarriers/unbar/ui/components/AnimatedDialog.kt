package com.breakthebarriers.unbar.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Animated dialog wrapper (A4, 1.0.15): dialogs scale in (0.95) +
 * fade in (150ms) on enter and scale out + fade out (120ms) on
 * dismiss, instead of popping in/out instantly. The [dismiss]
 * lambda plays the exit animation first and only then calls the
 * parent's [onDismiss], so the exit is actually seen. Pass it to
 * the dialog's onDismissRequest and to its dismiss/confirm buttons
 * (after they have done their action).
 *
 * (1.0.5-beta48) Once-per-open guard: the dialog stays on screen for
 * the 120ms exit, and a second tap in that window used to run the
 * confirm action again. Every close now goes through one flag, so
 * [onDismiss] runs once per open, and [AnimatedDialogScope.confirm]
 * runs its action only if the dialog has not started closing. Use
 * [AnimatedDialogScope.isClosing] to gate an action that a form runs
 * itself before calling dismiss. Timing and visuals are unchanged.
 */
class AnimatedDialogScope internal constructor(
    private val closed: BooleanArray,
    private val dismissAction: () -> Unit
) {
    /** (1.0.5-beta48) True once this open has started closing. */
    val isClosing: Boolean get() = closed[0]

    /**
     * (1.0.5-beta48) Runs [action] and closes the dialog, at most once
     * per open; later taps during the exit animation do nothing.
     */
    fun confirm(action: () -> Unit) {
        if (closed[0]) return
        dismissAction()
        action()
    }
}

@Composable
fun AnimatedDialog(
    onDismiss: () -> Unit,
    content: @Composable AnimatedDialogScope.(dismiss: () -> Unit) -> Unit
) {
    var visible by remember { mutableStateOf(false) }
    // (1.0.5-beta48) plain (non-snapshot) flag so a second click in
    // the same frame already sees it set.
    val closed = remember { BooleanArray(1) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { if (!closed[0]) visible = true }
    fun dismiss() {
        if (closed[0]) return
        closed[0] = true
        visible = false
        scope.launch {
            delay(120)
            onDismiss()
        }
    }
    // Rebuilt each composition so it always calls the current onDismiss.
    val dialogScope = AnimatedDialogScope(closed) { dismiss() }
    AnimatedVisibility(
        visible = visible,
        enter = scaleIn(initialScale = 0.95f, animationSpec = tween(150)) + fadeIn(animationSpec = tween(150)),
        exit = scaleOut(targetScale = 0.95f, animationSpec = tween(120)) + fadeOut(animationSpec = tween(120))
    ) {
        dialogScope.content(::dismiss)
    }
}
