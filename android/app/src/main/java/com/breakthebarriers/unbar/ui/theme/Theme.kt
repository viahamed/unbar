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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import com.breakthebarriers.unbar.R
import com.breakthebarriers.unbar.model.AppThemeMode

// 1.0.2 "Cloud" palette: softer, cleaner light and dark themes.
// Logo, icon and website use the same blue and orange.
// (1.0.8, user 2026-12-23) Custom colours: the two colour roles (main =
// blue, accent = orange) can be replaced by the user's own pair in
// Settings > Appearance > Colors. These names stay the app-wide way to
// read them; they are getters over UnbarPalette's snapshot state, so a
// change recolours every screen (and the widget on its next update).
val UnbarBlue: Color get() = UnbarPalette.mainLight
val UnbarBlueLight: Color get() = UnbarPalette.mainDark
val UnbarOrange: Color get() = UnbarPalette.accentLight
/** Text and icons on a filled accent (white on the default orange). */
val UnbarOnOrange: Color get() = UnbarPalette.onAccentLight

/** (1.0.8, user 2026-12-23) Text or icon colour on a filled brand
 *  colour: [default] with the Unbar colours (unchanged), and white or
 *  dark, whichever reads, with custom colours. */
fun onFill(bg: Color, default: Color = Color.White): Color =
    if (UnbarPalette.custom) UnbarPalette.readableOn(bg) else default

object UnbarPalette {
    val DefaultMainLight = Color(0xFF1A5BAA)
    val DefaultMainDark = Color(0xFF6E9FDB)
    val DefaultAccentLight = Color(0xFFF7853A)
    val DefaultAccentDark = Color(0xFFF7954A)

    private const val PREFS = "unbar_theme"
    private const val KEY_CUSTOM = "colors_custom"
    private const val KEY_MAIN = "colors_main"
    private const val KEY_ACCENT = "colors_accent"

    var custom by mutableStateOf(false)
        private set
    /** The colours the user picked (kept while Unbar is selected, so
     *  choosing Custom again brings them back). */
    var pickedMain by mutableStateOf(DefaultMainLight)
        private set
    var pickedAccent by mutableStateOf(DefaultAccentLight)
        private set

    // (1.0.8, user 2026-12-23) The picked colour is used exactly as
    // picked in both themes (it used to be darkened to lightness 0.45 in
    // the light theme and lightened to 0.62 in the dark theme, so very
    // light or very dark picks did not show as chosen). Text on filled
    // controls still picks white or dark by itself, and the low-contrast
    // warning tells the user when a pick is hard to read.
    val mainLight: Color get() = if (custom) pickedMain else DefaultMainLight
    val mainDark: Color get() = if (custom) pickedMain else DefaultMainDark
    val accentLight: Color get() = if (custom) pickedAccent else DefaultAccentLight
    val accentDark: Color get() = if (custom) pickedAccent else DefaultAccentDark
    val onMainLight: Color get() = if (custom) readableOn(mainLight) else Color.White
    val onMainDark: Color get() = if (custom) readableOn(mainDark) else Color(0xFF0B1E36)
    val onAccentLight: Color get() = if (custom) readableOn(accentLight) else Color.White
    val onAccentDark: Color get() = if (custom) readableOn(accentDark) else Color(0xFF1F0C00)

