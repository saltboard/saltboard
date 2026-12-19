// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The history chart of the metric detail: the "usual" band of each metric
 * ([MetricDetailMath.usualBand]) and the Sleep chart's bars, need line and ticks.
 */
class MetricDetailChartTest {
    private val today = LocalDate.parse("2026-12-03") // Thursday
    private val eps = 1e-9

    /** #135: 7D/30D bars with the sleep need line; 90D/1Y a line over the band, no need line. */
    @Test
    fun sleepChartIsBarsWithTheNeedLineOnShortRangesAndALineOnTrendRanges() {
        val history = HistoryData(primary = usual(7.0), goal = mapOf(today to 7.5))
        assertFalse(MetricDetailMath.sleepAsLine(DetailRange.D7))
        assertFalse(MetricDetailMath.sleepAsLine(DetailRange.D30))
        assertTrue(MetricDetailMath.sleepAsLine(DetailRange.D90))
        assertTrue(MetricDetailMath.sleepAsLine(DetailRange.Y1))
        assertEquals(7.5, MetricDetailMath.sleepNeedLine(history, today, DetailRange.D30)!!, eps)
        assertNull(MetricDetailMath.sleepNeedLine(history, today, DetailRange.D90))
        assertNull(MetricDetailMath.sleepNeedLine(history, today.minusDays(1), DetailRange.D7))
        // The line ranges are the ranges with the usual band.
        DetailRange.entries.filter { MetricDetailMath.sleepAsLine(it) }.forEach { range ->
            val band = MetricDetailMath.usualBand(DetailMetric.Sleep, history, today, range)
            assertTrue(band != null)
        }
    }

    @Test
    fun sleepLineTicksAreThreeWholeHoursCoveringEveryMark() {
        assertEquals(listOf(6.0, 7.0, 8.0), MetricDetailMath.sleepHourTicks(listOf(6.4, 7.0, 7.6)))
        assertEquals(listOf(5.0, 7.0, 9.0), MetricDetailMath.sleepHourTicks(listOf(5.2, 8.7)))
        assertEquals(listOf(7.0, 8.0, 9.0), MetricDetailMath.sleepHourTicks(listOf(7.0)))
        val ticks = MetricDetailMath.sleepHourTicks(listOf(3.5, 11.2, 7.0))
        assertTrue(ticks.first() <= 3.5 && ticks.last() >= 11.2)
        assertEquals(ticks.map { it.toInt().toDouble() }, ticks)
    }

    // ---------------------------------------------------------------- usual band

    /** [days] daily values ending the day before [today] (the 28-day baseline window). */
    private fun usual(value: Double, days: Int = 28) =
        (1..days).associate { today.minusDays(it.toLong()) to value }

    @Test
    fun restingHrBandIsTheUsualPlusMinusThreeOnEveryRange() {
        val history = HistoryData(primary = usual(52.0))
        DetailRange.entries.filter { it in DetailMetric.HeartRate.ranges }.forEach { range ->
            val band = MetricDetailMath.usualBand(DetailMetric.HeartRate, history, today, range)!!
            assertEquals(49.0, band.start, eps)
            assertEquals(55.0, band.endInclusive, eps)
        }
    }

    @Test
    fun noRestingHrBandBelowFourteenValidDays() {
        val history = HistoryData(primary = usual(52.0, days = 13))
        assertNull(
            MetricDetailMath.usualBand(DetailMetric.HeartRate, history, today, DetailRange.D90),
        )
    }

    @Test
    fun hrvBandIsGarminsLatestBalancedRangeOnOrBeforeTheDate() {
        val history = HistoryData(
            bandLow = mapOf(
                today.minusDays(3) to 40.0,
                today.minusDays(1) to 42.0,
                today.plusDays(1) to 50.0,
            ),
            bandHigh = mapOf(
                today.minusDays(3) to 60.0,
                today.minusDays(1) to 62.0,
                today.plusDays(1) to 70.0,
            ),
        )
        assertEquals(
            42.0..62.0,
            MetricDetailMath.usualBand(DetailMetric.Hrv, history, today, DetailRange.D7),
        )
        val empty = HistoryData(bandLow = mapOf(today to 50.0), bandHigh = mapOf(today to 50.0))
        assertNull(MetricDetailMath.usualBand(DetailMetric.Hrv, empty, today, DetailRange.D30))
    }

    @Test
    fun sleepBandIsTheUsualPlusMinusTwentyMinutesOnTrendRangesOnly() {
        val history = HistoryData(primary = usual(7.0))
        listOf(DetailRange.D90, DetailRange.Y1).forEach { range ->
            val band = MetricDetailMath.usualBand(DetailMetric.Sleep, history, today, range)!!
            assertEquals(7.0 - 20 / 60.0, band.start, eps)
            assertEquals(7.0 + 20 / 60.0, band.endInclusive, eps)
        }
        listOf(DetailRange.D7, DetailRange.D30).forEach { range ->
            assertNull(MetricDetailMath.usualBand(DetailMetric.Sleep, history, today, range))
        }
        assertNull(
            MetricDetailMath.usualBand(
                DetailMetric.Sleep,
                HistoryData(primary = usual(7.0, days = 13)),
                today,
                DetailRange.Y1,
            ),
        )
    }

    @Test
    fun vo2BandIsTheMeanOfTheEstimatesInTheRange() {
        val vo2 = mapOf(
            today.minusDays(120) to 30.0, // before 90D: left out there, inside 1Y
            today.minusDays(60) to 41.0,
            today.minusDays(10) to 43.0,
        )
        val history = HistoryData(primary = vo2)
        val d90 = MetricDetailMath.usualBand(DetailMetric.Vo2Max, history, today, DetailRange.D90)!!
        assertEquals(41.0, d90.start, eps)
        assertEquals(43.0, d90.endInclusive, eps)
        val y1 = MetricDetailMath.usualBand(DetailMetric.Vo2Max, history, today, DetailRange.Y1)!!
        assertEquals(38.0 - 1.0, y1.start, eps)
        assertEquals(38.0 + 1.0, y1.endInclusive, eps)
        listOf(DetailRange.D30, DetailRange.All).forEach { range ->
            assertNull(MetricDetailMath.usualBand(DetailMetric.Vo2Max, history, today, range))
        }
    }

    @Test
    fun vo2BandUsesTheGivenSportsEstimates() {
        val cycling = mapOf(today.minusDays(20) to 50.0, today.minusDays(5) to 52.0)
        val band = MetricDetailMath.usualBand(
            DetailMetric.Vo2Max,
            HistoryData(primary = mapOf(today to 40.0)),
            today,
            DetailRange.D90,
            vo2 = cycling,
        )!!
        assertEquals(50.0, band.start, eps)
        assertEquals(52.0, band.endInclusive, eps)
    }

    @Test
    fun weightAndTheOtherMetricsHaveNoBand() {
        val history = HistoryData(primary = usual(70.0))
        val unbanded = listOf(
            DetailMetric.Weight,
            DetailMetric.Steps,
            DetailMetric.Stress,
            DetailMetric.FitnessAge,
        )
        unbanded.forEach { metric ->
            assertNull(MetricDetailMath.usualBand(metric, history, today, DetailRange.Y1))
        }
    }
}
