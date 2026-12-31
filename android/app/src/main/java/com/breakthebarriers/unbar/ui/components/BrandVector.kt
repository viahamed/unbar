package com.breakthebarriers.unbar.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.res.vectorResource
import com.breakthebarriers.unbar.ui.theme.UnbarPalette
import com.breakthebarriers.unbar.ui.theme.isHighContrast

// The two-tone icons (Home stat cards, the
// warning icon, the quality and scan icons) are drawn in the app's blue
// #1A5BAA and orange #F7853A. This loads such an icon and repaints those
// two colours with the current main and accent colours, so custom colours
// reach them too. With the default palette the icon is unchanged. The
// About/splash logos are never loaded through this (brand exception);
// the Home header logo is, with themedMain = true, so its blue layer
// follows the theme's main colour (light blue in the dark theme) and
// both layers follow custom colours.
// Source-colour keys only: these are the colours as drawn in the
// drawable files, matched for repainting — never shown as-is when a
// custom palette or the themed header logo is in use.
private val DrawableBlue = Color(0xFF1A5BAA)
private val DrawableBlueDark = Color(0xFF6E9FDB)
private val DrawableOrange = Color(0xFFF7853A)

@Composable
fun brandVectorResource(@DrawableRes id: Int, themedMain: Boolean = false): ImageVector {
    val base = ImageVector.vectorResource(id)
 // Theme tokens: main = colorScheme.primary, accent =
 // colorScheme.secondary (custom colours included).
    val main = MaterialTheme.colorScheme.primary
 // High contrast: the accent role is black there (orange is never a
 // thin foreground on white), so two-tone icons draw their orange
 // layer black. The themed header LOGO keeps the logo orange (a logo
 // is brand art, exempt from text contrast).
    val accent = if (themedMain && isHighContrast()) DrawableOrange
        else MaterialTheme.colorScheme.secondary
    val custom = UnbarPalette.custom
    return remember(base, main, accent, custom, themedMain) {
 // Default palette: the icon exactly as drawn, in both themes
 // (the themed header logo's drawn blue already is the theme
 // main colour, so repainting it changes nothing by default).
        base.recolor { c ->
            when (c) {
                DrawableBlue, DrawableBlueDark -> main
                DrawableOrange -> accent
                else -> c
            }
        }
    }
}

private fun ImageVector.recolor(map: (Color) -> Color): ImageVector {
    val builder = ImageVector.Builder(
        name = name,
        defaultWidth = defaultWidth,
        defaultHeight = defaultHeight,
        viewportWidth = viewportWidth,
        viewportHeight = viewportHeight,
        tintColor = tintColor,
        tintBlendMode = tintBlendMode,
        autoMirror = autoMirror
    )
    fun brush(b: Brush?): Brush? =
        if (b is SolidColor) SolidColor(map(b.value.copy(alpha = 1f)).copy(alpha = b.value.alpha)) else b
    fun walk(group: VectorGroup) {
        for (node in group) {
            when (node) {
                is VectorPath -> builder.addPath(
                    pathData = node.pathData,
                    pathFillType = node.pathFillType,
                    name = node.name,
                    fill = brush(node.fill),
                    fillAlpha = node.fillAlpha,
                    stroke = brush(node.stroke),
                    strokeAlpha = node.strokeAlpha,
                    strokeLineWidth = node.strokeLineWidth,
                    strokeLineCap = node.strokeLineCap,
                    strokeLineJoin = node.strokeLineJoin,
                    strokeLineMiter = node.strokeLineMiter,
                    trimPathStart = node.trimPathStart,
                    trimPathEnd = node.trimPathEnd,
                    trimPathOffset = node.trimPathOffset
                )
                is VectorGroup -> {
                    builder.addGroup(
                        name = node.name,
                        rotate = node.rotation,
                        pivotX = node.pivotX,
                        pivotY = node.pivotY,
                        scaleX = node.scaleX,
                        scaleY = node.scaleY,
                        translationX = node.translationX,
                        translationY = node.translationY,
                        clipPathData = node.clipPathData
                    )
                    walk(node)
                    builder.clearGroup()
                }
            }
        }
    }
    walk(root)
    return builder.build()
}
