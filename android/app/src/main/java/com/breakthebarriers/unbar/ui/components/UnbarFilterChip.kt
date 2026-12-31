package com.breakthebarriers.unbar.ui.components

import androidx.compose.material3.MaterialTheme
import com.breakthebarriers.unbar.ui.theme.onFill
import com.breakthebarriers.unbar.ui.theme.hcAlpha
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

/**
 * A FilterChip whose selected state uses the bold ACCENT colour
 * (colorScheme.secondary, custom accent included) with white/black
 * text by the 0.179 split —
 * instead of the pale secondaryContainer tint the Material default
 * uses. The unselected state is left at the Material default
 * (transparent with an outline).
 *
 * Used for every option pill in the app (connection mode, MTU,
 * resolvers, language, theme, per-app routing) so the selected
 * option reads as the bold accent everywhere, in both themes.
 * Auto/System/default choices pass the main colour explicitly.
 */
@Composable
fun UnbarFilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    enabled: Boolean = true,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
 // The Servers-screen toggle chips fill blue when on.
    selectedColor: Color = MaterialTheme.colorScheme.secondary,
    selectedLabelColor: Color = onFill(selectedColor),
 // Passed through so a call site can share the
 // press state with Modifier.pressScale on the chip.
    interactionSource: MutableInteractionSource? = null
) {
 // Fallback source so every chip scales on press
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
            disabledSelectedContainerColor = selectedColor.copy(alpha = hcAlpha(0.38f))
        ),
        interactionSource = source
    )
}
