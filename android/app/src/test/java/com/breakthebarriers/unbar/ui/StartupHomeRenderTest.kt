package com.breakthebarriers.unbar.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.breakthebarriers.unbar.data.db.ServerEntity
import com.breakthebarriers.unbar.data.tunnel.ResolverScanStatus
import com.breakthebarriers.unbar.model.AppSettings
import com.breakthebarriers.unbar.model.AppThemeMode
import com.breakthebarriers.unbar.model.DisplayStatus
import com.breakthebarriers.unbar.model.TunnelUiSnapshot
import com.breakthebarriers.unbar.ui.screens.HomeScreen
import com.breakthebarriers.unbar.ui.theme.UnbarTheme
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Startup regression for beta3: the app showed the Compose splash
 * and then exited before Home appeared. Rendering the real Home
 * destination (not isolated chips) exercises every stat-card row,
 * including the intrinsic-height row containing the resolver scan
 * card.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class StartupHomeRenderTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun homeRendersAfterSplashWithSavedServer() {
        RuntimeEnvironment.setQualifiers("+en-notnight")
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            UnbarTheme(themeMode = AppThemeMode.LIGHT, persian = false) {
                Box(Modifier.fillMaxSize()) {
                    HomeScreen(
                        snapshotFlow = MutableStateFlow(TunnelUiSnapshot()),
                        displayStatusFlow = MutableStateFlow(DisplayStatus.DISCONNECTED),
                        latchedErrorFlow = MutableStateFlow(null),
                        killSwitchHoldingFlow = MutableStateFlow(false),
                        killSwitchReasonFlow = MutableStateFlow(null),
                        settings = AppSettings(activeServerId = 1L),
                        servers = listOf(
                            ServerEntity(
                                id = 1L,
                                name = "Test server",
                                zone = "example.invalid",
                                publicKeyB64 = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA="
                            )
                        ),
                        dailyUsageBytesFlow = MutableStateFlow(0L),
                        resolverScanStatusFlow = MutableStateFlow(ResolverScanStatus()),
                        onScanResolvers = {},
                        onStopScan = {},
                        onConnectClick = {},
                        onDisconnectClick = {},
                        onSwitchMode = {},
                        onNavigateToServers = {}
                    )
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.onNodeWithText("Resolvers").assertExists()
        composeRule.onNodeWithText("Scan").assertExists()
    }

    @Test
    fun homeRendersPersianDarkNarrowLargeFont() {
        RuntimeEnvironment.setQualifiers("+fa-w320dp-h640dp-night-mdpi")
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(density = 1f, fontScale = 1.3f),
                LocalLayoutDirection provides LayoutDirection.Rtl
            ) {
                UnbarTheme(themeMode = AppThemeMode.DARK, persian = true) {
                    Box(Modifier.fillMaxSize()) {
                        HomeScreen(
                            snapshotFlow = MutableStateFlow(TunnelUiSnapshot()),
                            displayStatusFlow =
                                MutableStateFlow(DisplayStatus.DISCONNECTED),
                            latchedErrorFlow = MutableStateFlow(null),
                            killSwitchHoldingFlow = MutableStateFlow(false),
                            killSwitchReasonFlow = MutableStateFlow(null),
                            settings = AppSettings(activeServerId = 1L),
                            servers = listOf(
                                ServerEntity(
                                    id = 1L,
                                    name = "Test server",
                                    zone = "example.invalid",
                                    publicKeyB64 =
                                        "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA="
                                )
                            ),
                            dailyUsageBytesFlow = MutableStateFlow(0L),
                            resolverScanStatusFlow =
                                MutableStateFlow(ResolverScanStatus()),
                            onScanResolvers = {},
                            onStopScan = {},
                            onConnectClick = {},
                            onDisconnectClick = {},
                            onSwitchMode = {},
                            onNavigateToServers = {}
                        )
                    }
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.onNodeWithText("ریزالورها").assertExists()
        composeRule.onNodeWithText("اسکن").assertExists()
    }
}
