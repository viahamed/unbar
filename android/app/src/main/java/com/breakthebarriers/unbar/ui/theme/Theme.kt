package com.breakthebarriers.unbar.ui.theme

import android.content.Context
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.border
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.breakthebarriers.unbar.R
import com.breakthebarriers.unbar.model.AppThemeMode
import com.breakthebarriers.unbar.widget.UnbarWidgetUpdater

// an older build "Cloud" palette: softer, cleaner light and dark themes.
// Logo, icon and website use the same blue and orange.
// Custom colours: the two colour roles (main =
// blue, accent = orange) can be replaced by the user's own pair in
// Settings > Appearance > Colors. These names stay the app-wide way to
// read them; they are getters over UnbarPalette's snapshot state, so a
// change recolours every screen (and the widget on its next update).
val UnbarBlue: Color get() = UnbarPalette.mainLight
val UnbarBlueLight: Color get() = UnbarPalette.mainDark
val UnbarOrange: Color get() = UnbarPalette.accentLight
/** Text and icons on a filled accent (black on the default orange:
 * its luminance ~0.37 is past the white/black split). */
val UnbarOnOrange: Color get() = UnbarPalette.onAccentLight

/** Text or icon colour on any filled colour — default or custom,
 * main or accent: white or black only, by the exact contrast-optimal
 * luminance split (see UnbarPalette.readableOn). Never navy/brown. */
fun onFill(bg: Color): Color = UnbarPalette.readableOn(bg)

/** A role colour ([fg]: main, accent, error) used as TEXT or a thin
 * icon on [bg]: kept as it is when it already reaches [minContrast]
 * (WCAG AA 4.5:1 by default), otherwise moved step by step toward
 * black or white (whichever reads on [bg]) until it does. The hue
 * stays recognisable; a very light custom pick on white, or a very
 * dark one on the dark surface, no longer turns into unreadable text. */
fun legibleOn(fg: Color, bg: Color, minContrast: Float = 4.5f): Color =
    UnbarPalette.legibleOn(fg, bg, minContrast)

/** A brand role colour (main or accent) used as TEXT or an icon on
 * [bg]. Owner rule: with the default palette the app's colours are
 * ONLY the exact logo blue and logo orange, so the role is returned
 * untouched (never shifted to another shade). Only a custom palette,
 * the user's own choice, is moved toward black/white by [legibleOn]
 * when it would be unreadable. */
fun brandText(fg: Color, bg: Color): Color = when {
    // High contrast: text never below 7:1 (WCAG AAA). The logo blue
    // is 6.7:1 on white, so blue text turns pure black there; the
    // palette stays logo blue/orange + neutrals only.
    UnbarPalette.highContrast -> hcTextColor(fg, bg)
    UnbarPalette.custom -> legibleOn(fg, bg)
    else -> fg
}

/** High contrast only: [fg] as it is when it reaches 7:1 on [bg],
 * else pure black or white (whichever reads on [bg]). */
fun hcTextColor(fg: Color, bg: Color): Color =
    if (UnbarPalette.contrast(fg, bg) >= 7f) fg else UnbarPalette.readableOn(bg)

/** True inside UnbarTheme while the High contrast theme is on. */
val LocalHighContrast = staticCompositionLocalOf { false }

@Composable
@ReadOnlyComposable
fun isHighContrast(): Boolean = LocalHighContrast.current

/** A role colour used as normal-size TEXT on the surface. Unchanged
 * in every theme except High contrast, where anything under 7:1 on
 * white (the logo blue, 6.7:1) becomes pure black. */
@Composable
@ReadOnlyComposable
fun hcText(fg: Color): Color =
    if (LocalHighContrast.current) hcTextColor(fg, Color.White) else fg

/** Alpha for a dimmed/disabled foreground. Unchanged in every theme
 * except High contrast, where it is raised so the dimmed element still
 * reaches 3:1 (black at 0.62 on white is ~6:1). */
@Composable
@ReadOnlyComposable
fun hcAlpha(alpha: Float): Float =
    if (LocalHighContrast.current) maxOf(alpha, 0.62f) else alpha

