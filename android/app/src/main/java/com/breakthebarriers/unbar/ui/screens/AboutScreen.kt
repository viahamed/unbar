package com.breakthebarriers.unbar.ui.screens

import com.breakthebarriers.unbar.ui.components.plainClickable
import com.breakthebarriers.unbar.ui.components.pressScale
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import androidx.annotation.DrawableRes
import com.breakthebarriers.unbar.ui.LocalTopBarInset
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.breakthebarriers.unbar.BuildConfig
import com.breakthebarriers.unbar.R
import com.breakthebarriers.unbar.ui.components.UnbarLogo
import com.breakthebarriers.unbar.model.AppThemeMode
import com.breakthebarriers.unbar.ui.theme.HeroCardRadius
import com.breakthebarriers.unbar.ui.theme.InnerPanelRadius
import com.breakthebarriers.unbar.ui.theme.OuterCardRadius
import com.breakthebarriers.unbar.ui.theme.UnbarOrange

// About: two cards on the surface.
//  1. Hero card (AboutHeroCard, layout "D" since 1.0.7): Unbar lockup |
//     BTB mark, the tagline with an orange accent bar, and pill chips
//     for the app version, the Soar core version and the licence.
//  2. Links card: Website, Telegram channel, Source code (icon tile +
//     title + subtitle + chevron, with dividers).
// Support Unbar (donation addresses) is a top-bar button that opens a
// popover like the Guide, see SupportPopover.kt.
// Nested radius: 24dp cards / 16dp padding / 8dp inner.
private const val WEBSITE_URL = "https://unbar.cc"
private const val TELEGRAM_CHANNEL_URL = "https://t.me/Unbarapp"
private const val SOURCE_URL = "https://github.com/viahamed/unbar"


@Composable
fun AboutScreen(themeMode: AppThemeMode) {
    val isDark = when (themeMode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            // (1.0.5-beta51): starts below the translucent top bar.
            .padding(top = LocalTopBarInset.current)
            .padding(horizontal = 16.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        AboutHeroCard(context = context, isDark = isDark)
        AboutLinksCard(context = context)
        Spacer(modifier = Modifier.height(96.dp))
        // (1.0.5-beta51): plus the navigation bar, which the screen now runs behind.
        Spacer(modifier = Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
    }
}

/**
 * Resources for the IN-APP theme, not the system one: the app's own
 * Light/Dark choice does not change the `-night` resource qualifier, so
 * drawable-night/ variants (btb_logo, about_app_icon) are resolved from
 * a configuration context with the matching night bit.
 */
@Composable
private fun themedVectorPainter(context: Context, isDark: Boolean, @DrawableRes resId: Int): Painter {
    val res = remember(context, isDark) {
        val cfg = Configuration(context.resources.configuration)
        cfg.uiMode = (cfg.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
            (if (isDark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO)
        context.createConfigurationContext(cfg).resources
    }
    val vector = remember(res, resId) { ImageVector.vectorResource(null, res, resId) }
    return rememberVectorPainter(vector)
}

private fun appVersionName(context: Context): String {
    return runCatching {
        @Suppress("DEPRECATION")
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }.getOrNull()?.takeIf { it.isNotBlank() } ?: BuildConfig.VERSION_NAME
}

// (1.0.7) Hero "D" (mockup 2026-12-21): one card on the surface.
//  - Logo row: Unbar lockup (wordmark + "by Break The Barriers") | thin
//    vertical rule | BTB mark (on a white tile in dark).
//  - Full-width divider.
//  - Tagline block with a 3dp orange accent bar at the start: the two
//    hero lines in onSurface, the "refuse to be cut off" line muted.
//  - Pill chips: "App <versionName>", "Soar v0.2.6", "GPL-3.0".
// Replaces the blue tagline band and the three-column facts strip.
private const val SOAR_CORE_VERSION = "v0.2.6"
private const val APP_LICENSE = "GPL-3.0"

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AboutHeroCard(context: Context, isDark: Boolean) {
    val versionName = remember(context) { appVersionName(context) }
    val divider = MaterialTheme.colorScheme.outlineVariant
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(HeroCardRadius))
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 20.dp, vertical = 20.dp)
    ) {
        // Logo row keeps LTR order in RTL too (Unbar first, then BTB).
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                UnbarLogo(isDark = isDark, showTagline = true, iconSize = 50.dp)
                Spacer(modifier = Modifier.weight(1f))
                Box(
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .width(1.dp)
                        .height(70.dp)
                        .background(divider)
                )
                val btb = @Composable {
                    Image(
                        painter = themedVectorPainter(context, false, R.drawable.btb_logo),
                        contentDescription = stringResource(R.string.cd_btb_logo),
                        modifier = Modifier
                            .height(if (isDark) 60.dp else 70.dp)
                            .aspectRatio(538f / 734f),
                        contentScale = ContentScale.Fit
                    )
                }
                if (isDark) {
                    // The blue BTB mark is faint on the dark surface: white tile.
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White)
                            .padding(horizontal = 7.dp, vertical = 5.dp)
                    ) { btb() }
                } else {
                    btb()
                }
            }
        }
        HorizontalDivider(thickness = 1.dp, color = divider)
        // Tagline with the orange accent bar on the leading edge.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 18.dp)
                .height(IntrinsicSize.Min)
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(2.dp))
                    .background(UnbarOrange)
            )
            Column(modifier = Modifier.padding(start = 14.dp)) {
                Text(
                    text = stringResource(R.string.about_line_2),
                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp, lineHeight = 22.sp),
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Start
                )
                Text(
                    text = stringResource(R.string.about_line_3),
                    modifier = Modifier.padding(top = 8.dp),
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 20.sp),
                    fontWeight = FontWeight.Normal,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Start
                )
            }
        }
        // FlowRow: on a 320-360 dp screen the third chip wraps to a
        // new line instead of being clipped. Only the Latin version
        // argument is isolated LTR (U+2066..U+2069), so in Persian the
        // label word still reads first, on the right.
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            HeroChip(stringResource(R.string.about_chip_app, "\u2066$versionName\u2069"))
            HeroChip(stringResource(R.string.about_chip_core, "\u2066$SOAR_CORE_VERSION\u2069"))
            HeroChip(APP_LICENSE)
        }
    }
}

