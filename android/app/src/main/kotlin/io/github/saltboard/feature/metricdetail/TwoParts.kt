// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import io.github.saltboard.core.metric.CaloriesView
import io.github.saltboard.core.metric.DayCalories
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.stats.TrendMath
import io.github.saltboard.data.model.IntensityMinutesV2
import java.time.LocalDate
import kotlin.math.roundToInt

/*
 * The two metrics whose day is the sum of two parts (docs/ux-metric-detail.md "Two parts"): the
 * calories, active and resting, and the intensity minutes, moderate and vigorous. Pure rules,
 * unit-tested in TwoPartsTest. A part that is not known is null, never 0.
 */

/** Whether the History chart of the state draws two parts. */
internal val MetricDetailUiState.hasTwoParts: Boolean
    get() = when (metric) {
        DetailMetric.Calories -> caloriesView == CaloriesView.All
        DetailMetric.Intensity -> true
        else -> false
    }

/** The state as [view] shows it: with [CaloriesView.Active] the active part is the metric. */
internal fun MetricDetailUiState.inView(view: CaloriesView): MetricDetailUiState = when {
    metric != DetailMetric.Calories || view == CaloriesView.All -> this

    else -> copy(
        caloriesView = view,
        history = history.copy(primary = history.firstPart, firstPart = emptyMap()),
    )
}

/**
 * The running day where it does not count: its resting calories still grow, so its total is in no
 * minimum, average or maximum and is not compared with the usual. Null where every day counts.
 */
internal val MetricDetailUiState.uncountedDay: LocalDate?
    get() = today.takeIf { metric == DetailMetric.Calories && hasTwoParts }

/**
 * The first part of the total of [day], in the unit of the total; null when the total or its parts
 * are not known.
 */
internal fun HistoryData.knownPart(metric: DetailMetric, day: LocalDate): Double? {
    val total = primary[day] ?: return null
    val first = firstPart[day] ?: return null
    return if (metric == DetailMetric.Calories) {
        DayCalories.of(first, total)?.active?.toDouble()
    } else {
        first
    }
}

/**
 * The first part of a week, of which [days] count: their mean, or their sum for a
 * [DetailMetric.weeklyTotal]. Null unless the parts of every day with a total are known: the
 * others alone would be the parts of another total.
 */
internal fun HistoryData.weekPart(metric: DetailMetric, days: List<LocalDate>): Double? {
    val parts = days.filter { it in primary }.map { knownPart(metric, it) }
    if (parts.any { it == null }) return null
    return if (metric.weeklyTotal) TrendMath.sum(parts) else TrendMath.mean(parts)
}

/** The days of a week that count: without [uncounted], unless no other one has a value. */
internal fun HistoryData.countedDays(
    days: List<LocalDate>,
    uncounted: LocalDate?,
): List<LocalDate> = days.filter { it != uncounted }.takeIf { counted ->
    counted.any { it in primary }
} ?: days

/**
 * A total and its parts as the whole numbers on the screen.
 *
 * @property second in its own unit: the vigorous minutes as they passed, which [total] counts
 *   twice.
 */
internal data class PartNumbers(val total: Int, val first: Int, val second: Int) {
    companion object {
        /** The parts always add up to the [total]: the second is what [first] leaves of it. */
        fun of(metric: DetailMetric, total: Double, first: Double): PartNumbers {
            val whole = total.roundToInt()
            val part = first.roundToInt()
            val rest = whole - part
            val passed = rest / IntensityMinutesV2.VIGOROUS_TIMES
            return PartNumbers(whole, part, if (metric == DetailMetric.Intensity) passed else rest)
        }
    }
}

/** The parts of the shown day; null when they are not known. */
internal fun MetricDetailUiState.dayParts(): PartNumbers? = history.knownPart(metric, date)
    ?.takeIf { hasTwoParts }
    ?.let { PartNumbers.of(metric, history.primary.getValue(date), it) }

/** The parts of a bar; null when they are not known. */
internal fun HistoryPoint.parts(metric: DetailMetric): PartNumbers? {
    val total = value ?: return null
    return firstPart?.let { PartNumbers.of(metric, total, it) }
}

/**
 * What the legend says about the shown range.
 *
 * @property parts the daily averages of the calories or the sums of the intensity minutes, over
 *   the days whose parts are known; null without such a day, and where no bar has parts (1Y with an
 *   incomplete day in every week).
 * @property hasTotalOnly a bar stands for a total without its parts.
 */
internal data class RangeParts(val parts: PartNumbers?, val hasTotalOnly: Boolean)

/** The [RangeParts] of the shown range, drawn as [points]. */
internal fun MetricDetailUiState.rangeParts(points: List<HistoryPoint>): RangeParts {
    val days = MetricDetailMath.window(date, range).days()
        .filter { it != uncountedDay && history.knownPart(metric, it) != null }
    val totals = days.map { history.primary[it] }
    val firsts = days.map { history.knownPart(metric, it) }
    val average = metric == DetailMetric.Calories
    val total = if (average) TrendMath.mean(totals) else TrendMath.sum(totals)
    val first = if (average) TrendMath.mean(firsts) else TrendMath.sum(firsts)
    val drawn = points.any { it.firstPart != null }
    return RangeParts(
        parts = if (drawn && total != null && first != null) {
            PartNumbers.of(metric, total, first)
        } else {
            null
        },
        hasTotalOnly = points.any { (it.value ?: 0.0) > 0.0 && it.firstPart == null },
    )
}
