// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import androidx.activity.ComponentActivity
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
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
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The whole app with a keyboard (#342): the Tab key goes through the top bar, the page and the tab
 * bar, with the standard bars on a wide window through the rail first, and no item it stops at is
 * under a bar, the chips of an activity or the header of a month, forwards and backwards.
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
    val locales = LocaleRule()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private lateinit var inputMode: InputModeManager

    @Test
    fun nothingHidesUnderTheStandardBar() = walkMe("use_translucent_bars=off")

    @Test
    fun nothingHidesUnderTheTranslucentBars() = walkMe("use_translucent_bars=on")

    @Test
    @Config(fontScale = 2f)
    fun nothingHidesUnderTheStandardBarWithLargeText() = walkMe("use_translucent_bars=off")

    @Test
    @Config(fontScale = 2f)
    fun nothingHidesUnderTheTranslucentBarsWithLargeText() = walkMe("use_translucent_bars=on")

    /** All the way round on Me, forwards and backwards. */
    private fun walkMe(settings: String) {
        open(TopLevelDestination.Me, settings) { shows(string(R.string.fitness_vo2_show_earlier)) }
        val down = round()
        assertOrder(down, Zone.TopBar, Zone.Page, Zone.Tabs)
        assertClear(down)
        // To the end once more, so the whole page is above, and back up to the top bar.
        until(Zone.Tabs)
        val up = until(Zone.TopBar, back = true)
        assertClear(up)
        assertEquals("the same stops both ways", page(down), page(up).reversed())
    }

    /** The other days are beside the shown one, and the focus never goes there. */
    @Test
    fun aPageOfDaysLeadsToTheTabBar() = walkToday("use_translucent_bars=off")

    @Test
    fun aPageOfDaysLeadsToTheTranslucentTabBar() {
        walkToday("use_translucent_bars=on")
        assertClear(round(back = true))
    }

    private fun walkToday(settings: String) {
        open(TopLevelDestination.Today, settings) { shows(string(R.string.today_steps_title)) }
        val stops = round()
        assertOrder(stops, Zone.TopBar, Zone.Page, Zone.Tabs)
        assertClear(stops)
    }

    @Test
    @Config(qualifiers = "en-rUS-w900dp-h1200dp-mdpi")
    fun aRailComesBeforeTheTopBar() {
        open(TopLevelDestination.Today, "use_translucent_bars=off") {
            shows(string(R.string.today_steps_title))
        }
        val stops = round()
        assertEquals("the keyboard starts on the rail", Zone.Tabs, stops.first().zone)
        assertOrder(stops, Zone.Tabs, Zone.TopBar, Zone.Page)
    }

    @Test
    fun aRowOfTheListStaysClearOfTheMonthsHeader() =
        walkActivities("use_translucent_bars=off", LIST_STOPS)

    @Test
    fun aRowOfTheListStaysClearOfTheTranslucentBars() =
        walkActivities("use_translucent_bars=on", LIST_STOPS / 2)

    private fun walkActivities(settings: String, presses: Int) {
        open(TopLevelDestination.Activities, settings) { shows(string(R.string.nav_activities)) }
        assertClear(walk(presses))
        assertClear(walk(presses, back = true))
    }

    @Test
    fun aCardStaysClearOfTheChipsOfTheLaps() = walkLaps("use_translucent_bars=off")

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
        assertClear(round())
        assertClear(round(back = true))
    }

    // ------------------------------------------------------------------ the app

    private fun open(tab: TopLevelDestination, settings: String, loaded: () -> Boolean) =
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
            SaltboardRoot(app.container, route)
        }
        compose.settleUntil(SETTLE_STEPS, "the screen, loaded") {
            loaded() && !compose.showsLoading()
        }
        compose.runOnUiThread { inputMode.requestInputMode(InputMode.Keyboard) }
        // The system gives the focus to an item at the top.
        compose.settle(SCROLL_STEPS)
    }

    private fun shows(text: String) = compose.shows(text)

    private fun string(id: Int): String = compose.activity.getString(id)

    // ------------------------------------------------------------------ the walk

    private enum class Zone { TopBar, Page, Tabs }

    /**
     * An item with the focus, where it is, and where the free part of the page lies at that moment:
     * from [top], the end of what is over the item, to [bottom], where the lower bars start.
     */
    private data class Stop(
        val name: String,
        val zone: Zone,
        val bounds: Rect,
        val top: Float,
        val bottom: Float,
    )

    /**
     * From the item with the focus with every press of the Tab key until it is back on the same bar
     * or on the page, where a long list goes on from the items it shows.
     */
    private fun round(back: Boolean = false): List<Stop> {
        val stops = mutableListOf(checkNotNull(focused()) { "nothing has the focus" })
        while (true) {
            val next = press(back)
            val home = stops.first().zone
            if (next.zone == home && stops.last().zone != home) return stops
            stops += next
            assertTrue("never back: ${stops.report()}", stops.size < MAX_STOPS)
        }
    }

    /** The items up to the first one of [zone]. */
    private fun until(zone: Zone, back: Boolean = false): List<Stop> {
        val stops = mutableListOf<Stop>()
        while (stops.lastOrNull()?.zone != zone) {
            stops += press(back)
            assertTrue("never there: ${stops.report()}", stops.size < MAX_STOPS)
        }
        return stops
    }

    /** The items the next [presses] of the Tab key go to. */
    private fun walk(presses: Int, back: Boolean = false): List<Stop> =
        List(presses) { press(back) }

    private fun press(back: Boolean): Stop {
        compose.onRoot().performKeyInput {
            if (back) withKeyDown(Key.ShiftLeft) { pressKey(Key.Tab) } else pressKey(Key.Tab)
        }
        compose.settle(SCROLL_STEPS)
        return checkNotNull(focused()) { "the focus is lost" }
    }

    private fun focused(): Stop? {
        val node = nodes(isFocused()).lastOrNull() ?: return null
        val path = generateSequence(node) { it.parent }
        val zone = when {
            path.any(TabLabelChecks.IS_TAB::matches) -> Zone.Tabs
            path.any { it.scrollsDown() } -> Zone.Page
            else -> Zone.TopBar
        }
        val window = compose.onRoot().fetchSemanticsNode().boundsInRoot
        val bounds = node.wholeBounds
        val bars = nodes(hasClickAction()).filter { bar -> bar.isOnABar() }.map { it.wholeBounds }
        val stuck = (chips() + months()).filter { part -> path.none { it.id == part.id } }
            .map { it.wholeBounds }
            // Under or behind it, not above it.
            .filter { bounds.bottom > it.top + SLACK }
        val above = bars.filter { it.center.y < window.center.y } + stuck
        return Stop(
            node.name(),
            zone,
            bounds,
            top = above.maxOfOrNull { it.bottom }?.coerceAtLeast(0f) ?: 0f,
            bottom = bars.filter { it.center.y > window.center.y }.minOfOrNull { it.top }
                ?: window.bottom,
        )
    }

    /** On the top bar, on a tab bar below the page, or the Share button of an activity. */
    private fun SemanticsNode.isOnABar(): Boolean =
        generateSequence(this) { it.parent }.none { it.scrollsDown() }

    private fun chips() =
        nodes(SemanticsMatcher.expectValue(SemanticsProperties.TestTag, SCOPE_CHIPS_TAG))

    private fun months() =
        nodes(isHeading()).filter { !it.isOnABar() && MONTH.containsMatchIn(it.name()) }

    private fun SemanticsNode.scrollsDown() = SemanticsProperties.VerticalScrollAxisRange in config

    private fun nodes(matcher: SemanticsMatcher): List<SemanticsNode> =
        compose.onAllNodes(matcher, useUnmergedTree = true).fetchSemanticsNodes()
            // A bar that is not there is measured, but not placed.
            .filter { it.layoutInfo.isPlaced }

    private fun SemanticsNode.name(): String {
        val own = config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull()
            ?: config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text
        return own ?: children.map { it.name() }.firstOrNull { it.isNotEmpty() }.orEmpty()
    }

    // ------------------------------------------------------------------ the rules

    private fun page(stops: List<Stop>) = stops.filter { it.zone == Zone.Page }.map { it.name }

    /** The round of [stops], from the first of [zones] on, goes through each of them once. */
    private fun assertOrder(stops: List<Stop>, vararg zones: Zone) {
        val walked = stops.map { it.zone }
        val from = walked.indices.firstOrNull { i ->
            walked[i] == zones.first() && walked[(i - 1).mod(walked.size)] != zones.first()
        } ?: 0
        val round = walked.drop(from) + walked.take(from)
        val runs = round.filterIndexed { i, zone -> i == 0 || round[i - 1] != zone }
        assertEquals(stops.report(), zones.toList(), runs)
    }

    /**
     * No stop on the page lies under what covers it. One that is higher than the free part of the
     * page is at least in it.
     */
    private fun assertClear(stops: List<Stop>) =
        stops.filter { it.zone == Zone.Page }.forEach { stop ->
            val fits = stop.bounds.height <= stop.bottom - stop.top
            val clear = if (fits) {
                stop.bounds.top >= stop.top - SLACK && stop.bounds.bottom <= stop.bottom + SLACK
            } else {
                stop.bounds.top < stop.bottom && stop.bounds.bottom > stop.top
            }
            assertTrue("${stop.name} is covered: ${stops.report()}", clear)
        }

    private fun List<Stop>.report() = joinToString("\n", prefix = "\n") {
        "${it.zone} ${it.name.take(NAME_CHARS)} at ${it.bounds.top}..${it.bounds.bottom}, " +
            "free ${it.top}..${it.bottom}"
    }

    private companion object {
        const val SETTLE_STEPS = 40

        /** Long enough for a page to scroll to the next item. */
        const val SCROLL_STEPS = 10
        const val MAX_STOPS = 60
        const val LIST_STOPS = 28
        const val NAME_CHARS = 40

        /** Rounding to whole pixels. */
        const val SLACK = 1.5f

        /** The header of a month: "December 2026". */
        val MONTH = Regex("^[A-Z][a-z]+ 20\\d\\d")
    }
}
