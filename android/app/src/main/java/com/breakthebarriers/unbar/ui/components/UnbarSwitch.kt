package com.breakthebarriers.unbar.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.breakthebarriers.unbar.R
import com.breakthebarriers.unbar.ui.theme.UnbarSwitchOffBorderDark
import com.breakthebarriers.unbar.ui.theme.UnbarSwitchOffBorderLight
import com.breakthebarriers.unbar.ui.theme.UnbarSwitchOffTrackDark
import com.breakthebarriers.unbar.ui.theme.UnbarSwitchOffTrackLight
import com.breakthebarriers.unbar.ui.theme.UnbarSwitchOffBorderHc
import com.breakthebarriers.unbar.ui.theme.UnbarSwitchOffTrackHc
import com.breakthebarriers.unbar.ui.theme.hcAlpha
import com.breakthebarriers.unbar.ui.theme.isHighContrast

// Switch model 2 blue as a custom composable, shared
// by every switch in the app. The M3 Switch shrinks its thumb when
// unchecked (16dp vs 24dp checked) — that is Material default
// behaviour, and it is exactly the "white circle gets small when
// off" bug viahamed reported. This switch is drawn by hand to match
// the approved model-2 preview exactly:
// - 46x28 track; ON = brand-blue track, OFF = neutral grey track
// (#E3E7EA) with a grey border (#C9D2DA), grey by design.
// - a FIXED 21dp white thumb in both states, sliding on a spring
// (~200ms, like the preview); no size change, ever.
// The API mirrors M3 Switch (checked / onCheckedChange / enabled /
// interactionSource) so call sites only swap the component. The
// interaction source is the caller's when given, so the existing
// pressScale(0.95) wiring on the call sites keeps working; toggleable
// (Role.Switch) emits the press to it and gives the switch proper
// accessibility semantics.
// Off-state neutrals live in the theme palette (Theme.kt), never
// tinted by custom colours. Dark theme uses the dark greys: the light
// greys made an OFF switch look white on the dark surface.

@Composable
fun UnbarSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource? = null,
 // False when an ancestor row owns the toggle (SwitchRow): the
 // switch is then purely visual and adds no second semantics node.
    interactive: Boolean = true,
    accent: Boolean = false
) {
    val fallbackSource = remember { MutableInteractionSource() }
    val source = interactionSource ?: fallbackSource
 // ON track: always the theme's MAIN colour (colorScheme.primary,
 // the user's custom main when set). On/selected states are a main
 // role everywhere; no per-switch accent override.
    val blue = if (accent) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
 // Spoken state ("On"/"Off") for TalkBack, in the app language. The
 // label is the caller's (contentDescription on [modifier] or the
 // owning row); the switch never repeats a title of its own.
    val stateText = stringResource(if (checked) R.string.switch_state_on else R.string.switch_state_off)
 // Animate the on/off progress, not the colours: a
 // light/dark switch changes primary, and an animated colour lagged
 // 200 ms behind the rest of the screen.
    val onFraction by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = tween(200),
        label = "switchTrack"
    )
 // In-app theme (not the system one): read it off the surface colour.
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
 // High contrast: grey off track + black border (>= 3:1 against the
 // white card and the white thumb). Other themes unchanged.
    val hc = isHighContrast()
    val offTrack = when {
        hc -> UnbarSwitchOffTrackHc
        dark -> UnbarSwitchOffTrackDark
        else -> UnbarSwitchOffTrackLight
    }
    val offBorder = when {
        hc -> UnbarSwitchOffBorderHc
        dark -> UnbarSwitchOffBorderDark
        else -> UnbarSwitchOffBorderLight
    }
    val effectiveEnabled = enabled && (onCheckedChange != null || !interactive)
    val trackColor = lerp(offTrack, blue, onFraction)
    val borderColor = lerp(offBorder, blue, onFraction)
 // Thumb inset is 2dp on both sides: off at x=2dp, on at
 // 46-2-21=23dp. Same spring length as the preview (~200ms).
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val thumbX by animateDpAsState(
 // ON sits at the end side, like platform switches: right in
 // LTR, left in RTL.
        targetValue = if (checked != isRtl) 23.dp else 2.dp,
        animationSpec = spring(
            stiffness = Spring.StiffnessMedium,
            dampingRatio = Spring.DampingRatioNoBouncy
        ),
        label = "switchThumb"
    )
 // The visible track stays exactly 46x28dp; the outer box is the
 // 48dp touch target, so the approved drawing does not grow.
    Box(
        modifier = modifier
            .size(48.dp)
            .then(
                if (interactive) {
                    Modifier
                        .toggleable(
                            value = checked,
                            onValueChange = { onCheckedChange?.invoke(it) },
                            enabled = effectiveEnabled,
                            role = Role.Switch,
                            interactionSource = source,
                            indication = null
                        )
                        .semantics { stateDescription = stateText }
                } else {
                    Modifier
                }
            )
            .alpha(if (effectiveEnabled) 1f else hcAlpha(0.45f)),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(width = 46.dp, height = 28.dp)
                .background(trackColor, CircleShape)
                .border(1.5.dp, borderColor, CircleShape),
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .offset(x = thumbX)
                    .size(21.dp)
                    .shadow(2.dp, CircleShape)
 // Thumb is ALWAYS white, on and off, in every
 // theme and custom colour (user, ):
 // the white/black readableOn split is for text
 // on filled surfaces, never for the switch thumb.
                    .background(Color.White, CircleShape)
            )
        }
    }
}
