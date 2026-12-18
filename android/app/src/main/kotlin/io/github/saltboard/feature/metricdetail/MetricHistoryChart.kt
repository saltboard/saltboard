// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.metric.HISTORY_YEARS
import io.github.saltboard.core.metric.HistoryChart
import io.github.saltboard.core.ui.DateSkeleton
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.chart.ChartLabel
import io.github.saltboard.core.ui.chart.SaltboardColumnChart
import io.github.saltboard.core.ui.chart.SaltboardLineChart
import io.github.saltboard.core.ui.chart.SaltboardRangeBarChart
import io.github.saltboard.core.ui.theme.SaltboardSizes
import java.time.format.TextStyle

/**
 * The History card's range buttons (7D · 30D · 90D · 1Y): a [ConnectedChoiceRow] whose short labels
 * stay on one line (a number and its unit) and read as the long ones ("30 days") in TalkBack.
 */
@Composable
internal fun RangeSelector(
    ranges: List<DetailRange>,
    selected: DetailRange,
    onSelect: (DetailRange) -> Unit,
) {
    ConnectedChoiceRow(
        options = ranges,
        selected = selected,
        label = { it.shortLabel() },
        onSelect = onSelect,
        description = { it.longLabel() },
        maxLines = 1,
    )
}

/**
 * The number a range's labels name, through [Format]: its days ("30D"), one year ("1Y") or the
 * years of history ("Last 3 years"); null for the short "All".
 */
private fun DetailRange.labelNumber(short: Boolean): String? = when (this) {
    DetailRange.D7, DetailRange.D30, DetailRange.D90 -> Format.integer(days)
    DetailRange.Y1 -> Format.integer(1).takeIf { short }
    DetailRange.All -> Format.integer(HISTORY_YEARS).takeIf { !short }
}

/** The range button's label: "7D", "30D", "90D", "1Y", "All". */
@Composable
private fun DetailRange.shortLabel(): String =
    labelNumber(short = true)?.let { stringResource(shortRes(), it) } ?: stringResource(shortRes())

/** The range's TalkBack name: "Last 30 days", "Last year, weekly averages". */
@Composable
private fun DetailRange.longLabel(): String =
    labelNumber(short = false)?.let { stringResource(longRes(), it) } ?: stringResource(longRes())

@StringRes
private fun DetailRange.shortRes(): Int = when (this) {
    DetailRange.D7 -> R.string.metric_range_7d
    DetailRange.D30 -> R.string.metric_range_30d
    DetailRange.D90 -> R.string.metric_range_90d
    DetailRange.Y1 -> R.string.metric_range_1y
    DetailRange.All -> R.string.metric_range_all
}

@StringRes
private fun DetailRange.longRes(): Int = when (this) {
    DetailRange.D7 -> R.string.metric_range_7d_long
    DetailRange.D30 -> R.string.metric_range_30d_long
    DetailRange.D90 -> R.string.metric_range_90d_long
    DetailRange.Y1 -> R.string.metric_range_1y_long
    DetailRange.All -> R.string.metric_range_all_long
}

/** X labels: day initials (7D), every 7th day (30D), month starts (90D), quarter starts (1Y weeks). */
internal fun pointLabels(points: List<HistoryPoint>, range: DetailRange): List<String> {
    val locale = Format.locale()
    return points.mapIndexed { i, p ->
        when (range) {
            DetailRange.D7 -> p.start.dayOfWeek.getDisplayName(TextStyle.NARROW, locale)

            DetailRange.D30 -> if ((points.size - 1 - i) % 7 ==
                0
            ) {
                Format.digits(p.start.dayOfMonth.toLong())
            } else {
                ""
            }

            DetailRange.D90 -> if (p.start.dayOfMonth ==
                1
            ) {
                p.start.month.getDisplayName(TextStyle.SHORT, locale)
            } else {
                ""
            }

            DetailRange.Y1, DetailRange.All -> {
                val prev = points.getOrNull(i - 1)
                val newMonth = prev == null || prev.end.month != p.end.month
                if (newMonth && (p.end.monthValue - 1) % 3 == 0 &&
                    i > 0
                ) {
                    p.end.month.getDisplayName(TextStyle.SHORT, locale)
                } else {
                    ""
                }
            }
        }
    }
}

/**
 * The History card's chart of [state]'s metric drawn as [chart]: Sleep's own chart with its
 * legend and score line, else bars (with the steps goal or the intensity 150 / week line), range
 * bars or a line. [onSelect] gets the index of the selected point in [points].
 */
