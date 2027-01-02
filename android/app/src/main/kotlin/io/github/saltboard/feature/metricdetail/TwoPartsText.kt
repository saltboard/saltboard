// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import io.github.saltboard.R
import io.github.saltboard.core.metric.CaloriesView
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.ui.Bidi
import io.github.saltboard.core.ui.DateSkeleton
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.besideUnit
import io.github.saltboard.core.ui.chart.ChartLegend
import io.github.saltboard.core.ui.chart.ChartLegendItem
import io.github.saltboard.core.ui.chart.ColumnParts
import io.github.saltboard.core.ui.chart.LegendMark
import io.github.saltboard.core.ui.components.ConnectedChoiceRow
import io.github.saltboard.core.ui.spokenMetricValue
import io.github.saltboard.core.ui.spokenParts
import io.github.saltboard.core.ui.spokenSentences
import io.github.saltboard.core.ui.spokenWhole
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.Topic
import io.github.saltboard.core.ui.titleRes
import io.github.saltboard.core.ui.unitOf
import io.github.saltboard.core.ui.vigorousMinutesText
import io.github.saltboard.core.ui.vigorousTimes

/*
 * The words, the colours and the legend of the metrics in two parts (docs/ux-metric-detail.md "Two
 * parts"). What they say comes from the rules in TwoParts.kt.
 */

/** All or only the active calories: above the number of the day, which the choice changes too. */
@Composable
internal fun CaloriesViewRow(view: CaloriesView, onView: (CaloriesView) -> Unit) {
    ConnectedChoiceRow(
        options = CaloriesView.entries,
        selected = view,
        label = { caloriesViewLabel(it) },
        onSelect = onView,
        title = stringResource(DetailMetric.Calories.titleRes()),
    )
}

@Composable
private fun caloriesViewLabel(view: CaloriesView): String = stringResource(
    when (view) {
        CaloriesView.All -> R.string.metric_calories_view_all
        CaloriesView.Active -> R.string.metric_calories_view_active
    },
)

/** What TalkBack calls the shown values: the metric, and that only the active part is shown. */
@Composable
internal fun MetricDetailUiState.spokenTitle(): String {
    val title = stringResource(metric.titleRes())
    return if (caloriesView == CaloriesView.Active) {
        spokenParts(title, caloriesViewLabel(caloriesView))
    } else {
        title
    }
}

/** "211 active · 1,126 resting", "20 moderate · 4 vigorous ×2". */
@Composable
internal fun partsText(metric: DetailMetric, parts: PartNumbers): String {
    val first = Format.integer(parts.first)
    val second = Format.integer(parts.second)
    return if (metric == DetailMetric.Intensity) {
        stringResource(R.string.metric_parts_intensity, first, second, vigorousTimes())
    } else {
        stringResource(R.string.metric_parts_calories, first, second)
    }
}

/** [partsText] after the [title] and the [total] in words, as TalkBack reads it. */
@Composable
private fun spokenPartsText(
    metric: DetailMetric,
    title: String,
    total: String,
    parts: PartNumbers,
): String = stringResource(
    if (metric == DetailMetric.Intensity) {
        R.string.metric_parts_intensity_spoken
    } else {
        R.string.calories_a11y
    },
    title,
    total,
    Format.integer(parts.first),
    Format.integer(parts.second),
)

/** The [value] of the shown day, and its [parts] where they are known, as TalkBack reads them. */
@Composable
internal fun MetricDetailUiState.spokenDay(value: Double, parts: PartNumbers?): String {
    val title = if (date == uncountedDay) {
        stringResource(R.string.today_calories_so_far)
    } else {
        spokenTitle()
    }
    val total = spokenMetricValue(metric, value)
    return if (parts == null) {
        spokenParts(title, total)
    } else {
        spokenPartsText(metric, title, total, parts)
    }
}

/**
 * A [point] of a chart in two parts as TalkBack reads it: "Tuesday 2 December, 2,120 kilocalories:
 * 430 active, 1,690 resting".
 */
@Composable
internal fun MetricDetailUiState.spokenPoint(point: HistoryPoint): String {
    val title = if (point.start == point.end) {
        Format.date(point.start, DateSkeleton.WEEKDAY_DAY_MONTH_LONG)
    } else {
        pointTitle(point)
    }
    val value = point.value ?: return spokenParts(title, stringResource(missingRes(point)))
    val total = spokenTotal(metric, value)
    val parts = point.parts(metric)
        ?: return spokenParts(title, total, stringResource(R.string.metric_part_total_only))
    return spokenPartsText(metric, title, total, parts)
}

