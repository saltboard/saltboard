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
import io.github.saltboard.core.metric.Vo2Estimate
import io.github.saltboard.core.metric.Vo2Sport
import io.github.saltboard.core.metric.Vo2Trend
import io.github.saltboard.core.metric.Vo2Year
import io.github.saltboard.core.stats.Change
import io.github.saltboard.core.stats.Direction
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.ui.DateSkeleton
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.chart.ChartLegend
import io.github.saltboard.core.ui.chart.ChartLegendItem
import io.github.saltboard.core.ui.chart.ChartLevel
import io.github.saltboard.core.ui.chart.LegendMark
import io.github.saltboard.core.ui.components.SaltboardLoadingIndicator
import io.github.saltboard.core.ui.components.fitnessChangeAmount
import io.github.saltboard.core.ui.components.saltboardButtonShapes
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
 * A change in the hero of a fitness detail: [shown] next to its arrow, [spoken] with the direction
 * in words, and optionally the numbers behind it in [detail].
 */
internal data class HeroChange(
    val change: Change,
    val shown: String,
    val spoken: String,
    val detail: String? = null,
)

/**
 * The VO2max hero's changes: the median of the last 90 days against the 90 before (left out while
 * the estimate is [stale]) and, on All, the first year's median against the latest year's.
 */
@Composable
internal fun vo2Changes(
    state: MetricDetailUiState,
    estimates: List<Vo2Estimate>,
    stale: Boolean,
): List<HeroChange> {
    val days = Format.integer(Vo2Trend.HALF_DAYS)
    val recent = if (stale) null else Vo2Trend.recentChange(estimates, state.date)
    val years = if (state.showsAllVo2Years) {
        Vo2Trend.yearsChange(Vo2History.yearMedians(state))
    } else {
        null
    }
    return listOfNotNull(
        recent?.let {
            HeroChange(
                change = it.change,
                shown = recentChangeText(it.change, days, spoken = false),
                spoken = recentChangeText(it.change, days, spoken = true),
                detail = stringResource(
                    R.string.fitness_vo2_medians,
                    days,
                    Format.decimal(it.recent),
                    Format.decimal(it.before),
                ),
            )
        },
        years?.let {
            val first = yearText(it.first)
            val last = yearText(it.last)
            HeroChange(
                change = it.change,
                shown = yearsChangeText(it.change, first, last, spoken = false),
                spoken = yearsChangeText(it.change, first, last, spoken = true),
            )
        },
    )
}

@Composable
private fun recentChangeText(change: Change, days: String, spoken: Boolean): String =
    if (change.direction == Direction.Same) {
        stringResource(R.string.fitness_vo2_change_before_same, days)
    } else {
        stringResource(
            R.string.fitness_vo2_change_before,
            fitnessChangeAmount(change, spoken),
            days,
        )
    }

@Composable
private fun yearsChangeText(change: Change, first: String, last: String, spoken: Boolean): String =
    if (change.direction == Direction.Same) {
        stringResource(R.string.fitness_vo2_change_years_same, first, last)
    } else {
        stringResource(
            R.string.fitness_vo2_change_years,
            fitnessChangeAmount(change, spoken),
            first,
            last,
        )
    }

private fun yearText(year: Vo2Year): String = Format.digits(year.year.toLong())

/** The [years]' medians as levels of the chart over [window] (X = days from its start). */
internal fun yearLevels(years: List<Vo2Year>, window: DateRange): List<ChartLevel> = years.map {
    val first = LocalDate.of(it.year, 1, 1)
    val start = maxOf(first, window.start)
    val end = minOf(first.plusYears(1), window.endInclusive)
    ChartLevel(
        MetricDetailMath.dayIndex(
            window,
            start,
        ).toDouble()..MetricDetailMath.dayIndex(window, end).toDouble(),
        it.median,
    )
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
            ChartLegendItem(LegendMark.Line, medianLabel).takeIf { years.isNotEmpty() },
        ),
    )
    if (years.isEmpty()) return
    val values = years.map { yearText(it) to Format.decimal(it.median) }
    val spoken = values.joinToString("; ") { (year, median) -> "$year, $median" }
    Column(
        Modifier.clearAndSetSemantics { contentDescription = "$medianLabel: $spoken" },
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
 * The end of the History card on All: "Show earlier" ([onShowEarlier]) with why the last read
 * stopped, or since when there are estimates once there is nothing earlier; then the way to the
 * sport that is over ([onSport]), which has no switch above the chart.
 */
@Composable
internal fun Vo2AllYearsFooter(
    state: MetricDetailUiState,
    onShowEarlier: () -> Unit,
    onSport: (Vo2Sport) -> Unit,
) {
    val earlier = state.vo2Earlier
    if (Vo2History.nothingEarlier(state)) {
        state.vo2Values().keys.minOrNull()?.let { first ->
            Text(
                stringResource(
                    R.string.fitness_vo2_first_estimate,
                    Format.date(first, DateSkeleton.DAY_MONTH_YEAR),
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    } else {
        earlier.error?.let {
            Text(
                stringResource(it.messageRes()),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        TextButton(
            onClick = onShowEarlier,
            shapes = saltboardButtonShapes(),
            enabled = !earlier.loading,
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
