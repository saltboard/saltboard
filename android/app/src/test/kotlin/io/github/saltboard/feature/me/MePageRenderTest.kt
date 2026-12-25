// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.me

import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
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
 * Me in the whole app on a usual phone: what its first screen holds, what it shows at night, and what
 * a finger does on the dots of the own months.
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
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun open(
        state: QaState,
        route: Any? = null,
        dataSet: QaDataSet = QaDataSet.TypicalDay,
    ) {
        val app = SyntheticApp(compose.activity, dataSet, state)
        app.applySettings(QaStart(TopLevelDestination.Me))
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
    fun theTilesAreWholeOnTheFirstScreen() {
        open(QaState.Loaded)
        compose.settleUntil(SETTLE_STEPS, "the tiles of Me") {
            compose.shows("Dots are estimates", substring = true) &&
                cards(RESTING_HR).isNotEmpty() && cards(FITNESS_AGE).isNotEmpty()
        }
        val window = compose.onRoot().fetchSemanticsNode().boundsInRoot
        val density = compose.density.density
        val free = window.height / density - TAB_BAR_DP - SYSTEM_BARS_DP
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

    /** A tap and a drag along the dots name the month under the finger; up and down is the page's. */
    @Test
    fun theDotsNameAMonthAndLeaveThePageItsScroll() {
        open(QaState.Loaded, dataSet = QaDataSet.ChangingMonths)
        compose.settleUntil(SETTLE_STEPS, "Me") { cards(RESTING_HR).isNotEmpty() }
        QaScroller(compose, compose::settle).scrollTo(QaScroll.parse("own-months"))
        compose.settleUntil(0, "the own months") { cards(OWN_MONTHS).isNotEmpty() }
        val place = scrolled()
        val newest = month()

        onTheDots { click(it) }
        val lowest = month()
        assertNotEquals("a tap at the low end", newest, lowest)
        onTheDots { start ->
            down(start)
            repeat(DRAG_FRAMES) { moveBy(Offset(width * 0.8f / DRAG_FRAMES, 0f)) }
            up()
        }
        val highest = month()
        assertTrue("$highest after $lowest", highest !in listOf(lowest, newest))
        assertEquals("the page stayed", place, scrolled(), 0f)

        onTheDots { start ->
            down(start)
            repeat(DRAG_FRAMES) { moveBy(Offset(0f, 100.dp.toPx() / DRAG_FRAMES)) }
            repeat(DRAG_FRAMES) { moveBy(Offset.Zero) }
            up()
        }
        assertTrue("$place, then ${scrolled()}", scrolled() < place)
        assertEquals("a scroll names no other month", highest, month())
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

    /** How far the page is scrolled, px. */
    private fun scrolled(): Float = compose.onNode(
        SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange),
    ).fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()

    private companion object {
        const val SETTLE_STEPS = 20
        const val DRAG_FRAMES = 20
        const val OWN_MONTHS = "You among your own months"
        const val RESTING_HR = "Resting heart rate, "
        const val FITNESS_AGE = "Fitness age, 35 years"

        /** The tab bar, and the status and gesture bars of a usual phone, in dp. */
        const val TAB_BAR_DP = 64
        const val SYSTEM_BARS_DP = 60
    }
}
