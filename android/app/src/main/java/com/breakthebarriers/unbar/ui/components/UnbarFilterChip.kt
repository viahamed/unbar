package com.breakthebarriers.unbar.ui.components

import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.breakthebarriers.unbar.ui.theme.UnbarOnOrange
import com.breakthebarriers.unbar.ui.theme.UnbarOrange

/**
 * A FilterChip whose selected state uses the bold brand orange
 * (UnbarOrange) with dark text, matching the Connect button —
 * instead of the pale secondaryContainer tint the Material default
 * uses. The unselected state is left at the Material default
 * (transparent with an outline).
 *
 * (1.0.5-beta5, H1/H2) The selected label colour is derived from
 * the fill, never hardcoded white: white on orange is only 2.51:1
 * and white on the dark theme's light blue only 2.75:1. An orange
 * fill gets UnbarOnOrange (#1F0C00: 7.54:1 on #F7853A); any other
 * fill (e.g. the theme primary on the Servers screen) gets
 * colorScheme.onPrimary (white on #1A5BAA = 6.73:1 light, dark navy
 * #0B1E36 on #6E9FDB = 6.10:1 dark). Pass [selectedLabelColor]
 * explicitly to override.
 *
 * Used for every option pill in the app (connection mode, MTU,
 * resolvers, language, theme, per-app routing) so the selected
 * option reads as bold orange everywhere, in both themes.
 */
@Composable
fun UnbarFilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    // (1.0.5) The Servers-screen toggle chips fill blue when on.
    selectedColor: Color = UnbarOrange,
    selectedLabelColor: Color? = null
) {
    val labelColor = selectedLabelColor ?: if (selectedColor == UnbarOrange) {
        UnbarOnOrange
    } else {
        MaterialTheme.colorScheme.onPrimary
    }
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = label,
        modifier = modifier,
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = selectedColor,
            selectedLabelColor = labelColor
        )
    )
}
