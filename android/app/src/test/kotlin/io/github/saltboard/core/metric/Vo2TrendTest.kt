// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.metric

import io.github.saltboard.core.metric.Vo2Sport.Cycling
import io.github.saltboard.core.metric.Vo2Sport.Running
import io.github.saltboard.core.stats.Direction
import io.github.saltboard.core.stats.Tone
import io.github.saltboard.core.stats.TrendMath
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The VO2max medians, their changes and the sport shown (docs/ux-fitness-metrics.md section 3). */
class Vo2TrendTest {
    private val today = LocalDate.parse("2026-12-05")
    private val eps = 1e-9

    private fun day(text: String) = LocalDate.parse(text)

    private fun estimate(day: LocalDate, value: Double) =
        Vo2Estimate(day, value, FitnessMath.roundHalfUp(value), Running)

    /** One estimate per value, on the days before [end] going back a day each, oldest first. */
    private fun upTo(end: LocalDate, vararg values: Double) =
        values.mapIndexed { i, v -> estimate(end.minusDays(values.size - 1L - i), v) }

    @Test
    fun medianOfOddEvenAndNoValues() {
        assertEquals(2.0, TrendMath.median(listOf(9.0, 1.0, 2.0))!!, eps)
        assertEquals(2.5, TrendMath.median(listOf(3.0, 1.0, 2.0, 9.0))!!, eps)
        assertNull(TrendMath.median(emptyList()))
    }

    @Test
    fun theChangeComparesMediansSoOneOutlierSaysNothing() {
        val before = upTo(today.minusDays(100), 41.0, 41.2, 35.0)
        val recent = upTo(today, 42.4, 42.6, 47.0)
        val change = Vo2Trend.recentChange(before + recent, today)!!
        assertEquals(42.6, change.recent, eps)
        assertEquals(41.0, change.before, eps)
        assertEquals(1.6, change.change.delta, eps)
        assertEquals(Direction.Up, change.change.direction)
        assertEquals(Tone.Good, change.change.tone)
    }

    @Test
    fun theHalvesAreTheLastNinetyDaysAndTheNinetyBefore() {
        val firstRecent = today.minusDays(89)
        val firstBefore = today.minusDays(179)
        val before = listOf(firstBefore, firstBefore.plusDays(1), firstRecent.minusDays(1))
            .map { estimate(it, 40.0) }
        val recent = listOf(firstRecent, today.minusDays(1), today).map { estimate(it, 42.0) }
        assertEquals(2.0, Vo2Trend.recentChange(before + recent, today)!!.change.delta, eps)
        // A day later the oldest estimate has left the days before: too few to compare.
        assertNull(Vo2Trend.recentChange(before + recent, today.plusDays(1)))
        // Estimates after the shown date do not count.
        assertNull(Vo2Trend.recentChange(before + recent, today.minusDays(1)))
    }

    @Test
    fun belowOnePointItIsAboutTheSame() {
        fun change(recent: Double) = Vo2Trend.recentChange(
            upTo(today.minusDays(100), 42.1, 42.1, 42.1) + upTo(today, recent, recent, recent),
            today,
        )!!.change
        assertEquals(Direction.Same, change(43.0).direction)
        // Exactly at the threshold counts, also where the decimals do not add up in binary.
        assertEquals(Direction.Up, change(43.1).direction)
        assertEquals(Direction.Down, change(41.1).direction)
    }

    @Test
    fun yearsNeedThreeEstimatesAndTheirFirstDay() {
        val estimates = upTo(day("2022-12-20"), 38.0, 39.0, 40.0) +
            upTo(day("2023-06-01"), 40.0, 41.04, 42.0) +
            upTo(day("2024-06-01"), 41.0, 42.0) +
            upTo(day("2026-06-01"), 44.0, 45.0, 46.0, 47.0)
        assertEquals(
            listOf(Vo2Year(2023, 41.0), Vo2Year(2026, 45.5)),
            Vo2Trend.yearMedians(estimates, readFrom = day("2022-12-01"), date = today),
        )
        assertEquals(
            listOf(Vo2Year(2022, 39.0), Vo2Year(2023, 41.0)),
            Vo2Trend.yearMedians(estimates, readFrom = day("2022-01-01"), date = day("2025-01-01")),
        )
    }

    @Test
    fun theYearsChangeIsTheFirstAgainstTheLatest() {
        val years = listOf(Vo2Year(2022, 42.6), Vo2Year(2024, 48.0), Vo2Year(2026, 46.3))
        val change = Vo2Trend.yearsChange(years)!!
        assertEquals(2022 to 2026, change.first.year to change.last.year)
        assertEquals(3.7, change.change.delta, eps)
        assertNull(Vo2Trend.yearsChange(years.take(1)))
    }

    private fun shown(
        running: List<LocalDate>,
        cycling: List<LocalDate>,
        choice: Vo2Sport? = null,
        allYears: Boolean = false,
    ) = Vo2Trend.shownSport(
        mapOf(Running to running, Cycling to cycling),
        today,
        choice,
        allYears,
    )

    @Test
    fun aSportIsOverAfterTwelveMonthsWithoutAnEstimate() {
        val lastDay = today.minusDays(364)
        fun current(ride: LocalDate) =
            Vo2Trend.currentSports(mapOf(Running to listOf(today), Cycling to listOf(ride)), today)
        assertEquals(listOf(Running, Cycling), current(lastDay))
        assertEquals(listOf(Running), current(lastDay.minusDays(1)))
        assertEquals(listOf(Running), current(today.plusDays(1)))
    }

    @Test
    fun theShownSportFollowsTheChoiceWhileThatSportIsCurrentOrOnAllYears() {
        val now = listOf(today.minusDays(3))
        val old = listOf(today.minusDays(900))
        assertEquals(Running, shown(now, now))
        assertEquals(Cycling, shown(now, now, choice = Cycling))
        assertEquals(Running, shown(now, old, choice = Cycling))
        assertEquals(Cycling, shown(now, old, choice = Cycling, allYears = true))
        assertEquals(Running, shown(now, emptyList(), choice = Cycling, allYears = true))
    }

    @Test
    fun withoutAChoiceTheCurrentSportShowsElseTheNewest() {
        val now = listOf(today.minusDays(3))
        val old = listOf(today.minusDays(900))
        val older = listOf(today.minusDays(1000))
        assertEquals(Cycling, shown(old, now))
        assertEquals(Cycling, shown(older, old))
        assertEquals(Running, shown(old, older))
        assertEquals(Running, shown(emptyList(), emptyList()))
    }
}
