// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.metric

import io.github.saltboard.core.stats.Change
import io.github.saltboard.core.stats.Polarity
import io.github.saltboard.core.stats.TrendMath
import io.github.saltboard.core.time.DateRange
import java.time.LocalDate
import kotlin.math.floor

/** The VO2max medians of the last days ([recent]) and of as many days before, with the [change]. */
data class Vo2Medians(val recent: Double, val before: Double, val change: Change)

/**
 * The median of the VO2max estimates of one calendar year, to one decimal.
 *
 * @property first the day of the year's first estimate.
 * @property last the day of its last one.
 * @property months in how many different months its estimates lie.
 */
data class Vo2Year(
    val median: Double,
    val first: LocalDate,
    val last: LocalDate,
    val months: Int,
) {
    val year: Int get() = first.year
}

/** The change from the median of the [first] year to that of the [last] one. */
data class Vo2YearsChange(val first: Vo2Year, val last: Vo2Year, val change: Change)

/**
 * The VO2max detail's change and yearly medians (docs/ux-fitness-metrics.md section 3): medians of
 * many estimates, since one single estimate says little, and which sport the detail shows. Each
 * function takes the estimates of one sport. Medians are rounded to the one decimal they are shown
 * with before they are compared, so the shown numbers add up.
 */
object Vo2Trend {
    /** Days of each half of [recentChange]: the last 90 days against the 90 before. */
    const val HALF_DAYS = 90

    /** Days before and including the shown date that [recentChange] reads. */
    const val COMPARED_DAYS = 2 * HALF_DAYS

    /** Fewer estimates than this have no median: one or two are single readings. */
    const val MIN_ESTIMATES = 3

    /**
     * A year with estimates in fewer different months stands for a part of the year only, such as
     * the first weeks with a watch, so [yearsChange] leaves it out.
     */
    const val MIN_MONTHS = 3

    /**
     * The smallest span of a VO2max chart's axis in ml/kg/min (docs/health.md section 2.3): with a
     * change below 1 "about the same", a year within 1 must not fill the chart.
     */
    const val AXIS_SPAN = 4

    /** A sport without an estimate in this many days before the shown date is over. */
    const val CURRENT_DAYS = 365

    /**
     * The median of the last [HALF_DAYS] days up to [date] against the [HALF_DAYS] days before;
     * null when either half has fewer than [MIN_ESTIMATES] estimates.
     */
    fun recentChange(estimates: List<Vo2Estimate>, date: LocalDate): Vo2Medians? {
        fun half(end: LocalDate): Double? {
            val days = DateRange.lastDays(end, HALF_DAYS)
            return median(estimates.filter { it.date in days })
        }
        val recent = half(date) ?: return null
        val before = half(date.minusDays(HALF_DAYS.toLong())) ?: return null
        return Vo2Medians(recent, before, change(recent, before))
    }

    /**
     * The median of each calendar year up to [date], oldest first. A year counts only when it has
     * [MIN_ESTIMATES] estimates and was read from its first day on ([readFrom]): the median of the
     * last weeks of a year would pass for the whole year's. Whether its estimates are spread over
     * enough of the year for a comparison is [yearsChange]'s question.
     */
    fun yearMedians(
        estimates: List<Vo2Estimate>,
        readFrom: LocalDate,
        date: LocalDate,
    ): List<Vo2Year> = estimates.filter { !it.date.isAfter(date) }
        .groupBy { it.date.year }
        .toSortedMap()
        .filterKeys { !LocalDate.of(it, 1, 1).isBefore(readFrom) }
        .values
        .mapNotNull { inYear -> median(inYear)?.let { yearOf(inYear.map(Vo2Estimate::date), it) } }

    private fun yearOf(days: List<LocalDate>, median: Double) =
        Vo2Year(median, days.min(), days.max(), days.distinctBy { it.month }.size)

    /**
     * The first of [years] with estimates in at least [MIN_MONTHS] different months against the
     * last such year; null with fewer than two of them.
     */
    fun yearsChange(years: List<Vo2Year>): Vo2YearsChange? {
        val spread = years.filter { it.months >= MIN_MONTHS }
        if (spread.size < 2) return null
        val first = spread.first()
        val last = spread.last()
        return Vo2YearsChange(first, last, change(last.median, first.median))
    }

    /** The sports of [estimates] (dates by sport) with one in [CURRENT_DAYS] days up to [date]. */
    fun currentSports(
        estimates: Map<Vo2Sport, Collection<LocalDate>>,
        date: LocalDate,
    ): List<Vo2Sport> {
        val recent = DateRange.lastDays(date, CURRENT_DAYS)
        return Vo2Sport.entries.filter { sport -> estimates[sport].orEmpty().any { it in recent } }
    }

    /**
     * The sport the detail shows: the user's [choice] while that sport is current, or on
     * [allYears], where a sport that is over stays reachable; otherwise the current sport (running
     * before cycling), else the one with the newest estimate, else running.
     */
    fun shownSport(
        estimates: Map<Vo2Sport, Collection<LocalDate>>,
        date: LocalDate,
        choice: Vo2Sport?,
        allYears: Boolean,
    ): Vo2Sport {
        val current = currentSports(estimates, date)
        val newest = estimates.mapNotNull { (sport, dates) ->
            dates.filter { !it.isAfter(date) }.maxOrNull()?.let { sport to it }
        }
        val chosen = choice?.takeIf { c ->
            c in current ||
                (allYears && newest.any { it.first == c })
        }
        return chosen
            ?: current.firstOrNull()
            ?: newest.maxByOrNull { it.second }?.first
            ?: Vo2Sport.Running
    }

    private fun median(estimates: List<Vo2Estimate>): Double? =
        estimates.takeIf { it.size >= MIN_ESTIMATES }
            ?.let { list -> TrendMath.median(list.map { it.precise }) }
            ?.let(::tenths)

    /** [now] against [then] with VO2max's ±1 threshold (health.md section 2). */
    private fun change(now: Double, then: Double): Change {
        val delta = tenths(now - then)
        val change = TrendMath.change(
            delta,
            0.0,
            FitnessMath.CHANGE_THRESHOLD,
            Polarity.HigherIsBetter,
        )
        return checkNotNull(change) { "both medians exist" }
    }

    private fun tenths(value: Double): Double = floor(value * 10 + 0.5) / 10
}