/** High contrast only: a visible near-black outline on a surface that
 * otherwise has none (cards, capsules, tiles). A border draws inside
 * the bounds, so no layout size changes. No-op in every other theme. */
fun Modifier.hcOutline(highContrast: Boolean, shape: Shape, width: Dp = 1.5.dp): Modifier =
    if (highContrast) this.border(width, Color.Black, shape) else this

object UnbarPalette {
    val DefaultMainLight = Color(0xFF1A5BAA)
    val DefaultMainDark = Color(0xFF6E9FDB)
    val DefaultAccentLight = Color(0xFFF7853A)
    // Logo orange in both themes (was #F7954A in the dark theme).
    val DefaultAccentDark = Color(0xFFF7853A)

    private const val PREFS = "unbar_theme"
    private const val KEY_CUSTOM = "colors_custom"
    private const val KEY_MAIN = "colors_main"
    private const val KEY_ACCENT = "colors_accent"

    var custom by mutableStateOf(false)
        private set
 // High contrast theme active (set by UnbarTheme): custom colours
 // are ignored there and text helpers aim for 7:1.
    @Volatile
    var highContrast: Boolean = false
        internal set
 /** The colours the user picked (kept while Unbar is selected, so
 * choosing Custom again brings them back). */
    var pickedMain by mutableStateOf(DefaultMainLight)
        private set
    var pickedAccent by mutableStateOf(DefaultAccentLight)
        private set

 // The picked colour is used exactly as
 // picked in both themes (it used to be darkened to lightness 0.45 in
 // the light theme and lightened to 0.62 in the dark theme, so very
 // light or very dark picks did not show as chosen). Text on filled
 // controls still picks white or dark by itself, and the low-contrast
 // warning tells the user when a pick is hard to read.
    val mainLight: Color get() = if (custom && !highContrast) pickedMain else DefaultMainLight
    val mainDark: Color get() = if (custom && !highContrast) pickedMain else DefaultMainDark
    val accentLight: Color get() = if (custom && !highContrast) pickedAccent else DefaultAccentLight
    val accentDark: Color get() = if (custom && !highContrast) pickedAccent else DefaultAccentDark
 // On-colours are white/black only, defaults included: main light
 // (L~0.106) -> white; main dark (L~0.332) and the default orange
 // (L~0.37) -> black. Custom picks follow the same rule.
    val onMainLight: Color get() = readableOn(mainLight)
    val onMainDark: Color get() = readableOn(mainDark)
    val onAccentLight: Color get() = readableOn(accentLight)
    val onAccentDark: Color get() = readableOn(accentDark)

    fun load(context: Context) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        custom = p.getBoolean(KEY_CUSTOM, false)
        pickedMain = Color(p.getInt(KEY_MAIN, DefaultMainLight.toArgb()))
        pickedAccent = Color(p.getInt(KEY_ACCENT, DefaultAccentLight.toArgb()))
    }

    fun set(context: Context, custom: Boolean, main: Color = pickedMain, accent: Color = pickedAccent) {
        this.custom = custom
        pickedMain = main.copy(alpha = 1f)
        pickedAccent = accent.copy(alpha = 1f)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_CUSTOM, custom)
            .putInt(KEY_MAIN, pickedMain.toArgb())
            .putInt(KEY_ACCENT, pickedAccent.toArgb())
            .apply()
        UnbarWidgetUpdater.update(context)
    }

 /** Back to Unbar's blue and orange; the picked pair is reset too. */
    fun reset(context: Context) =
        set(context, false, DefaultMainLight, DefaultAccentLight)

 /** White or black on a filled colour, split at the exact
 * contrast-optimal relative luminance L = 0.179: white and black
 * contrast are equal there ((L+0.05)^2 = 1.05*0.05), so darker
 * fills take white text and lighter fills black. No navy, no
 * brown, no brand exception — defaults and custom picks alike. */
    fun readableOn(bg: Color): Color =
        if (bg.luminance() > 0.179f) Color.Black else Color.White

    fun legibleOn(fg: Color, bg: Color, minContrast: Float = 4.5f): Color {
        if (contrast(fg, bg) >= minContrast) return fg
        val target = readableOn(bg)
        var t = 0.1f
        while (t < 1f) {
            val c = lerp(fg, target, t)
            if (contrast(c, bg) >= minContrast) return c
            t += 0.1f
        }
        return target
    }

 /** Contrast of [fg] on [bg] (WCAG ratio, 1 to 21). */
    fun contrast(fg: Color, bg: Color): Float {
        val a = fg.luminance() + 0.05f
        val b = bg.luminance() + 0.05f
        return if (a > b) a / b else b / a
    }
}

