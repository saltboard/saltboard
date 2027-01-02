// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import io.github.saltboard.core.metric.CaloriesView
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.model.CaloriesV2
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.model.IntensityMinutesV2
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The rules of the two metrics in two parts: what is known, what counts and how it adds up. */
class TwoPartsTest {
    /** A Thursday. */
    private val today = LocalDate.parse("2026-12-03")
    private val yesterday = today.minusDays(1)

    private fun calories(vararg days: Pair<LocalDate, CaloriesV2>) =
        HistoryMappers.fromDailySummaries(
            DetailMetric.Calories,
            days.map { (day, value) -> DailySummaryV2(calendarDate = "$day", calories = value) },
        )

    private fun minutes(vararg days: Pair<LocalDate, IntensityMinutesV2>) =
        HistoryMappers.fromDailySummaries(
            DetailMetric.Intensity,
            days.map { (day, value) ->
                DailySummaryV2(calendarDate = "$day", intensityMinutes = value)
            },
        )

    private fun state(
        metric: DetailMetric,
        history: HistoryData,
        range: DetailRange = DetailRange.D7,
        date: LocalDate = today,
    ) = MetricDetailUiState(metric, date, today, range, history, historyLoading = false)

    private fun MetricDetailUiState.points() =
        MetricDetailMath.series(metric, history, date, range, uncountedDay)

    // ------------------------------------------------------------------ a day

    @Test
    fun theCaloriesOfADayAreItsTotalInTwoParts() {
        val history = calories(yesterday to CaloriesV2(430.4, 2_120.3))
        val shown = state(DetailMetric.Calories, history, date = yesterday)
        assertEquals(PartNumbers(2_120, 430, 1_690), shown.dayParts())
        assertEquals(2_120.0, shown.dayHero(UnitSystem.Metric).value!!, 0.0)
    }

    @Test
    fun aPartThatIsNotKnownIsNeverZero() {
        val history = calories(
            today.minusDays(3) to CaloriesV2(burnedActive = null, burnedTotal = 1_700.0),
            today.minusDays(2) to CaloriesV2(burnedActive = 300.0, burnedTotal = null),
            yesterday to CaloriesV2(burnedActive = 0.0, burnedTotal = 1_600.0),
        )
        fun day(date: LocalDate) = state(DetailMetric.Calories, history, date = date)
        assertNull(day(today.minusDays(3)).dayParts())
        assertEquals(1_700.0, history.primary[today.minusDays(3)]!!, 0.0)
        // Active calories alone are no total: the page shows a dash, and the other view has them.
        val activeOnly = day(today.minusDays(2))
        assertNull(activeOnly.dayHero(UnitSystem.Metric).value)
        assertEquals(HeroGap.NoReadingDay, activeOnly.dayHero(UnitSystem.Metric).gap)
        val active = activeOnly.inView(CaloriesView.Active).dayHero(UnitSystem.Metric)
        assertEquals(300.0, active.value!!, 0.0)
        // A known zero is a part of nothing.
        assertEquals(PartNumbers(1_600, 0, 1_600), day(yesterday).dayParts())
    }

    @Test
    fun theVigorousMinutesAreThoseThatPassed() {
        val history = minutes(
            yesterday to IntensityMinutesV2(moderate = 200, vigorous = 4),
            today.minusDays(2) to IntensityMinutesV2(moderate = null, vigorous = 4),
            today.minusDays(3) to IntensityMinutesV2(moderate = 12, vigorous = null),
            today.minusDays(4) to IntensityMinutesV2(moderate = 0, vigorous = 0),
        )
        fun parts(days: Long) =
            state(DetailMetric.Intensity, history, date = today.minusDays(days)).dayParts()
        assertEquals(PartNumbers(total = 208, first = 200, second = 4), parts(1))
        assertNull(parts(2))
        assertEquals(8.0, history.primary[today.minusDays(2)]!!, 0.0)
        assertNull(parts(3))
        assertEquals(PartNumbers(0, 0, 0), parts(4))
    }

    @Test
    fun anotherMetricHasNoParts() {
        val steps = state(DetailMetric.Steps, HistoryData(primary = mapOf(today to 9_000.0)))
        assertFalse(steps.hasTwoParts)
        assertNull(steps.dayParts())
        assertNull(steps.uncountedDay)
        assertEquals(steps, steps.inView(CaloriesView.Active))
    }

    // ------------------------------------------------------------------ all or active

    @Test
    fun theViewChangesEveryNumber() {
        val days = (0L..28L).map { today.minusDays(it) to CaloriesV2(400.0 + it, 2_000.0 + it) }
        val all = state(DetailMetric.Calories, calories(*days.toTypedArray()), date = yesterday)
        val active = all.inView(CaloriesView.Active)
        assertEquals(2_001.0, all.dayHero(UnitSystem.Metric).value!!, 0.0)
        assertEquals(401.0, active.dayHero(UnitSystem.Metric).value!!, 0.0)
        assertNull(active.dayParts())
        assertNull(active.points().last().firstPart)
        val allUsual = all.dayHero(UnitSystem.Metric).usual as Usual.Known
        assertEquals(2_015.0, allUsual.mean, 0.0)
        val activeUsual = active.dayHero(UnitSystem.Metric).usual as Usual.Known
        assertEquals(415.0, activeUsual.mean, 0.0)
    }

