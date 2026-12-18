// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.FitnessCardModel
import io.github.saltboard.core.metric.UsualSleepTimes
import io.github.saltboard.core.stats.Change
import io.github.saltboard.core.stats.Direction
import io.github.saltboard.core.stats.TrendMath
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.GuideNumbers
import io.github.saltboard.core.ui.LocalUnitSystem
import io.github.saltboard.core.ui.chart.CalendarHeatGrid
import io.github.saltboard.core.ui.chart.ShareBar
import io.github.saltboard.core.ui.chart.TrendBarChart
import io.github.saltboard.core.ui.components.ActivityGlyph
import io.github.saltboard.core.ui.components.ActivityTotalsLine
import io.github.saltboard.core.ui.components.FitnessCard
import io.github.saltboard.core.ui.components.LastWeighInLine
import io.github.saltboard.core.ui.components.SaltboardCard
import io.github.saltboard.core.ui.components.SkeletonLine
import io.github.saltboard.core.ui.components.TrendChevron
import io.github.saltboard.core.ui.components.durationText
import io.github.saltboard.core.ui.components.lastWeighInText
import io.github.saltboard.core.ui.components.viewTrendClickable
import io.github.saltboard.core.ui.is24HourClock
import io.github.saltboard.core.ui.spokenDuration
import io.github.saltboard.core.ui.theme.SaltboardCorners
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.icon
import io.github.saltboard.core.ui.theme.tabularNumbers
import java.time.LocalDate

// ---------------------------------------------------------------- insights

/**
 * Insights are messages, not metrics: `secondaryContainer` with `extraLarge` corners and
 * `onSecondaryContainer` text. The icon keeps its trend color and a label (health.md: never color alone).
 */