// Buttons are rounded rectangles like the tabs and the
// VPN/Proxy switch, never full capsules (user, ).
val UnbarButtonShape = RoundedCornerShape(12.dp)

// Small text chips (About hero chips, Home country chip)
// match the filter chips (Import, Built-in...): 8dp, never capsules.
val UnbarChipShape = RoundedCornerShape(8.dp)

// The opaque top-bar surfaces (logo/title, Support,
// Guide/logs/theme actions) are rounded rectangles, not capsules.
// 16dp: between the 12dp buttons and the 20dp Home tiles.
val UnbarBarShape = RoundedCornerShape(16.dp)

// Home top bars: logo box and actions box share one height.
val TopBarBoxHeight = 48.dp // design A (Hamed 2026-12-31): 52 -> 48, corners stay 16dp like the bottom capsule

// Home stat tiles: 20dp corners (24dp read as capsules on
// 70dp-tall tiles) and a 16dp content inset like the status card.
val StatCardRadius = 20.dp
val UnbarOrangeDark: Color get() = UnbarPalette.accentDark
// Black text on the light blue (#6E9FDB, luminance ~0.33 > 0.179):
// white text on it is too faint (~2.75:1). Same value as the dark
// theme's onPrimary. Prefer onFill()/onPrimary; this names the pair.
val UnbarBlackOnBlueLight = Color.Black
val UnbarDarkBg = Color(0xFF101722)
val UnbarLightOnSurface = Color(0xFF172338)
val UnbarDarkOnSurface = Color(0xFFE3EAF3)
// Neutral greys (switch off state, widget power-off): never tinted
// by custom colours.
val UnbarSwitchOffTrackLight = Color(0xFFE3E7EA)
val UnbarSwitchOffBorderLight = Color(0xFFC9D2DA)
val UnbarSwitchOffTrackDark = Color(0xFF2B3646)
val UnbarSwitchOffBorderDark = Color(0xFF465469)
val UnbarNeutralGrey = Color(0xFF3A4658)
val UnbarDarkSurface = Color(0xFF18212E)
val UnbarDarkSurfaceVariant = Color(0xFF202B3A)
val UnbarLightBg = Color(0xFFF2F6FB)
// Splash background: a slightly lighter shade of the light background.
val UnbarLightSplashBg = Color(0xFFF6F9FD)
val UnbarLightSurface = Color(0xFFFFFFFF)
val UnbarLightSurfaceVariant = Color(0xFFE9F0F8)
// Brand palette is ONLY blue (logo blue and its shades) and orange
// (logo orange and its shades), in light and dark forms. No other
// colour is used anywhere in the app — in particular the Material 3
// defaults must NOT leak in: the baseline surfaceContainer colours
// are purple/lavender-tinted and showed up pink in the bottom
// navigation bar. Every surface container tone is therefore set
// explicitly to a blue-tinted neutral below.