    fun load(context: android.content.Context) {
        val p = context.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE)
        custom = p.getBoolean(KEY_CUSTOM, false)
        pickedMain = Color(p.getInt(KEY_MAIN, DefaultMainLight.toArgb()))
        pickedAccent = Color(p.getInt(KEY_ACCENT, DefaultAccentLight.toArgb()))
    }

    fun set(context: android.content.Context, custom: Boolean, main: Color = pickedMain, accent: Color = pickedAccent) {
        this.custom = custom
        pickedMain = main.copy(alpha = 1f)
        pickedAccent = accent.copy(alpha = 1f)
        context.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_CUSTOM, custom)
            .putInt(KEY_MAIN, pickedMain.toArgb())
            .putInt(KEY_ACCENT, pickedAccent.toArgb())
            .apply()
        com.breakthebarriers.unbar.widget.UnbarWidgetUpdater.update(context)
    }

    /** Back to Unbar's blue and orange; the picked pair is reset too. */
    fun reset(context: android.content.Context) =
        set(context, false, DefaultMainLight, DefaultAccentLight)

    /** White or dark navy, whichever reads better on [bg]. */
    fun readableOn(bg: Color): Color =
        if (bg.luminance() > 0.40f) Color(0xFF0B1E36) else Color.White

    /** Contrast of [fg] on [bg] (WCAG ratio, 1 to 21). */
    fun contrast(fg: Color, bg: Color): Float {
        val a = fg.luminance() + 0.05f
        val b = bg.luminance() + 0.05f
        return if (a > b) a / b else b / a
    }
}

// (1.0.8-beta4) Buttons are rounded rectangles like the tabs and the
// VPN/Proxy switch, never full capsules (user, 2026-12-23).
val UnbarButtonShape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)

// (1.0.8-beta5) Small text chips (About hero chips, Home country chip)
// match the filter chips (Import, Built-in...): 8dp, never capsules.
val UnbarChipShape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp)

// (1.0.8-beta5) The opaque top-bar surfaces (logo/title, Support,
// Guide/logs/theme actions) are rounded rectangles, not capsules.
// (1.0.8-beta6) 16dp: between the 12dp buttons and the 20dp Home tiles.
val UnbarBarShape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp)

// (1.0.8-beta6) Home top bars: logo box and actions box share one height.
val TopBarBoxHeight = 52.dp

// (1.0.8-beta6) Home stat tiles: 20dp corners (24dp read as capsules on
// 70dp-tall tiles) and a 16dp content inset like the status card.
val StatCardRadius = 20.dp
val UnbarOrangeDark: Color get() = UnbarPalette.accentDark
// Dark navy text on the light blue (#6E9FDB): white text on it is
// too faint (~2.75:1). Same value as the dark theme's onPrimary,
// which was chosen for exactly this fill.
val UnbarNavyOnBlueLight = Color(0xFF0B1E36)
val UnbarDarkBg = Color(0xFF101722)
val UnbarDarkSurface = Color(0xFF18212E)
val UnbarDarkSurfaceVariant = Color(0xFF202B3A)
val UnbarLightBg = Color(0xFFF2F6FB)
// Splash background: a slightly lighter shade of the light background.
val UnbarLightSplashBg = Color(0xFFF6F9FD)
val UnbarLightSurface = Color(0xFFFFFFFF)
val UnbarLightSurfaceVariant = Color(0xFFE9F0F8)
// Floating menu capsule, per theme.
val UnbarCapsuleLight = Color(0xFF173A6B)
val UnbarCapsuleDark = Color(0xFF212C3C)

private val LocalUnbarDark = staticCompositionLocalOf { false }

val UnbarCapsuleBlue: Color
    @Composable
    @ReadOnlyComposable
    get() = when {
        LocalUnbarDark.current -> UnbarCapsuleDark
        // (1.0.8) Custom colours: the light theme's dark-blue capsule
        // takes a dark shade of the main colour instead.
        UnbarPalette.custom -> lerp(Color.Black, UnbarBlue, 0.55f)
        else -> UnbarCapsuleLight
    }

// Brand palette is ONLY blue (logo blue and its shades) and orange
// (logo orange and its shades), in light and dark forms. No other
// colour is used anywhere in the app — in particular the Material 3
// defaults must NOT leak in: the baseline surfaceContainer colours
// are purple/lavender-tinted and showed up pink in the bottom
// navigation bar. Every surface container tone is therefore set
// explicitly to a blue-tinted neutral below.

