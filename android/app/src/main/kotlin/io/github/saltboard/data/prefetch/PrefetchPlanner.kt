// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.prefetch

import io.github.saltboard.core.metric.Vo2Blocks
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.repository.PeriodKind
import io.github.saltboard.data.repository.PrefetchFocus
import io.github.saltboard.data.repository.PrefetchItem
import java.time.LocalDate

/*
 * Prefetch (android/docs/architecture.md section 10): what to load around what the user looks at, so swiping to
 * the next day, or opening Trends, shows data at once. Pure planning here, by PrefetchRules (unit-tested
 * in PrefetchPlannerTest); the queue, budget and gates live in Prefetcher.
 */

object PrefetchPlanner {
    /**
     * The items to prefetch around [focus], in order, by [rules].
     *
     * Day: D−1, D+1, D−2, D+2, … up to [PrefetchRules.dayRadius] ([PrefetchRules.meteredDayRadius]
     * when [metered]): nearest first, the past before the future at equal distance, never after
     * [today] or before the history limit; then the warm-up of [PrefetchRules.warmPeriods] (weeks,
     * then months): the period containing [today], then [PrefetchRules.warmPreviousPeriods] periods
     * before it (the metered knobs when [metered]), so Trends opens from the cache in both lengths.
     *
     * Trends, for the kinds in [PrefetchRules.periodNeighbours]: the previous period (with its
     * own comparison period), then the next one if it has started; on a [metered] network only the
     * previous one, and only for the kinds in [PrefetchRules.meteredPeriodNeighbours]. Then the
     * period a change of the length opens ([PrefetchRules.otherLength],
     * [PrefetchRules.meteredOtherLength]), with its comparison period.
     *
     * Metric detail: the focus's request of D−1, D+1, … up to [PrefetchRules.metricDayRadius]
     * ([PrefetchRules.meteredMetricDayRadius] when [metered]), in the Day order and limits, and no
     * warm-up: the detail's history is loaded by the screen and shared by its neighbouring days.
     *
     * VO2max years: the next year of 28-day blocks before what Me has read, newest first, down to
     * the start of the usual history ([PrefetchRules.vo2Years], [PrefetchRules.meteredVo2Years]).
     * One year at a time, so Me can stop where the estimates begin.
     *
     * The rest of the past of Me: the one part it names ([PrefetchRules.meHistory],
     * [PrefetchRules.meteredMeHistory]).
     */
    fun plan(
        focus: PrefetchFocus,
        today: LocalDate,
        metered: Boolean,
        rules: PrefetchRules = PrefetchRules.App,
    ): List<PrefetchItem> = when (focus) {
        is PrefetchFocus.Day -> days(focus, today, metered, rules) +
            warm(today, metered, rules)

        is PrefetchFocus.Period -> neighbours(focus, today, metered, rules) +
            otherLength(focus, metered, rules)

        is PrefetchFocus.MetricDay -> {
            val radius = if (metered) rules.meteredMetricDayRadius else rules.metricDayRadius
            nearDays(focus.date, radius, today, rules).map { PrefetchItem.DayPart(it, focus.call) }
        }

        is PrefetchFocus.Vo2Years -> {
            val wanted = if (metered) rules.meteredVo2Years else rules.vo2Years
            val blocks = Vo2Blocks.between(Vo2Blocks.usualStart(today), focus.readFrom)
                .take(Vo2Blocks.YEAR_BLOCKS)
            listOfNotNull(PrefetchItem.Vo2Years(blocks).takeIf { wanted && blocks.isNotEmpty() })
        }

        is PrefetchFocus.MeHistory -> {
            val wanted = if (metered) rules.meteredMeHistory else rules.meHistory
            listOfNotNull(PrefetchItem.MeHistory(focus.part, today).takeIf { wanted })
        }
    }

    /** The days around the [focus], each with what the focused day asks for: no hidden card. */
    private fun days(
        focus: PrefetchFocus.Day,
        today: LocalDate,
        metered: Boolean,
        rules: PrefetchRules,
    ): List<PrefetchItem> {
        val radius = if (metered) rules.meteredDayRadius else rules.dayRadius
        return nearDays(focus.date, radius, today, rules).map { PrefetchItem.Day(it, focus.calls) }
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
     * The periods Trends opens on (containing [today]) and the ones before them, weeks first, each
     * with its comparison period.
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

    private fun otherLength(
        focus: PrefetchFocus.Period,
        metered: Boolean,
        rules: PrefetchRules,
    ): List<PrefetchItem> {
        val wanted = if (metered) rules.meteredOtherLength else rules.otherLength
        val other = focus.otherLength?.takeIf { wanted } ?: return emptyList()
        return listOf(PrefetchItem.Period(other, shift(other, focus.kind.other, -1)))
    }

    /** The week or month containing [date] (ISO week, calendar month), as Trends shows it. */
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