@Composable
private fun HeroChip(text: String) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        // The caller isolates the Latin version argument; the label
        // itself follows the paragraph direction.
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp, lineHeight = 16.sp),
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1
        )
    }
}

@Composable
private fun AboutCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(OuterCardRadius))
            .background(MaterialTheme.colorScheme.surface)
            .padding(16.dp)
    ) {
        content()
    }
}

@Composable
private fun AboutLinksCard(context: Context) {
    fun open(url: String) {
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    }
    AboutCard {
        AboutLinkRow(
            icon = { Icon(Icons.Rounded.Language, contentDescription = null, modifier = Modifier.size(20.dp)) },
            title = stringResource(R.string.about_link_website),
            subtitle = "unbar.cc",
            onClick = { open(WEBSITE_URL) }
        )
        HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = MaterialTheme.colorScheme.outline)
        AboutLinkRow(
            icon = {
                Icon(
                    painterResource(R.drawable.ic_about_telegram),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
            },
            title = stringResource(R.string.about_link_telegram),
            subtitle = "@Unbarapp",
            onClick = { open(TELEGRAM_CHANNEL_URL) }
        )
        HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp), color = MaterialTheme.colorScheme.outline)
        AboutLinkRow(
            icon = {
                Icon(
                    painterResource(R.drawable.ic_about_github),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
            },
            title = stringResource(R.string.about_link_source),
            subtitle = "github.com/viahamed/unbar",
            onClick = { open(SOURCE_URL) }
        )
    }
}

@Composable
private fun AboutLinkRow(
    icon: @Composable () -> Unit,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val linkSource = remember { MutableInteractionSource() }
    val linkPress = remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(InnerPanelRadius))
            .plainClickable(onClick = onClick, interactionSource = linkSource, pressState = linkPress),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(InnerPanelRadius))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            CompositionLocalProvider(
                androidx.compose.material3.LocalContentColor provides MaterialTheme.colorScheme.primary
            ) {
                icon()
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            // Handles/URLs are Latin: shown LTR, but start-aligned in
            // the screen's direction (right in Persian), like the mockup.
            Text(
                text = "\u2066$subtitle\u2069",
                modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Start
            )
        }
        Icon(
            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp).pressScale(linkPress, 0.85f)
        )
    }
}
