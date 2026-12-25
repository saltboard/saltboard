// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.repository.Part
import io.github.saltboard.feature.today.TodayModelBuilder
import io.github.saltboard.feature.today.TodayParts
import io.github.saltboard.feature.today.steps
import io.github.saltboard.qa.QaClock
import io.github.saltboard.qa.QaDataSet
import io.github.saltboard.qa.SyntheticAccount
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * A day is "met" on Today and in Trends or in neither, also while Garmin's automatic goal changes
 * from day to day (#364).
 */
class StepGoalsAgreeTest {
    private val account = SyntheticAccount(QaDataSet.ChangingStepGoals, QaClock.Test)
    private val today = account.today

    private fun page(period: TrendsPeriod, range: DateRange): StepsStats {
        fun days(of: DateRange) = Part.Loaded(account.dailySummaries(of))
        val before = period.previous(range)
        val parts = TrendsParts(
            PeriodParts(range, days = days(range)),
            PeriodParts(before, days = days(before)),
            baseline = days(DateRange.lastDays(range.start.minusDays(1), 28)),
        )
        return TrendsAggregator.summarize(period, parts, today).steps
    }

    @Test
    fun trendsAndTodayCallTheSameDaysMet() {
        val periods = listOf(
            TrendsPeriod.Week to DateRange.isoWeek(today),
            TrendsPeriod.Month to DateRange.month(today),
            TrendsPeriod.Month to DateRange.month(today.minusMonths(1)),
        )
        for ((period, range) in periods) {
            val trends = page(period, range)
            val shown = range.days().filter { !it.isAfter(today) }
            val met = shown.map { date ->
                val parts = TodayParts(date, summary = Part.Loaded(account.dailySummary(date)))
                TodayModelBuilder.steps(parts, context = emptyMap()).goalMet
            }
            val inTrends = shown.indices.map { trends.shareOfGoal(it)!! >= 1 }
            assertEquals("$range", met, inTrends)
            assertEquals("$range", met.count { it }, trends.daysAtGoal)
            assertNull("no one number stands for them", trends.sharedGoal)

            // The goal of the last day alone would count other days.
            val last = trends.goals[shown.lastIndex]!!
            assertNotEquals("$range", met, trends.perDay.filterNotNull().map { it >= last })
        }
    }
}
