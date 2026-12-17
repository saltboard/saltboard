// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.prefetch

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.repository.DayCall
import java.time.LocalDate

/*
 * Prefetch (android/docs/architecture.md section 10): what to load around what the user looks at, so swiping to
 * the next day, or opening the Week tab, shows data at once. Pure planning here, by PrefetchRules (unit-tested
 * in PrefetchPlannerTest); the queue, budget and gates live in Prefetcher.
 */

/** What the user looks at. Screens report it; ViewModels never prefetch themselves. */
sealed interface PrefetchFocus {
    /** The Today pager shows [date]. */
    data class Day(val date: LocalDate) : PrefetchFocus

    /** Week or Month shows [range]; [kind] says how to step to the neighbours. */
    data class Period(val range: DateRange, val kind: PeriodKind) : PrefetchFocus

    /**
     * A metric detail shows [date]; [call] is the request of that day its page needs beyond the
     * history it has loaded (the Day card's, or the fitness age of the day).
     */
    data class MetricDay(val date: LocalDate, val call: DayCall<*>) : PrefetchFocus
}

enum class PeriodKind { Week, Month }

/** One unit of prefetch work; its parts are the repository calls a screen makes for it. */
sealed interface PrefetchItem {
    /**
     * The per-day parts of `day(date)` (the 28-day context buckets are shared and usually cached).
     */
    data class Day(val date: LocalDate) : PrefetchItem

    /**
     * The `PeriodCalls` parts of [range] and of its comparison period [previous], plus the
     * baseline and the fitness age of [range] (Week/Month load all of them).
     */
    data class Period(val range: DateRange, val previous: DateRange) : PrefetchItem

    /** One request of a day, [call] of [date] (a metric detail's neighbouring day). */
    data class DayPart(val date: LocalDate, val call: DayCall<*>) : PrefetchItem
}

object PrefetchPlanner {
    /**
     * The items to prefetch around [focus], in order, by [rules].
     *
     * Day: D−1, D+1, D−2, D+2, … up to [PrefetchRules.dayRadius] ([PrefetchRules.meteredDayRadius]
     * when [metered]): nearest first, the past before the future at equal distance, never after
     * [today] or before the history limit; then the warm-up of [PrefetchRules.warmPeriods] (weeks,
     * then months): the period containing [today], then [PrefetchRules.warmPreviousPeriods] periods
     * before it (the metered knobs when [metered]), so the Week and Month tabs open from the cache.
     *
     * Week/Month, for the kinds in [PrefetchRules.periodNeighbours]: the previous period (with its
     * own comparison period), then the next one if it has started; on a [metered] network only the
     * previous one, and only for the kinds in [PrefetchRules.meteredPeriodNeighbours].
     *
     * Metric detail: the focus's request of D−1, D+1, … up to [PrefetchRules.metricDayRadius]
     * ([PrefetchRules.meteredMetricDayRadius] when [metered]), in the Day order and limits, and no
     * warm-up: the detail's history is loaded by the screen and shared by its neighbouring days.
     */
    fun plan(
        focus: PrefetchFocus,
        today: LocalDate,
        metered: Boolean,
        rules: PrefetchRules = PrefetchRules.App,
    ): List<PrefetchItem> = when (focus) {
        is PrefetchFocus.Day -> days(focus.date, today, metered, rules) +
            warm(today, metered, rules)

        is PrefetchFocus.Period -> neighbours(focus, today, metered, rules)

        is PrefetchFocus.MetricDay -> {
            val radius = if (metered) rules.meteredMetricDayRadius else rules.metricDayRadius
            nearDays(focus.date, radius, today, rules).map { PrefetchItem.DayPart(it, focus.call) }
        }
    }

    private fun days(
        date: LocalDate,
        today: LocalDate,
        metered: Boolean,
        rules: PrefetchRules,
    ): List<PrefetchItem> {
        val radius = if (metered) rules.meteredDayRadius else rules.dayRadius
        return nearDays(date, radius, today, rules).map { PrefetchItem.Day(it) }
    }

    /**
     * The days up to [radius] away from [date], nearest first, the past before the future at
     * equal distance, never after [today] or before the history limit.
     */
    private fun nearDays(
        date: LocalDate,
        radius: Int,
        today: LocalDate,
        rules: PrefetchRules,
    ): List<LocalDate> {
        val oldest = today.minusYears(rules.historyYears)
        return (1..radius).flatMap { d ->
            listOf(date.minusDays(d.toLong()), date.plusDays(d.toLong()))
        }.filter { !it.isAfter(today) && !it.isBefore(oldest) }
    }

    /**
     * The periods the Week/Month tabs open on (containing [today]) and the ones before them, weeks
     * first, each with its comparison period.
     */
    private fun warm(today: LocalDate, metered: Boolean, rules: PrefetchRules): List<PrefetchItem> {
        val kinds = if (metered) rules.meteredWarmPeriods else rules.warmPeriods
        val back = if (metered) rules.meteredWarmPreviousPeriods else rules.warmPreviousPeriods
        return PeriodKind.entries.filter { it in kinds }.flatMap { kind ->
            val current = current(kind, today)
            (0..back.coerceAtLeast(0)).map { steps ->
                val range = shift(current, kind, -steps.toLong())
                PrefetchItem.Period(range, shift(range, kind, -1))
            }
        }
    }

    private fun neighbours(
        focus: PrefetchFocus.Period,
        today: LocalDate,
        metered: Boolean,
        rules: PrefetchRules,
    ): List<PrefetchItem> {
        val kinds = if (metered) rules.meteredPeriodNeighbours else rules.periodNeighbours
        if (focus.kind !in kinds) return emptyList()
        val previous = shift(focus.range, focus.kind, -1)
        val next = shift(focus.range, focus.kind, 1)
        val withNext = !metered && !next.start.isAfter(today)
        return buildList {
            add(PrefetchItem.Period(previous, shift(previous, focus.kind, -1)))
            if (withNext) add(PrefetchItem.Period(next, focus.range))
        }
    }

    /** The week or month containing [date] (ISO week, calendar month), as Week/Month show it. */
    fun current(kind: PeriodKind, date: LocalDate): DateRange = when (kind) {
        PeriodKind.Week -> DateRange.isoWeek(date)
        PeriodKind.Month -> DateRange.month(date)
    }

    /** The week or month [steps] away from [range] (a month keeps calendar-month bounds). */
    fun shift(range: DateRange, kind: PeriodKind, steps: Long): DateRange = when (kind) {
        PeriodKind.Week -> DateRange.isoWeek(range.start.plusWeeks(steps))
        PeriodKind.Month -> DateRange.month(range.start.withDayOfMonth(1).plusMonths(steps))
    }
}