    @Test
    fun theRunningDayCountsOnlyInTheActiveCalories() {
        val days = (1L..28L).map { today.minusDays(it) to CaloriesV2(400.0, 2_000.0) } +
            (today to CaloriesV2(50.0, 700.0))
        val all = state(DetailMetric.Calories, calories(*days.toTypedArray()))
        assertEquals(today, all.uncountedDay)
        val hero = all.dayHero(UnitSystem.Metric)
        assertTrue(hero.soFar)
        assertNull(hero.usual)
        assertEquals(PartNumbers(700, 50, 650), hero.parts)
        assertEquals(2_000.0, historySummary(all.points(), all.uncountedDay)!!.stats.min, 0.0)
        assertEquals(PartNumbers(2_000, 400, 1_600), all.rangeParts(all.points()).parts)

        val active = all.inView(CaloriesView.Active)
        assertNull(active.uncountedDay)
        assertFalse(active.dayHero(UnitSystem.Metric).soFar)
        assertNotNull(active.dayHero(UnitSystem.Metric).usual)
        assertEquals(50.0, historySummary(active.points())!!.stats.min, 0.0)
        // The minutes of today count as they come.
        assertNull(state(DetailMetric.Intensity, HistoryData()).uncountedDay)
    }

    // ------------------------------------------------------------------ weeks and ranges

    @Test
    fun aWeekAveragesTheCaloriesAndAddsUpTheMinutes() {
        val monday = LocalDate.parse("2026-11-23")
        val burned = calories(
            monday to CaloriesV2(400.0, 2_000.0),
            monday.plusDays(1) to CaloriesV2(600.0, 2_200.0),
        )
        val week = state(DetailMetric.Calories, burned, DetailRange.Y1).points()
            .single { it.start == monday }
        assertEquals(PartNumbers(2_100, 500, 1_600), week.parts(DetailMetric.Calories))
        val moved = minutes(
            monday to IntensityMinutesV2(moderate = 20, vigorous = 4),
            monday.plusDays(1) to IntensityMinutesV2(moderate = 10, vigorous = 1),
        )
        val sum = state(DetailMetric.Intensity, moved, DetailRange.Y1).points()
            .single { it.start == monday }
        assertEquals(PartNumbers(40, 30, 5), sum.parts(DetailMetric.Intensity))
    }

    @Test
    fun aWeekWithADayWithoutPartsIsWhole() {
        val monday = LocalDate.parse("2026-11-23")
        val history = calories(
            monday to CaloriesV2(400.0, 2_000.0),
            monday.plusDays(1) to CaloriesV2(null, 2_200.0),
            // No total: the day is not in the average, so it cannot spoil its parts.
            monday.plusDays(7) to CaloriesV2(400.0, 2_000.0),
            monday.plusDays(8) to CaloriesV2(300.0, null),
        )
        val year = state(DetailMetric.Calories, history, DetailRange.Y1)
        val points = year.points()
        val whole = points.single { it.start == monday }
        assertEquals(2_100.0, whole.value!!, 0.0)
        assertNull(whole.firstPart)
        assertEquals(400.0, points.single { it.start == monday.plusDays(7) }.firstPart!!, 0.0)
        assertTrue(year.rangeParts(points).hasTotalOnly)
    }

    /** The legend names no part that no bar shows, on the screen or to TalkBack. */
    @Test
    fun aYearOfIncompleteWeeksHasNoPartsInItsLegend() {
        val monday = LocalDate.parse("2026-11-23")
        val history = calories(
            monday to CaloriesV2(400.0, 2_000.0),
            monday.plusDays(1) to CaloriesV2(null, 2_200.0),
        )
        val year = state(DetailMetric.Calories, history, DetailRange.Y1)
        assertEquals(RangeParts(parts = null, hasTotalOnly = true), year.rangeParts(year.points()))
        val month = state(DetailMetric.Calories, history, DetailRange.D30)
        val parts = month.rangeParts(month.points()).parts
        assertEquals(PartNumbers(2_000, 400, 1_600), parts)
    }

    @Test
    fun theRunningDayIsInItsWeekOnlyWhenItIsAlone() {
        val monday = LocalDate.parse("2026-11-30")
        val history = calories(
            monday to CaloriesV2(400.0, 2_000.0),
            today to CaloriesV2(50.0, 700.0),
        )
        val week = state(DetailMetric.Calories, history, DetailRange.Y1).points().last()
        assertEquals(2_000.0, week.value!!, 0.0)
        val alone = calories(today to CaloriesV2(50.0, 700.0))
        val running = state(DetailMetric.Calories, alone, DetailRange.Y1)
        assertEquals(700.0, running.points().last().value!!, 0.0)
        assertNull(running.rangeParts(running.points()).parts)
    }

    @Test
    fun theLegendSumsTheMinutesOfTheDaysWithBothParts() {
        val history = minutes(
            yesterday to IntensityMinutesV2(moderate = 120, vigorous = 3),
            today to IntensityMinutesV2(moderate = 80, vigorous = 1),
            today.minusDays(3) to IntensityMinutesV2(moderate = 12, vigorous = null),
            // Before the range.
            today.minusDays(9) to IntensityMinutesV2(moderate = 99, vigorous = 9),
        )
        val week = state(DetailMetric.Intensity, history)
        val legend = week.rangeParts(week.points())
        assertEquals(PartNumbers(total = 208, first = 200, second = 4), legend.parts)
        assertTrue(legend.hasTotalOnly)
    }

    @Test
    fun aDayWithoutMinutesIsNoTotalWithoutParts() {
        val history = minutes(
            yesterday to IntensityMinutesV2(moderate = 0, vigorous = null),
            today to IntensityMinutesV2(moderate = 10, vigorous = 0),
        )
        val week = state(DetailMetric.Intensity, history)
        assertFalse(week.rangeParts(week.points()).hasTotalOnly)
    }
}
