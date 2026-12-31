package com.breakthebarriers.unbar.ui.screens

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import com.breakthebarriers.unbar.R
import com.breakthebarriers.unbar.ui.components.CompactOutlinedButton
import com.breakthebarriers.unbar.ui.components.UnbarAlertDialog
import com.breakthebarriers.unbar.ui.components.UnbarFilterChip
import com.breakthebarriers.unbar.ui.components.WarningBox
import com.breakthebarriers.unbar.ui.components.neutralTextButtonColors
import com.breakthebarriers.unbar.ui.components.plainClickable
import com.breakthebarriers.unbar.ui.components.pressScale
import com.breakthebarriers.unbar.ui.theme.UnbarPalette

// Colors, under Theme in
// Appearance: Unbar (the default blue and orange) or Custom, where the
// user picks the main and the accent colour freely (no suggested
// colours). One pick serves both themes; text on filled controls turns
// white or dark by itself; the widget follows automatically.
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ColorsSubsection() {
    val context = LocalContext.current
    val custom = UnbarPalette.custom
    var editing by remember { mutableStateOf<Int?>(null) } // 0 main, 1 accent

    Text(
        stringResource(R.string.colors_label),
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.SemiBold
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        UnbarFilterChip(
            selected = !custom,
            onClick = { UnbarPalette.set(context, false) },
            label = { Text(stringResource(R.string.colors_unbar), maxLines = 1, softWrap = false) },
 // The default: blue, like System.
            selectedColor = MaterialTheme.colorScheme.primary,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimary
        )
        UnbarFilterChip(
            selected = custom,
            onClick = { UnbarPalette.set(context, true) },
            label = { Text(stringResource(R.string.colors_custom), maxLines = 1, softWrap = false) }
        )
    }
    if (custom) {
        ColorRow(
            label = stringResource(R.string.colors_main),
            color = MaterialTheme.colorScheme.primary,
            onClick = { editing = 0 }
        )
        ColorRow(
            label = stringResource(R.string.colors_accent),
            color = MaterialTheme.colorScheme.secondary,
            onClick = { editing = 1 }
        )
        val card = MaterialTheme.colorScheme.surface
        val low = UnbarPalette.contrast(MaterialTheme.colorScheme.primary, card) < 3f ||
            UnbarPalette.contrast(MaterialTheme.colorScheme.secondary, card) < 3f
        if (low) {
            WarningBox(text = stringResource(R.string.colors_low_contrast))
        }
        CompactOutlinedButton(
            text = stringResource(R.string.colors_reset),
            onClick = { UnbarPalette.reset(context) },
            contentColor = MaterialTheme.colorScheme.primary
        )
    }

    editing?.let { which ->
        ColorPickerDialog(
            title = stringResource(if (which == 0) R.string.colors_main else R.string.colors_accent),
            initial = if (which == 0) UnbarPalette.pickedMain else UnbarPalette.pickedAccent,
            onDismiss = { editing = null },
            onPick = { c ->
                if (which == 0) UnbarPalette.set(context, true, main = c)
                else UnbarPalette.set(context, true, accent = c)
                editing = null
            }
        )
    }
}

@Composable
private fun ColorRow(label: String, color: Color, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        val swatchPress = remember { mutableStateOf(false) }
        Box(
            modifier = Modifier
                .size(32.dp)
                .pressScale(swatchPress, 0.85f)
                .background(color, CircleShape)
                .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                // The swatch button is named after its row ("Main").
                .semantics { contentDescription = label }
                .plainClickable(pressState = swatchPress, onClick = onClick)
        )
    }
}

// A free picker: hue, saturation and lightness sliders with a preview.
@Composable
private fun ColorPickerDialog(
    title: String,
    initial: Color,
    onDismiss: () -> Unit,
    onPick: (Color) -> Unit
) {
    val start = remember(initial) {
        FloatArray(3).also { ColorUtils.colorToHSL(initial.toArgb(), it) }
    }
    var h by remember { mutableFloatStateOf(start[0]) }
    var s by remember { mutableFloatStateOf(start[1]) }
    var l by remember { mutableFloatStateOf(start[2]) }
    val current = Color(ColorUtils.HSLToColor(floatArrayOf(h, s, l)))

    UnbarAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .background(current, CircleShape)
                            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                    )
                    Spacer(Modifier.width(12.dp))
                    Box(
                        modifier = Modifier
                            .size(width = 96.dp, height = 32.dp)
                            .background(current, MaterialTheme.shapes.small),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Unbar", color = UnbarPalette.readableOn(current), style = MaterialTheme.typography.labelLarge)
                    }
                }
                SliderRow(stringResource(R.string.color_hue), h, 0f..360f, current) { h = it }
                SliderRow(stringResource(R.string.color_saturation), s, 0f..1f, current) { s = it }
                SliderRow(stringResource(R.string.color_lightness), l, 0f..1f, current) { l = it }
            }
        },
        confirmButton = {
            TextButton(onClick = { onPick(current) }) { Text(stringResource(R.string.colors_apply)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, colors = neutralTextButtonColors()) { Text(stringResource(R.string.cancel)) }
        }
    )
}

@Composable
private fun SliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    tint: Color,
    onChange: (Float) -> Unit
) {
    Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Slider(
        value = value.coerceIn(range.start, range.endInclusive),
        onValueChange = onChange,
        valueRange = range,
        // The label above is a separate node; name the slider itself.
        modifier = Modifier.semantics { contentDescription = label },
        colors = SliderDefaults.colors(thumbColor = tint, activeTrackColor = tint)
    )
}