// Built from UnbarPalette, so custom colours apply; with the
// default palette every value is the same as before.
private fun lightColors() = lightColorScheme(
    primary = UnbarBlue,
    onPrimary = UnbarPalette.onMainLight,
    primaryContainer = if (UnbarPalette.custom) lerp(Color.White, UnbarBlue, 0.12f) else Color(0xFFE2ECF9),
    // Logo blue itself on the pale blue container (was navy #0B2E5A,
    // a darkened blue — not a logo colour). #1A5BAA on #E2ECF9 ~5.6:1.
    onPrimaryContainer = if (UnbarPalette.custom) lerp(Color.Black, UnbarBlue, 0.45f) else UnbarBlue,
    secondary = UnbarOrange,
    onSecondary = UnbarPalette.onAccentLight,
    secondaryContainer = if (UnbarPalette.custom) lerp(Color.White, UnbarOrange, 0.12f) else Color(0xFFFFEEDF),
    // Orange text/icons use the accent itself, never a darkened brown.
    onSecondaryContainer = UnbarOrange,
    background = UnbarLightBg,
    onBackground = UnbarLightOnSurface,
    surface = UnbarLightSurface,
    onSurface = UnbarLightOnSurface,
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
    outlineVariant = Color(0xFFC9D6E6),
    tertiary = UnbarOrange,
    onTertiary = UnbarPalette.onAccentLight,
    tertiaryContainer = if (UnbarPalette.custom) lerp(Color.White, UnbarOrange, 0.12f) else Color(0xFFFFEEDF),
    onTertiaryContainer = UnbarOrange,
    inverseSurface = UnbarDarkSurface,
    inverseOnSurface = UnbarDarkOnSurface,
    inversePrimary = UnbarPalette.mainDark,
    scrim = Color.Black,
    surfaceTint = UnbarBlue,
 // Error IS the accent (default or custom), used exactly as it is
 // (no darkening toward brown); errors always pair it with an icon.
    error = UnbarOrange,
    onError = UnbarPalette.readableOn(UnbarOrange),
    errorContainer = lerp(UnbarLightSurface, UnbarOrange, 0.16f),
    onErrorContainer = UnbarOrange
)

private fun darkColors() = darkColorScheme(
    primary = UnbarBlueLight,
 // Black on the light blue: white text on #6E9FDB was too faint
 // on filled buttons (luminance ~0.33, past the 0.179 split).
    onPrimary = UnbarPalette.onMainDark,
    primaryContainer = if (UnbarPalette.custom) lerp(UnbarDarkSurface, UnbarBlueLight, 0.25f) else Color(0xFF1E3352),
    onPrimaryContainer = if (UnbarPalette.custom) legibleOn(Color.White, lerp(UnbarDarkSurface, UnbarBlueLight, 0.25f)) else Color.White,
    secondary = UnbarOrangeDark,
    onSecondary = UnbarPalette.onAccentDark,
    secondaryContainer = if (UnbarPalette.custom) lerp(UnbarDarkSurface, UnbarOrangeDark, 0.25f) else Color(0xFF3B2716),
    onSecondaryContainer = UnbarOrangeDark,
    background = UnbarDarkBg,
    onBackground = UnbarDarkOnSurface,
    surface = UnbarDarkSurface,
    onSurface = UnbarDarkOnSurface,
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
    outlineVariant = Color(0xFF35455C),
    tertiary = UnbarOrangeDark,
    onTertiary = UnbarPalette.onAccentDark,
    tertiaryContainer = if (UnbarPalette.custom) lerp(UnbarDarkSurface, UnbarOrangeDark, 0.25f) else Color(0xFF3B2716),
    onTertiaryContainer = UnbarOrangeDark,
    inverseSurface = UnbarLightSurface,
    inverseOnSurface = UnbarLightOnSurface,
    inversePrimary = UnbarPalette.mainLight,
    scrim = Color.Black,
    surfaceTint = UnbarBlueLight,
 // Error IS the accent, unchanged (see the light scheme).
    error = UnbarOrangeDark,
    onError = UnbarPalette.readableOn(UnbarOrangeDark),
    errorContainer = lerp(UnbarDarkSurface, UnbarOrangeDark, 0.22f),
    onErrorContainer = UnbarOrangeDark
)

// High contrast (low-vision), based on light: only the logo blue
// #1A5BAA (and #6E9FDB as inversePrimary), the logo orange #F7853A and
// pure neutrals. White background and surfaces, every text pure black
// (secondary text too), near-black outlines (>= 3:1), blue for actions
// and on/selected states (white on it). Orange is never a foreground
// here: the accent/error foreground roles are black, and orange only
// appears as a fill (containers) with black content. Custom colours
// are ignored in this theme.
private val HcBlue = Color(0xFF1A5BAA)
private val HcBlueLight = Color(0xFF6E9FDB)
private val HcOrange = Color(0xFFF7853A)
private val HcGrey = Color(0xFFEBEBEB) // fills only; black on it ~18:1
private val HcMidGrey = Color(0xFF767676) // 4.5:1 on white: dividers, off tracks

