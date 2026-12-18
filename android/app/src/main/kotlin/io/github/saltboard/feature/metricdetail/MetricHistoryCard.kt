// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.saltboard.R
import io.github.saltboard.core.metric.CompositionMetric
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.metric.FitnessMath
import io.github.saltboard.core.metric.HistoryChart
import io.github.saltboard.core.stats.Change
import io.github.saltboard.core.stats.Direction
import io.github.saltboard.core.stats.Tone
import io.github.saltboard.core.ui.AutoRefreshEffect
import io.github.saltboard.core.ui.DateSkeleton
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.LocalUnitSystem
import io.github.saltboard.core.ui.PagedScrollMemory
import io.github.saltboard.core.ui.PeriodTitles
import io.github.saltboard.core.ui.RelativeDay
import io.github.saltboard.core.ui.TrackPosition
import io.github.saltboard.core.ui.VisibilityEffect
import io.github.saltboard.core.ui.art.MetricIcon
import io.github.saltboard.core.ui.art.glyph
import io.github.saltboard.core.ui.chart.ChartLabel
import io.github.saltboard.core.ui.chart.SaltboardColumnChart
import io.github.saltboard.core.ui.chart.SaltboardLineChart
import io.github.saltboard.core.ui.chart.SaltboardRangeBarChart
import io.github.saltboard.core.ui.chart.SaltboardStackSegment
import io.github.saltboard.core.ui.chart.SaltboardStackedBar
import io.github.saltboard.core.ui.chart.describeUsualRange
import io.github.saltboard.core.ui.components.AddWeighInHint
import io.github.saltboard.core.ui.components.AutoSizeNumber
import io.github.saltboard.core.ui.components.ChartSkeleton
import io.github.saltboard.core.ui.components.GarminSourceLabel
import io.github.saltboard.core.ui.components.LastWeighInLine
import io.github.saltboard.core.ui.components.PeriodBarLabels
import io.github.saltboard.core.ui.components.PeriodBarState
import io.github.saltboard.core.ui.components.SaltboardCard
import io.github.saltboard.core.ui.components.SaltboardDatePickerDialog
import io.github.saltboard.core.ui.components.SaltboardHintCard
import io.github.saltboard.core.ui.components.SaltboardHintTone
import io.github.saltboard.core.ui.components.SaltboardOpenGarminConnectButton
import io.github.saltboard.core.ui.components.SaltboardPeriodPager
import io.github.saltboard.core.ui.components.SaltboardPeriodTopBar
import io.github.saltboard.core.ui.components.SaltboardPullToRefreshBox
import io.github.saltboard.core.ui.components.SaltboardRefreshBar
import io.github.saltboard.core.ui.components.SaltboardShape
import io.github.saltboard.core.ui.components.SkeletonCards
import io.github.saltboard.core.ui.components.saltboardButtonShapes
import io.github.saltboard.core.ui.components.saltboardShape
import io.github.saltboard.core.ui.is24HourClock
import io.github.saltboard.core.ui.messageRes
import io.github.saltboard.core.ui.openGarminConnectApp
import io.github.saltboard.core.ui.rememberPageListState
import io.github.saltboard.core.ui.rememberPagedScrollMemory
import io.github.saltboard.core.ui.saltboardViewModel
import io.github.saltboard.core.ui.theme.SaltboardSizes
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.metricNumber
import io.github.saltboard.core.ui.theme.tabularNumbers
import io.github.saltboard.core.ui.translucent.SaltboardScreenContent
import io.github.saltboard.core.ui.translucent.saltboardScaffoldInsets
import io.github.saltboard.core.ui.translucent.withTranslucentChrome
import io.github.saltboard.core.ui.unitWord
import io.github.saltboard.data.error.GarminException
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.floor

/**
 * History: title, the 7D/30D/90D/1Y selector right under it (it belongs to this chart), the
 * metric's [switch] when it has one, then the chart, a chart-sized placeholder while the range
 * loads, or the empty text. [chart] and [name] (the series TalkBack names) default to the
 * metric's; a switch passes the shown series' own.
 */
