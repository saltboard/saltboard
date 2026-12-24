// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.stats.Change
import io.github.saltboard.core.stats.TrendMath
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.GuideNumbers
import io.github.saltboard.core.ui.chart.CalendarHeatGrid
import io.github.saltboard.core.ui.chart.TrendBarChart
import io.github.saltboard.core.ui.components.SkeletonLine
import io.github.saltboard.core.ui.signedInt
import io.github.saltboard.core.ui.theme.SaltboardCorners
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import java.time.LocalDate

// ---------------------------------------------------------------- Month heat-grid

/**
 * The Month calendar: a cell per day tinted by steps, a dot per day with an activity. [showEmpty]
 * draws every cell even without data (an empty month, or activities that failed); when the
 * activities failed, the legend and TalkBack say so instead of implying days without activity.
 */
@Composable
internal fun HeatGridCard(
    summary: TrendsSummary,
    onOpenDay: (LocalDate) -> Unit,
    showEmpty: Boolean = false,
) {
    val activitiesFailed = summary.failed.any(TrendsInput.Activities)
    // An empty month still draws every cell, plain (docs/ux-empty-states.md section 5).
    if (!showEmpty && summary.steps.validDays == 0 &&
        summary.activities.activeDays.isEmpty()
    ) {
        return
    }
    val levels = summary.steps.perDay.map { TrendMath.heatLevel(it, summary.steps.goal) }
    val activitySuffix = stringResource(R.string.period_cell_activity)
    // One TalkBack node per day: "Wednesday 3 December, 8,412 steps, 84 percent of goal, activity".
    val cellTexts = summary.days.mapIndexed { i, date ->
        val steps = summary.steps.perDay.getOrNull(i)
        val base = if (steps == null) {
            stringResource(R.string.period_cell_no_data, dayLabelLong(date))
        } else {
            val percent = (steps / summary.steps.goal * 100).toInt()
            stringResource(
                R.string.period_cell_steps,
                dayLabelLong(date),
                Format.integer(steps),
                percent,
            )
        }
        if (date in summary.activities.activeDays) base + activitySuffix else base
    }
    TrendCard(
        title = stringResource(R.string.trends_calendar_title),
        trailing = daysAtGoal(summary.steps.daysAtGoal, summary.steps.validDays),
    ) {
        CalendarHeatGrid(
            days = summary.days,
            levels = levels,
            dotDays = summary.activities.activeDays,
            today = summary.today,
            weekdayLabels = weekdayInitials(),
            description = if (activitiesFailed) {
                stringResource(
                    R.string.trends_calendar_desc_activities_failed,
                    pluralStringResource(
                        R.plurals.trends_calendar_desc_goal,
                        summary.steps.validDays,
                        summary.steps.daysAtGoal,
                        summary.steps.validDays,
                    ),
                )
            } else {
                calendarDescription(
                    summary.steps.daysAtGoal,
                    summary.steps.validDays,
                    summary.activities.activeDays.size,
                )
            },
            onDayClick = onOpenDay,
            openDayLabel = stringResource(R.string.period_open_day),
            cellDescription = { i -> cellTexts[i] },
        )
        if (activitiesFailed) {
            // No dots is unknown here, not "no activity": the legend says so instead.
            Text(
                stringResource(R.string.trends_calendar_activities_failed),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
            ) {
                Box(
                    Modifier.size(
                        6.dp,
                    ).clip(SaltboardCorners.Circle).background(MaterialTheme.colorScheme.onSurface),
                )
                Text(
                    stringResource(R.string.trends_calendar_legend),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

// ---------------------------------------------------------------- steps

@Composable
internal fun StepsCard(summary: TrendsSummary) {
    val steps = summary.steps
    val avg = steps.dailyAverage ?: return
    val metric = stringResource(R.string.metric_steps)
    TrendCard(
        title = metric,
        trailing = daysAtGoal(steps.daysAtGoal, steps.validDays),
        metric = DetailMetric.Steps,
    ) {
        HeroValue(
            Format.integer(avg),
            unit = null,
            label = withCoverage(
                stringResource(R.string.trends_daily_average),
                summary.coverage(steps.perDay),
            ),
        )
        ChangeLine(steps.change, summary.previousReference(), pending = steps.changePending)
        StepsChart(summary, metric)
        UsualLine(
            steps.baseline?.let { Format.integer(it) },
            steps.changeVsBaseline,
            pending = steps.baselinePending,
            compares = summary.comparesDays,
        )
    }
}

/** "3 of 7 days at goal": the noun agrees with [validDays], the days with step data. */
@Composable
internal fun daysAtGoal(daysAtGoal: Int, validDays: Int): String =
    pluralStringResource(R.plurals.trends_days_at_goal, validDays, daysAtGoal, validDays)

/**
 * TalkBack text of the month calendar: "Calendar of the month. 12 of 30 days reached the step
 * goal, 1 day with an activity." Each count is its own plural, because the two nouns agree with
 * different numbers: the goal part with [validDays], the activity part with [activeDays].
 */
@Composable
internal fun calendarDescription(daysAtGoal: Int, validDays: Int, activeDays: Int): String =
    stringResource(
        R.string.trends_calendar_desc,
        pluralStringResource(R.plurals.trends_calendar_desc_goal, validDays, daysAtGoal, validDays),
        pluralStringResource(R.plurals.trends_calendar_desc_activity, activeDays, activeDays),
    )

/**
 * The steps bars of a period: 0-step days as baseline ticks, future days with faded labels, and
 * the TalkBack line "Steps this week, 3 of 7 days with data, total 24,310 …". Shared by the steps
 * card and its empty frame.
 */
@Composable
internal fun StepsChart(summary: TrendsSummary, metric: String) {
    val steps = summary.steps
    val zeroTooltip = summary.days.map {
        stringResource(R.string.trends_steps_zero_tooltip, dayLabel(it), Format.integer(0))
    }
    TrendBarChart(
        values = steps.perDay,
        xLabels = xLabels(summary.period, summary.days),
        description = seriesDescription(
            metric,
            summary,
            steps.perDay,
            total = steps.total?.let { Format.integer(it) },
        ) { Format.integer(it) },
        tooltip = { i ->
            steps.perDay[i]?.let { "${dayLabel(summary.days[i])} · ${Format.integer(it)}" }
                ?: zeroTooltip[i].takeIf { steps.zeroDays.getOrNull(i) == true }
        },
        formatTick = ::compactTick,
        highlightIndex = summary.todayIndex(),
        goal = steps.goal,
        goalLabel = stringResource(R.string.trends_goal),
        zeroTicks = steps.zeroDays,
        futureFrom = summary.futureFrom,
    )
}

/**
 * "Your usual (28 days): X" + change vs usual; hidden when the baseline is not valid (< 14 days).
 * [pending]: the baseline is still loading, so placeholders keep the lines' place; the change
 * line has one only when the period [compares] its days ([TrendsSummary.comparesDays]).
 */
@Composable
internal fun UsualLine(
    usual: String?,
    change: Change?,
    pending: Boolean = false,
    compares: Boolean = true,
    formatDelta: (Double) -> String = { signedInt(it) },
) {
    if (usual == null) {
        if (pending) UsualLinePlaceholder(compares)
        return
    }
    StatLine(stringResource(R.string.trends_usual_28d, GuideNumbers.baselineDays()), usual)
    ChangeLine(change, Reference.Usual, formatDelta = formatDelta)
}

/**
 * The [UsualLine] lines while their baseline loads (also in a card's skeleton): grey pills
 * as tall as the lines, so they fill in without moving the card. The change line has one only
 * when the period [compares] its days.
 */
@Composable
internal fun UsualLinePlaceholder(compares: Boolean) {
    SkeletonLine(
        MaterialTheme.colorScheme.surfaceContainerHighest,
        MaterialTheme.typography.bodyMedium,
        USUAL_PLACEHOLDER_WIDTH,
    )
    if (compares) ChangeLinePlaceholder(Reference.Usual)
}

/** Width of the placeholder of a "usual" line whose baseline is still loading. */
private val USUAL_PLACEHOLDER_WIDTH = 200.dp
