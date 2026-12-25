// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.me

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import io.github.saltboard.R
import io.github.saltboard.navigation.AllMetricsRoute
import io.github.saltboard.navigation.SaltboardRoot
import io.github.saltboard.navigation.TopLevelDestination
import io.github.saltboard.qa.QaStart
import io.github.saltboard.qa.QaState
import io.github.saltboard.qa.SyntheticApp
import io.github.saltboard.testing.settle
import io.github.saltboard.testing.settleUntil
import io.github.saltboard.testing.shows
import io.github.saltboard.testing.talkBackText
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Me in the whole app on a usual phone: what its first screen holds, and what it shows at night.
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

    private fun open(state: QaState, route: Any? = null) {
        val app = SyntheticApp(compose.activity, state = state)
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

    private companion object {
        const val SETTLE_STEPS = 20
        const val RESTING_HR = "Resting heart rate, "
        const val FITNESS_AGE = "Fitness age, 35 years"

        /** The tab bar, and the status and gesture bars of a usual phone, in dp. */
        const val TAB_BAR_DP = 64
        const val SYSTEM_BARS_DP = 60
    }
}