private fun highContrastColors() = lightColorScheme(
    primary = HcBlue,
    onPrimary = Color.White,
    primaryContainer = HcGrey,
    onPrimaryContainer = Color.Black,
    secondary = Color.Black,
    onSecondary = Color.White,
    secondaryContainer = HcOrange,
    onSecondaryContainer = Color.Black,
    tertiary = Color.Black,
    onTertiary = Color.White,
    tertiaryContainer = HcOrange,
    onTertiaryContainer = Color.Black,
    background = Color.White,
    onBackground = Color.Black,
    surface = Color.White,
    onSurface = Color.Black,
    surfaceVariant = HcGrey,
    onSurfaceVariant = Color.Black,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color.White,
    surfaceContainerHigh = HcGrey,
    surfaceContainerHighest = HcGrey,
    surfaceDim = HcGrey,
    surfaceBright = Color.White,
    outline = Color.Black,
    outlineVariant = HcMidGrey,
    inverseSurface = Color.Black,
    inverseOnSurface = Color.White,
    inversePrimary = HcBlueLight,
    scrim = Color.Black,
 // White tint: no tonal colour cast on elevated surfaces.
    surfaceTint = Color.White,
    error = Color.Black,
    onError = Color.White,
    errorContainer = HcOrange,
    onErrorContainer = Color.Black
)

/** High contrast switch neutrals: grey off track (4.5:1 against both
 * the white card and the white thumb) with a black border. */
val UnbarSwitchOffTrackHc = HcMidGrey
val UnbarSwitchOffBorderHc = Color.Black

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnbarTheme(
    themeMode: AppThemeMode,
    persian: Boolean = false,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT, AppThemeMode.HIGH_CONTRAST -> false
        AppThemeMode.DARK -> true
    }
    val highContrast = themeMode == AppThemeMode.HIGH_CONTRAST
    UnbarPalette.highContrast = highContrast

 // Reads UnbarPalette's state, so picking a colour recomposes.
    val scheme = when {
        highContrast -> highContrastColors()
        darkTheme -> darkColors()
        else -> lightColors()
    }
    MaterialTheme(
        colorScheme = scheme,
        typography = if (persian) UnbarTypographyFa else UnbarTypographyEn,
        shapes = UnbarShapes
    ) {
 // UX rule, app-wide: no touch ripple or grey press box on
 // any button, menu item, row or icon. Material 3 components read
 // LocalRippleConfiguration (null = no ripple); plain clickable()
 // reads LocalIndication. Both must be set inside MaterialTheme,
 // which provides the ripple defaults.
        CompositionLocalProvider(
            LocalRippleConfiguration provides null,
            LocalIndication provides NoIndication,
            LocalHighContrast provides highContrast,
            content = content
        )
    }
}
// UX rule, app-wide: text is centred in its line box, so an
// icon beside a label, or a label inside a chip, button or pill, has
// equal space above and below. Same sizes as Material 3's defaults.
private val CenteredLine = LineHeightStyle(
    alignment = LineHeightStyle.Alignment.Center,
    trim = LineHeightStyle.Trim.None
)

// Control labels use the visible glyph box, not the font's full
// ascent/descent box: Inter/Vazirmatn metrics otherwise make text
// in small buttons, chips, badges and segmented controls look
// off-centre. Body/title text keeps the centred line box above.
private val ControlLine = LineHeightStyle(
    alignment = LineHeightStyle.Alignment.Center,
    trim = LineHeightStyle.Trim.Both
)

private fun TextStyle.centred(): TextStyle = copy(lineHeightStyle = CenteredLine)

private fun TextStyle.controlLabel(): TextStyle = copy(
    lineHeight = (fontSize.value * 1.15f).sp,
    lineHeightStyle = ControlLine,
    platformStyle = PlatformTextStyle(includeFontPadding = false)
)

