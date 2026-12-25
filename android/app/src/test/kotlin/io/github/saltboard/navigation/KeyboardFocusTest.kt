// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import androidx.activity.ComponentActivity
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.withKeyDown
import io.github.saltboard.R
import io.github.saltboard.feature.activitydetail.SCOPE_CHIPS_TAG
import io.github.saltboard.qa.QaDataSet
import io.github.saltboard.qa.QaScreen
import io.github.saltboard.qa.QaStart
import io.github.saltboard.qa.ScreenshotRenderTest
import io.github.saltboard.qa.SyntheticApp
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
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The whole app with a keyboard (#342): the Tab key goes through the top bar, the page and the tab
 * bar, on a wide window through the rail first, and no item it stops at is under a bar, the chips of
 * an activity or the header of a month, forwards and backwards.
 */
@OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    application = android.app.Application::class,
    qualifiers = "en-rUS-w411dp-h891dp-mdpi",
)
class KeyboardFocusTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var inputMode: InputModeManager
    private lateinit var focus: FocusManager

    @Test
    fun nothingHidesUnderTheStandardBar() = walkMe(settings = "")

    @Test
    fun nothingHidesUnderTheTranslucentBars() = walkMe("use_translucent_bars=on")

    @Test
    @Config(fontScale = 2f)
    fun nothingHidesUnderTheStandardBarWithLargeText() = walkMe(settings = "")

    @Test
    @Config(fontScale = 2f)
    fun nothingHidesUnderTheTranslucentBarsWithLargeText() = walkMe("use_translucent_bars=on")

    /** Me from its first stop to the tab bar and back. */
    private fun walkMe(settings: String) {
        open(TopLevelDestination.Me, settings) { shows(string(EARLIER)) }
        val down = walk(Key.Tab, until = { it.zone == Zone.Tabs })
        assertOrder(down, Zone.TopBar, Zone.Page, Zone.Tabs)
        assertClear(down)
        val up = walk(Key.Tab, back = true, until = { it.zone == Zone.TopBar })
        assertOrder(up, Zone.Page, Zone.TopBar)
        assertClear(up)
        assertEquals("the page has the same stops both ways", names(down), names(up).reversed())
    }

    /** The pages of the other days are beside the shown one, and the focus never goes there. */
    @Test
    fun aPageOfDaysLeadsToTheTabBar() {
        open(TopLevelDestination.Today) { shows(string(R.string.today_steps_title)) }
        val stops = walk(Key.Tab, until = { it.zone == Zone.Tabs })
        assertOrder(stops, Zone.TopBar, Zone.Page, Zone.Tabs)
        assertClear(stops)
    }

    @Test
    @Config(qualifiers = "en-rUS-w900dp-h1200dp-mdpi")
    fun aRailComesFirst() {
        open(TopLevelDestination.Me) { shows(string(EARLIER)) }
        val stops = walk(Key.Tab, until = { it.zone == Zone.Page })
        assertOrder(stops, Zone.Tabs, Zone.TopBar, Zone.Page)
    }

    @Test
    fun aRowOfTheListStaysClearOfTheMonthsHeader() {
        open(TopLevelDestination.Activities) { shows(string(R.string.nav_activities)) }
        val down = walk(Key.Tab, until = { it.zone == Zone.Page }, more = LIST_STOPS)
        assertClear(down)
        val up = walk(Key.Tab, back = true, until = { it.zone == Zone.TopBar })
        assertClear(up)
    }

    @Test
    fun aCardStaysClearOfTheChipsOfTheLaps() = walkLaps(settings = "")

    @Test
    @Config(fontScale = 2f)
    fun aCardStaysClearOfTheChipsWithLargeText() = walkLaps("use_translucent_bars=on")

    private fun walkLaps(settings: String) {
        val app = app(settings, TopLevelDestination.Activities, QaDataSet.RunWithLaps)
        val detail = ScreenshotRenderTest.launchRoute(
            QaScreen.parse("activity-detail"),
            app.account,
        )
        show(app, detail) { shows(string(R.string.act_stat_avg_pace)) }
        val down = walk(Key.Tab, until = { it.name == string(R.string.share_action) })
        assertClear(down)
        val up = walk(Key.Tab, back = true, until = { it.zone == Zone.TopBar })
        assertClear(up)
    }

    // ------------------------------------------------------------------ the app

    private fun open(tab: TopLevelDestination, settings: String = "", loaded: () -> Boolean) =
        show(app(settings, tab), route = null, loaded)

    private fun app(
        settings: String,
        tab: TopLevelDestination,
        dataSet: QaDataSet = QaDataSet.TypicalDay,
    ) = SyntheticApp(compose.activity, dataSet).apply { applySettings(QaStart(tab), settings) }

    private fun show(app: SyntheticApp, route: Any?, loaded: () -> Boolean) {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            inputMode = LocalInputModeManager.current
            focus = LocalFocusManager.current
            SaltboardRoot(app.container, route)
        }
        compose.settleUntil(SETTLE_STEPS, "the screen, loaded") {
            loaded() && !compose.showsLoading()
        }
        compose.runOnUiThread { inputMode.requestInputMode(InputMode.Keyboard) }
        compose.settle(1)
        // The system gives the focus to the item at the top; every walk starts without one.
        compose.runOnUiThread { focus.clearFocus(force = true) }
        compose.settle(1)
    }

    private fun shows(text: String) = compose.shows(text)

    private fun string(id: Int): String = compose.activity.getString(id)

    // ------------------------------------------------------------------ the walk

    private enum class Zone { TopBar, Page, Tabs }

    /** An item with the focus: where it is, and what lies over the page at that moment. */
    private data class Stop(
        val name: String,
        val zone: Zone,
        val bounds: Rect,
        val covers: Map<String, Rect>,
    )

    /**
     * Presses [key] until the item with the focus is [until], then [more] times, and returns every
     * item on the way.
     */
    private fun walk(
        key: Key,
        back: Boolean = false,
        more: Int = 0,
        until: (Stop) -> Boolean,
    ): List<Stop> {
        val stops = mutableListOf<Stop>()
        var left = more
        while (stops.lastOrNull()?.let(until) != true || left-- > 0) {
            assertTrue("never there: ${stops.report()}", stops.size < MAX_STOPS)
            compose.onRoot().performKeyInput {
                if (back) withKeyDown(Key.ShiftLeft) { pressKey(key) } else pressKey(key)
            }
            compose.settle(SCROLL_STEPS)
            stops += checkNotNull(focused()) { "no focus after ${stops.report()}" }
        }
        return stops
    }

    private fun focused(): Stop? {
        val node = compose.onAllNodes(isFocused(), useUnmergedTree = true)
            .fetchSemanticsNodes().lastOrNull() ?: return null
        val isTab = generateSequence(node) { it.parent }.any(TabLabelChecks.IS_TAB::matches)
        val zone = when {
            isTab -> Zone.Tabs
            generateSequence(node) { it.parent }.any { it.scrollsDown() } -> Zone.Page
            else -> Zone.TopBar
        }
        return Stop(node.name(), zone, node.wholeBounds, covers(node))
    }

    private fun SemanticsNode.scrollsDown() = SemanticsProperties.VerticalScrollAxisRange in config

    /** The bars, the sticky chips and the headers of the months, unless [node] is on them. */
    private fun covers(node: SemanticsNode): Map<String, Rect> {
        val tabs = nodes(TabLabelChecks.IS_TAB)
        val chips = nodes(
            SemanticsMatcher.expectValue(SemanticsProperties.TestTag, SCOPE_CHIPS_TAG),
        )
        val months = nodes(isHeading()).filter { heading ->
            generateSequence(heading) { it.parent }.any { it.scrollsDown() } && isMonth(heading)
        }
        val share = nodes(hasText(string(R.string.share_action))).filter { button ->
            generateSequence(button) { it.parent }.none { it.scrollsDown() }
        }
        return (tabs + chips + months + share)
            // A bar that is not there is measured, but not placed.
            .filter { it.layoutInfo.isPlaced }
            .filter { cover -> generateSequence(node) { it.parent }.none { it.id == cover.id } }
            .associate { "${it.name()} ${it.id}" to it.wholeBounds }
    }

    private fun isMonth(node: SemanticsNode) = MONTH.containsMatchIn(node.name())

    private fun nodes(matcher: SemanticsMatcher): List<SemanticsNode> =
        compose.onAllNodes(matcher, useUnmergedTree = true).fetchSemanticsNodes()

    private fun SemanticsNode.name(): String {
        val own = config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull()
            ?: config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text
        return own ?: children.map { it.name() }.firstOrNull { it.isNotEmpty() }.orEmpty()
    }

    // ------------------------------------------------------------------ the rules

    /** The page's stops of [stops], once each. */
    private fun names(stops: List<Stop>) = stops.filter { it.zone == Zone.Page }.map { it.name }

    /** [stops] go through [zones] one after the other and come back to none. */
    private fun assertOrder(stops: List<Stop>, vararg zones: Zone) {
        val walked = stops.map { it.zone }
        val runs = walked.filterIndexed { i, zone -> i == 0 || walked[i - 1] != zone }
        assertEquals(stops.report(), zones.toList(), runs)
    }

    /**
     * No stop lies under a cover or outside the window. One that is higher than the free part of the
     * page fills it instead.
     */
    private fun assertClear(stops: List<Stop>) {
        val window = compose.onRoot().fetchSemanticsNode().boundsInRoot
        val topBar = stops.filter { it.zone == Zone.TopBar && it.bounds.bottom < window.center.y }
            .maxOfOrNull { it.bounds.bottom } ?: 0f
        stops.filter { it.zone == Zone.Page }.forEach { stop ->
            val covers = stop.covers.values
            val bottom = covers.filter { it.top > window.center.y }.minOfOrNull { it.top }
                ?: window.bottom
            val top = covers.filter { it.bottom < window.center.y && it.isStuckOver(stop) }
                .maxOfOrNull { it.bottom }?.coerceAtLeast(topBar) ?: topBar
            val hidden = stop.bounds.top < top - SLACK || stop.bounds.bottom > bottom + SLACK
            val fits = stop.bounds.height <= bottom - top
            assertTrue(
                "$top to $bottom is free, ${stop.name}: ${stops.report()}",
                !(hidden && fits),
            )
            if (!fits) {
                assertTrue(
                    "$top to $bottom is free, ${stop.name} is not in it: ${stops.report()}",
                    stop.bounds.top < bottom && stop.bounds.bottom > top,
                )
            }
        }
    }

    /** Whether [stop] is under or behind these chips or this header, not above them. */
    private fun Rect.isStuckOver(stop: Stop) = stop.bounds.bottom > top + SLACK

    private fun List<Stop>.report() = joinToString("\n", prefix = "\n") {
        "${it.zone} ${it.name.take(NAME_CHARS)} ${it.bounds.top}..${it.bounds.bottom} ${it.covers}"
    }

    private companion object {
        const val SETTLE_STEPS = 40

        /** Long enough for a page to scroll to the next item. */
        const val SCROLL_STEPS = 16
        const val MAX_STOPS = 80
        const val LIST_STOPS = 20
        const val NAME_CHARS = 40

        /** The button of the first card of Me, there once its data is. */
        val EARLIER = R.string.fitness_vo2_show_earlier

        /** Rounding to whole pixels. */
        const val SLACK = 1.5f

        /** The header of a month: "December 2026". */
        val MONTH = Regex("^[A-Z][a-z]+ 20\\d\\d")
    }
}
