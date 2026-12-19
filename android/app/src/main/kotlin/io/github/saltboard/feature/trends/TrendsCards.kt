// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import androidx.compose.foundation.background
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.stats.Change
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.GuideNumbers
import io.github.saltboard.core.ui.LocalUnitSystem
import io.github.saltboard.core.ui.chart.ShareBar
import io.github.saltboard.core.ui.components.SaltboardCard
import io.github.saltboard.core.ui.components.TrendChevron
import io.github.saltboard.core.ui.components.durationText
import io.github.saltboard.core.ui.components.viewTrendClickable
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.icon
import io.github.saltboard.core.ui.theme.tabularNumbers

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
