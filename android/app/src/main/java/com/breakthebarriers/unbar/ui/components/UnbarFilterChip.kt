package com.breakthebarriers.unbar.ui.components

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.breakthebarriers.unbar.ui.theme.UnbarOrange
import com.breakthebarriers.unbar.ui.theme.UnbarOnOrange

/**
 * A FilterChip whose selected state uses the bold brand orange
 * (UnbarOrange) with white text, matching the Connect button —
 * instead of the pale secondaryContainer tint the Material default
 * uses. The unselected state is left at the Material default
 * (transparent with an outline).
 *
 * Used for every option pill in the app (connection mode, MTU,
 * resolvers, language, theme, per-app routing) so the selected
 * option reads as bold orange everywhere, in both themes.
 */
@Composable
fun UnbarFilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    enabled: Boolean = true,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    // (1.0.5) The Servers-screen toggle chips fill blue when on.
    selectedColor: Color = UnbarOrange,
    selectedLabelColor: Color = UnbarOnOrange,
    // (1.0.5-beta13) Passed through so a call site can share the
    // press state with Modifier.pressScale on the chip.
    interactionSource: MutableInteractionSource? = null
) {
    // (1.0.5-beta13) Fallback source so every chip scales on press
    // even when the call site passes none — e.g. chips inside
    // forEach loops, where a per-item source would mean
    // restructuring the loop. The remember is unconditional (never
    // inside a conditional branch) and the source is picked
    // afterwards. Call sites that pass their own source already
    // apply pressScale themselves, so the component only scales
    // when it created the source; otherwise the chip would
    // double-scale to 0.9025.
    val fallbackSource = remember { MutableInteractionSource() }
    val source = interactionSource ?: fallbackSource
    FilterChip(
        selected = selected,
        onClick = onClick,
        enabled = enabled,
        label = label,
        modifier = if (interactionSource == null) {
            modifier.pressScale(source, 0.95f, enabled = enabled)
        } else {
            modifier
        },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = selectedColor,
            selectedLabelColor = selectedLabelColor,
            disabledSelectedContainerColor = selectedColor.copy(alpha = 0.38f)
        ),
        interactionSource = source
    )
}