@Composable
internal fun HistoryCard(
    state: MetricDetailUiState,
    points: List<HistoryPoint>,
    hasValues: Boolean,
    onRange: (DetailRange) -> Unit,
    onShowDay: (LocalDate) -> Unit,
    switch: (@Composable () -> Unit)? = null,
    chart: HistoryChart = state.metric.chart,
    name: String? = null,
) {
    val metric = state.metric
    val unit = unitOf(metric).orEmpty()
    var selected by remember(points.size, state.range) { mutableStateOf<Int?>(null) }
    val labels = pointLabels(points, state.range)
    val highlight = MetricDetailMath.indexOf(points, state.date)
    fun valueText(v: Double?) = v?.let { "${formatValue(metric, it)} $unit".trim() } ?: "–"
    val tooltip: (
        Int,
    ) -> String = { i -> "${pointTitle(points[i])} · ${valueText(points[i].value)}" }
    val baseline = MetricDetailMath.baseline(state.history.primary, state.date)
    val band = MetricDetailMath.usualBand(metric, state.history, state.date, state.range)
    val description = historyDescription(metric, points, unit, band, name)

    val window = MetricDetailMath.window(state.date, state.range)
    SaltboardCard {
        Column(
            Modifier.padding(SaltboardSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
        ) {
            HistoryHeader(MetricDetailMath.rangeLabel(window, state.range))
            RangeSelector(metric.ranges, state.range, onRange)
            switch?.invoke()
            if (!hasValues) {
                // Grid lines, a centred chip and "—" stats (docs/ux-empty-states.md section 6).
                ChartPlaceholder(
                    loading = state.historyLoading,
                    emptyText = emptyRangeText(metric, state.range),
                    emptyHint = stringResource(R.string.metric_empty_range_hint)
                        .takeUnless { state.range.isLong },
                )
                if (!state.historyLoading) {
                    val dash = stringResource(R.string.today_value_missing)
                    StatsTiles(
                        listOf(
                            stringResource(R.string.metric_min) to dash,
                            stringResource(R.string.metric_avg) to dash,
                            stringResource(R.string.metric_max) to dash,
                        ),
                    )
                }
                return@Column
            }
            HistoryChartOf(
                state = state,
                chart = chart,
                points = points,
                labels = labels,
                highlight = highlight,
                band = band,
                tooltip = tooltip,
                description = description,
                onSelect = { selected = it },
            )
            historyLegend(metric, band)?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (baseline == null && usesBaseline(metric) && metric == DetailMetric.HeartRate) {
                Text(
                    stringResource(R.string.metric_building_baseline),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            // Selected point + "Show day" (changes the selected date, the hero and the Day chart).
            selected?.let { i ->
                val p = points.getOrNull(i) ?: return@let
                SelectedPointRow(
                    tooltip(i),
                    MetricDetailMath.dayOf(p, state.today),
                    state.date,
                    onShowDay,
                )
            }
            // Min / Avg / Max belong to the range, so they sit inside its card (ux-metric-detail.md).
            MetricDetailMath.stats(window.days().map { state.history.primary[it] })?.let { stats ->
                val unitText = unitOf(metric)
                StatsTiles(
                    listOf(
                        stringResource(R.string.metric_min) to stats.min,
                        stringResource(R.string.metric_avg) to stats.avg,
                        stringResource(R.string.metric_max) to stats.max,
                    ).map { (label, v) ->
                        label to
                            listOfNotNull(formatValue(metric, v), unitText).joinToString(" ")
                    },
                )
            }
        }
    }
}

/**
 * History card header: the title (a heading) and the resolved dates of the range at the end of
 * the same line. When both do not fit on one line (German or French at 200 % font on a small
 * phone) the range moves under the title, which keeps the whole width and wraps only between
 * words: neither is ever squeezed into breaking inside a word (android/docs/design.md §4.1).
 */
@Composable
internal fun HistoryHeader(rangeText: String) {
    val title = stringResource(R.string.metric_history_title)
    FlowRow(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {
            heading()
            contentDescription = "$title, $rangeText"
        },
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.align(Alignment.CenterVertically),
        )
        Text(
            rangeText,
            style = MaterialTheme.typography.labelMedium.tabularNumbers(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.CenterVertically),
        )
    }
}

/**
 * The chart area while a range loads (a block of the chart's size) or when it has no data: the
 * chart's grid lines with a centred [emptyText] chip on `surface` and an optional [emptyHint]
 * under it (docs/ux-empty-states.md section 6).
 */
@Composable
internal fun ChartPlaceholder(
    loading: Boolean,
    emptyText: String = stringResource(R.string.metric_empty_range),
    emptyHint: String? = null,
) {
    if (loading) {
        ChartSkeleton()
    } else {
        val grid = MaterialTheme.colorScheme.outlineVariant
        Box(
            Modifier
                .fillMaxWidth()
                .height(SaltboardSizes.chartOnDetail)
                .drawBehind {
                    val stroke = 1.dp.toPx()
                    repeat(EMPTY_CHART_GRID_LINES) { i ->
                        val y = size.height * i / (EMPTY_CHART_GRID_LINES - 1)
                        drawLine(grid, Offset(0f, y), Offset(size.width, y), stroke)
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = SaltboardSpacing.m, vertical = SaltboardSpacing.xs)
                    .semantics(mergeDescendants = true) {},
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    emptyText,
                    style = MaterialTheme.typography.titleSmall,
                    textAlign = TextAlign.Center,
                )
                if (emptyHint != null) {
                    Text(
                        emptyHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

/** Grid lines drawn in an empty chart area, top and bottom included. */
private const val EMPTY_CHART_GRID_LINES = 4

/** "No HRV readings in these 30 days"; "Nothing in the last year" for the long ranges. */
@Composable
private fun emptyRangeText(metric: DetailMetric, range: DetailRange): String = when (range) {
    DetailRange.Y1 -> stringResource(R.string.metric_empty_range_year)

    DetailRange.All -> stringResource(R.string.metric_empty_range_all)

    else -> stringResource(
        R.string.metric_empty_range_days,
        stringResource(metric.titleRes()),
        range.days,
    )
}

/** The scrubbed point's text and, when it is another day, "Show day". */
@Composable
internal fun SelectedPointRow(
    text: String,
    day: LocalDate,
    shownDate: LocalDate,
    onShowDay: (LocalDate) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium.tabularNumbers(),
            modifier = Modifier.weight(1f),
        )
        if (day != shownDate) {
            TextButton(
                onClick = { onShowDay(day) },
                shapes = saltboardButtonShapes(),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.metric_show_day))
            }
        }
    }
}

/** Equal stats tiles (label over value) on `surfaceContainer`, inside the History card. */
@Composable
internal fun StatsTiles(tiles: List<Pair<String, String>>) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
    ) {
        tiles.forEach { (label, value) ->
            Column(
                Modifier
                    .weight(1f)
                    .clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(SaltboardSpacing.s)
                    .semantics(mergeDescendants = true) {},
                verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.numberToLabel),
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                AutoSizeNumber(value, style = MaterialTheme.typography.titleLarge.metricNumber())
            }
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
 * The History chart's legend under it: what the shaded usual [band] is (resting HR), or what
 * HRV's and SpO2's lines are; null when there is nothing to explain. Sleep draws its own
 * [ChartLegend] ([SleepHistoryChart]).
 */
@Composable
private fun historyLegend(metric: DetailMetric, band: ClosedFloatingPointRange<Double>?): String? =
    when (metric) {
        DetailMetric.HeartRate -> band?.let { stringResource(R.string.metric_legend_usual_band) }
        DetailMetric.Hrv -> stringResource(R.string.metric_legend_hrv)
        DetailMetric.Spo2 -> stringResource(R.string.metric_legend_spo2)
        else -> null
    }

/**
 * TalkBack summary of the History chart, with the usual [band] when one is drawn; [seriesName]
 * names the shown series when it is not the metric itself (Body Battery's overnight charge).
 */
@Composable
private fun historyDescription(
    metric: DetailMetric,
    points: List<HistoryPoint>,
    unit: String,
    band: ClosedFloatingPointRange<Double>?,
    seriesName: String? = null,
): String {
    val stats = MetricDetailMath.stats(points.map { it.value })
    val name = seriesName ?: stringResource(metric.titleRes())
    if (stats == null) return stringResource(R.string.trends_chart_desc_empty, name)
    val spokenUnit = unitSpoken(metric) ?: unit
    fun v(x: Double) = "${formatValue(metric, x)} $spokenUnit".trim()
    val summary = pluralStringResource(
        R.plurals.metric_history_desc,
        points.size,
        name,
        points.size,
        v(stats.avg),
        v(stats.min),
        v(stats.max),
    )
    return band?.let {
        describeUsualRange(summary, formatValue(metric, it.start), v(it.endInclusive))
    } ?: summary
}

// ---------------------------------------------------------------- stats + about
