// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.ui.formatValue
import io.github.saltboard.core.ui.titleRes
import io.github.saltboard.data.model.BodyBatteryV2
import io.github.saltboard.data.model.CaloriesV2
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.model.GoalValueV2
import io.github.saltboard.data.model.IntensityMinutesV2
import io.github.saltboard.data.model.MovementV2
import io.github.saltboard.data.model.StressV2
import io.github.saltboard.data.model.ValueStatsV2
import java.time.LocalDate
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Metric detail: hero/tooltip numbers per metric, titles, range labels with the default locale,
 * the day axis of the short ranges and the per-metric mapping of the v2 daily summaries.
 */
class MetricDetailFormatTest {
    private lateinit var savedLocale: Locale
    private val today = LocalDate.of(2026, 12, 3)
    private val eps = 1e-9

    @Before
    fun setUp() {
        savedLocale = Locale.getDefault()
        Locale.setDefault(Locale.UK)
    }

    @After
    fun tearDown() = Locale.setDefault(savedLocale)

    @Test
    fun valuesAreFormattedPerMetric() {
        assertEquals("7h 30m", formatValue(DetailMetric.Sleep, 7.5))
        assertEquals("8.0", formatValue(DetailMetric.Distance, 8.04))
        assertEquals("79.6", formatValue(DetailMetric.Weight, 79.56))
        assertEquals("52.0", formatValue(DetailMetric.Vo2Max, 52.0))
        assertEquals("38.5", formatValue(DetailMetric.FitnessAge, 38.46))
        assertEquals("10,412", formatValue(DetailMetric.Steps, 10412.4))
        assertEquals("52", formatValue(DetailMetric.HeartRate, 51.6))
    }

    /**
     * Body Battery events: a signed whole number with a true minus sign, in the locale's digits
     * (#159).
     */
    @Test
    fun eventImpactIsSignedInTheLocaleDigits() {
        assertEquals("+12", eventImpactText(12))
        assertEquals("\u22125", eventImpactText(-5))
        assertEquals("0", eventImpactText(0))
        Locale.setDefault(Locale.forLanguageTag("ar-EG"))
        assertEquals("+\u0661\u0662", eventImpactText(12))
        assertEquals("\u2212\u0665", eventImpactText(-5))
    }

    @Test
    fun everyMetricHasItsOwnTitle() {
        val titles = DetailMetric.entries.map { it.titleRes() }
        assertEquals(DetailMetric.entries.size, titles.toSet().size)
        assertEquals(R.string.metric_title_hrv, DetailMetric.Hrv.titleRes())
        assertEquals(R.string.trends_sleep_title, DetailMetric.Sleep.titleRes())
        assertEquals(R.string.fitness_age, DetailMetric.FitnessAge.titleRes())
    }

    @Test
    fun rangeLabelUsesTheDefaultLocale() {
        val week = MetricDetailMath.window(today, DetailRange.D7)
        assertEquals("27 Nov – 3 Dec", MetricDetailMath.rangeLabel(week, DetailRange.D7))
        // Months only, inside one month: just the month.
        val early = MetricDetailMath.window(LocalDate.of(2026, 12, 20), DetailRange.D7)
        assertEquals(
            "Dec",
            MetricDetailMath.rangeLabel(early, DetailRange.D7, monthsOnly = true),
        )
    }

    @Test
    fun shortRangesLabelEveryWeekBackFromTheLastDay() {
        val week = MetricDetailMath.dayAxisLabels(
            MetricDetailMath.window(today, DetailRange.D7),
            DetailRange.D7,
        )
        assertEquals(listOf("3"), week.map { it.text })
        val month = MetricDetailMath.dayAxisLabels(
            MetricDetailMath.window(today, DetailRange.D30),
            DetailRange.D30,
        )
        assertEquals(listOf("5", "12", "19", "26", "3"), month.map { it.text })
        val quarter = MetricDetailMath.dayAxisLabels(
            MetricDetailMath.window(today, DetailRange.D90),
            DetailRange.D90,
        )
        assertEquals(listOf("Oct", "Nov", "Dec"), quarter.map { it.text })
    }

    @Test
    fun showDayNeverOpensAFutureDay() {
        val past = HistoryPoint(today.minusDays(13), today.minusDays(7), 1.0, null, null)
        assertEquals(today.minusDays(7), MetricDetailMath.dayOf(past, today))
        val current = HistoryPoint(today.minusDays(2), today.plusDays(4), 1.0, null, null)
        assertEquals(today, MetricDetailMath.dayOf(current, today))
    }

    @Test
    fun dailySummariesFeedEachMetric() {
        val day = LocalDate.of(2026, 12, 1)
        val days = listOf(
            DailySummaryV2(
                calendarDate = "2026-12-01",
                bodyBattery = BodyBatteryV2(maxValue = 88, minValue = 12, latestValue = 55),
                stress = StressV2(avgLevel = 31),
                pulseOx = ValueStatsV2(avgValue = 96.0, minValue = 89.0),
                intensityMinutes = IntensityMinutesV2(moderate = 10, vigorous = 5),
                calories = CaloriesV2(burnedActive = 512.0),
                movement = MovementV2(
                    steps = GoalValueV2(value = 9000.0, distanceInMeters = 6400.0),
                ),
            ),
            // Stress -1 means "not enough data"; no date means no row.
            DailySummaryV2(calendarDate = "2026-12-02", stress = StressV2(avgLevel = -1)),
            DailySummaryV2(calendarDate = null, stress = StressV2(avgLevel = 40)),
        )
        fun of(metric: DetailMetric) = HistoryMappers.fromDailySummaries(metric, days)

        val bb = of(DetailMetric.BodyBattery)
        assertEquals(88.0, bb.primary[day]!!, eps)
        assertEquals(55.0, bb.latest[day]!!, eps)
        assertEquals(12.0, bb.secondary[day]!!, eps)
        assertEquals(mapOf(day to 31.0), of(DetailMetric.Stress).primary)
        val spo2 = of(DetailMetric.Spo2)
        assertEquals(96.0, spo2.primary[day]!!, eps)
        assertEquals(89.0, spo2.secondary[day]!!, eps)
        assertEquals(20.0, of(DetailMetric.Intensity).primary[day]!!, eps)
        assertEquals(512.0, of(DetailMetric.ActiveKcal).primary[day]!!, eps)
        assertEquals(6.4, of(DetailMetric.Distance).primary[day]!!, eps)
        assertTrue(of(DetailMetric.Weight).primary.isEmpty())
    }
}
