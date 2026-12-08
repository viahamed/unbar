package com.breakthebarriers.unbar.ui

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * (1.0.5-beta51) Height of the translucent top bar that floats over the
 * top-level screens (Home, Servers, Settings, About). The screens scroll
 * behind the bar, like Telegram, so each one starts its scroll content
 * this far down. 0 on screens with no floating top bar.
 */
val LocalTopBarInset = compositionLocalOf { 0.dp }
