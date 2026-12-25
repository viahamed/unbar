package com.breakthebarriers.unbar.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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

/**
 * Layout regression (1.0.6): Fastest | Auto switch | orange +
 * always side by side — equal chip halves, 10dp gaps, 32dp
 * visual height (48dp touch target), + 40dp wide — even at
 * narrow width and large font. Labels stay on one line with
 * no ellipsis (check/icon included) in FA/EN (mirrored) and
 * light/dark, selected and unselected.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ServerAutoToggleChipsTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun renderChips(
        themeMode: AppThemeMode,
        persian: Boolean,
        onSetAutoSelectOnConnect: (Boolean) -> Unit = {},
        onSetAutoFailover: (Boolean) -> Unit = {},
        onAddServer: () -> Unit = {},
        autoSelectOnConnect: Boolean = false,
        autoFailover: Boolean = true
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
                        ServerAutoToggleChips(
                            autoSelectOnConnect = autoSelectOnConnect,
                            isAutoSelecting = false,
                            onSetAutoSelectOnConnect = onSetAutoSelectOnConnect,
                            autoFailover = autoFailover,
                            onSetAutoFailover = onSetAutoFailover,
                            onAddServer = onAddServer
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun assertEqualHalvesOneRow(labels: List<String>, addLabel: String, persian: Boolean) {
        val boundsByLabel = labels.associateWith { label ->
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
            // didOverflowWidth is not usable here: with
            // TextOverflow.Visible it reports true even when the
            // measured text (50-53px) sits well inside its 92px
            // max-width constraint. Prove no truncation directly:
            // the single line must contain every character and
            // fit inside its constraint.
            assertTrue(
                "$label label ellipsized/overflowed: " + layoutResults.map {
                    "${it.size} constraints=${it.layoutInput.constraints} " +
                        "lineEnd=${it.getLineEnd(0)}/${label.length} " +
                        "bounds=${textNode.boundsInRoot}"
                },
                layoutResults.all {
                    it.getLineEnd(0) == label.length &&
                        it.size.width <= it.layoutInput.constraints.maxWidth &&
                        !it.didOverflowHeight
                }
            )
            composeRule.onNodeWithText(label)
                .fetchSemanticsNode().boundsInRoot
        }

        val bounds = boundsByLabel.values.toList()
        bounds.forEach { chip ->
            // (320 - 40dp + - 2x10dp gaps) / 2 equal halves;
            // 48dp touch height around the 32dp visual chip.
            assertEquals("chip width", 130f, chip.width, 1f)
            assertEquals("touch height", 48f, chip.height, 1f)
            assertEquals("row top", bounds.first().top, chip.top, 1f)
            assertEquals("row bottom", bounds.first().bottom, chip.bottom, 1f)
        }
        val addBounds = composeRule
            .onNodeWithContentDescription(addLabel)
            .fetchSemanticsNode().boundsInRoot
        assertEquals("+ width", 40f, addBounds.width, 1f)
        assertEquals("+ touch height", 48f, addBounds.height, 1f)
        assertEquals("+ row top", bounds.first().top, addBounds.top, 1f)
        val leftToRight = (bounds + addBounds).sortedBy { it.left }
        assertEquals("row left", 0f, leftToRight.first().left, 1f)
        assertEquals("row right", 320f, leftToRight.last().right, 1f)
        assertEquals("gap 1", 10f, leftToRight[1].left - leftToRight[0].right, 1f)
        assertEquals("gap 2", 10f, leftToRight[2].left - leftToRight[1].right, 1f)
        // + at the end: right in English, mirrored left in Persian.
        if (persian) {
            assertEquals("+ mirrored left", 0f, addBounds.left, 1f)
        } else {
            assertEquals("+ right", 320f, addBounds.right, 1f)
        }
    }

    @Test
    fun englishLightNarrowLargeFont() {
        var fastest: Boolean? = null
        var autoSwitch: Boolean? = null
        var added = false
        renderChips(
            themeMode = AppThemeMode.LIGHT,
            persian = false,
            onSetAutoSelectOnConnect = { fastest = it },
            onSetAutoFailover = { autoSwitch = it },
            onAddServer = { added = true }
        )
        assertEqualHalvesOneRow(listOf("Fastest", "Auto switch"), "Add server", persian = false)
        composeRule.onNodeWithText("Fastest").assertIsNotSelected()
        composeRule.onNodeWithText("Auto switch").assertIsSelected()
        composeRule.onNodeWithText("Fastest").performClick()
        composeRule.onNodeWithText("Auto switch").performClick()
        composeRule.onNodeWithContentDescription("Add server").performClick()
        assertEquals(true, fastest)
        assertEquals(false, autoSwitch)
        assertTrue(added)
    }

    @Test
    fun englishDarkNarrowLargeFont() {
        renderChips(
            themeMode = AppThemeMode.DARK, persian = false,
            autoSelectOnConnect = true, autoFailover = true
        )
        assertEqualHalvesOneRow(listOf("Fastest", "Auto switch"), "Add server", persian = false)
    }

    @Test
    fun persianLightNarrowLargeFont() {
        renderChips(themeMode = AppThemeMode.LIGHT, persian = true)
        assertEqualHalvesOneRow(listOf("سریع‌ترین", "تعویض خودکار"), "افزودن سرور", persian = true)
    }

    @Test
    fun persianDarkNarrowLargeFont() {
        renderChips(
            themeMode = AppThemeMode.DARK, persian = true,
            autoSelectOnConnect = true, autoFailover = true
        )
        assertEqualHalvesOneRow(listOf("سریع‌ترین", "تعویض خودکار"), "افزودن سرور", persian = true)
    }
}