/** Why [point] has no bar: its days could not be read, or they have no value. */
@StringRes
private fun MetricDetailUiState.missingRes(point: HistoryPoint): Int = when {
    !historyComplete -> R.string.reason_a11y_not_loaded
    point.start == point.end -> R.string.reason_a11y_no_reading
    else -> R.string.metric_empty_range
}

/** What TalkBack reads for each of [points]; null where a bar has one part: it reads the marker. */
internal fun MetricDetailUiState.spokenPoints(
    points: List<HistoryPoint>,
): (@Composable (Int) -> String)? = if (hasTwoParts) {
    { i -> spokenPoint(points[i]) }
} else {
    null
}

/** A total in words; the minutes as intensity minutes, which are more than those that passed. */
@Composable
private fun spokenTotal(metric: DetailMetric, value: Double): String =
    if (metric == DetailMetric.Intensity) {
        spokenWhole(R.plurals.unit_spoken_intensity_minutes, Format.integer(value))
    } else {
        spokenMetricValue(metric, value)
    }

/** The parts of the bars of [points]; null for a metric whose bars have none. */
@Composable
internal fun MetricDetailUiState.columnParts(points: List<HistoryPoint>): ColumnParts? {
    if (!hasTwoParts) return null
    val second = secondPartColor(metric)
    val unknown = unknownPartsColor()
    // Kept while a drag over the bars draws the card again for each of them.
    return remember(points, second, unknown) {
        ColumnParts(points.map { it.firstPart }, second, unknown)
    }
}

/** The part on top of a bar; the one under it has the [seriesColor] of the metric. */
@Composable
private fun secondPartColor(metric: DetailMetric): Color = if (metric == DetailMetric.Intensity) {
    SaltboardTheme.topics.of(Topic.Fitness).accent
} else {
    SaltboardTheme.topics.data.caloriesResting
}

/** A total without its parts: no colour of a part. */
@Composable
private fun unknownPartsColor(): Color = SaltboardTheme.topics.neutral.quietMark

/**
 * The legend under a chart in two parts: what the numbers are (averages a day or sums), each part
 * with its number over the range, and that vigorous minutes count double. One text for TalkBack.
 */
@Composable
internal fun PartsLegend(state: MetricDetailUiState, points: List<HistoryPoint>) {
    val metric = state.metric
    val range = remember(state, points) { state.rangeParts(points) }
    val parts = range.parts
    val hasParts = points.any { it.firstPart != null }
    // Only days of 0 without an answer about a part: no bar, so nothing to explain.
    if (!hasParts && !range.hasTotalOnly) return
    val intensity = metric == DetailMetric.Intensity
    val what = stringResource(
        if (intensity) R.string.metric_parts_sum else R.string.metric_parts_daily_average,
    )
    val totalOnly = stringResource(R.string.metric_part_total_only).takeIf { range.hasTotalOnly }
    val sentences = listOfNotNull(
        parts?.let { spokenPartsText(metric, what, spokenTotal(metric, it.total.toDouble()), it) }
            // The running day alone: its parts are at the top of the page.
            ?: stringResource(R.string.trends_today_so_far).takeIf { totalOnly == null },
        totalOnly,
    )
    val spoken = spokenSentences(sentences)
    Column(
        Modifier.clearAndSetSemantics { contentDescription = spoken },
        verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs),
    ) {
        if (parts != null) LegendText(what)
        ChartLegend(
            buildList {
                if (hasParts) addAll(partItems(metric, parts))
                totalOnly?.let { add(ChartLegendItem(LegendMark.Bar, it, unknownPartsColor())) }
            },
        )
        if (intensity && parts != null) {
            LegendText(stringResource(R.string.metric_parts_vigorous_double))
        }
    }
}

/** Both parts in the order of the bar from below, with "—" while no day counts. */
@Composable
private fun partItems(metric: DetailMetric, parts: PartNumbers?): List<ChartLegendItem> {
    val missing = stringResource(R.string.today_value_missing)
    val unit = unitOf(metric).orEmpty()
    fun number(value: Int?): String =
        value?.let { Bidi.inSentence(besideUnit(Format.integer(it), unit)) } ?: missing
    val first = number(parts?.first)
    val texts = if (metric == DetailMetric.Intensity) {
        stringResource(R.string.metric_part_moderate, first) to
            vigorousMinutesText(parts?.second ?: 0)
    } else {
        stringResource(R.string.metric_part_active, first) to
            stringResource(R.string.metric_part_resting, number(parts?.second))
    }
    return listOf(
        ChartLegendItem(LegendMark.Bar, texts.first, seriesColor(metric)),
        ChartLegendItem(LegendMark.Bar, texts.second, secondPartColor(metric)),
    )
}
