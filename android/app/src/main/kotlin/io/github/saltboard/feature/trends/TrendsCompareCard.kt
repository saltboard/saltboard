// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.metric.ChangeRow
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.stats.Direction
import io.github.saltboard.core.ui.Bidi
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.components.ActivityGlyph
import io.github.saltboard.core.ui.components.CardSkeleton
import io.github.saltboard.core.ui.components.GoalBar
import io.github.saltboard.core.ui.components.MetricListRow
import io.github.saltboard.core.ui.components.MetricTextRow
import io.github.saltboard.core.ui.components.RowsCard
import io.github.saltboard.core.ui.components.StatusLine
import io.github.saltboard.core.ui.components.TopicBadgeLargeSize
import io.github.saltboard.core.ui.components.WholeWordsText
import io.github.saltboard.core.ui.components.differenceText
import io.github.saltboard.core.ui.components.quietRowDetailStyle
import io.github.saltboard.core.ui.components.rowTitle
import io.github.saltboard.core.ui.components.rowValue
import io.github.saltboard.core.ui.components.spokenDifference
import io.github.saltboard.core.ui.components.spokenRowValue
import io.github.saltboard.core.ui.components.unbroken
import io.github.saltboard.core.ui.loadingText
import io.github.saltboard.core.ui.signedPercent
import io.github.saltboard.core.ui.spokenDuration
import io.github.saltboard.core.ui.spokenList
import io.github.saltboard.core.ui.spokenParts
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.metricNumber
import kotlin.math.abs

/*
 * "Compared with the week before" and the sports of the period (docs/ux-trends.md section 4):
 * neutral cards of rows that open the metric or the activities.
 */

/**
 * What changed against the period before, with both numbers and the days they count; one quiet
 * sentence when every metric is about the same. Besides the sentence in the steps this is the only
 * place of Trends that compares with the period before.
 */
@Composable
internal fun CompareCard(
    changes: PeriodChanges,
    summary: TrendsSummary,
    modifier: Modifier = Modifier,
    clickable: Boolean = true,
) = RowsCard(
    when (summary.period) {
        TrendsPeriod.Week -> R.string.trends_compared_week
        TrendsPeriod.Month -> R.string.trends_compared_month
    },
    modifier,
) {
    if (changes.rows.isEmpty()) {
        StatusLine(
            samePeriodSentence(changes.days, summary),
            Modifier.padding(horizontal = SaltboardSpacing.m, vertical = SaltboardSpacing.xxs),
        )
    }
    changes.rows.forEach { row -> ComparedRowItem(row, summary, clickable) }
}

@Composable
private fun ComparedRowItem(row: ComparedRow, summary: TrendsSummary, clickable: Boolean) {
    val metric = row.kind.metric
    val text = if (metric != null) metricText(row, metric, summary.period) else timeText(row)
    val openMetric = LocalOpenMetric.current?.takeIf { clickable }
    val openActivities = LocalOpenActivities.current?.takeIf { clickable }
    MetricTextRow(
        metric = metric,
        title = text.shown.title,
        detail = detailText(row, summary, text.shown),
        // One isolate around all of it: the sign goes with its number.
        value = Bidi.isolate(Bidi.strip(text.shown.difference)),
        spoken = spokenList(
            listOf(
                text.spoken.title,
                detailText(row, summary, text.spoken),
                text.spoken.difference,
            ),
        ),
        onOpen = if (metric != null) {
            openMetric?.let { { it(metric) } }
        } else {
            openActivities?.let { { it(null) } }
        },
        clickLabel = if (metric == null) R.string.activities_show else R.string.metric_view_trend,
    )
}

/** The words of one row: [shown], and [spoken] for TalkBack. */
private class RowText(val shown: RowWords, val spoken: RowWords)

private class RowWords(
    val title: String,
    val recent: String,
    val before: String,
    val difference: String,
)

@Composable
private fun metricText(row: ComparedRow, metric: DetailMetric, period: TrendsPeriod): RowText {
    val change = ChangeRow(metric, row.recent, row.before, row.change)
    // A month compares its average week, which would read as the sum of the named days.
    val aWeek = if (metric == DetailMetric.Intensity && period == TrendsPeriod.Month) {
        stringResource(R.string.trends_a_week)
    } else {
        null
    }
    return RowText(
        shown = RowWords(
            rowTitle(metric),
            listOfNotNull(rowValue(metric, row.recent), aWeek).joinToString(" "),
            rowValue(metric, row.before),
            differenceText(change),
        ),
        spoken = RowWords(
            rowTitle(metric, spoken = true),
            listOfNotNull(spokenRowValue(metric, row.recent), aWeek).joinToString(" "),
            spokenRowValue(metric, row.before),
            spokenDifference(change),
        ),
    )
}

