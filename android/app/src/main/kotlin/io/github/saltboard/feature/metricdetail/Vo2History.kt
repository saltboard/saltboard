// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.metric.Vo2Sport
import io.github.saltboard.core.metric.Vo2Trend
import io.github.saltboard.core.metric.Vo2Year
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.error.GarminException
import java.time.LocalDate

/**
 * VO2max: the years before the usual history, read on request ("Show earlier"). [readFrom] is the
 * oldest day that is loaded (null: none beyond the usual history), [loading] while a year is being
 * read, [error] why the last read stopped early (what arrived before stays).
 */
data class Vo2Earlier(
    val readFrom: LocalDate? = null,
    val loading: Boolean = false,
    val error: GarminException? = null,
)

/**
 * Pure rules of the VO2max history over all years (docs/ux-fitness-metrics.md section 3), on the
 * same 28-day blocks as the rest of the history, so every block has one cache key.
 */
internal object Vo2History {
    /** Blocks one "Show earlier" reads: 13 × 28 = 364 days, one request each. */
    const val STEP_BLOCKS = 13

    private val blockDays = DetailMetric.Vo2Max.source.chunkDays.toLong()

    /** Days of one "Show earlier"; without an estimate in them there is nothing earlier. */
    private val stepDays = STEP_BLOCKS * blockDays

    /** The first day of the oldest block that the All range of [date] loads by itself. */
    fun usualStart(date: LocalDate, today: LocalDate): LocalDate = MetricDetailMath.chunks(
        MetricDetailMath.fetchWindow(date, DetailRange.All, DetailMetric.Vo2Max),
        DetailMetric.Vo2Max.source.chunkDays,
        today,
    ).last().start

    /** The first day of the oldest block read for [state]'s day; always the first of a block. */
    fun readFrom(state: MetricDetailUiState): LocalDate {
        val usual = usualStart(state.date, state.today)
        return minOf(usual, state.vo2Earlier.readFrom ?: usual)
    }

    /** The [count] blocks before [day] (the first day of a block), newest first. */
    fun blocksBefore(day: LocalDate, count: Int = STEP_BLOCKS): List<DateRange> = (1..count).map {
        val start = day.minusDays(it * blockDays)
        DateRange(start, start.plusDays(blockDays - 1))
    }

    /** The blocks before [day] back to [oldest], newest first; empty when [oldest] is not older. */
    fun blocksBetween(oldest: LocalDate, day: LocalDate): List<DateRange> =
        generateSequence(day.minusDays(blockDays)) { it.minusDays(blockDays) }
            .takeWhile { !it.isBefore(oldest) }
            .map { DateRange(it, it.plusDays(blockDays - 1)) }
            .toList()

    /**
     * True when the search for earlier estimates is over: a whole step before the first estimate,
     * and before the usual history of today, was read and holds none.
     */
    fun nothingEarlier(state: MetricDetailUiState): Boolean {
        val usual = usualStart(state.today, state.today)
        val first = firstEstimate(state) ?: usual
        return !readFrom(state).isAfter(minOf(first, usual).minusDays(stepDays))
    }

    /** The oldest loaded estimate of either sport. */
    private fun firstEstimate(state: MetricDetailUiState): LocalDate? =
        (state.history.primary.keys + state.history.secondary.keys).minOrNull()

    /**
     * The days the History card shows: the range's own window; on All with earlier years read,
     * back to them, or to the start of the first estimate's year once there is nothing earlier.
     */
    fun window(state: MetricDetailUiState): DateRange {
        val usual = MetricDetailMath.window(state.date, state.range)
        val earlier = state.vo2Earlier.readFrom
        if (!state.showsAllVo2Years || earlier == null) return usual
        val first = firstEstimate(state)?.takeIf {
            nothingEarlier(state) && !it.isAfter(state.date)
        }
        val start = first?.let { maxOf(readFrom(state), it.withDayOfYear(1)) }
            ?: minOf(usual.start, earlier)
        return DateRange(start, state.date)
    }

    /** The yearly medians of the shown sport in [window] ([Vo2Trend.yearMedians]). */
    fun yearMedians(state: MetricDetailUiState): List<Vo2Year> = Vo2Trend.yearMedians(
        MetricDetailMath.vo2Estimates(state.history, state.vo2Sport),
        readFrom = window(state).start,
        date = state.date,
    )

    /** The days of the loaded estimates by sport. */
    fun days(history: HistoryData): Map<Vo2Sport, Set<LocalDate>> = mapOf(
        Vo2Sport.Running to history.primary.keys,
        Vo2Sport.Cycling to history.secondary.keys,
    )

    /** True when both sports are current, so the Running / Cycling switch shows. */
    fun showsSwitch(state: MetricDetailUiState): Boolean =
        Vo2Trend.currentSports(days(state.history), state.date).size == Vo2Sport.entries.size

    /**
     * The sport that All offers besides the shown one when there is no switch: the one that has
     * estimates but is over; null when there is none.
     */
    fun otherSport(state: MetricDetailUiState): Vo2Sport? {
        if (!state.showsAllVo2Years || showsSwitch(state)) return null
        return days(state.history).entries.firstOrNull { (sport, dates) ->
            sport != state.vo2Sport && dates.any { !it.isAfter(state.date) }
        }?.key
    }
}

/** VO2max on the All range: one dot per estimate, the yearly medians and "Show earlier". */
internal val MetricDetailUiState.showsAllVo2Years: Boolean
    get() = metric == DetailMetric.Vo2Max && range == DetailRange.All
