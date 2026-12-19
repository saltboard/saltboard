// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The "usual" band behind the history chart ([MetricDetailMath.usualBand]) of each metric. */
class MetricDetailBandTest {
    private val today = LocalDate.parse("2026-12-03") // Thursday
    private val eps = 1e-9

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
