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
    /** Blocks one "Show earlier" reads at most: 13 × 28 = 364 days, one request each. */
    const val STEP_BLOCKS = 13

    /** "Show earlier" ends with the block of this day, so an empty search has an end. */
    val OLDEST: LocalDate = LocalDate.of(2012, 1, 1)

    private val blockDays = DetailMetric.Vo2Max.source.chunkDays.toLong()

    /** Days of one "Show earlier"; so many without an estimate say how far back was searched. */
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

    /** Whether every block of [days] was read ([MetricDetailUiState.readBlocks]). */
    fun isRead(state: MetricDetailUiState, days: DateRange): Boolean =
        MetricDetailMath.chunks(days, blockDays.toInt(), state.today)
            .all { it.start in state.readBlocks }

    /** True while there are days before the read ones, down to [OLDEST]. */
    fun canSearchEarlier(state: MetricDetailUiState): Boolean = readFrom(state).isAfter(OLDEST)

    /**
     * The blocks the next "Show earlier" reads, newest first: the [STEP_BLOCKS] before the oldest
     * read day, none that ends before [OLDEST]. A block between them and the usual history of today
     * that was left out (a day change stops a history load) comes first, so no hole stays.
     */
    fun nextBlocks(state: MetricDetailUiState): List<DateRange> {
        val from = readFrom(state)
        val newest = maxOf(from, usualStart(state.today, state.today))
        return blocksBetween(from.minusDays(stepDays), newest)
            .filter { it.start !in state.readBlocks && !it.endInclusive.isBefore(OLDEST) }
            .take(STEP_BLOCKS)
    }

    /** The blocks before [day] back to [oldest], newest first; empty when [oldest] is not older. */
    fun blocksBetween(oldest: LocalDate, day: LocalDate): List<DateRange> =
        generateSequence(day.minusDays(blockDays)) { it.minusDays(blockDays) }
            .takeWhile { !it.isBefore(oldest) }
            .map { DateRange(it, it.plusDays(blockDays - 1)) }
            .toList()

    /** The oldest loaded estimate of the shown sport up to the shown day. */
    fun firstEstimate(state: MetricDetailUiState): LocalDate? =
        state.vo2Values().keys.filter { !it.isAfter(state.date) }.minOrNull()

    /**
     * The first day searched, once a whole step before [firstEstimate] (or up to the shown day when
     * there is none) was read and holds no estimate; null before that. It may still be a break: the
     * search can go on.
     */
    fun searchedFrom(state: MetricDetailUiState): LocalDate? {
        val from = readFrom(state)
        val lastEmpty = firstEstimate(state)?.minusDays(1) ?: state.date
        return from.takeIf {
            !it.plusDays(stepDays - 1).isAfter(lastEmpty) && isRead(state, DateRange(it, lastEmpty))
        }
    }

    /**
     * The days the History card shows: the range's own window; on All with earlier years read,
     * back to them, or to the start of the first estimate's year while only empty years were read
     * before it.
     */
    fun window(state: MetricDetailUiState): DateRange {
        val usual = MetricDetailMath.window(state.date, state.range)
        val earlier = state.vo2Earlier.readFrom
        if (!state.showsAllVo2Years || earlier == null) return usual
        val first = firstEstimate(state)?.takeIf { searchedFrom(state) != null }
        val start = first?.let { maxOf(readFrom(state), it.withDayOfYear(1)) }
            ?: minOf(usual.start, earlier)
        return DateRange(start, state.date)
    }

    /**
     * The yearly medians of the shown sport in [window] ([Vo2Trend.yearMedians]); a year with a
     * block that was not read (still loading, or refused) has none.
     */
    fun yearMedians(state: MetricDetailUiState): List<Vo2Year> = Vo2Trend.yearMedians(
        MetricDetailMath.vo2Estimates(state.history, state.vo2Sport),
        readFrom = window(state).start,
        date = state.date,
    ).filter {
        val first = LocalDate.of(it.year, 1, 1)
        isRead(state, DateRange(first, minOf(first.plusYears(1).minusDays(1), state.date)))
    }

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
