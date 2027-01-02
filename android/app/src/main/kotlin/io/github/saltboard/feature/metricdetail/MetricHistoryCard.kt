// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.metric.HistoryChart
import io.github.saltboard.core.ui.Bidi
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.GuideNumbers
import io.github.saltboard.core.ui.besideUnit
import io.github.saltboard.core.ui.chart.ChartLabel
import io.github.saltboard.core.ui.chart.SaltboardLineChart
import io.github.saltboard.core.ui.chart.describeUsualRange
import io.github.saltboard.core.ui.formatValue
import io.github.saltboard.core.ui.spokenMetricValue
import io.github.saltboard.core.ui.spokenParts
import io.github.saltboard.core.ui.titleRes
import io.github.saltboard.core.ui.unitOf
import io.github.saltboard.core.ui.usualBandLegend
import java.time.LocalDate

/**
 * The History card of a metric with one value a day ([HistoryFrame]). [chart] and [name] (the
 * series TalkBack names) default to the metric's; a [switch] passes the shown series' own.
 */
@Composable
internal fun HistoryCard(
    state: MetricDetailUiState,
    points: List<HistoryPoint>,
    hasValues: Boolean,
    onRange: (DetailRange) -> Unit,
    onShowDay: (LocalDate) -> Unit,
    switch: @Composable () -> Unit = {},
    chart: HistoryChart = state.metric.chart,
    name: String? = null,
) {
    val metric = state.metric
    val unit = unitOf(metric).orEmpty()
    var selected by remember(points.size, state.range) { mutableStateOf<Int?>(null) }
    fun valueText(v: Double?) =
        v?.let { Bidi.inSentence(besideUnit(formatValue(metric, it), unit)) } ?: "–"
    val tooltip: (Int) -> String =
        { i -> "${pointTitle(points[i])} · ${valueText(points[i].value)}" }
    val band = MetricDetailMath.usualBand(metric, state.history, state.date, state.range)
    val description = historyDescription(state, points, band, name ?: state.spokenTitle())
    val window = MetricDetailMath.window(state.date, state.range)
    val stats = MetricDetailMath.stats(
        window.days().filter { it != state.uncountedDay }.map { state.history.primary[it] },
    )
    val empty = HistoryEmpty(
        emptyRangeText(stringResource(metric.titleRes()), state.range),
        longerRangeHint(state.range),
    )
    HistoryFrame(
        state = state,
        dates = MetricDetailMath.rangeLabel(window, state.range),
        onRange = onRange,
        empty = empty.takeUnless { hasValues },
        // They belong to the range, so they sit inside its card (ux-metric-detail.md).
        stats = rangeStatsTiles(
            stats,
            shown = { listOfNotNull(formatValue(metric, it), unitOf(metric)).joinToString(" ") },
            spoken = { spokenMetricValue(metric, it) },
        ),
        switch = switch,
        footer = { if (hasValues) RangeFactsLines(state, charge = name != null) },
    ) {
        HistoryChartOf(
            state = state,
            chart = chart,
            points = points,
            labels = pointLabels(points, state.range),
            highlight = MetricDetailMath.indexOf(points, state.date),
            band = band,
            tooltip = tooltip,
            description = description,
            onSelect = { selected = it },
        )
        if (state.hasTwoParts) PartsLegend(state, points)
        historyLegend(metric, band)?.let { shown ->
            LegendText(shown, historyLegend(metric, band, spoken = true) ?: shown)
        }
        // Selected point + "Show day" (changes the selected date, the hero and the Day chart).
        selected?.let { i ->
            val p = points.getOrNull(i) ?: return@let
            val parts = if (state.hasTwoParts) p.parts(metric) else null
            SelectedPointRow(
                listOfNotNull(tooltip(i), parts?.let { partsText(metric, it) }).joinToString("\n"),
                MetricDetailMath.dayOf(p, state.today),
                state.date,
                onShowDay,
                spoken = if (state.hasTwoParts) spokenPoint(metric, p) else null,
            )
        }
    }
}

@Composable
internal fun SleepScoreLine(points: List<HistoryPoint>, labels: List<String>) {
    val idx = points.indices.filter { points[it].secondary != null }
    if (idx.size < 2) return
    Text(
        stringResource(R.string.metric_sleep_score),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    SaltboardLineChart(
        x = idx.map { it.toDouble() },
        y = idx.map { points[it].secondary!! },
        xRange = 0.0..(points.size - 1).coerceAtLeast(1).toDouble(),
        xLabels = labels.mapIndexedNotNull { i, t ->
            if (t.isEmpty()) null else ChartLabel(i.toDouble(), t)
        },
        gapThreshold = 1.5,
        tooltip = { i ->
            "${pointTitle(points[idx[i]])} · ${Format.integer(points[idx[i]].secondary)}"
        },
    )
}

/**
 * The History chart's legend under it: what the shaded usual [band] is, or that it is still being
 * learned (resting HR), or what HRV's and SpO2's lines are; null when there is nothing to explain.
 * Sleep draws its own [ChartLegend] ([SleepHistoryChart]). [spoken] is TalkBack's form.
 */
@Composable
private fun historyLegend(
    metric: DetailMetric,
    band: ClosedFloatingPointRange<Double>?,
    spoken: Boolean = false,
): String? {
    val hrvDays = GuideNumbers.hrvAverageDays()
    return when (metric) {
        DetailMetric.HeartRate -> if (band != null) {
            usualBandLegend(spoken)
        } else {
            stringResource(R.string.metric_building_baseline)
        }

        DetailMetric.Hrv -> stringResource(R.string.metric_legend_hrv, hrvDays)

        DetailMetric.Spo2 -> stringResource(R.string.metric_legend_spo2)

        else -> null
    }
}

/**
 * TalkBack summary of the History chart, with the usual [band] when one is drawn; [name] names the
 * shown series. Where only the running day has a value, which does not count, it is that day.
 */
@Composable
private fun historyDescription(
    state: MetricDetailUiState,
    points: List<HistoryPoint>,
    band: ClosedFloatingPointRange<Double>?,
    name: String,
): String {
    val metric = state.metric
    val shown = historySummary(points, state.uncountedDay)
    if (shown == null) {
        return points.firstOrNull { it.value != null }
            ?.let { spokenParts(name, spokenPoint(metric, it)) }
            ?: stringResource(R.string.trends_chart_desc_empty, name)
    }
    val summary = pluralStringResource(
        R.plurals.metric_history_desc,
        shown.count,
        name,
        shown.count,
        spokenMetricValue(metric, shown.stats.avg),
        spokenMetricValue(metric, shown.stats.min),
        spokenMetricValue(metric, shown.stats.max),
    )
    return band?.let {
        describeUsualRange(
            summary,
            formatValue(metric, it.start),
            spokenMetricValue(metric, it.endInclusive),
        )
    } ?: summary
}
