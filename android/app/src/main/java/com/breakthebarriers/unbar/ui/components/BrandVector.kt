package com.breakthebarriers.unbar.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.ui.res.vectorResource
import com.breakthebarriers.unbar.ui.theme.UnbarBlue
import com.breakthebarriers.unbar.ui.theme.UnbarOrange
import com.breakthebarriers.unbar.ui.theme.UnbarPalette

// (1.0.8, user 2026-12-23) The two-tone icons (Home stat cards, the
// warning icon, the quality and scan icons) are drawn in the app's blue
// #1A5BAA and orange #F7853A. This loads such an icon and repaints those
// two colours with the current main and accent colours, so custom colours
// reach them too. With the default palette the icon is unchanged. Logos
// are never loaded through this.
private val DrawableBlue = Color(0xFF1A5BAA)
private val DrawableOrange = Color(0xFFF7853A)

@Composable
fun brandVectorResource(@DrawableRes id: Int): ImageVector {
    val base = ImageVector.vectorResource(id)
    val main = UnbarBlue
    val accent = UnbarOrange
    val custom = UnbarPalette.custom
    return remember(base, main, accent, custom) {
        // Default palette: the icon exactly as drawn, in both themes.
        if (!custom) base
        else base.recolor { c ->
            when (c) {
                DrawableBlue -> main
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
