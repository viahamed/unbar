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
 * Layout regression (1.0.6): in Settings, "Scan resolvers + Stop +
 * Pause" overflowed a narrow card and Compose squeezed Pause into
 * a tall narrow oval with the label wrapped as "Pau / se". The
 * buttons must wrap whole to the next row instead: one-line
 * labels, equal heights, sane shape — FA/EN, light/dark, narrow
 * width and large font.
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

    private fun assertOneLineEqualHeightButtons(labels: List<String>) {
        val buttonHeights = labels.map { label ->
            // The merged semantics node for a labelled button is the
            // button itself (48dp tall); the unmerged text node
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
            val buttonBounds = composeRule.onNodeWithText(label)
                .fetchSemanticsNode().boundsInRoot
            assertTrue(
                "$label button is a narrow oval: bounds=$buttonBounds",
                buttonBounds.width > buttonBounds.height
            )
            buttonBounds.height
        }
        assertTrue(
            "button heights differ: $buttonHeights",
            buttonHeights.max() - buttonHeights.min() <= 1f
        )
        assertTrue(
            "buttons too short: $buttonHeights",
            buttonHeights.all { abs(it - 48f) <= 1f || it > 48f }
        )
    }

    @Test
    fun pauseStaysOneLineEnglishLightNarrowLargeFont() {
        renderActions(
            scanPaused = false,
            themeMode = AppThemeMode.LIGHT,
            persian = false
        )
        assertOneLineEqualHeightButtons(listOf("Scan resolvers", "Stop", "Pause"))
    }

    @Test
    fun resumeStaysOneLineEnglishLightNarrowLargeFont() {
        renderActions(
            scanPaused = true,
            themeMode = AppThemeMode.LIGHT,
            persian = false
        )
        assertOneLineEqualHeightButtons(listOf("Scan resolvers", "Stop", "Resume"))
    }

    @Test
    fun pauseStaysOneLinePersianDarkNarrowLargeFont() {
        renderActions(
            scanPaused = false,
            themeMode = AppThemeMode.DARK,
            persian = true
        )
        assertOneLineEqualHeightButtons(listOf("اسکن ریزالورها", "توقف", "مکث"))
    }

    @Test
    fun resumeStaysOneLinePersianDarkNarrowLargeFont() {
        renderActions(
            scanPaused = true,
            themeMode = AppThemeMode.DARK,
            persian = true
        )
        assertOneLineEqualHeightButtons(listOf("اسکن ریزالورها", "توقف", "ادامه"))
    }
}
