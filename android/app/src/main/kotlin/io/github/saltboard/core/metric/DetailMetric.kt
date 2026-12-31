// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.metric

import io.github.saltboard.core.stats.Polarity

/*
 * Keys of the metric detail screen (docs/ux-metric-detail.md), shared by the screens that open it
 * (Today, Trends), the navigation route and feature/metricdetail.
 */

/**
 * Where a metric's daily history comes from (each source has its own maximum range per request).
 */
enum class HistorySource(val chunkDays: Int) {
    /**
     * `v2/dailysummaries`; Garmin allows 365 days, the app fetches quarters so a short range stays
     * small.
     */
    DailySummaries(91),

    /** `hrv/daily` (max 28 days). */
    Hrv(28),

    /** `dailySleepSummariesByDate` (max 31 days). */
    Sleep(31),

    /** `weight/range` (max 365 days). */
    Weight(365),

    /** `maxmet/daily` (max 28 days): VO2max estimates. */
    MaxMet(28),

    /**
     * `fitnessage/v2/{date}`: one day per call, so history is sampled weekly (ux-fitness-metrics.md
     * section 1); [chunkDays] is the sampling step.
     */
    FitnessAgeWeekly(7),
}

/**
 * How the History card draws a metric. [Points] = values on the days they exist joined by a line
 * (weight, VO2max); [StepLine] = a value that holds between samples (fitness age).
 */
enum class HistoryChart { Line, Bars, RangeBars, Points, StepLine }

/** The metrics with a detail screen. Heart rate and resting heart rate share one screen. */
enum class DetailMetric(
    val source: HistorySource,
    val chart: HistoryChart,
    val polarity: Polarity,
    /**
     * "About the same" threshold for a change (health.md section 2), in the unit of the metric's
     * history: sleep in hours, percent with [percentChange]. One rule for the detail, Trends and
     * Me.
     */
    val threshold: Double,
    val percentChange: Boolean = false,
    /**
     * 1Y plots weekly totals instead of weekly means (intensity minutes, health.md: weekly total).
     */
    val weeklyTotal: Boolean = false,
) {
    HeartRate(HistorySource.DailySummaries, HistoryChart.Line, Polarity.LowerIsBetter, 3.0),
    Hrv(HistorySource.Hrv, HistoryChart.Line, Polarity.Neutral, 3.0),
    BodyBattery(
        HistorySource.DailySummaries,
        HistoryChart.RangeBars,
        Polarity.HigherIsBetter,
        10.0,
    ),
    Stress(HistorySource.DailySummaries, HistoryChart.Bars, Polarity.LowerIsBetter, 5.0),
    Spo2(HistorySource.DailySummaries, HistoryChart.Line, Polarity.Neutral, 1.0),
    Sleep(HistorySource.Sleep, HistoryChart.Bars, Polarity.HigherIsBetter, UsualBand.SLEEP_HOURS),
    Steps(
        HistorySource.DailySummaries,
        HistoryChart.Bars,
        Polarity.HigherIsBetter,
        10.0,
        percentChange = true,
    ),
    Intensity(
        HistorySource.DailySummaries,
        HistoryChart.Bars,
        Polarity.HigherIsBetter,
        10.0,
        percentChange = true,
        weeklyTotal = true,
    ),
    ActiveKcal(
        HistorySource.DailySummaries,
        HistoryChart.Bars,
        Polarity.Neutral,
        10.0,
        percentChange = true,
    ),
    Distance(
        HistorySource.DailySummaries,
        HistoryChart.Bars,
        Polarity.HigherIsBetter,
        10.0,
        percentChange = true,
    ),
    Weight(HistorySource.Weight, HistoryChart.Points, Polarity.Neutral, 0.1),

    /** Garmin's VO2max estimate (ml/kg/min), ux-fitness-metrics.md section 3. */
    Vo2Max(HistorySource.MaxMet, HistoryChart.Points, Polarity.HigherIsBetter, 1.0),

    /** Garmin's fitness age (years), sampled weekly, ux-fitness-metrics.md section 4. */
    FitnessAge(HistorySource.FitnessAgeWeekly, HistoryChart.StepLine, Polarity.LowerIsBetter, 1.0),
    ;

    /**
     * The ranges offered in the History card (docs/ux-metric-detail.md "Range selector placement"):
     * VO2max and fitness age change weekly at most, so they skip 7D and add All (3 years); the rest
     * offer 7D..1Y.
     */
    val ranges: List<DetailRange>
        get() = if (isFitnessEstimate) FITNESS_RANGES else DAILY_RANGES

    /**
     * Range shown when the screen opens without a valid one: 90D for the fitness estimates, 30D
     * otherwise.
     */
    val defaultRange: DetailRange
        get() = if (isFitnessEstimate) DetailRange.D90 else DetailRange.D30

    /** True for Garmin's slow-moving fitness estimates (no Day chart, no 7D, an All range). */
    val isFitnessEstimate: Boolean get() = this == Vo2Max || this == FitnessAge

    /** [range] when this metric offers it, else the nearest offered one (7D -> 30D, All -> 1Y). */
    fun coerceRange(range: DetailRange): DetailRange = when {
        range in ranges -> range
        range == DetailRange.All -> DetailRange.Y1
        else -> ranges.firstOrNull { it.days >= range.days } ?: defaultRange
    }

    companion object {
        private val DAILY_RANGES =
            listOf(DetailRange.D7, DetailRange.D30, DetailRange.D90, DetailRange.Y1)
        private val FITNESS_RANGES =
            listOf(DetailRange.D30, DetailRange.D90, DetailRange.Y1, DetailRange.All)

        fun fromName(name: String?): DetailMetric =
            entries.firstOrNull { it.name == name } ?: HeartRate
    }
}

/** Years of history the app keeps ([DetailRange.All]; product.md history limit). */
const val HISTORY_YEARS = 3

/**
 * History ranges of the metric detail screen; [days] counts the shown days ending on the selected
 * date.
 */
enum class DetailRange(val days: Int) {
    D7(7),
    D30(30),
    D90(90),
    Y1(365),

    /** Everything the app keeps: [HISTORY_YEARS] years (product.md history limit). */
    All(HISTORY_YEARS * 365 + 1),
    ;

    /** True when the chart plots weekly points (1Y and All) instead of days. */
    val isLong: Boolean get() = this == Y1 || this == All

    companion object {
        fun fromName(name: String?): DetailRange = entries.firstOrNull { it.name == name } ?: D30
    }
}
