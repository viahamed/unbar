package com.breakthebarriers.unbar.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.VectorDrawable
import android.util.TypedValue
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.breakthebarriers.unbar.R
import com.breakthebarriers.unbar.model.AppThemeMode
import com.breakthebarriers.unbar.ui.components.UnbarFilterChip
import com.breakthebarriers.unbar.ui.components.UnbarSwitch
import com.breakthebarriers.unbar.ui.theme.UnbarTheme
import java.io.File
import java.io.FileOutputStream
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
 * Whole-class UI audit regression (1.0.6): chip rows that used to be
 * plain Rows squeezed the last chip at 320dp / fontScale 1.3 (same
 * class as the Settings Pause bug). They are FlowRows now: whole
 * chips wrap, labels stay one line, touch targets stay >= 48dp.
 * Also pins the Android 12+ splash to the approved logo lockup
 * instead of the enlarged launcher "Ub" icon.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class UiAuditLayoutTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @OptIn(ExperimentalLayoutApi::class)
    private fun renderChipScene(persian: Boolean, dark: Boolean) {
        RuntimeEnvironment.setQualifiers(if (persian) "+fa" else "+en")
        // Freeze the clock so captureToImage does not wait forever
        // on the switch/press springs.
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(density = 1f, fontScale = 1.3f),
                LocalLayoutDirection provides
                    if (persian) LayoutDirection.Rtl else LayoutDirection.Ltr
            ) {
                UnbarTheme(
                    themeMode = if (dark) AppThemeMode.DARK else AppThemeMode.LIGHT,
                    persian = persian
                ) {
                    Column(
                        modifier = Modifier
                            .width(320.dp)
                            .background(MaterialTheme.colorScheme.background)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Per-app routing chips (288dp inner width).
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            UnbarFilterChip(
                                selected = true,
                                onClick = {},
                                label = {
                                    Text(
                                        stringResource(R.string.per_app_bypass_selected),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            )
                            UnbarFilterChip(
                                selected = false,
                                onClick = {},
                                label = {
                                    Text(
                                        stringResource(R.string.per_app_only_selected),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            )
                            UnbarFilterChip(
                                selected = false,
                                onClick = {},
                                label = {
                                    Text(
                                        stringResource(R.string.per_app_system_apps),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            )
                        }
                        // Settings discovery chips (256dp card inner).
                        Box(Modifier.width(256.dp)) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                UnbarFilterChip(
                                    selected = true,
                                    onClick = {},
                                    label = {
                                        Text(
                                            stringResource(R.string.discovery_builtin),
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                )
                                UnbarFilterChip(
                                    selected = false,
                                    onClick = {},
                                    label = {
                                        Text(
                                            stringResource(R.string.discovery_custom),
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                )
                                UnbarFilterChip(
                                    selected = false,
                                    onClick = {},
                                    label = {
                                        Text(
                                            stringResource(R.string.discovery_import),
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                )
                            }
                        }
                        // Scan-transport chips locked while scanning:
                        // truly disabled, not just a no-op click.
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            UnbarFilterChip(
                                selected = true,
                                onClick = {},
                                enabled = false,
                                label = {
                                    Text(
                                        stringResource(R.string.scan_over_udp),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            )
                            UnbarFilterChip(
                                selected = false,
                                onClick = {},
                                enabled = false,
                                label = {
                                    Text(
                                        stringResource(R.string.scan_over_udp_tcp),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(stringResource(R.string.tcp_mode_label))
                            UnbarSwitch(checked = true, onCheckedChange = {})
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(stringResource(R.string.kill_switch_label))
                            UnbarSwitch(
                                checked = false,
                                onCheckedChange = {},
                                enabled = false
                            )
                        }
                        OutlinedButton(onClick = {}) {
                            Text(
                                stringResource(R.string.geo_files_update),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(600)
    }

    private fun assertOneLine(label: String) {
        val node = composeRule.onNodeWithText(label, useUnmergedTree = true)
            .fetchSemanticsNode()
        val results = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)
            ?.action?.invoke(results)
        assertTrue(
            "$label wrapped: ${results.firstOrNull()?.lineCount}",
            results.isNotEmpty() && results.all { it.lineCount == 1 }
        )
        val bounds = composeRule.onNodeWithText(label)
            .fetchSemanticsNode().boundsInRoot
        assertTrue("$label squeezed: $bounds", bounds.width > bounds.height)
        // Visual chip height stays the approved 32dp; Material's
        // minimumInteractiveComponentSize gives it a 48dp touch
        // area around that drawing (semantics bounds are visual).
        assertTrue("$label chip collapsed: $bounds", bounds.height >= 31f)
    }

    private fun capture(name: String) {
        // captureToImage times out under Robolectric here; draw the
        // activity decor view (native graphics) instead.
        val decor = composeRule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(
            decor.width.coerceAtLeast(1),
            decor.height.coerceAtLeast(1),
            Bitmap.Config.ARGB_8888
        )
        decor.draw(Canvas(bitmap))
        val file = File("/tmp/$name")
        FileOutputStream(file).use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    @Test
    fun chipRowsWrapWholePersianDarkNarrowLargeFont() {
        renderChipScene(persian = true, dark = true)
        listOf(
            "همه به‌جز انتخاب‌شده‌ها",
            "فقط انتخاب‌شده‌ها",
            "سیستم",
            "داخلی",
            "سفارشی",
            "وارد کردن"
        ).forEach(::assertOneLine)
        capture("unbar-ui-audit-fa-dark.png")
    }

    @Test
    fun chipRowsWrapWholeEnglishLightNarrowLargeFont() {
        renderChipScene(persian = false, dark = false)
        listOf("Bypass selected", "Only selected", "System", "Built-in", "Custom", "Import")
            .forEach(::assertOneLine)
        capture("unbar-ui-audit-en-light.png")
    }

    @Test
    fun disabledChipAndSwitchReportDisabled() {
        renderChipScene(persian = false, dark = false)
        val chip = composeRule.onNodeWithText("UDP").fetchSemanticsNode()
        assertTrue(
            "locked scan chip still enabled",
            chip.config.getOrNull(SemanticsProperties.Disabled) != null
        )
        // Both switches expose a 48dp target.
        val switches = composeRule.onAllNodes(
            androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(
                SemanticsProperties.ToggleableState
            )
        ).fetchSemanticsNodes()
        assertEquals(2, switches.size)
        switches.forEach { node ->
            assertTrue(
                "switch target < 48dp: ${node.boundsInRoot}",
                node.boundsInRoot.width >= 47f && node.boundsInRoot.height >= 47f
            )
        }
        assertTrue(
            "disabled switch still enabled",
            switches.any {
                it.config.getOrNull(SemanticsProperties.Disabled) != null
            }
        )
    }

    @Test
    fun splashUsesApprovedLogoLockupLightAndDark() {
        val context = RuntimeEnvironment.getApplication()
        fun splashIcon(qualifiers: String): Int {
            RuntimeEnvironment.setQualifiers(qualifiers)
            val theme = context.resources.newTheme()
            theme.applyStyle(R.style.Theme_Unbar, true)
            val value = TypedValue()
            val found = theme.resolveAttribute(
                android.R.attr.windowSplashScreenAnimatedIcon,
                value,
                true
            )
            assertTrue("splash icon attr missing for $qualifiers", found)
            return value.resourceId
        }
        assertEquals(R.drawable.splash_icon_light, splashIcon("+en-notnight-mdpi"))
        assertEquals(R.drawable.splash_icon_dark, splashIcon("+en-night-mdpi"))

        // Regression for the beta3 repeat-start defect: the splash
        // icon must be a single 288dp vector (not a layer-list the
        // OEM renderer can enlarge/mask), with the whole approved
        // lockup drawn inside the 192dp visible circle.
        listOf(R.drawable.splash_icon_light, R.drawable.splash_icon_dark)
            .forEach { id ->
                val drawable = context.getDrawable(id)
                assertTrue(
                    "splash icon is not a single vector: $drawable",
                    drawable is VectorDrawable
                )
                drawable!!
                assertEquals(288, drawable.intrinsicWidth)
                assertEquals(288, drawable.intrinsicHeight)
                val bitmap = Bitmap.createBitmap(288, 288, Bitmap.Config.ARGB_8888)
                drawable.setBounds(0, 0, 288, 288)
                drawable.draw(Canvas(bitmap))
                var minX = 288; var minY = 288; var maxX = -1; var maxY = -1
                var maxRadiusSq = 0
                for (y in 0 until 288) for (x in 0 until 288) {
                    if (android.graphics.Color.alpha(bitmap.getPixel(x, y)) > 0) {
                        if (x < minX) minX = x
                        if (y < minY) minY = y
                        if (x > maxX) maxX = x
                        if (y > maxY) maxY = y
                        val dx = x - 144; val dy = y - 144
                        val rSq = dx * dx + dy * dy
                        if (rSq > maxRadiusSq) maxRadiusSq = rSq
                    }
                }
                assertTrue("splash lockup missing/tiny: ${maxX-minX}x${maxY-minY}",
                    maxX - minX >= 143 && maxY - minY >= 58)
                // Visible-pixel geometry of the 148.48x64dp lockup box: the
                // drawn lockup itself is about 143x60dp, centred as
                // the Compose splash, centred horizontally and 30dp
                // above the canvas centre (logo centre y=114 of 288).
                assertTrue(
                    "splash lockup geometry drifted: x=$minX..$maxX y=$minY..$maxY",
                    kotlin.math.abs((minX + maxX) / 2.0 - 143.5) <= 2.0 &&
                        kotlin.math.abs((minY + maxY) / 2.0 - 113.5) <= 2.0 &&
                        maxX - minX in 143..148 &&
                        maxY - minY in 58..62
                )
                assertTrue(
                    "splash lockup escapes visible circle: r2=$maxRadiusSq",
                    maxRadiusSq <= 97 * 97
                )
            }
    }
}
