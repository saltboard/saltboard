// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import io.github.saltboard.core.stats.Change
import io.github.saltboard.core.stats.ComparableDays
import io.github.saltboard.core.stats.Polarity
import io.github.saltboard.core.stats.TrendMath
import io.github.saltboard.core.stats.comparableDays
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.model.DailySummaryV2
import java.time.LocalDate

/*
 * What the change lines of Week and Month compare (docs/health.md section 2, "Comparisons use
 * completed days"). The big numbers and the charts show every day up to today; a change line
 * reads only the days that [comparableDays] allows. Pure Kotlin, tested in TrendsComparisonTest.
 */

/**
 * One metric of the shown period ([current]) and of the period before it ([previous]), both over
 * the comparable days; null where those days have no value. [waiting]: the period before is still
 * loading.
 */
data class Compared(
    val current: Double?,
    val previous: Double?,
    private val waiting: Boolean = false,
) {
    /** A change will show once the period before has loaded: its line keeps its place. */
    val pending: Boolean get() = waiting && current != null

    /** The change against the period before ([TrendMath.change]). */
    fun change(threshold: Double, polarity: Polarity, percent: Boolean = false): Change? =
        TrendMath.change(current, previous, threshold, polarity, percent)
}

/**
 * Compares the values of [range] with those of [previous], the period before it, as of [today].
 * The values of the period before are null while they are loading.
 */
class PeriodComparison(
    val range: DateRange,
    private val previous: DateRange,
    private val today: LocalDate,
) {
    /**
     * A metric that grows or moves during the day (steps, distance, calories, intensity minutes,
     * resting heart rate, stress, the day's highest Body Battery): completed days only. [summary]
     * turns the values, one per compared day, into the compared number.
     */
    fun <T> days(
        shown: Map<LocalDate, T>,
        before: Map<LocalDate, T>?,
        summary: (List<Double?>) -> Double? = TrendMath::mean,
        value: (T) -> Double?,
    ): Compared = compare(comparableDays(range, previous, today), shown, before, summary, value)

    /**
     * A metric of the night that ends on the day (sleep, HRV, overnight charge): final once the
     * watch has sent it, so today counts as soon as it has a value.
     */
    fun <T> nights(
        shown: Map<LocalDate, T>,
        before: Map<LocalDate, T>?,
        value: (T) -> Double?,
    ): Compared {
        val todayIsFinal = shown[today]?.let(value) != null
        val days = comparableDays(range, previous, today, todayIsFinal)
        return compare(days, shown, before, TrendMath::mean, value)
    }

    private fun <T> compare(
        days: ComparableDays?,
        shown: Map<LocalDate, T>,
        before: Map<LocalDate, T>?,
        summary: (List<Double?>) -> Double?,
        value: (T) -> Double?,
    ): Compared {
        fun of(range: DateRange?, values: Map<LocalDate, T>?): Double? {
            if (range == null || values == null) return null
            return summary(TrendMath.perDay(range.days(), values, value))
        }
        return Compared(
            of(days?.current, shown),
            of(days?.previous, before),
            waiting = before == null,
        )
    }
}

/**
 * The daily summaries behind a Week/Month page: those of the shown period ([shown]), of the
 * period before it ([before], null while loading) and of the 28-day [baseline].
 */
internal class PeriodDays(
    private val comparison: PeriodComparison,
    private val shown: Map<LocalDate, DailySummaryV2>,
    private val before: Map<LocalDate, DailySummaryV2>?,
    private val baseline: List<DailySummaryV2>,
    /** The baseline is still loading. */
    val baselinePending: Boolean,
) {
    private val days = comparison.range.days()

    /** One value per day of the shown period, today included; null where there is none. */
    fun perDay(value: (DailySummaryV2) -> Double?): List<Double?> =
        TrendMath.perDay(days, shown, value)

    /** The person's usual [value]: the baseline's mean, null with too few valid days. */
    fun usual(value: (DailySummaryV2) -> Double?): Double? = TrendMath.baseline(baseline.map(value))

    /** [PeriodComparison.days] of [value]. */
    fun compared(
        summary: (List<Double?>) -> Double? = TrendMath::mean,
        value: (DailySummaryV2) -> Double?,
    ): Compared = comparison.days(shown, before, summary, value)

    /** [PeriodComparison.nights] of [value]. */
    fun comparedNights(value: (DailySummaryV2) -> Double?): Compared =
        comparison.nights(shown, before, value)
}
