package com.breakthebarriers.unbar.ui

import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp

/**
 * Height of the translucent top bar that floats over the
 * top-level screens (Home, Servers, Settings, About). The screens scroll
 * behind the bar, like Telegram, so each one starts its scroll content
 * this far down. 0 on screens with no floating top bar.
 */
val LocalTopBarInset = compositionLocalOf { 0.dp }

/**
 * Lets the top-level screen tell UnbarApp whether its content can scroll
 * at all. The top/bottom capsules fade while scrolling only when it can;
 * on a screen whose content fits (no scroll) they stay opaque.
 */
class CapsuleScrollProbe {
    var probe: (() -> Boolean)? = null
    fun canScroll(): Boolean = probe?.invoke() ?: true
}

val LocalCapsuleScrollProbe = staticCompositionLocalOf { CapsuleScrollProbe() }

/** Call once in a top-level screen with its main scroll state. */
@Composable
fun ReportCapsuleScroll(state: ScrollableState) {
    val holder = LocalCapsuleScrollProbe.current
    DisposableEffect(holder, state) {
        val mine: () -> Boolean = { state.canScrollForward || state.canScrollBackward }
        holder.probe = mine
        onDispose { if (holder.probe === mine) holder.probe = null }
    }
}