// Embedded brand fonts: Vazirmatn for the Persian UI,
// Inter for the English UI (same pairing as Unbar for Windows).
// ExtraBold was never requested anywhere and is
// gone; Inter is subset to Latin, Latin Extended, combining marks and
// U+2000-2BFF punctuation/symbols (Cyrillic, Greek, Vietnamese and
// private-use glyphs dropped; all OpenType features and hinting kept).
// Other scripts fall back to the system font. Recipe:
// pyftsubset inter_<w>.ttf --unicodes=U+0000-036F,U+2000-2BFF,U+FEFF,U+FFFD
// --layout-features='*' --name-IDs='*' --name-languages='*'
// --notdef-outline --glyph-names --hinting
// Both are SIL OFL 1.1 — see third_party/vazirmatn/OFL.txt and
// third_party/inter/OFL.txt. Monospace spots (logs, addresses,
// credentials) keep FontFamily.Monospace on purpose.
private val Vazirmatn = FontFamily(
    Font(R.font.vazirmatn_regular, FontWeight.Normal),
    Font(R.font.vazirmatn_medium, FontWeight.Medium),
    Font(R.font.vazirmatn_semibold, FontWeight.SemiBold),
    Font(R.font.vazirmatn_bold, FontWeight.Bold)
)

private val Inter = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold)
)

private fun unbarTypography(family: FontFamily): Typography = Typography().let { t ->
    Typography(
        displayLarge = t.displayLarge.centred().copy(fontFamily = family),
        displayMedium = t.displayMedium.centred().copy(fontFamily = family),
        displaySmall = t.displaySmall.centred().copy(fontFamily = family),
        headlineLarge = t.headlineLarge.centred().copy(fontFamily = family),
        headlineMedium = t.headlineMedium.centred().copy(fontFamily = family),
        headlineSmall = t.headlineSmall.centred().copy(fontFamily = family),
        titleLarge = t.titleLarge.centred().copy(fontFamily = family),
        titleMedium = t.titleMedium.centred().copy(fontFamily = family),
        titleSmall = t.titleSmall.centred().copy(fontFamily = family),
        bodyLarge = t.bodyLarge.centred().copy(fontFamily = family),
        bodyMedium = t.bodyMedium.centred().copy(fontFamily = family),
        bodySmall = t.bodySmall.centred().copy(fontFamily = family),
        labelLarge = t.labelLarge.controlLabel().copy(fontFamily = family),
        labelMedium = t.labelMedium.controlLabel().copy(fontFamily = family),
        labelSmall = t.labelSmall.controlLabel().copy(fontFamily = family)
    )
}

private val UnbarTypographyFa: Typography = unbarTypography(Vazirmatn)
private val UnbarTypographyEn: Typography = unbarTypography(Inter)

// UX rule, app-wide: nested corner radius = outer radius -
// padding. Top-level cards are 24dp with 16dp padding, so panels,
// list boxes, text fields and menus inside them are 8dp. (Capsule
// menu: 16dp capsule, 5dp inset -> 11dp pill; mode switch: 10dp
// track, 2dp inset -> 8dp segment.)
val OuterCardRadius = 24.dp
val InnerPanelRadius = 8.dp
// Connected status card: the VPN/Proxy switch (10dp track) sits 16dp from
// its corner, so the card is 10 + 16 = 26dp (nested-radius rule).
// inset 20 -> 16dp, the same as the stat tiles.
val HeroCardRadius = 26.dp

private val UnbarShapes = Shapes(
    extraSmall = RoundedCornerShape(InnerPanelRadius), // text fields, menus
    small = RoundedCornerShape(InnerPanelRadius),
 // Dialogs: 24dp content inset + 8dp inner fields/boxes = 32dp.
    extraLarge = RoundedCornerShape(32.dp)
)

// Indication that draws nothing: no ripple, no pressed overlay.
private object NoIndication : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode =
        object : Modifier.Node() {}

    override fun equals(other: Any?): Boolean = other === this
    override fun hashCode(): Int = -1
}
