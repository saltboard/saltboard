// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import io.github.saltboard.R
import io.github.saltboard.navigation.SaltboardRoot
import io.github.saltboard.testing.LocaleRule
import io.github.saltboard.testing.settle
import io.github.saltboard.testing.settleUntil
import io.github.saltboard.testing.shows
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The renders of the Weight detail that show body fat or 7 days, on the three weigh-ins. */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [35],
    application = android.app.Application::class,
    qualifiers = "en-rUS-w411dp-h1900dp-mdpi",
)
class QaCompositionChoiceTest {
    @get:Rule
    val locales = LocaleRule()

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun theChartShowsTheBodyFat() {
        val screen = open("metric-weight-body-fat", QaDataSet.ThreeWeighIns)
        waitForNoLine()
        choice().choose(checkNotNull(screen.composition))
        waitForChart("Body fat, 3 points.")
        waitForNoLine()
    }

    @Test
    fun sevenDaysHoldOneAverage() {
        open("metric-weight-d7", QaDataSet.ThreeWeighIns)
        waitForChart("Weight, 2 points.")
        waitForNoLine()
    }

    @Test
    fun anAccountWithoutWeighInsHasNoChoice() {
        val screen = open("metric-weight-body-fat", QaDataSet.EmptyAccount)
        val title = compose.activity.getString(R.string.metric_history_title)
        compose.settleUntil(STEPS, title) { hasDescription("$title, ") }
        val error = assertThrows(QaInputException::class.java) {
            choice().choose(checkNotNull(screen.composition))
        }
        assertTrue(error.message, error.message.orEmpty().contains("Body fat"))
    }

    private fun choice() = QaCompositionChoice(compose, compose.activity, compose::settle)

    /** Draws the screen [key] over [dataSet] as the job does, up to the choice of the value. */
    private fun open(key: String, dataSet: QaDataSet): QaScreen {
        val screen = QaScreen.parse(key)
        val app = SyntheticApp(compose.activity, dataSet)
        app.applySettings(ScreenshotRenderTest.start(screen))
        compose.mainClock.autoAdvance = false
        val route = ScreenshotRenderTest.launchRoute(screen, app.account)
        compose.setContent { SaltboardRoot(app.container, route) }
        return screen
    }

    private fun waitForChart(summary: String) =
        compose.settleUntil(STEPS, summary) { hasDescription(summary) }

    private fun waitForNoLine() {
        val text = compose.activity.getString(R.string.composition_legend_no_line, "14")
        compose.settleUntil(STEPS, text) { compose.shows(text) }
    }

    private fun hasDescription(text: String): Boolean =
        compose.onAllNodes(hasContentDescription(text, substring = true), useUnmergedTree = true)
            .fetchSemanticsNodes().isNotEmpty()

    private companion object {
        const val STEPS = 40
    }
}
