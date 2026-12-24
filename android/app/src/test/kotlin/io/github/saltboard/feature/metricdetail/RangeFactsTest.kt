// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.stats.Direction
import io.github.saltboard.data.model.DailySleep
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The words under the numbers of 7D and 30D ([RangeFacts]). Synthetic values. */
class RangeFactsTest {
    private val today = LocalDate.parse("2026-12-03")
    private val eps = 1e-9

    /** [value] of each of the last [days] days, today first (0 days ago). */
    private fun series(days: Int, value: (Int) -> Double): Map<LocalDate, Double> =
        (0 until days).associate { today.minusDays(it.toLong()) to value(it) }

    private fun facts(
        metric: DetailMetric,
        history: HistoryData,
        range: DetailRange = DetailRange.D7,
        date: LocalDate = today,
        charge: Boolean = false,
        compared: Boolean = true,
    ) = RangeFacts.of(MetricDetailUiState(metric, date, today, range, history), charge, compared)

    @Test
    fun theLastFullDaysAreComparedWithAsManyBefore() {
        // An unfinished today with 500 steps would read as a fall.
        val steps = series(20) {
            if (it == 0) {
                500.0
            } else if (it <= 7) {
                12_000.0
            } else {
                10_000.0
            }
        }
        val facts = facts(DetailMetric.Steps, HistoryData(primary = steps))!!
        assertFalse(facts.nights)
        assertEquals(7, facts.days)
        assertEquals(12_000.0, facts.change!!.recent, eps)
        assertEquals(10_000.0, facts.change!!.before, eps)
        assertEquals(20.0, facts.change!!.change.delta, eps)
    }

    @Test
    fun aPastDayCountsItself() {
        val steps = series(30) { if (it in 7..13) 12_000.0 else 10_000.0 }
        val facts = facts(
            DetailMetric.Steps,
            HistoryData(primary = steps),
            date = today.minusDays(7),
        )!!
        assertEquals(12_000.0, facts.change!!.recent, eps)
    }

    @Test
    fun aNightCountsOnceItHasAValue() {
        val hrv = series(20) { if (it <= 6) 60.0 else 50.0 }
        assertEquals(60.0, facts(DetailMetric.Hrv, HistoryData(hrv))!!.change!!.recent, eps)
        val waiting = facts(DetailMetric.Hrv, HistoryData(hrv - today))!!
        assertTrue(waiting.nights)
        // Seven nights up to yesterday: six of 60 ms and one of 50 ms.
        assertEquals(59.0, waiting.change!!.recent, eps)
    }

    @Test
    fun intensityIsComparedAsASum() {
        val minutes = series(20) { if (it <= 7) 30.0 else 20.0 }
        val change = facts(DetailMetric.Intensity, HistoryData(primary = minutes))!!.change!!
        assertEquals(210.0, change.recent, eps)
        assertEquals(140.0, change.before, eps)
    }

    @Test
    fun tooFewDaysOrALongRangeSayNothing() {
        val steps = series(400) { 10_000.0 }
        assertNull(facts(DetailMetric.Steps, HistoryData(primary = steps), DetailRange.Y1))
        // Three of seven days before are too few.
        assertNull(facts(DetailMetric.Steps, HistoryData(primary = series(11) { 10_000.0 })))
        assertNotNull(facts(DetailMetric.Steps, HistoryData(primary = series(12) { 10_000.0 })))
    }

    @Test
    fun theSleepScoreStandsBesideTheDuration() {
        val history = HistoryData(
            primary = series(14) { 7.0 },
            secondary = series(14) { if (it <= 6) 80.0 else 70.0 },
        )
        val facts = facts(DetailMetric.Sleep, history)!!
        assertEquals(Direction.Same, facts.change!!.change.direction)
        assertEquals(80.0, facts.score!!.recent, eps)
        assertEquals(10.0, facts.score!!.change!!.delta, eps)
        assertNull(facts(DetailMetric.Hrv, history)!!.score)
    }

    @Test
    fun theHrvStatusShareNeedsHalfTheRange() {
        fun share(days: Int, range: DetailRange) = facts(
            DetailMetric.Hrv,
            HistoryData(
                primary = series(60) { 50.0 },
                labels = series(days) { 0.0 }.mapValues { "BALANCED" },
            ),
            range,
        )!!.hrvShare
        assertNull(share(3, DetailRange.D7))
        assertNotNull(share(4, DetailRange.D7))
        assertNull(share(14, DetailRange.D30))
        assertNotNull(share(15, DetailRange.D30))
    }

    @Test
    fun theHotSeasonIsNamedWhenOneSideHasIt() {
        val october = LocalDate.parse("2026-10-07")
        val heartRate = (0L..60L).associate { october.minusDays(it) to 50.0 }
        fun note(metric: DetailMetric) =
            facts(metric, HistoryData(primary = heartRate), date = october)!!.hotSeason
        assertTrue(note(DetailMetric.HeartRate))
        assertFalse(note(DetailMetric.Hrv))
        val december = HistoryData(primary = series(14) { 50.0 })
        assertFalse(facts(DetailMetric.HeartRate, december)!!.hotSeason)
    }

    /** The days before the range come later, or not at all: the rest is said without them. */
    @Test
    fun withoutTheDaysBeforeNothingIsSaidAboutAChange() {
        val nights = HistoryData(
            primary = series(14) { 7.0 },
            secondary = series(14) { if (it <= 6) 80.0 else 70.0 },
        )
        val facts = facts(DetailMetric.Sleep, nights, compared = false)!!
        assertNull(facts.change)
        assertEquals(80.0, facts.score!!.recent, eps)
        assertNull(facts.score!!.before)
        assertNull(facts.score!!.change)
        assertFalse(facts.hotSeason)
        assertNull(facts(DetailMetric.Steps, nights, compared = false))
    }

    @Test
    fun onlyAWeekAndAMonthOfADailyMetricAreCompared() {
        fun window(metric: DetailMetric, range: DetailRange) =
            MetricDetailMath.comparedWindow(metric, today, range)
        // 60 days, and one for a today that does not count yet.
        assertEquals(today.minusDays(60), window(DetailMetric.Steps, DetailRange.D30)!!.start)
        // The chart of a week reads its days before it anyway, for the usual.
        assertTrue(
            window(DetailMetric.Steps, DetailRange.D7)!!.start >
                MetricDetailMath.fetchWindow(today, DetailRange.D7).start,
        )
        assertNull(window(DetailMetric.Steps, DetailRange.D90))
        assertNull(window(DetailMetric.Weight, DetailRange.D30))
        assertNull(window(DetailMetric.Vo2Max, DetailRange.D30))
    }

    /** Rule R4, the sentence of Today, for the seven nights up to the shown day (#350). */
    @Test
    fun severalShortNightsAreNamed() {
        fun nights(short: Int) = HistoryData(
            nights = (0 until 7).associate { ago ->
                val day = today.minusDays(ago.toLong())
                day to DailySleep(sleepTimeSeconds = if (ago < short) 6 * 3_600 else 8 * 3_600)
            },
        )
        assertEquals(3, facts(DetailMetric.Sleep, nights(short = 3))!!.shortNights)
        assertNull(facts(DetailMetric.Sleep, nights(short = 2)))
        // The nights of a later day do not count.
        val before = facts(DetailMetric.Sleep, nights(short = 3), date = today.minusDays(1))
        assertNull(before)
    }
}
