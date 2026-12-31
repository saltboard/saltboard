// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import io.github.saltboard.qa.QaDataSet
import io.github.saltboard.qa.QaScroll
import io.github.saltboard.qa.QaScroller
import io.github.saltboard.qa.SyntheticApp
import io.github.saltboard.testing.LocaleRule
import io.github.saltboard.testing.settle
import io.github.saltboard.testing.settleUntil
import io.github.saltboard.testing.shows
import io.github.saltboard.testing.showsLoading
import io.github.saltboard.testing.wholeBounds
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
 * The whole app with each tab bar at 200 % font: on every tab, scrolled to the end, the last text
 * of the screen stands clear of the bar, and the bar is still where it was, with all its tabs.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    application = android.app.Application::class,
    qualifiers = "en-rUS-w360dp-h800dp-xhdpi",
)
class TabBarsRenderTest {
    @get:Rule
    val locales = LocaleRule()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun theStandardBarStaysAndCoversNothing() = checkEveryTab("use_translucent_bars=off")

    @Test
    fun theTranslucentBarStaysAndCoversNothing() = checkEveryTab("use_translucent_bars=on")

    private fun checkEveryTab(settings: String) {
        RuntimeEnvironment.setFontScale(2f)
        // Five months: the end of a list of years is too many windows away at this font size.
        val app = SyntheticApp(compose.activity, QaDataSet.FiveMonths)
        app.applySettings(settings = settings)
        compose.mainClock.autoAdvance = false
        compose.setContent { SaltboardRoot(app.container) }
        compose.settleUntil(SETTLE_STEPS, "the tabs") { compose.shows(name(DESTINATIONS.last())) }
        val before = DESTINATIONS.map { tab(it).fetchSemanticsNode().wholeBounds }
        DESTINATIONS.forEach { destination ->
            tab(destination).performClick()
            compose.settleUntil(SETTLE_STEPS, "$destination, loaded") { !compose.showsLoading() }
            tab(destination).assertIsSelected()
            QaScroller(compose, compose::settle).scrollTo(QaScroll.End)
            val after = DESTINATIONS.map { tab(it).fetchSemanticsNode().wholeBounds }
            assertEquals("$destination: the bar moved", before, after)
            assertClear(destination, after)
        }
    }

    /** No text of the shown page reaches below the top of the bar's [tabs]. */
    private fun assertClear(destination: TopLevelDestination, tabs: List<Rect>) {
        val window = compose.onRoot().fetchSemanticsNode().boundsInRoot
        val top = tabs.minOf { it.top }
        val lowest = compose.onAllNodes(IN_THE_LIST, useUnmergedTree = true).fetchSemanticsNodes()
            // A pager's neighbouring pages lie beside the window.
            .filter { it.wholeBounds.left >= 0f && it.wholeBounds.right <= window.right }
            .maxBy { it.wholeBounds.bottom }
        val bottom = lowest.wholeBounds.bottom
        assertTrue("$destination: ${lowest.text()} ends at $bottom, bar at $top", bottom <= top)
    }

    private fun tab(destination: TopLevelDestination) =
        compose.onNode(TabLabelChecks.IS_TAB and hasText(name(destination)))

    private fun name(destination: TopLevelDestination): String =
        compose.activity.getString(destination.label)

    private fun SemanticsNode.text() = config.getOrNull(SemanticsProperties.Text)

    private companion object {
        const val SETTLE_STEPS = 40
        val DESTINATIONS = TopLevelDestination.entries

        /** A text inside a vertically scrolling list: not one of a bar. */
        val IN_THE_LIST = SemanticsMatcher("text in a list") { node ->
            node.config.contains(SemanticsProperties.Text) &&
                generateSequence(node.parent) { it.parent }.any {
                    it.config.contains(SemanticsProperties.VerticalScrollAxisRange)
                }
        }
    }
}
