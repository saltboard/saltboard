// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import io.github.saltboard.core.metric.ActivityTotals
import io.github.saltboard.core.metric.MetricChange
import io.github.saltboard.core.metric.toSummaryActivity
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.ui.Format
import io.github.saltboard.data.repository.Part
import io.github.saltboard.qa.QaClock
import io.github.saltboard.qa.QaDataSet
import io.github.saltboard.qa.SyntheticAccount
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * One period says the same numbers everywhere: the tile, the sports and the activity list count the
 * same recorded activities, and the calendar's dots stand on their days (#350).
 */
class TrendsTotalsAgreeTest {
    private val account = SyntheticAccount(QaDataSet.TypicalDay, QaClock.Test)

    private val periods = listOf(
        TrendsPeriod.Week to DateRange.isoWeek(account.today),
        TrendsPeriod.Month to DateRange.month(account.today),
        TrendsPeriod.Month to DateRange.month(account.today.minusMonths(1)),
    )

    private fun page(period: TrendsPeriod, range: DateRange): TrendsSummary {
        fun parts(of: DateRange) = PeriodParts(
            of,
            days = Part.Loaded(account.dailySummaries(of)),
            sleep = Part.Loaded(account.sleepSummaries(of)),
            hrv = Part.Loaded(account.hrvSummaries(of)),
            activities = Part.Loaded(recorded(of)),
        )
        val parts = TrendsParts(parts(range), parts(period.previous(range)))
        return TrendsAggregator.summarize(period, parts, account.today)
    }

    private fun recorded(range: DateRange) =
        account.activities.filter { it.start.toLocalDate() in range }.map(account::listItem)

    @Test
    fun trendsTheActivityListAndTheCalendarAgree() {
        for ((period, range) in periods) {
            val trends = page(period, range).activities
            val list = ActivityTotals.of(recorded(range).map { it.toSummaryActivity() })
            assertEquals("$range", list.count, trends.count)
            assertEquals("$range", list.durationS, trends.totalSeconds, EPS)
            assertEquals("$range", trends.count, trends.byType.sumOf { it.count })
            assertEquals("$range", trends.totalSeconds, trends.byType.sumOf { it.seconds }, EPS)
            val dots = account.activities.map { it.start.toLocalDate() }.filter { it in range }
            assertEquals("$range", dots.toSet(), trends.activeDays)
        }
    }

    /**
     * An activity of 1 h 24 min 45 s is "1h 24m" in the list, on its tile and in the comparison.
     */
    @Test
    fun theActivityTimeCountsFullMinutesLikeTheList() {
        val seconds = 5_085.0
        assertEquals(5_040.0, MetricChange.fullMinutes(seconds), EPS)
        val week = periods.first().second
        val row = PeriodChanges.of(
            mapOf(ComparedKind.ActivityTime to Compared(seconds, 3_600.0, ComparedDays(week))),
            week,
        )!!.rows.single()
        assertEquals(Format.activityDuration(seconds), Format.activityDuration(row.recent))
    }

    /** The bars, the total and the days at goal come from the same days. */
    @Test
    fun theStepsAgreeWithTheirDays() {
        for ((period, range) in periods) {
            val summary = page(period, range)
            val steps = summary.steps
            assertEquals("$range", steps.perDay.filterNotNull().sum(), steps.total!!, EPS)
            val completed = summary.days.zip(steps.perDay)
                .mapNotNull { (day, value) -> value.takeIf { day.isBefore(account.today) } }
            assertEquals("$range", completed.average(), steps.headline!!.value, EPS)
            val atGoal = steps.perDay.zip(steps.goals).count { (value, goal) ->
                value != null && value >= goal!!
            }
            assertEquals("$range", atGoal, steps.daysAtGoal)
        }
    }

    private companion object {
        const val EPS = 1e-6
    }
}
