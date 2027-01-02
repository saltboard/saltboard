// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.metric.HISTORY_YEARS
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.components.ChartSkeleton
import io.github.saltboard.core.ui.components.SaltboardCard
import io.github.saltboard.core.ui.components.saltboardButtonShapes
import io.github.saltboard.core.ui.haptics.opening
import io.github.saltboard.core.ui.inWords
import io.github.saltboard.core.ui.readInWords
import io.github.saltboard.core.ui.spokenParts
import io.github.saltboard.core.ui.theme.SaltboardSizes
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.tabularNumbers
import java.time.LocalDate

/**
 * The History card of a metric's page: the title with the resolved [dates] of the range, the range
 * selector right under it (it belongs to this chart), the [switch] of a metric that has one, then
 * the [chart] with what belongs to it (legend, selected point), the [stats] of the range and the
 * [footer]. The card stays when a range has no values: with [empty] the chart is a placeholder of
 * its size, a block while the range loads, and the [stats] wait until it has loaded.
 */
@Composable
internal fun HistoryFrame(
    state: MetricDetailUiState,
    dates: String,
    onRange: (DetailRange) -> Unit,
    empty: HistoryEmpty?,
    stats: List<StatsTile>,
    switch: @Composable () -> Unit = {},
    footer: @Composable () -> Unit = {},
    chart: @Composable () -> Unit,
) {
    SaltboardCard {
        Column(
            Modifier.padding(SaltboardSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.s),
        ) {
            HistoryHeader(dates)
            RangeSelector(state.metric.ranges, state.range, onRange)
            switch()
            if (empty != null) ChartPlaceholder(state, empty) else chart()
            val statsKnown = empty == null || !state.historyLoading
            if (stats.isNotEmpty() && statsKnown) StatsTiles(stats)
            footer()
        }
    }
}

/** What the History card says in place of a chart ([text]) and what helps ([hint]). */
internal class HistoryEmpty(val text: String, val hint: String? = null)

/**
 * History card header: the title (a heading) and the resolved dates of the range at the end of
 * the same line. When both do not fit on one line (German or French at 200 % font on a small
 * phone) the range moves under the title, which keeps the whole width and wraps only between
 * words: neither is ever squeezed into breaking inside a word (android/docs/design.md §4.1).
 */
@Composable
internal fun HistoryHeader(rangeText: String) {
    val title = stringResource(R.string.metric_history_title)
    val spoken = spokenParts(title, rangeText)
    FlowRow(
        Modifier.fillMaxWidth().clearAndSetSemantics {
            heading()
            contentDescription = spoken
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
 * chart's grid lines with a centred text of [empty] in a chip on `surface` and its hint under it
 * (docs/ux-empty-states.md section 6). A history with days that could not be loaded says
 * only that: nobody knows whether the range is empty.
 */
@Composable
private fun ChartPlaceholder(state: MetricDetailUiState, empty: HistoryEmpty) {
    val text = if (state.historyIncomplete) {
        stringResource(R.string.reason_not_loaded)
    } else {
        empty.text
    }
    val hint = empty.hint.takeUnless { state.historyIncomplete }
    if (state.historyLoading) {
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
                    text,
                    style = MaterialTheme.typography.titleSmall,
                    textAlign = TextAlign.Center,
                )
                if (hint != null) {
                    Text(
                        hint,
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

/**
 * What an empty [range] of [name] says: "No HRV readings in these 30 days", or "Nothing in the last
 * year" for the long ranges.
 */
@Composable
internal fun emptyRangeText(name: String, range: DetailRange): String = when (range) {
    DetailRange.Y1 -> stringResource(R.string.metric_empty_range_year)

    DetailRange.All ->
        stringResource(R.string.metric_empty_range_all, Format.integer(HISTORY_YEARS))

    else -> stringResource(R.string.metric_empty_range_days, name, range.days)
}

/** "Pick a longer range to look further back", where there is a longer one. */
@Composable
internal fun longerRangeHint(range: DetailRange): String? =
    stringResource(R.string.metric_empty_range_hint).takeUnless { range.isLong }

/**
 * The scrubbed point's [text] and, when it is another day, "Show day"; TalkBack reads [spoken]
 * where it says more than the text.
 */
@Composable
internal fun SelectedPointRow(
    text: String,
    day: LocalDate,
    shownDate: LocalDate,
    onShowDay: (LocalDate) -> Unit,
    canShowDay: Boolean = true,
    spoken: String? = null,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium.tabularNumbers(),
            modifier = Modifier.weight(1f).readInWords(text, spoken ?: text),
        )
        if (canShowDay && day != shownDate) {
            TextButton(
                onClick = opening { onShowDay(day) },
                shapes = saltboardButtonShapes(),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.metric_show_day))
            }
        }
    }
}

/** Min / Avg / Max of the range, [shown] and [spoken] by the metric; "—" without [stats]. */
@Composable
internal fun rangeStatsTiles(
    stats: RangeStats?,
    shown: @Composable (Double) -> String,
    spoken: @Composable (Double) -> String,
): List<StatsTile> = listOf(
    R.string.metric_min to stats?.min,
    R.string.metric_avg to stats?.avg,
    R.string.metric_max to stats?.max,
).map { (label, value) ->
    if (value == null) {
        StatsTile(stringResource(label), stringResource(R.string.today_value_missing))
    } else {
        StatsTile(stringResource(label), shown(value), spoken(value))
    }
}

/**
 * What a line, a band or a dash of the chart means, in the quiet text under it; read as [words].
 */
@Composable
internal fun LegendText(text: String, words: String = text.inWords()) {
    Text(
        text,
        Modifier.readInWords(text, words),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
