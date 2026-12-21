package com.breakthebarriers.unbar.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.breakthebarriers.unbar.model.AppThemeMode
import com.breakthebarriers.unbar.ui.theme.UnbarTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/**
 * Layout regression (1.0.6): the approved compact Settings scan
 * row keeps Scan + Stop + Pause/Resume on one row at narrow
 * width and large font. Buttons are content-fit and 32dp high
 * visually with 8dp gaps; every touch target is 48dp high. Labels
 * stay on one line (ellipsizing only if necessary) — FA/EN,
 * light/dark.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ResolverScanActionsTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun renderActions(
        scanPaused: Boolean,
        themeMode: AppThemeMode,
        persian: Boolean
    ) {
        RuntimeEnvironment.setQualifiers(if (persian) "+fa" else "+en")
        composeRule.setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(density = 1f, fontScale = 1.3f),
                LocalLayoutDirection provides
                    if (persian) LayoutDirection.Rtl else LayoutDirection.Ltr
            ) {
                UnbarTheme(themeMode = themeMode, persian = persian) {
                    Box(Modifier.width(320.dp)) {
                        ResolverScanActions(
                            testing = true,
                            scanPaused = scanPaused,
                            onTestResolvers = {},
                            onStopScan = {},
                            onPauseScan = {},
                            onResumeScan = {}
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun assertCompactOneRowButtons(labels: List<String>) {
        val boundsByLabel = labels.associateWith { label ->
            // The merged semantics node for a labelled button is
            // the button/touch target; the unmerged text node
            // carries the actual text layout. Ask the layout for
            // its line count instead of inferring wrapping from
            // bounds — a wrapped label ("Pau / se") reports 2.
            val textNode = composeRule
                .onNodeWithText(label, useUnmergedTree = true)
                .fetchSemanticsNode()
            val layoutResults = mutableListOf<TextLayoutResult>()
            textNode.config
                .getOrNull(SemanticsActions.GetTextLayoutResult)
                ?.action?.invoke(layoutResults)
            assertTrue(
                "$label label wrapped: lineCount=" +
                    "${layoutResults.firstOrNull()?.lineCount}",
                layoutResults.isNotEmpty() &&
                    layoutResults.all { it.lineCount == 1 }
            )
            composeRule.onNodeWithText(label)
                .fetchSemanticsNode().boundsInRoot
        }

        val bounds = boundsByLabel.values.toList()
        // One row: identical vertical bounds, 48dp touch height.
        bounds.forEach { button ->
            assertEquals("touch height", 48f, button.height, 1f)
            assertEquals("row top", bounds.first().top, button.top, 1f)
            assertEquals("row bottom", bounds.first().bottom, button.bottom, 1f)
        }
        // Content-fit widths: no button is stretched to fill the
        // row, and the tight 32dp visual spec leaves no 76dp boxes.
        assertTrue(bounds.all { it.width < 160f })
        val leftToRight = bounds.sortedBy { it.left }
        assertEquals(
            "first gap",
            8f,
            leftToRight[1].left - leftToRight[0].right,
            1f
        )
        assertEquals(
            "second gap",
            8f,
            leftToRight[2].left - leftToRight[1].right,
            1f
        )
        assertTrue(
            "buttons overlap or leave the row: $bounds",
            bounds.all { it.left >= 0f && it.right <= 320f }
        )
    }

    @Test
    fun pauseStaysOneLineEnglishLightNarrowLargeFont() {
        renderActions(
            scanPaused = false,
            themeMode = AppThemeMode.LIGHT,
            persian = false
        )
        assertCompactOneRowButtons(listOf("Scan resolvers", "Stop", "Pause"))
    }

    @Test
    fun resumeStaysOneLineEnglishLightNarrowLargeFont() {
        renderActions(
            scanPaused = true,
            themeMode = AppThemeMode.LIGHT,
            persian = false
        )
        assertCompactOneRowButtons(listOf("Scan resolvers", "Stop", "Resume"))
    }

    @Test
    fun pauseStaysOneLinePersianDarkNarrowLargeFont() {
        renderActions(
            scanPaused = false,
            themeMode = AppThemeMode.DARK,
            persian = true
        )
        assertCompactOneRowButtons(listOf("اسکن ریزالورها", "توقف", "مکث"))
    }

    @Test
    fun resumeStaysOneLinePersianDarkNarrowLargeFont() {
        renderActions(
            scanPaused = true,
            themeMode = AppThemeMode.DARK,
            persian = true
        )
        assertCompactOneRowButtons(listOf("اسکن ریزالورها", "توقف", "ادامه"))
    }
}
