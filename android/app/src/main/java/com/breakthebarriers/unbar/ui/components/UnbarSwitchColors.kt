package com.breakthebarriers.unbar.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// (1.0.5-beta13) Switch model 2 blue, shared by every Switch in the
// app so the three call sites cannot drift apart again.
// ON: brand-blue track with a white thumb. OFF: neutral grey track
// (#E3E7EA) with a grey border (#C9D2DA) and a white thumb — grey
// by design, so "off" reads as off, not as a disabled control.
private val SwitchOffTrack = Color(0xFFE3E7EA)
private val SwitchOffBorder = Color(0xFFC9D2DA)

@Composable
fun unbarSwitchColors(): SwitchColors {
    val blue = MaterialTheme.colorScheme.primary
    return SwitchDefaults.colors(
        checkedTrackColor = blue,
        checkedThumbColor = Color.White,
        checkedBorderColor = blue,
        uncheckedTrackColor = SwitchOffTrack,
        uncheckedThumbColor = Color.White,
        uncheckedBorderColor = SwitchOffBorder
    )
}
