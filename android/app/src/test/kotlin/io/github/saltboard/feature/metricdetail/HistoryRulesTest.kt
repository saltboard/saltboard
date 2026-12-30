// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import io.github.saltboard.R
import io.github.saltboard.core.metric.CompositionMetric
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.metric.Vo2Blocks
import io.github.saltboard.core.metric.Vo2Sport
import io.github.saltboard.core.time.DateRange
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the History cards and the Day chart draw, as rules ([WeightHistory], [FitnessHistory]). */
class HistoryRulesTest {
    private val today = LocalDate.parse("2026-12-05")

    private fun state(metric: DetailMetric, history: HistoryData = HistoryData()) =
        MetricDetailUiState(
            metric = metric,
            date = today,
            today = today,
            range = DetailRange.D30,
            history = history,
            historyLoading = false,
        )

    private fun days(count: Long, value: Double) =
        (0L until count).associate { today.minusDays(it) to value }

    @Test
    fun aMetricTheScaleDoesNotMeasureGivesTheWeight() {
        val alone = state(DetailMetric.Weight, HistoryData(days(3, 80.0)))
            .weightHistory(CompositionMetric.Muscle)
        assertEquals(CompositionMetric.Weight, alone.metric)
        assertEquals(emptyList<CompositionMetric>(), alone.choices)
        val measured = state(
            DetailMetric.Weight,
            HistoryData(days(3, 80.0), muscle = days(2, 41.0)),
        ).weightHistory(CompositionMetric.Muscle)
        assertEquals(CompositionMetric.Muscle, measured.metric)
        assertEquals(
            listOf(CompositionMetric.Weight, CompositionMetric.Muscle),
            measured.choices,
        )
        assertEquals(RangeStats(41.0, 41.0, 41.0), measured.stats)
    }

    @Test
    fun theWeighInsOfTheRangeAndAnAverageThatStartsWithIt() {
        val shown = state(DetailMetric.Weight, HistoryData(days(60, 80.0)))
            .weightHistory(CompositionMetric.Weight)
        assertEquals(30, shown.values.size)
        assertEquals(shown.window.start, shown.values.keys.first())
        assertEquals(shown.window.start, shown.line.single().first().date)
        assertEquals(80.0, shown.latestAverage!!, 0.0)
    }

    @Test
    fun aRangeWithoutWeighInsHasNoStats() {
        val older = HistoryData(mapOf(today.minusDays(50) to 80.0))
        val shown = state(DetailMetric.Weight, older).weightHistory(CompositionMetric.Weight)
        assertTrue(shown.values.isEmpty())
        assertNull(shown.stats)
        assertTrue(shown.line.isEmpty())
        assertNull(shown.latestAverage)
    }

    /** Days, and on 1Y weeks, without a value are gaps in the chart and not points. */
    @Test
    fun aDailyChartCountsItsValues() {
        val points = (0L until 30L).map {
            val day = today.minusDays(29 - it)
            val value = if (it == 3L || it == 20L) 50.0 + it else null
            HistoryPoint(day, day, value, secondary = null, low = null)
        }
        assertEquals(HistorySummary(2, RangeStats(53.0, 61.5, 70.0)), historySummary(points))
        assertNull(historySummary(points.map { it.copy(value = null) }))
        assertNull(historySummary(emptyList()))
    }

    @Test
    fun aLevelIsDashedFromItsLastValue() {
        val vo2 = state(DetailMetric.Vo2Max, HistoryData(mapOf(today.minusDays(9) to 42.2)))
        val shown = vo2.fitnessHistory()
        assertEquals(20 to 42.2, shown.carry)
        assertFalse(shown.dotsOnly)
        assertNotNull(shown.ticks)
        assertNull(state(DetailMetric.Vo2Max).fitnessHistory().series)
        // Before the range: nothing but the dash across it.
        val older = vo2.copy(history = HistoryData(mapOf(today.minusDays(50) to 40.0)))
            .fitnessHistory()
        assertEquals(0 to 40.0, older.carry)
        assertEquals(true, older.series?.onlyCarried)
    }

    @Test
    fun allYearsAreDotsWithTheirMedians() {
        val years = (0L..35L).map { LocalDate.parse("2024-01-10").plusMonths(it) }
            .filterNot { it.isAfter(today) }
            .associateWith { 40.0 }
        val usual = DateRange(Vo2Blocks.usualStart(today), today)
        val vo2 = state(DetailMetric.Vo2Max, HistoryData(years)).copy(
            readBlocks = MetricDetailMath.chunks(usual, 28, today).map { it.start }.toSet(),
        )
        assertTrue(vo2.fitnessHistory().years.isEmpty())
        val all = vo2.copy(range = DetailRange.All).fitnessHistory()
        assertEquals(listOf(2024, 2025, 2026), all.years.map { it.year })
        assertTrue(all.dotsOnly)
        assertNull(all.carry)
    }

    @Test
    fun theFitnessAgeKeepsTheAxisOfTheChart() {
        val samples = HistoryData(mapOf(today to 33.4, today.minusDays(7) to 34.0))
        val shown = state(DetailMetric.FitnessAge, samples).fitnessHistory()
        assertNull(shown.ticks)
        assertNull(shown.band)
        assertNull(shown.carry)
        assertEquals(2, shown.series?.points?.size)
    }

    @Test
    fun theHeaderAndTheTooltipNameTheSport() {
        val both = state(
            DetailMetric.Vo2Max,
            HistoryData(primary = days(1, 42.0), secondary = days(1, 45.0)),
        )
        assertEquals(R.string.fitness_vo2_history_running, both.fitnessDatesRes())
        assertEquals(R.string.fitness_vo2_tooltip_running, both.fitnessTooltipRes())
        val cycling = both.copy(vo2Choice = Vo2Sport.Cycling)
        assertEquals(R.string.fitness_vo2_history_cycling, cycling.fitnessDatesRes())
        assertEquals(R.string.fitness_vo2_tooltip_cycling, cycling.fitnessTooltipRes())
        assertEquals(45.0, cycling.fitnessHistory().series!!.points.single().second, 0.0)
        val age = state(DetailMetric.FitnessAge)
        assertEquals(R.string.fitness_weekly, age.fitnessDatesRes())
        assertEquals(R.string.fitness_age_tooltip, age.fitnessTooltipRes())
    }

    @Test
    fun theDayChartCoversTheDayOrTheHoursOfTheNight() {
        val day = DayChart.Line(hours = listOf(8.5, 9.0), values = listOf(1.0, 2.0))
        assertEquals(0..24, day.axis)
        assertEquals(listOf(0, 6, 12, 18, 24), day.labelledHours.toList())
        val night = day.copy(hours = listOf(-1.5, 6.2), fullDay = false)
        assertEquals(-2..7, night.axis)
        assertEquals(listOf(-2, 0, 2, 4, 6), night.labelledHours.toList())
    }
}
