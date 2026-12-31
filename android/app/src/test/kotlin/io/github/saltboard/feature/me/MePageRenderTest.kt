// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.me

import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.navigation.AllMetricsRoute
import io.github.saltboard.navigation.SaltboardRoot
import io.github.saltboard.navigation.TopLevelDestination
import io.github.saltboard.qa.QaDataSet
import io.github.saltboard.qa.QaScroll
import io.github.saltboard.qa.QaScroller
import io.github.saltboard.qa.QaStart
import io.github.saltboard.qa.QaState
import io.github.saltboard.qa.SyntheticApp
import io.github.saltboard.testing.LocaleRule
import io.github.saltboard.testing.settle
import io.github.saltboard.testing.settleUntil
import io.github.saltboard.testing.shows
import io.github.saltboard.testing.talkBackText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Me in the whole app on a usual phone: what its first screen holds, what it shows at night, and
 * what a finger does on the dots of the own months.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    application = android.app.Application::class,
    qualifiers = "en-rUS-w411dp-h914dp-xxhdpi",
)
class MePageRenderTest {
    @get:Rule
    val locales = LocaleRule()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun open(
        state: QaState,
        route: Any? = null,
        dataSet: QaDataSet = QaDataSet.TypicalDay,
        settings: String = "",
    ) {
        val app = SyntheticApp(compose.activity, dataSet, state)
        app.applySettings(QaStart(TopLevelDestination.Me), settings)
        compose.mainClock.autoAdvance = false
        compose.setContent { SaltboardRoot(app.container, route) }
    }

    /** The cards whose description starts with [spoken]. */
    private fun cards(spoken: String): List<SemanticsNode> =
        compose.onAllNodes(hasContentDescription(spoken, substring = true)).fetchSemanticsNodes()

    /**
     * Under the VO2max card with its chart, both tiles are whole above the tab bar, also with the
     * bars of the system, which the test's window has not got.
     */
    @Test
    fun theTilesAreWholeOnTheFirstScreen() =
        assertTilesAreWhole("use_translucent_bars=on", FLOATING_TAB_BAR_DP)

    @Test
    fun theTilesAreWholeAboveTheStandardTabBar() =
        assertTilesAreWhole("use_translucent_bars=off", STANDARD_TAB_BAR_DP)

    private fun assertTilesAreWhole(settings: String, tabBarDp: Int) {
        open(QaState.Loaded, settings = settings)
        compose.settleUntil(SETTLE_STEPS, "the tiles of Me") {
            compose.shows("Dots are estimates", substring = true) &&
                cards(RESTING_HR).isNotEmpty() && cards(FITNESS_AGE).isNotEmpty()
        }
        val window = compose.onRoot().fetchSemanticsNode().boundsInRoot
        val density = compose.density.density
        val free = window.height / density - tabBarDp - SYSTEM_BARS_DP
        for (name in listOf(RESTING_HR, FITNESS_AGE)) {
            val bottom = cards(name).minOf { it.boundsInRoot.bottom } / density
            assertTrue("$name ends at $bottom dp of $free", bottom <= free)
        }
    }

    /** Without a network the evening before is shown, dated, and the notice is no error page. */
    @Test
    fun afterMidnightWithoutANetworkTheEveningBeforeShowsWithItsDate() {
        open(QaState.AfterMidnight)
        compose.settleUntil(SETTLE_STEPS, "Me after midnight") {
            compose.shows("saved Dec 16", substring = true) && cards(RESTING_HR).isNotEmpty()
        }
        compose.settle(SETTLE_STEPS)
        assertTrue(compose.shows("VO2max, running"))
        assertTrue("the fitness age names its day", compose.shows("Updated Dec 16"))
        val strings = compose.activity
        for (id in listOf(R.string.hint_offline_title, R.string.action_retry, R.string.today_now)) {
            assertFalse(strings.getString(id), compose.shows(strings.getString(id)))
        }
    }

    /** The list calls the values of the evening before what they are. */
    @Test
    fun afterMidnightTheListOfAllMetricsNamesTheDay() {
        open(QaState.AfterMidnight, AllMetricsRoute)
        compose.settleUntil(SETTLE_STEPS, "all metrics after midnight") {
            cards("Body Battery, 55, Yesterday").isNotEmpty()
        }
        assertTrue(cards("Sleep, 7 hours").all { "Yesterday" in it.talkBackText() })
        assertTrue("no value is one of today", cards(", Today").isEmpty())
    }

    /**
     * A tap and a drag along the dots name the month under the finger; up and down is the page's.
     */
    @Test
    fun theDotsNameAMonthAndLeaveThePageItsScroll() {
        open(QaState.Loaded, dataSet = QaDataSet.ChangingMonths)
        compose.settleUntil(SETTLE_STEPS, "Me") { cards(RESTING_HR).isNotEmpty() }
        QaScroller(compose, compose::settle).scrollTo(QaScroll.parse("own-months"))
        compose.settleUntil(0, "the own months") { cards(OWN_MONTHS).isNotEmpty() }
        val place = cardTop()
        val newest = month()

        onTheDots { click(it) }
        val lowest = month()
        assertNotEquals("a tap at the low end", newest, lowest)
        onTheDots { start ->
            down(start)
            repeat(DRAG_FRAMES) { moveBy(Offset(width * 0.4f / DRAG_FRAMES, 0f)) }
            up()
        }
        val middle = month()
        assertTrue("$middle after $lowest", middle !in listOf(lowest, newest))
        assertEquals("the page stayed", place, cardTop(), 0f)

        onTheDots { start ->
            down(start)
            repeat(DRAG_FRAMES) { moveBy(Offset(0f, 100.dp.toPx() / DRAG_FRAMES)) }
            repeat(DRAG_FRAMES) { moveBy(Offset.Zero) }
            up()
        }
        assertTrue("$place, then ${cardTop()}", cardTop() > place)
        assertEquals("a scroll names no other month", middle, month())
    }

    /** What the card of the own months says of the named month: "November, 9,803 steps a day". */
    private fun month(): String =
        cards(OWN_MONTHS).single().config[SemanticsProperties.StateDescription]

    /** A touch that starts at the low end of the dots, which stand over the axis and its line. */
    private fun onTheDots(gesture: TouchInjectionScope.(Offset) -> Unit) {
        compose.onNode(hasContentDescription(OWN_MONTHS, substring = true)).performTouchInput {
            gesture(Offset(2.dp.toPx(), height - 70.dp.toPx()))
        }
        compose.settle(SETTLE_STEPS)
    }

    /** Where the card of the own months stands, px down the window: the page takes it along. */
    private fun cardTop(): Float = cards(OWN_MONTHS).single().positionInRoot.y

    private companion object {
        const val SETTLE_STEPS = 20
        const val DRAG_FRAMES = 20
        const val OWN_MONTHS = "You among your own months"
        const val RESTING_HR = "Resting heart rate, "
        const val FITNESS_AGE = "Fitness age, 35.4 years"

        /** The tab bars, the floating one with its gap to the gesture bar, in dp. */
        const val STANDARD_TAB_BAR_DP = 64
        const val FLOATING_TAB_BAR_DP = 72

        /** The status and gesture bars of a usual phone, in dp. */
        const val SYSTEM_BARS_DP = 60
    }
}
