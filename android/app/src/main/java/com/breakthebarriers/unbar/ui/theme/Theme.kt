package com.breakthebarriers.unbar.ui.theme

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import com.breakthebarriers.unbar.model.AppThemeMode

// 1.0.2 "Cloud" palette: softer, cleaner light and dark themes.
// Logo, icon and website use the same blue and orange.
val UnbarBlue = Color(0xFF1A5BAA)
val UnbarBlueLight = Color(0xFF6E9FDB)
val UnbarOrange = Color(0xFFF7853A)
val UnbarOrangeDark = Color(0xFFF7954A)
// (1.0.5-beta5, H1/H3) Text/icon colours that stay readable on the
// brand fills and surfaces in BOTH themes. White on UnbarOrange is
// only 2.51:1 (light) / 2.25:1 (dark), and the orange error token on
// a light surface is 2.51:1 — both far under the 4.5:1 AA bar for
// text (3:1 for icons), so neither may be used for text:
// - UnbarOnOrange (#1F0C00): dark text/icons ON an orange fill
//   (chips, FAB, buttons, pills): 7.54:1 on #F7853A, 8.42:1 on #F7954A.
// - UnbarErrorText: orange-hued text/icons on a plain surface or
//   on the tinted error banner: #9A3D00 in the light theme (6.90:1
//   on white, 6.10:1 on the banner's #FEEEE3, 6.36:1 on #F2F6FB)
//   and UnbarOrangeDark in the dark theme (8.01:1 on #101722,
//   7.22:1 on #18212E, 5.68:1 on the dark banner tint). The
//   Dec-3 suggestion #C25A10 is only 4.41:1 on white, so it is
//   NOT used. The colorScheme `error` slot itself stays orange:
//   it is only for fills/borders now, never for text.
val UnbarOnOrange = Color(0xFF1F0C00)
val UnbarDarkBg = Color(0xFF101722)
val UnbarDarkSurface = Color(0xFF18212E)
val UnbarDarkSurfaceVariant = Color(0xFF202B3A)
val UnbarLightBg = Color(0xFFF2F6FB)
// Splash background: a slightly lighter shade of the light background.
val UnbarLightSplashBg = Color(0xFFF6F9FD)
val UnbarLightSurface = Color(0xFFFFFFFF)
val UnbarLightSurfaceVariant = Color(0xFFE9F0F8)
// Connected status card and floating menu capsule, per theme.
val UnbarHeroBlueDark = Color(0xFF26548F)
val UnbarCapsuleLight = Color(0xFF173A6B)
val UnbarCapsuleDark = Color(0xFF212C3C)

private val LocalUnbarDark = staticCompositionLocalOf { false }

val UnbarHeroBlue: Color
    @Composable
    @ReadOnlyComposable
    get() = if (LocalUnbarDark.current) UnbarHeroBlueDark else UnbarBlue

// (1.0.5-beta5, H3) Error/warning text colour — see UnbarOnOrange
// above for the numbers. Light theme: dark orange #9A3D00; dark
// theme: the orange error token itself, which is light enough there.
val UnbarErrorText: Color
    @Composable
    @ReadOnlyComposable
    get() = if (LocalUnbarDark.current) UnbarOrangeDark else Color(0xFF9A3D00)

val UnbarCapsuleBlue: Color
    @Composable
    @ReadOnlyComposable
    get() = if (LocalUnbarDark.current) UnbarCapsuleDark else UnbarCapsuleLight

// Brand palette is ONLY blue (logo blue and its shades) and orange
// (logo orange and its shades), in light and dark forms. No other
// colour is used anywhere in the app — in particular the Material 3
// defaults must NOT leak in: the baseline surfaceContainer colours
// are purple/lavender-tinted and showed up pink in the bottom
// navigation bar. Every surface container tone is therefore set
// explicitly to a blue-tinted neutral below.

private val LightColors = lightColorScheme(
    primary = UnbarBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE2ECF9),
    onPrimaryContainer = Color(0xFF0B2E5A),
    secondary = UnbarOrange,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFEEDF),
    onSecondaryContainer = Color(0xFF6E330A),
    background = UnbarLightBg,
    onBackground = Color(0xFF172338),
    surface = UnbarLightSurface,
    onSurface = Color(0xFF172338),
    surfaceVariant = UnbarLightSurfaceVariant,
    onSurfaceVariant = Color(0xFF5B6B82),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFF6F9FD),
    surfaceContainer = Color(0xFFEEF3F9),
    surfaceContainerHigh = Color(0xFFE9F0F8),
    surfaceContainerHighest = Color(0xFFE2EAF4),
    surfaceDim = Color(0xFFDCE5F0),
    surfaceBright = Color(0xFFFFFFFF),
    outline = Color(0xFFDCE5F0),
    // (1.0.5-beta5, H3) Orange stays the `error` slot for fills and
    // borders only — never for text (2.51:1 on white). Error and
    // warning TEXT uses UnbarErrorText instead.
    error = UnbarOrange,
    onError = Color.White
)

