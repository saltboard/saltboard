// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.navigation

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import io.github.saltboard.BuildConfig
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.ui.titleRes
import io.github.saltboard.qa.QaDataSet
import io.github.saltboard.qa.QaStart
import io.github.saltboard.qa.QaState
import io.github.saltboard.qa.SyntheticApp
import io.github.saltboard.testing.LocaleRule
import io.github.saltboard.testing.settle
import io.github.saltboard.testing.settleUntil
import io.github.saltboard.testing.shows
import io.github.saltboard.testing.showsLoading
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The Me tab in the whole app, with accounts of every age: what each shows, the way to the settings
 * that only this tab has and that name the commit of the build, the list of all metrics and the way
 * back, and "Show weight" off. The window is tall, so every card is composed.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    application = android.app.Application::class,
    qualifiers = "en-rUS-w411dp-h2400dp-mdpi",
)
class MeTabTest {
    @get:Rule
    val locales = LocaleRule()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun sixYearsHaveAChartAndTheWayToTheYearsBefore() {
        open(QaDataSet.Vo2MaxSixYears)
        waitFor("VO2max, running")
        assertShown("Dots are estimates, lines the typical value per year", "Show earlier")
        assertShown("Fitness age", "Resting HR", "Weight", "All metrics")
        // The sleep has a row among the changes, but no tile.
        assertMissing("average of 28 nights", LEARNING)
    }

    @Test
    fun theFirstNineDaysHaveTheStepsAndWhatIsStillMissing() {
        open(QaDataSet.NineDays)
        waitFor(LEARNING)
        assertShown("average of 9 full days", "Learning your usual, 9 of 14 days")
        assertShown("Resting HR", "Sleep", "All metrics")
        assertMissing("VO2max, running", "Show earlier")
    }

    @Test
    fun threeWeeksHaveANumberAndNoChart() {
        open(QaDataSet.ThreeWeeks)
        waitFor("VO2max, running")
        assertShown(LEARNING, "After about three weeks of nights, 20 of 21 so far")
        assertMissing("Dots are estimates", "Higher or lower than your usual")
    }

    @Test
    fun aYearHasAChart() {
        open(QaDataSet.OneYear)
        waitFor("VO2max, running")
        assertTrue(compose.shows("Dots are estimates", substring = true))
        assertMissing(LEARNING)
    }

    @Test
    fun aWatchWithoutVo2MaxKeepsTheStepsAndHasNoLearningCard() {
        open(QaDataSet.NoVo2Max)
        waitFor("average of 14 full days")
        assertShown("Fitness age", "Resting HR")
        assertMissing("VO2max, running", LEARNING)
    }

    /** Every group, both references, and the last of 36 months among the others. */
    @Test
    fun changingWeeksShowEveryGroupAndTheOwnMonths() {
        open(QaDataSet.ChangingMonths)
        waitFor(CHANGES)
        assertShown("Improving", "Higher than usual", "Lower than usual", "Steady")
        assertShown("Below the reference", "Floors", "Intensity")
        assertTrue(compose.shows("35 months before", substring = true))
        // The activities have not been read on this phone.
        assertMissing("Running")
    }

    @Test
    fun fiveMonthsAreComparedAndTooFewForOwnMonths() {
        open(QaDataSet.FiveMonths)
        waitFor(CHANGES)
        assertShown("Steady")
        assertFalse(compose.shows(OWN_MONTHS, substring = true))
    }

    @Test
    fun whatAWatchDoesNotMeasureIsNotThere() {
        open(QaDataSet.NoFloors)
        waitFor(CHANGES)
        assertTrue(compose.shows(OWN_MONTHS, substring = true))
        assertMissing("Floors")
    }

    @Test
    fun theFirstWeeksHaveNeither() {
        open(QaDataSet.NineDays)
        waitFor(LEARNING)
        assertMissing(CHANGES, "Below the reference")
        assertFalse(compose.shows(OWN_MONTHS, substring = true))
    }