@Composable
internal fun HistoryChartOf(
    state: MetricDetailUiState,
    chart: HistoryChart,
    points: List<HistoryPoint>,
    labels: List<String>,
    highlight: Int?,
    band: ClosedFloatingPointRange<Double>?,
    tooltip: (Int) -> String,
    description: String,
    onSelect: (Int?) -> Unit,
) {
    val metric = state.metric
    val values = points.map { it.value }
    val unit = unitOf(metric).orEmpty()
    fun valueText(v: Double?) = v?.let { "${formatValue(metric, it)} $unit".trim() } ?: "–"
    if (metric == DetailMetric.Sleep) {
        SleepHistoryChart(
            state = state,
            points = points,
            labels = labels,
            highlight = highlight,
            band = band,
            tooltip = tooltip,
            description = description,
            onSelect = onSelect,
        )
        SleepScoreLine(points, labels)
        return
    }
    when (chart) {
        HistoryChart.Bars -> {
            val (goal, goalLabel) = barGoal(state)
            SaltboardColumnChart(
                values = values,
                height = SaltboardSizes.chartOnDetail,
                color = seriesColor(metric),
                labels = labels,
                highlightIndex = highlight,
                goal = goal,
                goalLabel = goalLabel,
                yFormatter = { v -> io.github.saltboard.core.ui.chart.chartAxisNumber(v) },
                tooltip = tooltip,
                contentDescription = description,
                onSelect = onSelect,
                band = band,
            )
        }

        HistoryChart.RangeBars -> SaltboardRangeBarChart(
            lows = points.map { it.low },
            highs = values,
            height = SaltboardSizes.chartOnDetail,
            color = seriesColor(metric),
            labels = labels,
            highlightIndex = highlight,
            yRange = 0.0..100.0,
            tooltip = { i ->
                "${pointTitle(points[i])} · ${valueText(points[i].low)}–${valueText(values[i])}"
            },
            contentDescription = description,
            onSelect = onSelect,
        )

        HistoryChart.Line, HistoryChart.Points, HistoryChart.StepLine -> {
            val idx = values.indices.filter { values[it] != null }
            val secondaryIdx = if (metric == DetailMetric.Hrv || metric == DetailMetric.Spo2) {
                points.indices.filter { points[it].secondary != null }
            } else {
                emptyList()
            }
            SaltboardLineChart(
                x = idx.map { it.toDouble() },
                y = idx.map { values[it]!! },
                height = SaltboardSizes.chartOnDetail,
                color = seriesColor(metric),
                xRange = 0.0..(points.size - 1).coerceAtLeast(1).toDouble(),
                xLabels = labels.mapIndexedNotNull { i, t ->
                    if (t.isEmpty()) null else ChartLabel(i.toDouble(), t)
                },
                unit = unit,
                gapThreshold = if (chart == HistoryChart.Points) null else 1.5,
                band = band,
                showPoints = chart == HistoryChart.Points || idx.size <= 31,
                secondaryX = secondaryIdx.map { it.toDouble() },
                secondaryY = secondaryIdx.map { points[it].secondary!! },
                tooltip = { i -> tooltip(idx[i]) },
                contentDescription = description,
                onSelect = { i -> onSelect(idx.getOrNull(i)) },
            )
        }
    }
}

/**
 * The dashed line of a bar History chart and its label: the steps goal (the day's, else 10,000)
 * up to 90D, the intensity "150 / week" on 1Y, none for the other metrics.
 */
@Composable
private fun barGoal(state: MetricDetailUiState): Pair<Double?, String?> {
    val long = state.range.isLong
    return when (state.metric) {
        DetailMetric.Steps -> {
            val goal = if (long) null else state.history.goal[state.date] ?: STEP_GOAL_DEFAULT
            goal to stringResource(R.string.trends_goal)
        }

        DetailMetric.Intensity -> {
            val goal = if (long) WEEKLY_INTENSITY_GOAL else null
            goal to stringResource(R.string.metric_150_week, Format.integer(WEEKLY_INTENSITY_GOAL))
        }

        else -> null to null
    }
}

/** The steps goal line when Garmin sent no goal for the day. */
private const val STEP_GOAL_DEFAULT = 10_000.0

/** The intensity minutes a week the 1Y line marks (docs/health.md). */
private const val WEEKLY_INTENSITY_GOAL = 150.0

internal fun pointTitle(p: HistoryPoint): String {
    if (p.start == p.end) return Format.date(p.start, DateSkeleton.WEEKDAY_DAY_MONTH)
    val f = Format.formatter(DateSkeleton.DAY_MONTH)
    return "${p.start.format(f)} – ${p.end.format(f)}"
}
