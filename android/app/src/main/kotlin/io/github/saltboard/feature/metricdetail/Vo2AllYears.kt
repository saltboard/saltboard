// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.metric.Vo2Blocks
import io.github.saltboard.core.metric.Vo2Estimate
import io.github.saltboard.core.metric.Vo2Sport
import io.github.saltboard.core.metric.Vo2Trend
import io.github.saltboard.core.metric.Vo2Year
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.ui.DateSkeleton
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.chart.ChartLegend
import io.github.saltboard.core.ui.chart.ChartLegendItem
import io.github.saltboard.core.ui.chart.LegendMark
import io.github.saltboard.core.ui.components.FitnessChange
import io.github.saltboard.core.ui.components.SaltboardLoadingIndicator
import io.github.saltboard.core.ui.components.saltboardButtonShapes
import io.github.saltboard.core.ui.components.vo2RecentChange
import io.github.saltboard.core.ui.components.vo2YearText
import io.github.saltboard.core.ui.components.vo2YearsChange
import io.github.saltboard.core.ui.components.vo2YearsText
import io.github.saltboard.core.ui.messageRes
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.tabularNumbers
import java.time.LocalDate

/*
 * VO2max over all years (docs/ux-fitness-metrics.md section 3): the hero's changes between medians,
 * and what the History card adds on the All range under its chart: the yearly medians, "Show
 * earlier" and the way to a sport that is over.
 */

/**
 * The VO2max hero's changes: the median of the last 90 days against the 90 before (left out while
 * the estimate is [stale] and until all these days were read) and, on All, the first year's median
 * against the latest year's.
 */
@Composable
internal fun vo2Changes(
    state: MetricDetailUiState,
    estimates: List<Vo2Estimate>,
    stale: Boolean,
): List<FitnessChange> {
    val compared = DateRange.lastDays(state.date, Vo2Trend.COMPARED_DAYS)
    val recent = if (stale || !Vo2History.isRead(state, compared)) {
        null
    } else {
        Vo2Trend.recentChange(estimates, state.date)
    }
    val years = if (state.showsAllVo2Years) {
        Vo2Trend.yearsChange(Vo2History.yearMedians(state))
    } else {
        null
    }
    return listOfNotNull(recent?.let { vo2RecentChange(it) }, years?.let { vo2YearsChange(it) })
}

/** What the History card shows under the chart of all years: the legend and [years]' medians. */
@Composable
internal fun Vo2YearMedians(years: List<Vo2Year>) {
    val medianLabel = stringResource(R.string.fitness_vo2_year_median)
    ChartLegend(
        listOfNotNull(
            ChartLegendItem(
                LegendMark.Dots,
                stringResource(R.string.fitness_vo2_estimates),
                SaltboardTheme.colors.seriesSteps,
            ),
            ChartLegendItem(LegendMark.Line, medianLabel, MaterialTheme.colorScheme.onSurface)
                .takeIf { years.isNotEmpty() },
        ),
    )
    if (years.isEmpty()) return
    val values = years.map { vo2YearText(it) to Format.decimal(it.median) }
    val spoken = vo2YearsText(years)
    Column(
        Modifier.clearAndSetSemantics { contentDescription = spoken },
        verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.numberToLabel),
    ) {
        Text(
            medianLabel,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.m)) {
            values.forEach { (year, median) ->
                Row(horizontalArrangement = Arrangement.spacedBy(SaltboardSpacing.xxs)) {
                    Text(
                        year,
                        style = MaterialTheme.typography.bodyMedium.tabularNumbers(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.alignByBaseline(),
                    )
                    Text(
                        median,
                        style = MaterialTheme.typography.titleSmall.tabularNumbers(),
                        modifier = Modifier.alignByBaseline(),
                    )
                }
            }
        }
    }
}

/**
 * The end of the History card on All: how far back was searched once that is a whole year before
 * the first estimate, why the last read stopped, "Show earlier" ([onShowEarlier]) down to
 * [Vo2Blocks.OLDEST], and the way to the sport that is over ([onSport]), which has no switch above
 * the chart.
 */
@Composable
internal fun Vo2AllYearsFooter(
    state: MetricDetailUiState,
    onShowEarlier: () -> Unit,
    onSport: (Vo2Sport) -> Unit,
) {
    val earlier = state.vo2Earlier
    Vo2History.searchedFrom(state)?.let { SearchedText(it, Vo2History.firstEstimate(state)) }
    earlier.error?.let {
        Text(
            stringResource(it.messageRes()),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
    if (earlier.loading || Vo2History.canSearchEarlier(state)) {
        TextButton(
            onClick = onShowEarlier,
            shapes = saltboardButtonShapes(),
            // The usual history comes first, so its requests and these never run side by side.
            enabled = !earlier.loading && !state.historyLoading,
            modifier = Modifier.heightIn(min = 48.dp),
        ) {
            // The label stays while a year loads; the loading indicator sits next to it.
            if (earlier.loading) {
                SaltboardLoadingIndicator(Modifier.size(24.dp), color = LocalContentColor.current)
                Spacer(Modifier.width(SaltboardSpacing.xs))
            }
            Text(
                stringResource(
                    if (earlier.loading) {
                        R.string.fitness_vo2_loading_earlier
                    } else {
                        R.string.fitness_vo2_show_earlier
                    },
                ),
            )
        }
    }
    Vo2History.otherSport(state)?.let { other ->
        TextButton(
            onClick = { onSport(other) },
            shapes = saltboardButtonShapes(),
            modifier = Modifier.heightIn(min = 48.dp),
        ) {
            Text(
                stringResource(
                    if (other == Vo2Sport.Cycling) {
                        R.string.fitness_vo2_show_cycling
                    } else {
                        R.string.fitness_vo2_show_running
                    },
                ),
            )
        }
    }
}

/**
 * The [first] estimate found (null: none) and the day the search reached ([from]): only what was
 * read, since a long break looks the same as the start. TalkBack hears it when a tap on "Show
 * earlier" found nothing, which changes nothing else.
 */
@Composable
private fun SearchedText(from: LocalDate, first: LocalDate?) {
    val searched = Format.date(from, DateSkeleton.DAY_MONTH_YEAR)
    Text(
        if (first == null) {
            stringResource(R.string.fitness_vo2_none_found, searched)
        } else {
            stringResource(
                R.string.fitness_vo2_first_estimate,
                Format.date(first, DateSkeleton.DAY_MONTH_YEAR),
                searched,
            )
        },
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}
