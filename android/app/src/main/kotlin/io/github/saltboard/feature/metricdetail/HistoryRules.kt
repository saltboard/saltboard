// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import androidx.annotation.StringRes
import io.github.saltboard.R
import io.github.saltboard.core.metric.BodyCompositionMath
import io.github.saltboard.core.metric.CompositionMetric
import io.github.saltboard.core.metric.DailyAverage
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.Vo2Sport
import io.github.saltboard.core.metric.Vo2Trend
import io.github.saltboard.core.metric.Vo2Year
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.ui.chart.levelTicks
import java.time.LocalDate

/*
 * What the History cards draw and say: pure rules, unit-tested in HistoryRulesTest. A daily
 * metric's card draws [MetricDetailMath.series].
 */

/**
 * What TalkBack says about the chart of a daily metric: how many of its days (weeks on 1Y) have a
 * value, and their [stats].
 */
internal data class HistorySummary(val count: Int, val stats: RangeStats)

/**
 * The [HistorySummary] of [points] without the bar of the day [uncounted] alone; null when none
 * has a value.
 */
internal fun historySummary(
    points: List<HistoryPoint>,
    uncounted: LocalDate? = null,
): HistorySummary? {
    val values = points.filterNot { it.start == it.end && it.end == uncounted }
        .mapNotNull { it.value }
    return MetricDetailMath.stats(values)?.let { HistorySummary(values.size, it) }
}

/**
 * The Weight card: one [metric] at a time.
 *
 * @property choices what the switch offers; empty for a scale that measures the weight alone.
 * @property values the weigh-ins in [window], oldest first; none for an empty card.
 * @property line the 14-day average drawn in [window] ([BodyCompositionMath.trendLine]): the chart,
 *   its legend and TalkBack all follow it. Empty without a line.
 */
internal data class WeightHistory(
    val choices: List<CompositionMetric>,
    val metric: CompositionMetric,
    val window: DateRange,
    val values: Map<LocalDate, Double>,
    val line: List<List<DailyAverage>>,
) {
    val stats: RangeStats? get() = MetricDetailMath.stats(values.values.toList())

    /** The average at the end of [line]; null without one. */
    val latestAverage: Double? get() = line.lastOrNull()?.last()?.value
}

/** The [WeightHistory] of the shown range; a [chosen] metric that was not measured gives Weight. */
internal fun MetricDetailUiState.weightHistory(chosen: CompositionMetric): WeightHistory {
    val choices = MetricDetailMath.compositionMetrics(history)
    val metric = if (chosen in choices) chosen else CompositionMetric.Weight
    val window = MetricDetailMath.window(date, range)
    val all = MetricDetailMath.compositionValues(history, metric)
    return WeightHistory(
        choices = choices,
        metric = metric,
        window = window,
        values = all.filterKeys { it in window }.toSortedMap(),
        line = BodyCompositionMath.trendLine(averagedValues(metric), window),
    )
}

/**
 * The card of VO2max or fitness age, a level that holds between its values.
 *
 * @property series the values on the days of [window]; null for an empty card.
 * @property band the usual range behind the line.
 * @property years the yearly medians of VO2max on All.
 * @property dotsOnly VO2max on All: estimates without a line. Where they end is plain, so only a
 *   range without any is dashed ([carry]).
 * @property ticks the axis of VO2max, which moves little; null for the chart's own.
 */
internal data class FitnessHistory(
    val window: DateRange,
    val days: List<LocalDate>,
    val series: LevelSeries?,
    val band: ClosedFloatingPointRange<Double>?,
    val years: List<Vo2Year>,
    val dotsOnly: Boolean,
    val ticks: List<Double>?,
) {
    /** Where the dashed "no new estimate since" starts; null without one. */
    val carry: Pair<Int, Double>? get() = series?.carryFrom?.takeUnless { dotsOnly }
}

/** The [FitnessHistory] of the shown range and, for VO2max, of the shown sport. */
internal fun MetricDetailUiState.fitnessHistory(): FitnessHistory {
    val isVo2 = metric == DetailMetric.Vo2Max
    val window = Vo2History.window(this)
    val values = if (isVo2) vo2Values() else history.primary
    val series = MetricDetailMath.levelSeries(values, window)
    val band = MetricDetailMath.usualBand(metric, history, date, range, vo2 = values)
    val years = if (showsAllVo2Years) Vo2History.yearMedians(this) else emptyList()
    val drawn = series?.points.orEmpty().map { it.second } + years.map { it.median } +
        listOfNotNull(band?.start, band?.endInclusive, series?.carryFrom?.second)
    return FitnessHistory(
        window = window,
        days = window.days(),
        series = series,
        band = band,
        years = years,
        dotsOnly = showsAllVo2Years && series?.onlyCarried == false,
        ticks = if (isVo2) levelTicks(drawn, Vo2Trend.AXIS_SPAN) else null,
    )
}

/** The values the VO2max chart shows: running (`primary`) or cycling (`secondary`). */
internal fun MetricDetailUiState.vo2Values(): Map<LocalDate, Double> =
    if (vo2Sport == Vo2Sport.Cycling) history.secondary else history.primary

/** The dates in the header of the card, with the sport or "weekly" before them. */
@StringRes
internal fun MetricDetailUiState.fitnessDatesRes(): Int = when {
    metric != DetailMetric.Vo2Max -> R.string.fitness_weekly
    vo2Sport == Vo2Sport.Cycling -> R.string.fitness_vo2_history_cycling
    else -> R.string.fitness_vo2_history_running
}

/** The selected point: its day and its value with the unit or the sport. */
@StringRes
internal fun MetricDetailUiState.fitnessTooltipRes(): Int = when {
    metric != DetailMetric.Vo2Max -> R.string.fitness_age_tooltip
    vo2Sport == Vo2Sport.Cycling -> R.string.fitness_vo2_tooltip_cycling
    else -> R.string.fitness_vo2_tooltip_running
}
