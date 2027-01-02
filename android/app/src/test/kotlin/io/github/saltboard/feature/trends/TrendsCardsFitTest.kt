// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.metric.SportTotal
import io.github.saltboard.feature.today.TodayFitTest
import io.github.saltboard.feature.trends.TrendsSamples.failing
import io.github.saltboard.testing.shippedLanguages
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The cards of Trends show every text whole ([TodayFitTest]), with the longest usual values. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class TrendsCardsFitTest(language: String) : TodayFitTest(language) {
    private val week = summary(TrendsPeriod.Week)
    private val month = summary(TrendsPeriod.Month)

    /** The running period of [TrendsSamples] with long numbers. */
    private fun summary(period: TrendsPeriod): TrendsSummary {
        val range = when (period) {
            TrendsPeriod.Week -> TrendsSamples.runningWeek
            TrendsPeriod.Month -> TrendsSamples.runningMonth
        }
        val summary = TrendsSamples.summary(period, TrendsSamples.parts(period, range))
        return summary.copy(
            steps = summary.steps.copy(
                headline = Headline(23_456.0, days = 12, soFar = false),
                total = 712_345.0,
            ),
            distance = summary.distance.copy(
                total = 512_400.0,
                headline = Headline(17_800.0, days = 12, soFar = false),
            ),
            activeKcal = summary.activeKcal.copy(
                total = 34_567.0,
                headline = Headline(1_234.0, days = 12, soFar = false),
            ),
            activities = summary.activities.copy(
                count = 28,
                totalSeconds = 45 * 3_600.0 + 50 * 60,
                byType = ActivityGroup.entries.map {
                    SportTotal(it, count = 12, seconds = 12 * 3_600.0 + 45 * 60)
                },
            ),
            intensity = summary.intensity.copy(
                vigorous = summary.intensity.vigorous?.let { 615 },
            ),
            sleep = summary.sleep.copy(meanDurationSeconds = 10.75 * 3_600),
        )
    }

    /** [card] with what it opens, as on the page: its tiles are found by their click. */
    private fun card(card: TrendsCard, summary: TrendsSummary): @Composable () -> Unit = {
        CompositionLocalProvider(LocalOpenMetric provides {}, LocalOpenActivities provides {}) {
            TrendsCardOf(card, summary, TrendsCardActions({}, {}))
        }
    }

    private fun assertCards(cards: List<TrendsCard>) = assertWhole(
        cards.associate { "${it.key} week" to card(it, week) } +
            cards.associate { "${it.key} month" to card(it, month) },
    )

    @Test
    fun theStepsAndTheTilesAreWhole() {
        assertCards(listOf(TrendsCard.Steps, TrendsCard.OnFoot, TrendsCard.Effort))
        assertSideBySide("on-foot week", "on-foot month", "effort week", "effort month")
    }

    @Test
    fun theComparisonTheSportsAndTheNightsAreWhole() =
        assertCards(listOf(TrendsCard.Compared, TrendsCard.Sports, TrendsCard.Sleep))

    @Test
    fun theRecoveryIsWhole() {
        assertCards(listOf(TrendsCard.Heart, TrendsCard.Energy))
        assertSideBySide("heart week", "energy week")
    }

    /** The first day, a tile that failed, and a period that is over. */
    @Test
    fun theOtherStatesAreWhole() {
        val monday = TrendsSamples.runningWeek.start
        val first = TrendsSamples.summary(
            TrendsPeriod.Week,
            TrendsSamples.parts(TrendsPeriod.Week, TrendsSamples.runningWeek, monday),
            monday,
        )
        val closed = TrendsSamples.parts(TrendsPeriod.Month, TrendsSamples.closedMonth)
        val over = TrendsSamples.summary(TrendsPeriod.Month, closed)
        val noVigorous = week.copy(intensity = week.intensity.copy(vigorous = 0))
        val failed = TrendsSamples.summary(
            TrendsPeriod.Month,
            closed.failing(TrendsInput.Days, TrendsInput.Activities),
        )
        assertWhole(
            mapOf(
                "first day" to card(TrendsCard.Steps, first),
                "first tiles" to card(TrendsCard.Effort, first),
                "no vigorous minutes" to card(TrendsCard.Effort, noVigorous),
                "over" to card(TrendsCard.Steps, over),
                "over compared" to card(TrendsCard.Compared, over),
                "failed tiles" to card(TrendsCard.Effort, failed),
                "failed energy" to card(TrendsCard.Energy, failed),
            ),
        )
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun languages(): List<Array<Any>> = shippedLanguages()
    }
}