private val DarkColors = darkColorScheme(
    primary = UnbarBlueLight,
    // (1.0.5) Dark navy on the light blue: white text on #6E9FDB was
    // too faint on filled buttons.
    onPrimary = Color(0xFF0B1E36),
    primaryContainer = Color(0xFF1E3352),
    onPrimaryContainer = Color.White,
    secondary = UnbarOrangeDark,
    onSecondary = Color(0xFF1F0C00),
    secondaryContainer = Color(0xFF3B2716),
    onSecondaryContainer = Color(0xFFFFD3B2),
    background = UnbarDarkBg,
    onBackground = Color(0xFFE3EAF3),
    surface = UnbarDarkSurface,
    onSurface = Color(0xFFE3EAF3),
    surfaceVariant = UnbarDarkSurfaceVariant,
    onSurfaceVariant = Color(0xFF8FA0B6),
    surfaceContainerLowest = Color(0xFF0C121B),
    surfaceContainerLow = Color(0xFF141C28),
    surfaceContainer = Color(0xFF18212E),
    surfaceContainerHigh = Color(0xFF202B3A),
    surfaceContainerHighest = Color(0xFF283445),
    surfaceDim = Color(0xFF0C121B),
    surfaceBright = Color(0xFF263142),
    outline = Color(0xFF273345),
    error = UnbarOrangeDark,
    onError = Color(0xFF1F0C00)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnbarTheme(
    themeMode: AppThemeMode,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }

    CompositionLocalProvider(LocalUnbarDark provides darkTheme) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            typography = UnbarTypography,
            shapes = UnbarShapes
        ) {
            // (1.0.5) UX rule, app-wide: no touch ripple or grey press box on
            // any button, menu item, row or icon. Material 3 components read
            // LocalRippleConfiguration (null = no ripple); plain clickable()
            // reads LocalIndication. Both must be set inside MaterialTheme,
            // which provides the ripple defaults.
            CompositionLocalProvider(
                LocalRippleConfiguration provides null,
                LocalIndication provides NoIndication,
                content = content
            )
        }
    }
}

// (1.0.2) UX rule, app-wide: text is centred in its line box, so an
// icon beside a label, or a label inside a chip, button or pill, has
// equal space above and below. Same sizes as Material 3's defaults.
private val CenteredLine = LineHeightStyle(
    alignment = LineHeightStyle.Alignment.Center,
    trim = LineHeightStyle.Trim.None
)

private fun TextStyle.centred(): TextStyle = copy(lineHeightStyle = CenteredLine)

private val UnbarTypography: Typography = Typography().let { t ->
    Typography(
        displayLarge = t.displayLarge.centred(),
        displayMedium = t.displayMedium.centred(),
        displaySmall = t.displaySmall.centred(),
        headlineLarge = t.headlineLarge.centred(),
        headlineMedium = t.headlineMedium.centred(),
        headlineSmall = t.headlineSmall.centred(),
        titleLarge = t.titleLarge.centred(),
        titleMedium = t.titleMedium.centred(),
        titleSmall = t.titleSmall.centred(),
        bodyLarge = t.bodyLarge.centred(),
        bodyMedium = t.bodyMedium.centred(),
        bodySmall = t.bodySmall.centred(),
        labelLarge = t.labelLarge.centred(),
        labelMedium = t.labelMedium.centred(),
        labelSmall = t.labelSmall.centred()
    )
}

// (1.0.2) UX rule, app-wide: nested corner radius = outer radius -
// padding. Top-level cards are 24dp with 16dp padding, so panels,
// list boxes, text fields and menus inside them are 8dp. (Capsule
// menu: 16dp capsule, 5dp inset -> 11dp pill; mode switch: 10dp
// track, 2dp inset -> 8dp segment.)
val OuterCardRadius = 24.dp
val InnerPanelRadius = 8.dp
// Connected status card: the VPN/Proxy switch (10dp track) sits 20dp from
// its corner, so the card is 10 + 20 = 30dp (nested-radius rule).
val HeroCardRadius = 30.dp

private val UnbarShapes = Shapes(
    extraSmall = RoundedCornerShape(InnerPanelRadius), // text fields, menus
    small = RoundedCornerShape(InnerPanelRadius),
    // Dialogs: 24dp content inset + 8dp inner fields/boxes = 32dp.
    extraLarge = RoundedCornerShape(32.dp)
)

// (1.0.5) Indication that draws nothing: no ripple, no pressed overlay.
private object NoIndication : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode =
        object : Modifier.Node() {}

    override fun equals(other: Any?): Boolean = other === this
    override fun hashCode(): Int = -1
}
