// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.saltboard.R
import io.github.saltboard.core.metric.UsualBand
import io.github.saltboard.core.stats.TrendMath
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.chart.ChartLabel
import io.github.saltboard.core.ui.chart.ChartLegend
import io.github.saltboard.core.ui.chart.ChartLegendItem
import io.github.saltboard.core.ui.chart.ChartReferenceLine
import io.github.saltboard.core.ui.chart.LegendMark
import io.github.saltboard.core.ui.chart.SaltboardColumnChart
import io.github.saltboard.core.ui.chart.SaltboardLineChart
import io.github.saltboard.core.ui.theme.SaltboardSizes
import io.github.saltboard.core.ui.theme.SaltboardTheme

/*
 * The Sleep History chart (docs/ux-metric-detail.md "Sleep chart", #135): one clear reading per
 * range. 7D and 30D: a bar per night with the dashed 7 h line and Garmin's dotted sleep need of
 * the selected night. 90D and 1Y: the nights (1Y: weekly means) as a line over the usual band on
 * an axis fitted to them, with the dashed 7 h line. No label sits on the chart: a legend under it
 * names every mark, and the TalkBack description names the same marks.
 */

/**
 * The Sleep History chart of [state] with its legend. [points] are the plotted nights or weeks,
 * [labels] their X labels, [band] the usual band ([MetricDetailMath.usualBand], 90D and 1Y only),
 * [description] the chart's summary ([band] included) to which the reference lines are added.
 */
@Composable
internal fun SleepHistoryChart(
    state: MetricDetailUiState,
    points: List<HistoryPoint>,
    labels: List<String>,
    highlight: Int?,
    band: ClosedFloatingPointRange<Double>?,
    tooltip: (Int) -> String,
    description: String,
    onSelect: (Int?) -> Unit,
) {
    val guide = MetricDetailMath.SLEEP_GUIDE_HOURS
    val need = MetricDetailMath.sleepNeedLine(state.history, state.date, state.range)
    val lines = listOfNotNull(
        ChartReferenceLine(guide),
        need?.let { ChartReferenceLine(it, dashed = false, dotted = true) },
    )
    val guideText = stringResource(R.string.trends_sleep_7h, Format.digits(guide.toLong()))
    val spoken = if (need == null) {
        stringResource(R.string.metric_sleep_lines_desc, description, guideText)
    } else {
        stringResource(
            R.string.metric_sleep_lines_need_desc,
            description,
            guideText,
            Format.duration(need * SECONDS_PER_HOUR),
        )
    }
    val values = points.map { it.value }
    if (MetricDetailMath.sleepAsLine(state.range)) {
        val idx = values.indices.filter { values[it] != null }
        val ticks = MetricDetailMath.sleepHourTicks(
            idx.map { values[it]!! } + listOfNotNull(guide, band?.start, band?.endInclusive),
        )
        SaltboardLineChart(
            x = idx.map { it.toDouble() },
            y = idx.map { values[it]!! },
            height = SaltboardSizes.chartOnDetail,
            xRange = 0.0..(points.size - 1).coerceAtLeast(1).toDouble(),
            xLabels = labels.mapIndexedNotNull { i, t ->
                if (t.isEmpty()) null else ChartLabel(i.toDouble(), t)
            },
            yFormatter = { v -> Format.hours(v) },
            yTicks = ticks,
            gapThreshold = 1.5,
            band = band,
            referenceLines = lines,
            tooltip = { i -> tooltip(idx[i]) },
            contentDescription = spoken,
            onSelect = { i -> onSelect(idx.getOrNull(i)) },
        )
    } else {
        SaltboardColumnChart(
            values = values,
            height = SaltboardSizes.chartOnDetail,
            color = SaltboardTheme.colors.seriesSteps,
            labels = labels,
            highlightIndex = highlight,
            goal = null,
            yFormatter = { v -> Format.hours(v) },
            tooltip = tooltip,
            contentDescription = spoken,
            referenceLines = lines,
            onSelect = onSelect,
        )
    }
    ChartLegend(
        listOfNotNull(
            ChartLegendItem(LegendMark.Dashed, guideText),
            need?.let {
                ChartLegendItem(LegendMark.Dotted, stringResource(R.string.metric_sleep_need))
            },
            band?.let {
                ChartLegendItem(
                    LegendMark.Band,
                    stringResource(
                        R.string.metric_legend_sleep_usual,
                        Format.integer(TrendMath.BASELINE_DAYS),
                        Format.integer(UsualBand.SLEEP_HOURS * MINUTES_PER_HOUR),
                    ),
                )
            },
        ),
    )
}

private const val SECONDS_PER_HOUR = 3600.0
private const val MINUTES_PER_HOUR = 60