    @Test
    fun offlineTheSavedNumbersStay() {
        open(QaDataSet.TypicalDay, QaState.Offline)
        waitFor("VO2max, running")
        assertTrue(compose.shows("Offline", substring = true))
    }

    @Test
    fun onlyMeOpensTheSettings() {
        val app = open(QaDataSet.TypicalDay)
        waitFor("VO2max, running")
        gear().assertCountEquals(1)
        gear()[0].performClick()
        waitFor(string(R.string.settings_contributors))
        // The commit the build comes from, after the time of the build.
        val commit = string(R.string.settings_build).substringAfter("%1\$s")
            .replace("%2\$s", BuildConfig.GIT_SHA)
        assertTrue(commit, compose.shows(commit, substring = true))
        back()
        waitFor("VO2max, running")
        tab(TopLevelDestination.Me).assertIsSelected()
        (TopLevelDestination.entries - TopLevelDestination.Me).forEach {
            tab(it).performClick()
            compose.settleUntil(STEPS, "$it") { !compose.showsLoading() }
            gear().assertCountEquals(0)
        }
        compose.settleUntil(steps = 0, "the tab, stored") {
            runBlocking { app.container.preferences.lastTab.first() == "Activities" }
        }
    }

    @Test
    fun allMetricsListsEveryDetailAndLeadsThereAndBack() {
        open(QaDataSet.TypicalDay)
        openAllMetrics()
        val names = DetailMetric.entries.map { string(it.titleRes()) }
        assertEquals(emptyList<String>(), names.filterNot { compose.shows(it) })
        val hrv = hasContentDescription(string(DetailMetric.Hrv.titleRes()), substring = true)
        compose.onAllNodes(hrv)[0].performClick()
        waitFor("30D")
        back()
        waitFor(string(R.string.topic_heart))
        back()
        waitFor("VO2max, running")
    }

    @Test
    fun showWeightOffHidesItHereAndInAllMetrics() {
        open(QaDataSet.TypicalDay, settings = "show_weight=off")
        waitFor("VO2max, running")
        assertMissing("Weight")
        openAllMetrics()
        assertShown("Steps", "Fitness age")
        assertMissing("Weight", string(R.string.topic_body))
    }

    private fun open(
        dataSet: QaDataSet,
        state: QaState = QaState.Loaded,
        settings: String = "",
    ): SyntheticApp {
        val app = SyntheticApp(compose.activity, dataSet, state)
        app.applySettings(QaStart(TopLevelDestination.Me), settings)
        compose.mainClock.autoAdvance = false
        compose.setContent { SaltboardRoot(app.container) }
        return app
    }

    private fun openAllMetrics() {
        waitFor("All metrics")
        compose.onAllNodes(hasContentDescription("All metrics", substring = true))[0].performClick()
        waitFor(string(R.string.topic_heart))
    }

    private fun waitFor(text: String) = compose.settleUntil(STEPS, "\"$text\", loaded") {
        compose.shows(text) && !compose.showsLoading()
    }

    private fun assertShown(vararg texts: String) =
        assertEquals("not shown", emptyList<String>(), texts.filterNot { compose.shows(it) })

    private fun assertMissing(vararg texts: String) =
        assertEquals("shown", emptyList<String>(), texts.filter { compose.shows(it) })

    private fun gear() = compose.onAllNodes(hasContentDescription(string(R.string.settings_title)))

    private fun tab(destination: TopLevelDestination) =
        compose.onNode(TabLabelChecks.IS_TAB and hasText(string(destination.label)))

    private fun back() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.settle(STEPS)
    }

    private fun string(id: Int): String = compose.activity.getString(id)

    private companion object {
        const val STEPS = 20
        const val CHANGES = "Over the last months"
        const val OWN_MONTHS = "You among your own months"
        const val LEARNING = "Your watch is still getting to know you"
    }
}
