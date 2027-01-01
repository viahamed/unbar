package com.breakthebarriers.unbar.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.foundation.clickable
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.breakthebarriers.unbar.model.AppThemeMode
import com.breakthebarriers.unbar.ui.theme.UnbarTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * TalkBack regression (1.1.3): a closed popover must leave no
 * full-screen traversal-group node behind. Compose's accessibility
 * layer treats such a node as covering everything drawn under it
 * and drops the whole app from TalkBack (empty tree in 1.1.1/1.1.2).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AnchoredPopoverA11yTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val traversalGroups =
        SemanticsMatcher.keyIsDefined(SemanticsProperties.IsTraversalGroup)

    @Test
    fun closedPopoverLeavesNoOverlayNode() {
        var open by mutableStateOf(false)
        composeRule.setContent {
            UnbarTheme(themeMode = AppThemeMode.LIGHT) {
                Box(Modifier.fillMaxSize()) {
                    Text("Page button", modifier = Modifier.clickable {})
                    AnchoredPopover(
                        visible = open,
                        icon = Icons.Rounded.Favorite,
                        title = "Popover",
                        anchor = Offset(100f, 100f),
                        bottomLimitPx = 0f,
                        onDismiss = { open = false }
                    ) { Text("Popover body") }
                }
            }
        }
        composeRule.onAllNodes(traversalGroups, useUnmergedTree = true).assertCountEquals(0)
        composeRule.onNodeWithText("Page button").assertExists()

        open = true
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Popover body").assertExists()

        open = false
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.waitForIdle()
        composeRule.onAllNodes(traversalGroups, useUnmergedTree = true).assertCountEquals(0)
    }
}
