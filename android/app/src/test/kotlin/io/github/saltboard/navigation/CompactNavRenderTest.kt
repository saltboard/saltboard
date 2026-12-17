// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The navigation bars on small phones (android/docs/design.md §4.1), rendered on Android 12
 * (API 31, the minSdk): at 320 dp only the selected tab keeps its label, the others are icons
 * named by their content description, and all four tabs fit with 48 dp touch targets; at 360 dp
 * and 100 % font every label shows; at 200 % font only the selected one does. Both looks: the M3E
 * short navigation bar and the floating tab bar. On a wide window the M3E navigation rail shows the
 * same four tabs, every one labelled.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31], application = android.app.Application::class)
class CompactNavRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    @Config(qualifiers = "w320dp-h640dp-mdpi")
    fun shortBarAt320dpLabelsOnlySelectedTab() {
        setNav(widthDp = 320) { Suite(SHORT_BAR) }
        assertOnlySelectedLabelled(widthDp = 320)
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp-mdpi")
    fun shortBarAt360dpLabelsEveryTab() {
        setNav(widthDp = 360) { Suite(SHORT_BAR) }
        TopLevelDestination.entries.forEach { compose.onNodeWithText(label(it)).assertExists() }
        assertTabsFit(widthDp = 360)
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp-mdpi")
    fun shortBarAt200PercentFontLabelsOnlySelectedTab() {
        setNav(widthDp = 360, fontScale = 2f) { Suite(SHORT_BAR) }
        assertOnlySelectedLabelled(widthDp = 360)
    }

    @Test
    @Config(qualifiers = "w320dp-h640dp-mdpi")
    fun floatingTabBarAt320dpLabelsOnlySelectedTab() {
        setNav(widthDp = 320) { FloatingTabBarSample() }
        assertOnlySelectedLabelled(widthDp = 320)
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp-mdpi")
    fun floatingTabBarAt360dpLabelsEveryTab() {
        setNav(widthDp = 360) { FloatingTabBarSample() }
        TopLevelDestination.entries.forEach { compose.onNodeWithText(label(it)).assertExists() }
        assertTabsFit(widthDp = 360)
    }

    @Test
    @Config(qualifiers = "w840dp-h640dp-mdpi")
    fun railOnAWideWindowLabelsEveryTab() {
        setNav(widthDp = 840) { Suite(NavigationSuiteType.WideNavigationRailCollapsed) }
        TopLevelDestination.entries.forEach { compose.onNodeWithText(label(it)).assertExists() }
        assertTabsFit(widthDp = 840)
    }

    /** The M3E navigation suite as the app draws it, as [type]. */
    @Composable
    private fun Suite(type: NavigationSuiteType) {
        NavigationSuiteScaffold(
            navigationItems = {
                SaltboardNavigationItems(current = SELECTED, navigationType = type, onTab = {})
            },
            navigationSuiteType = type,
        ) {
            Text("content")
        }
    }

    @Composable
    private fun FloatingTabBarSample() {
        FloatingTabBar(current = SELECTED, minimized = false, onSelect = {}, onExpand = {})
    }

    /** Renders [content] in a window [widthDp] wide (mdpi: 1 px = 1 dp) at [fontScale]. */
    private fun setNav(widthDp: Int, fontScale: Float = 1f, content: @Composable () -> Unit) {
        compose.setContent {
            CompositionLocalProvider(
                LocalWindowInfo provides FixedWindow(IntSize(widthDp, HEIGHT_DP)),
                LocalDensity provides Density(1f, fontScale),
            ) {
                MaterialTheme { content() }
            }
        }
        compose.waitForIdle()
    }

    private fun assertOnlySelectedLabelled(widthDp: Int) {
        compose.onNodeWithText(label(SELECTED)).assertExists()
        TopLevelDestination.entries.filter { it != SELECTED }.forEach {
            compose.onNodeWithText(label(it)).assertDoesNotExist()
            compose.onNodeWithContentDescription(label(it)).assertExists()
        }
        assertTabsFit(widthDp)
    }

    /** Four tabs, each at least 48 dp wide and inside the window. */
    private fun assertTabsFit(widthDp: Int) {
        val tabs = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected))
            .fetchSemanticsNodes()
        assertEquals(TABS, tabs.size)
        tabs.forEach { tab ->
            val bounds = tab.boundsInRoot
            assertTrue("tab $bounds narrower than 48 dp", bounds.width >= MIN_TOUCH_DP - 0.5f)
            val inside = bounds.left >= 0f && bounds.right <= widthDp
            assertTrue("tab $bounds outside $widthDp dp", inside)
        }
    }

    private fun label(destination: TopLevelDestination): String =
        compose.activity.getString(destination.label)

    /** A window of a fixed size: the width [io.github.saltboard.core.ui.windowWidthDp] reads. */
    private class FixedWindow(private val size: IntSize) : WindowInfo {
        override val isWindowFocused: Boolean = true
        override val containerSize: IntSize get() = size
    }

    private companion object {
        val SELECTED = TopLevelDestination.Today
        val SHORT_BAR = NavigationSuiteType.ShortNavigationBarCompact
        const val TABS = 4
        const val HEIGHT_DP = 640
        const val MIN_TOUCH_DP = 48f
    }
}