/** The activity time, which is no metric of its own. */
@Composable
private fun timeText(row: ComparedRow): RowText {
    val title = stringResource(R.string.trends_activity_time)
    val higher = row.change.direction == Direction.Up
    return RowText(
        shown = RowWords(
            title,
            unbroken(Format.duration(row.recent)),
            unbroken(Format.duration(row.before)),
            signedPercent(row.change.delta),
        ),
        spoken = RowWords(
            title,
            spokenDuration(row.recent),
            spokenDuration(row.before),
            stringResource(
                if (higher) R.string.change_higher else R.string.change_lower,
                Format.integer(abs(row.change.delta)) + "%",
            ),
        ),
    )
}

/** "Mon–Tue 8,622, before 13,064"; a whole period that is over names no days. */
@Composable
private fun detailText(row: ComparedRow, summary: TrendsSummary, words: RowWords): String =
    if (summary.isComplete && row.days.whole) {
        stringResource(R.string.trends_compared_values, words.recent, words.before)
    } else {
        stringResource(
            R.string.trends_compared_days,
            comparedDaysText(row.days, summary.period),
            words.recent,
            words.before,
        )
    }

/** The card while one of its parts loads, in the size of three rows. */
@Composable
internal fun CompareCardSkeleton(summary: TrendsSummary, modifier: Modifier = Modifier) {
    val usual = remember(summary) { TrendsUsual.changes(summary) } ?: return
    val title = when (summary.period) {
        TrendsPeriod.Week -> R.string.trends_compared_week
        TrendsPeriod.Month -> R.string.trends_compared_month
    }
    CardSkeleton(
        label = loadingText(stringResource(title)),
        tone = SaltboardTheme.topics.neutral,
        modifier = modifier,
        lines = 4,
    ) {
        CompareCard(usual, summary, clickable = false)
    }
}

/** The sports of the period, the longest first, each with its time and a bar of its share. */
@Composable
internal fun SportsCard(
    activities: ActivityStats,
    modifier: Modifier = Modifier,
    clickable: Boolean = true,
) = RowsCard(R.string.trends_sports, modifier) {
    val longest = activities.byType.maxOfOrNull { it.seconds }?.coerceAtLeast(1.0) ?: 1.0
    val open = LocalOpenActivities.current?.takeIf { clickable }
    activities.byType.forEach { type ->
        val name = stringResource(groupName(type.group))
        val count =
            pluralStringResource(R.plurals.trends_activity_count, type.count, type.count)
        val color = SaltboardTheme.colors.forActivity(type.group)
        MetricListRow(
            spoken = spokenParts(name, spokenDuration(type.seconds), count),
            onOpen = open?.let { { it(type.group) } },
            clickLabel = R.string.activities_show,
            leading = { ActivityGlyph(type.group, size = TopicBadgeLargeSize) },
            main = {
                WholeWordsText(name, MaterialTheme.typography.titleSmall)
                WholeWordsText(
                    count,
                    quietRowDetailStyle(),
                    color = SaltboardTheme.topics.neutral.secondaryContent,
                )
                GoalBar(
                    progress = { (type.seconds / longest).toFloat() },
                    color = color,
                    trackColor = lerp(
                        SaltboardTheme.topics.neutral.container,
                        color,
                        TRACK_STRENGTH,
                    ),
                    modifier = Modifier.padding(top = SaltboardSpacing.xxs),
                    height = 8.dp,
                )
            },
            aside = {
                Text(
                    unbroken(Format.duration(type.seconds)),
                    style = MaterialTheme.typography.titleSmall.metricNumber(),
                    softWrap = false,
                )
            },
        )
    }
}

/** The card while the activities load, in the size of two sports. */
@Composable
internal fun SportsCardSkeleton(summary: TrendsSummary, modifier: Modifier = Modifier) =
    CardSkeleton(
        label = loadingText(stringResource(R.string.trends_sports)),
        tone = SaltboardTheme.topics.neutral,
        modifier = modifier,
        lines = 3,
    ) {
        SportsCard(TrendsUsual.tiles(summary).activities, clickable = false)
    }

@StringRes
private fun groupName(group: ActivityGroup): Int = when (group) {
    ActivityGroup.Run -> R.string.trends_group_run
    ActivityGroup.Bike -> R.string.trends_group_bike
    ActivityGroup.Swim -> R.string.trends_group_swim
    ActivityGroup.WaterSports -> R.string.trends_group_water
    ActivityGroup.Walk -> R.string.trends_group_walk
    ActivityGroup.StrengthCardio -> R.string.trends_group_strength
    ActivityGroup.Other -> R.string.trends_group_other
}

/** How far the empty part of a bar goes from the card's colour to the sport's. */
private const val TRACK_STRENGTH = 0.2f