// (1.0.8) Built from UnbarPalette, so custom colours apply; with the
// default palette every value is the same as before.
private fun lightColors() = lightColorScheme(
    primary = UnbarBlue,
    onPrimary = UnbarPalette.onMainLight,
    primaryContainer = if (UnbarPalette.custom) lerp(Color.White, UnbarBlue, 0.12f) else Color(0xFFE2ECF9),
    onPrimaryContainer = if (UnbarPalette.custom) lerp(Color.Black, UnbarBlue, 0.45f) else Color(0xFF0B2E5A),
    secondary = UnbarOrange,
    onSecondary = UnbarPalette.onAccentLight,
    secondaryContainer = if (UnbarPalette.custom) lerp(Color.White, UnbarOrange, 0.12f) else Color(0xFFFFEEDF),
    onSecondaryContainer = if (UnbarPalette.custom) lerp(Color.Black, UnbarOrange, 0.45f) else Color(0xFF6E330A),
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
    error = UnbarOrange,
    onError = UnbarPalette.onAccentLight
)

private fun darkColors() = darkColorScheme(
    primary = UnbarBlueLight,
    // (1.0.5) Dark navy on the light blue: white text on #6E9FDB was
    // too faint on filled buttons.
    onPrimary = UnbarPalette.onMainDark,
    primaryContainer = if (UnbarPalette.custom) lerp(UnbarDarkSurface, UnbarBlueLight, 0.25f) else Color(0xFF1E3352),
    onPrimaryContainer = Color.White,
    secondary = UnbarOrangeDark,
    onSecondary = UnbarPalette.onAccentDark,
    secondaryContainer = if (UnbarPalette.custom) lerp(UnbarDarkSurface, UnbarOrangeDark, 0.25f) else Color(0xFF3B2716),
    onSecondaryContainer = if (UnbarPalette.custom) lerp(Color.White, UnbarOrangeDark, 0.35f) else Color(0xFFFFD3B2),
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
    onError = UnbarPalette.onAccentDark
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnbarTheme(
    themeMode: AppThemeMode,
    persian: Boolean = false,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }

    CompositionLocalProvider(LocalUnbarDark provides darkTheme) {
        // Reads UnbarPalette's state, so picking a colour recomposes.
        val scheme = if (darkTheme) darkColors() else lightColors()
        MaterialTheme(
            colorScheme = scheme,
            typography = if (persian) UnbarTypographyFa else UnbarTypographyEn,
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

// (1.0.6) Embedded brand fonts: Vazirmatn for the Persian UI,
// Inter for the English UI (same pairing as Unbar for Windows).
// (1.0.8-beta3, size) ExtraBold was never requested anywhere and is
// gone; Inter is subset to Latin, Latin Extended, combining marks and
// U+2000-2BFF punctuation/symbols (Cyrillic, Greek, Vietnamese and
// private-use glyphs dropped; all OpenType features and hinting kept).
// Other scripts fall back to the system font. Recipe:
//   pyftsubset inter_<w>.ttf --unicodes=U+0000-036F,U+2000-2BFF,U+FEFF,U+FFFD
//     --layout-features='*' --name-IDs='*' --name-languages='*'
//     --notdef-outline --glyph-names --hinting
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

// (1.0.2) UX rule, app-wide: nested corner radius = outer radius -
// padding. Top-level cards are 24dp with 16dp padding, so panels,
// list boxes, text fields and menus inside them are 8dp. (Capsule
// menu: 16dp capsule, 5dp inset -> 11dp pill; mode switch: 10dp
// track, 2dp inset -> 8dp segment.)
val OuterCardRadius = 24.dp
val InnerPanelRadius = 8.dp
// Connected status card: the VPN/Proxy switch (10dp track) sits 16dp from
// its corner, so the card is 10 + 16 = 26dp (nested-radius rule).
// (1.0.8-beta6) inset 20 -> 16dp, the same as the stat tiles.
val HeroCardRadius = 26.dp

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