@Composable
internal fun InsightsCard(insights: List<TrendInsight>) {
    if (insights.isEmpty()) return
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
    ) {
        Column(
            Modifier.padding(SaltboardSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
        ) {
            insights.forEach { insight ->
                val (icon, tint) = when (insight.severity) {
                    InsightSeverity.Positive ->
                        Icons.Filled.CheckCircle to
                            SaltboardTheme.colors.trendGood

                    InsightSeverity.Info ->
                        Icons.Filled.Info to
                            MaterialTheme.colorScheme.onSecondaryContainer

                    InsightSeverity.Attention ->
                        Icons.Filled.Warning to
                            SaltboardTheme.colors.trendWarn
                }
                Row(
                    Modifier.semantics(mergeDescendants = true) {
                    },
                    horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
                ) {
                    Icon(
                        icon,
                        contentDescription = severityLabel(insight.severity),
                        tint = tint,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(insightText(insight), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun severityLabel(severity: InsightSeverity): String = stringResource(
    when (severity) {
        InsightSeverity.Positive -> R.string.trends_insight_positive
        InsightSeverity.Info -> R.string.trends_insight_info
        InsightSeverity.Attention -> R.string.trends_insight_attention
    },
)

@Composable
private fun insightText(insight: TrendInsight): String = when (insight) {
    is TrendInsight.IntensityGoalReached -> stringResource(
        R.string.trends_insight_intensity_reached,
        GuideNumbers.weeklyIntensityMinutes(),
    )

    is TrendInsight.IntensityToGo -> pluralStringResource(
        R.plurals.trends_insight_intensity_to_go,
        insight.minutesToGo,
        insight.minutesToGo,
        GuideNumbers.weeklyIntensityMinutes(),
    )

    is TrendInsight.IntensityMonthAverageReached -> pluralStringResource(
        R.plurals.trends_insight_intensity_month,
        insight.perWeek,
        Format.integer(insight.perWeek),
        GuideNumbers.weeklyIntensityMinutes(),
    )

    is TrendInsight.ShortNights ->
        stringResource(R.string.trends_insight_short_nights, GuideNumbers.sleepHours())

    is TrendInsight.Vo2MaxUp -> stringResource(R.string.trends_insight_vo2max_up)
}

// ---------------------------------------------------------------- totals row

/**
 * The totals tiles of [this] summary: one per known value, and the activity time's tile with
 * "Couldn't load" when the activities failed (an unknown time is never left out silently).
 */
private val TrendsSummary.totalsTiles: List<TotalKind>
    get() = buildList {
        if (steps.dailyAverage != null) add(TotalKind.Steps)
        if (distance.total != null) add(TotalKind.Distance)
        if (activeKcal.total != null) add(TotalKind.ActiveKcal)
        if (intensity.total != null) add(TotalKind.Intensity)
        if (failed.any(TrendsInput.Activities)) {
            add(TotalKind.ActivitiesFailed)
        } else if (activities.count > 0) {
            add(TotalKind.ActivityTime)
        }
    }

/**
 * True when the period has a day value for a totals tile: else the totals keep their slot with
 * the frame ([TotalsFrameCard]).
 */
internal val TrendsSummary.hasTotalsTiles: Boolean
    get() = steps.dailyAverage != null || distance.total != null || activeKcal.total != null ||
        intensity.total != null || activities.count > 0

@Composable
internal fun TotalsCard(summary: TrendsSummary) {
    val reference = summary.period.previousReference()
    val tiles = summary.totalsTiles
    if (tiles.isEmpty()) return
    SaltboardCard {
        Column(
            Modifier.padding(SaltboardSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
        ) {
            Text(
                stringResource(R.string.trends_totals_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(bottom = SaltboardSpacing.xxs),
            )
            // Tiles are contained blocks: `shapes.medium` on `surfaceContainer`, one level above the
            // card, equal height per row.
            tiles.chunked(2).forEach { row ->
                Row(
                    Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
                ) {
                    row.forEach { kind ->
                        Box(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(MaterialTheme.shapes.medium)
                                .background(MaterialTheme.colorScheme.surfaceContainer),
                        ) { TotalTileFor(kind, summary, reference) }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

/** A totals tile that opens its metric (ripple in the tile's `shapes.medium`, at least 48 dp). */
@Composable
private fun Modifier.tileClickable(metric: DetailMetric?): Modifier {
    val open = LocalOpenMetric.current
    val onClick = if (metric != null && open != null) ({ open(metric) }) else null
    return this.fillMaxSize().viewTrendClickable(
        MaterialTheme.shapes.medium,
        onClick,
    ).heightIn(min = 48.dp).padding(SaltboardSpacing.s)
}

@Composable
private fun TileLabel(text: String, tappable: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        // One line next to the chevron (a wrapped "Active calories per day" looks broken); the labels are short,
        // larger fonts ellipsize and TalkBack still reads the whole label.
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (tappable) TrendChevron(16.dp)
    }
}

private enum class TotalKind {
    Steps,
    Distance,
    ActiveKcal,
    Intensity,
    ActivityTime,

    /** The activities failed: the activity time is unknown ("—", "couldn't load"). */
    ActivitiesFailed,
}

@Composable
private fun TotalTileFor(kind: TotalKind, summary: TrendsSummary, reference: Reference) {
    val units = LocalUnitSystem.current
    when (kind) {
        TotalKind.Steps -> TotalTile(
            label = stringResource(R.string.trends_steps_per_day),
            value = Format.integer(summary.steps.dailyAverage),
            unit = null,
            secondary = withCoverage(
                stringResource(R.string.trends_total_value, Format.integer(summary.steps.total)),
                summary.coverage(summary.steps.perDay),
            ),
            change = summary.steps.change,
            changePending = summary.steps.changePending,
            reference = reference,
            metric = DetailMetric.Steps,
        )

        TotalKind.Distance -> TotalTile(
            label = stringResource(R.string.metric_distance),
            value =
                summary.distance.total?.let { Format.longDistanceMeasure(it, units).number }
                    ?: Format.decimal(null),
            unit = units.distanceUnit.symbol,
            secondary = stringResource(
                R.string.trends_per_day_value,
                Format.distance(summary.distance.dailyAverage, units),
            ),
            change = summary.distance.change,
            changePending = summary.distance.changePending,
            reference = reference,
            metric = DetailMetric.Distance,
        )

        TotalKind.ActiveKcal -> TotalTile(
            label = stringResource(R.string.trends_active_kcal_per_day),
            value = Format.integer(summary.activeKcal.dailyAverage),
            unit = stringResource(R.string.unit_kcal),
            secondary = stringResource(
                R.string.trends_total_value,
                Format.integer(summary.activeKcal.total),
            ),
            change = summary.activeKcal.change,
            changePending = summary.activeKcal.changePending,
            reference = reference,
            metric = DetailMetric.ActiveKcal,
        )

        TotalKind.Intensity -> IntensityTile(summary)

        TotalKind.ActivityTime -> TotalTile(
            label = stringResource(R.string.trends_activity_time),
            value = null,
            unit = null,
            duration = summary.activities.totalSeconds,
            secondary = pluralText(
                R.plurals.trends_activity_count,
                summary.activities.count,
                summary.activities.count,
            ),
            change = summary.activities.timeChange,
            changePending = summary.activities.changePending,
            reference = reference,
        )

        TotalKind.ActivitiesFailed -> TotalTile(
            label = stringResource(R.string.trends_activity_time),
            value = stringResource(R.string.today_value_missing),
            unit = null,
            secondary = stringResource(R.string.trends_tile_failed),
            change = null,
            reference = reference,
        )
    }
}

@Composable
private fun TotalTile(
    label: String,
    value: String?,
    unit: String?,
    duration: Double? = null,
    secondary: String?,
    change: Change?,
    reference: Reference,
    changePending: Boolean = false,
    formatDelta: (Double) -> String = { signedInt(it) },
    metric: DetailMetric? = null,
) {
    Column(
        Modifier.tileClickable(metric).semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.numberToLabel),
    ) {
        TileLabel(label, metric != null && LocalOpenMetric.current != null)
        if (duration != null) {
            HeroValue(durationText(duration, heroStyle(large = false)), label = null, large = false)
        } else {
            HeroValue(value = value.orEmpty(), unit = unit, label = null, large = false)
        }
        if (secondary != null) {
            Text(
                secondary,
                style = MaterialTheme.typography.bodySmall.tabularNumbers(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        ChangeLine(change, reference, pending = changePending, formatDelta = formatDelta)
    }
}

@Composable
private fun IntensityTile(summary: TrendsSummary) {
    val intensity = summary.intensity
    val isWeek = summary.period == TrendsPeriod.Week
    val shown = if (isWeek) intensity.total else intensity.perWeekAverage
    val goal = intensity.weeklyGoal
    Column(
        Modifier.tileClickable(DetailMetric.Intensity).semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.numberToLabel),
    ) {
        TileLabel(
            stringResource(
                if (isWeek) R.string.metric_intensity_minutes else R.string.trends_intensity_per_week,
            ),
            LocalOpenMetric.current != null,
        )
        HeroValue(
            value = Format.integer(shown),
            unit = stringResource(R.string.unit_min),
            label = null,
            large = false,
        )
        Text(
            stringResource(R.string.trends_of_goal, Format.integer(goal)),
            style = MaterialTheme.typography.bodySmall.tabularNumbers(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ShareBar(
            fraction = ((shown ?: 0.0) / goal).toFloat(),
            color = SaltboardTheme.colors.seriesIntensity,
            modifier = Modifier.padding(vertical = SaltboardSpacing.xxs),
        )
        ChangeLine(
            intensity.change,
            summary.period.previousReference(),
            pending = intensity.changePending,
        )
    }
}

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
        ChangeLine(steps.change, summary.period.previousReference(), pending = steps.changePending)
        StepsChart(summary, metric)
        UsualLine(
            steps.baseline?.let { Format.integer(it) },
            steps.changeVsBaseline,
            pending = steps.baselinePending,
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
 * [pending]: the baseline is still loading, so placeholders keep the two lines' place.
 */
@Composable
internal fun UsualLine(
    usual: String?,
    change: Change?,
    pending: Boolean = false,
    formatDelta: (Double) -> String = { signedInt(it) },
) {
    if (usual == null) {
        if (pending) UsualLinePlaceholder()
        return
    }
    StatLine(stringResource(R.string.trends_usual_28d, GuideNumbers.baselineDays()), usual)
    ChangeLine(change, Reference.Usual, formatDelta = formatDelta)
}

/**
 * The two [UsualLine] lines while their baseline loads (also in a card's skeleton): grey pills
 * as tall as the lines, so they fill in without moving the card.
 */
@Composable
internal fun UsualLinePlaceholder() {
    SkeletonLine(
        MaterialTheme.colorScheme.surfaceContainerHighest,
        MaterialTheme.typography.bodyMedium,
        USUAL_PLACEHOLDER_WIDTH,
    )
    ChangeLinePlaceholder(Reference.Usual)
}

// ---------------------------------------------------------------- sleep

@Composable
internal fun SleepCard(summary: TrendsSummary) {
    val sleep = summary.sleep
    if (!sleep.hasData) return
    // Fixed data-series color, never the dynamic primary.
    val primary = SaltboardTheme.colors.seriesSteps
    val colors = sleep.qualifierPerNight.map { q ->
        // Bars colored by Garmin's score qualifier (product.md "bar per night colored by score").
        when (q?.uppercase()) {
            "EXCELLENT" -> primary
            "GOOD" -> primary.copy(alpha = 0.75f)
            "FAIR" -> primary.copy(alpha = 0.5f)
            "POOR" -> primary.copy(alpha = 0.3f)
            else -> MaterialTheme.colorScheme.outline
        }
    }
    val hours = sleep.durationPerNight.map { it?.div(3600.0) }
    val metric = stringResource(R.string.trends_sleep_title)
    TrendCard(
        title = metric,
        trailing = pluralText(
            R.plurals.trends_short_nights,
            sleep.shortNights,
            sleep.shortNights,
            sleep.nights,
            GuideNumbers.sleepHours(),
        ),
        metric = DetailMetric.Sleep,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.l)) {
            val meanSeconds = sleep.meanDurationSeconds
            if (meanSeconds != null) {
                HeroValue(
                    durationText(meanSeconds, heroStyle()),
                    label = withCoverage(
                        stringResource(R.string.trends_avg_per_night),
                        summary.coverage(sleep.durationPerNight),
                        nights = true,
                    ),
                )
            } else {
                HeroValue(
                    Format.duration(null),
                    unit = null,
                    label = stringResource(R.string.trends_avg_per_night),
                )
            }
            if (sleep.meanScore != null) {
                HeroValue(
                    Format.integer(sleep.meanScore),
                    unit = null,
                    label = stringResource(R.string.trends_avg_sleep_score),
                )
            }
        }
        SleepChangeLines(summary)
        UsualTimesLine(sleep.usualTimes)
        TrendBarChart(
            values = hours,
            xLabels = xLabels(summary.period, summary.days),
            description = seriesDescription(
                metric,
                summary,
                sleep.durationPerNight,
                nights = true,
            ) {
                Format.duration(it)
            },
            tooltip = { i ->
                sleep.durationPerNight[i]?.let { seconds ->
                    val score = sleep.scorePerNight[i]?.let { " · ${Format.integer(it)}" }.orEmpty()
                    "${dayLabel(summary.days[i])} · ${Format.duration(seconds)}$score"
                }
            },
            formatTick = { Format.hours(it) },
            barColors = colors,
            futureFrom = summary.futureFrom,
            goal = TrendMath.SHORT_NIGHT_SECONDS / 3600.0,
            goalLabel = stringResource(R.string.trends_sleep_7h, GuideNumbers.sleepHours()),
        )
        Text(
            TrendsLegend.Sleep.text(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * The Sleep card's comparison with the previous period: the duration change, the score change
 * when the period has a score, and the hot-season note under them.
 */
@Composable
private fun SleepChangeLines(summary: TrendsSummary) {
    val sleep = summary.sleep
    ChangeLine(
        sleep.durationChange,
        summary.period.previousReference(),
        pending = sleep.changePending,
        formatDelta = ::signedDuration,
    )
    // The score line waits for the comparison period only when the period has a score.
    if (sleep.scoreChange != null || (sleep.changePending && sleep.meanScore != null)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
        ) {
            Text(
                stringResource(R.string.metric_sleep_score),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ChangeLine(
                sleep.scoreChange,
                summary.period.previousReference(),
                pending = sleep.changePending,
            )
        }
    }
    if (summary.hotSeasonNote) HotSeasonNote(R.string.trends_sleep_hot_season)
}

/**
 * "Usually 23:20–07:05 · varies by about 40 min" (docs/health.md §2, sleep timing), or only
 * "Usually 23:20–07:05" when the variation rounds to 0 min; nothing without [times] (too few
 * nights).
 */
@Composable
internal fun UsualTimesLine(times: UsualSleepTimes?) {
    if (times == null) return
    val is24Hour = is24HourClock()
    val window = Format.timeWindow(times.start, times.end, is24Hour)
    val start = Format.timeOfDay(times.start, is24Hour)
    val end = Format.timeOfDay(times.end, is24Hour)
    if (times.variationMinutes == 0) {
        SummaryLine(
            stringResource(R.string.trends_sleep_usual_times_steady, window),
            spoken = stringResource(R.string.trends_sleep_usual_times_steady_spoken, start, end),
        )
    } else {
        SummaryLine(
            stringResource(
                R.string.trends_sleep_usual_times,
                window,
                Format.duration(times.variationMinutes * 60),
            ),
            spoken = stringResource(
                R.string.trends_sleep_usual_times_spoken,
                start,
                end,
                spokenDuration(times.variationMinutes * 60.0),
            ),
        )
    }
}

// ---------------------------------------------------------------- activities by type

@Composable
internal fun ActivityTypesCard(summary: TrendsSummary) {
    val stats = summary.activities
    if (stats.byType.isEmpty()) return
    val maxSeconds = stats.byType.maxOf { it.seconds }.coerceAtLeast(1.0)
    TrendCard(
        title = stringResource(R.string.trends_activities_title),
        trailing = pluralText(R.plurals.trends_activity_count, stats.count, stats.count),
    ) {
        // The period's totals above the type rows; the count is in the header
        // (ux-activity-summaries.md).
        ActivityTotalsLine(stats.totals, withCount = false)
        val openActivities = LocalOpenActivities.current
        val showLabel = stringResource(R.string.activities_show)
        stats.byType.forEach { type ->
            val color = SaltboardTheme.colors.forActivity(type.group)
            // Each row opens the Activities list filtered to this group and period (ripple + chevron).
            val rowClick = openActivities?.let { open ->
                Modifier.clip(
                    MaterialTheme.shapes.small,
                ).clickable(onClickLabel = showLabel, role = Role.Button) {
                    open(type.group)
                }
            } ?: Modifier
            Row(
                modifier = Modifier.fillMaxWidth().then(
                    rowClick,
                ).heightIn(min = 48.dp).semantics(mergeDescendants = true) {
                },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
            ) {
                ActivityGlyph(type.group, size = 36.dp)
                Column(
                    Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
                ) {
                    Row(Modifier.fillMaxWidth()) {
                        Text(
                            groupName(type.group),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            "${Format.duration(
                                type.seconds,
                            )} · ${pluralText(
                                R.plurals.trends_activity_count,
                                type.count,
                                type.count,
                            )}",
                            style = MaterialTheme.typography.bodyMedium.tabularNumbers(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    ShareBar(fraction = (type.seconds / maxSeconds).toFloat(), color = color)
                }
                if (openActivities != null) TrendChevron(20.dp)
            }
        }
        if (stats.timeChange != null || stats.changePending) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.trends_activity_time),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(SaltboardSpacing.xs))
                ChangeLine(
                    stats.timeChange,
                    summary.period.previousReference(),
                    pending = stats.changePending,
                )
            }
        }
    }
}

@Composable
private fun groupName(group: ActivityGroup): String = stringResource(
    when (group) {
        ActivityGroup.Run -> R.string.trends_group_run
        ActivityGroup.Bike -> R.string.trends_group_bike
        ActivityGroup.Swim -> R.string.trends_group_swim
        ActivityGroup.WaterSports -> R.string.trends_group_water
        ActivityGroup.Walk -> R.string.trends_group_walk
        ActivityGroup.StrengthCardio -> R.string.trends_group_strength
        ActivityGroup.Other -> R.string.trends_group_other
    },
)

// ---------------------------------------------------------------- VO2max + weight

/**
 * The shared Fitness card (ux-fitness-metrics.md section 2.1): the VO2max change
 * is "this period vs the previous one"; each tile opens its detail.
 */
@Composable
internal fun TrendsFitnessCard(model: FitnessCardModel) {
    val open = LocalOpenMetric.current
    FitnessCard(
        model = model,
        changeText = { change ->
            if (change.direction == Direction.Same) {
                stringResource(R.string.fitness_change_same_short)
            } else {
                stringResource(
                    R.string.fitness_change_this_period,
                    Format.decimal(kotlin.math.abs(change.delta)),
                )
            }
        },
        onOpenVo2Max = open?.let { { it(DetailMetric.Vo2Max) } },
        onOpenFitnessAge = open?.let { { it(DetailMetric.FitnessAge) } },
    )
}

/**
 * The Weight card (docs/product.md, Week/Month): the period's latest weigh-in with its change and
 * average, or for a period without weigh-ins the latest one before it ([EarlierWeighInCard]).
 */
@Composable
internal fun WeightCard(summary: TrendsSummary) {
    val weight = summary.weight
    if (weight == null) {
        summary.earlierWeighIn?.let { EarlierWeighInCard(it, summary.today) }
        return
    }
    val units = LocalUnitSystem.current
    val unit = units.weightUnit.symbol
    TrendCard(
        title = stringResource(R.string.trends_weight_title),
        trailing = pluralText(R.plurals.trends_weigh_ins, weight.count, weight.count),
        metric = DetailMetric.Weight,
    ) {
        HeroValue(
            Format.weightMeasure(weight.latestKg, units).number,
            unit = unit,
            label = stringResource(R.string.trends_latest),
        )
        // Weight is neutral (health.md): arrow and number only, never a judgment color. The
        // change is a difference of weights, so it converts with the same factor.
        ChangeLine(weight.change, Reference.PeriodStart, onDate = weight.referenceDate) {
            signedDecimal(units.weight(it), " $unit")
        }
        if (weight.count >
            1
        ) {
            StatLine(
                stringResource(R.string.trends_period_average),
                Format.weight(weight.meanKg, units),
            )
        }
        weight.latestBodyFat?.let {
            StatLine(stringResource(R.string.trends_body_fat), "${Format.decimal(it)}%")
        }
    }
}

/**
 * The Weight card of a period without weigh-ins (#143), like Today's Weight card: the latest
 * weigh-in before it, muted, with "Last weigh-in ‹date›" (the history icon when it is out of
 * date, so the state is never colour alone) and its body fat. No change and no average: the
 * weigh-in is not the period's.
 */
@Composable
private fun EarlierWeighInCard(weighIn: EarlierWeighIn, today: LocalDate) {
    val units = LocalUnitSystem.current
    TrendCard(title = stringResource(R.string.trends_weight_title), metric = DetailMetric.Weight) {
        HeroValue(
            Format.weightMeasure(weighIn.kg, units).number,
            unit = units.weightUnit.symbol,
            label = null,
            muted = true,
        )
        val spokenDate = lastWeighInText(weighIn.date, today, long = true)
        LastWeighInLine(
            lastWeighInText(weighIn.date, today),
            weighIn.outOfDate,
            MaterialTheme.typography.labelMedium,
            Modifier.semantics { contentDescription = spokenDate },
        )
        weighIn.bodyFat?.let {
            StatLine(stringResource(R.string.trends_body_fat), "${Format.decimal(it)}%")
        }
    }
}

/** Width of the placeholder of a "usual" line whose baseline is still loading. */
private val USUAL_PLACEHOLDER_WIDTH = 200.dp
