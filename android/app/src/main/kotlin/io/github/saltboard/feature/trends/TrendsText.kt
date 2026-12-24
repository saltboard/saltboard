// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import io.github.saltboard.R
import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.stats.Change
import io.github.saltboard.core.stats.Direction
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.ui.DateSkeleton
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.components.unbroken
import java.time.LocalDate
import java.time.format.TextStyle
import kotlin.math.abs

/*
 * Words the cards of Trends share: how days are named, the sentence that compares a period with the
 * one before it, and what TalkBack reads for the days of a chart.
 */

/** Opens a metric's detail for the shown period; null = nothing to open (a loading card). */
internal val LocalOpenMetric = staticCompositionLocalOf<((DetailMetric) -> Unit)?> { null }

/**
 * Opens the activities of the shown period, of one group or (null) all of them; null = nothing to
 * open.
 */
internal val LocalOpenActivities = staticCompositionLocalOf<((ActivityGroup?) -> Unit)?> { null }

/** Full day name for TalkBack: "Monday 3 December". */
internal fun dayLabelLong(date: LocalDate): String =
    Format.date(date, DateSkeleton.WEEKDAY_DAY_MONTH_LONG)

/** X-axis labels: day initials for a week, 1/8/15/22/29 for a month (design.md section 5). */
internal fun xLabels(period: TrendsPeriod, days: List<LocalDate>): List<String?> = days.map { d ->
    when {
        period == TrendsPeriod.Week -> Format.weekday(d.dayOfWeek, TextStyle.NARROW)
        (d.dayOfMonth - 1) % DAYS_A_WEEK == 0 -> Format.digits(d.dayOfMonth.toLong())
        else -> null
    }
}

/** Index of today within the period. */
internal fun TrendsSummary.todayIndex(): Int? = days.indexOf(today).takeIf { it >= 0 }

/** The days a comparison counts, on one line: "Mon–Tue" of a week, "Dec 1–22" of a month. */
internal fun daysText(days: DateRange, period: TrendsPeriod): String {
    val skeleton = when (period) {
        TrendsPeriod.Week -> DateSkeleton.WEEKDAY_SHORT
        TrendsPeriod.Month -> DateSkeleton.DAY_MONTH
    }
    return unbroken(
        if (days.dayCount == 1) {
            Format.date(days.start, skeleton)
        } else {
            Format.dateRange(days.start, days.endInclusive, skeleton)
        },
    )
}

/**
 * [daysText] of a comparison, and how many of them count when some were not worn in one of the two
 * periods: "Mon – Wed (2 of 3 days)".
 */
@Composable
internal fun comparedDaysText(days: ComparedDays, period: TrendsPeriod): String {
    val range = daysText(days.range, period)
    if (days.whole) return range
    val all = days.range.dayCount
    return "$range (${pluralStringResource(R.plurals.trends_coverage_days, all, days.worn, all)})"
}

/** "34%" the way the language writes it, on one line. */
@Composable
private fun percentText(delta: Double): String = unbroken(
    stringResource(R.string.composition_percent_value, Format.integer(abs(delta))),
)

/**
 * "Mon–Tue: 34% less than the week before": the [change] of [days], completed days of the shown
 * period, against the same days of the period before. A period that is over and was worn whole names
 * no days. One whole sentence per case, so every language orders its words itself.
 */
@Composable
internal fun comparisonSentence(
    change: Change,
    days: ComparedDays,
    summary: TrendsSummary,
): String {
    val week = summary.period == TrendsPeriod.Week
    val percent = percentText(change.delta)
    if (summary.isComplete && days.whole) {
        return when (change.direction) {
            Direction.Same -> samePeriodSentence(days, summary)

            Direction.Up -> stringResource(
                if (week) R.string.trends_more_week else R.string.trends_more_month,
                percent,
            )

            Direction.Down -> stringResource(
                if (week) R.string.trends_less_week else R.string.trends_less_month,
                percent,
            )
        }
    }
    val shown = comparedDaysText(days, summary.period)
    return when (change.direction) {
        Direction.Same -> samePeriodSentence(days, summary)

        Direction.Up -> stringResource(
            if (week) R.string.trends_more_week_days else R.string.trends_more_month_days,
            shown,
            percent,
        )

        Direction.Down -> stringResource(
            if (week) R.string.trends_less_week_days else R.string.trends_less_month_days,
            shown,
            percent,
        )
    }
}

/** "Dec 1–22: much like the month before", or without the days once the period is over. */
@Composable
internal fun samePeriodSentence(days: ComparedDays, summary: TrendsSummary): String {
    val week = summary.period == TrendsPeriod.Week
    return if (summary.isComplete && days.whole) {
        stringResource(if (week) R.string.trends_same_week else R.string.trends_same_month)
    } else {
        stringResource(
            if (week) R.string.trends_same_week_days else R.string.trends_same_month_days,
            comparedDaysText(days, summary.period),
        )
    }
}

/** "1 of 2 full days at goal", or null without a goal or a day to count ([StepsStats.daysAtGoal]). */
@Composable
internal fun daysAtGoalText(steps: StepsStats, isComplete: Boolean): String? {
    if (steps.goal == null || steps.goalDays == 0) return null
    // Today is not counted until it has reached the goal: "full days" says why it is missing.
    val plural = if (isComplete || steps.todayAtGoal) {
        R.plurals.trends_days_at_goal
    } else {
        R.plurals.trends_full_days_at_goal
    }
    return pluralStringResource(plural, steps.goalDays, steps.daysAtGoal, steps.goalDays)
}

/** Why a card of the shown period has no value: "no readings this week". */
@Composable
internal fun noReadingsText(period: TrendsPeriod): String = stringResource(
    when (period) {
        TrendsPeriod.Week -> R.string.trends_no_readings_week
        TrendsPeriod.Month -> R.string.trends_no_readings_month
    },
)

/**
 * The highest and the lowest of [values], one per day of [days], for TalkBack: "highest 10,702 on
 * Monday 21 December, lowest 6,541 on Tuesday 22 December"; null with fewer than two days.
 */
@Composable
internal fun spokenHighLow(
    days: List<LocalDate>,
    values: List<Double?>,
    write: @Composable (Double) -> String,
): String? {
    val summary = SeriesSummary.of(days, values) ?: return null
    return stringResource(
        R.string.trends_a11y_high_low,
        write(summary.highest.first),
        dayLabelLong(summary.highest.second),
        write(summary.lowest.first),
        dayLabelLong(summary.lowest.second),
    )
}

internal const val DAYS_A_WEEK = 7
