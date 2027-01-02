// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.model.DailySleep
import java.time.LocalDate

/** Accumulated history of one metric, by calendar date. */
data class HistoryData(
    val primary: Map<LocalDate, Double> = emptyMap(),
    /** Second series: HRV 7-day average, lowest SpO2, Body Battery low, sleep score. */
    val secondary: Map<LocalDate, Double> = emptyMap(),
    /** Garmin's word for the day: HRV status, sleep score qualifier. */
    val labels: Map<LocalDate, String> = emptyMap(),
    /** Garmin's band per day (HRV balanced range). */
    val bandLow: Map<LocalDate, Double> = emptyMap(),
    val bandHigh: Map<LocalDate, Double> = emptyMap(),
    /** Goal per day (steps goal, sleep need in hours). */
    val goal: Map<LocalDate, Double> = emptyMap(),
    /**
     * Garmin's whole number for the day, when it differs from [primary] (VO2max: integer value).
     */
    val display: Map<LocalDate, Double> = emptyMap(),
    /** Garmin's whole number for [secondary] (VO2max: the cycling integer value). */
    val secondaryDisplay: Map<LocalDate, Double> = emptyMap(),
    /** Weight: body fat in percent of the day's last weigh-in (never unit-converted). */
    val bodyFat: Map<LocalDate, Double> = emptyMap(),
    /** Weight: muscle mass of the day's last weigh-in, in kg (converted with the weight). */
    val muscle: Map<LocalDate, Double> = emptyMap(),
    /** Weight: body water in percent of the day's last weigh-in (never unit-converted). */
    val bodyWater: Map<LocalDate, Double> = emptyMap(),
    /**
     * Body Battery: the overnight charge of the night ending on the day (the wake-up day), in
     * points; a night without one is missing (#48).
     */
    val charge: Map<LocalDate, Double> = emptyMap(),
    /** Body Battery: the latest level of the day, which on a day that is over is its last. */
    val latest: Map<LocalDate, Double> = emptyMap(),
    /** Sleep: Garmin's nights, for when the person usually sleeps. */
    val nights: Map<LocalDate, DailySleep> = emptyMap(),
    /**
     * The first of the two parts that [primary] is the sum of: the active calories, the moderate
     * minutes. The calories have it also on a day without a total (docs/ux-metric-detail.md "Two
     * parts").
     */
    val firstPart: Map<LocalDate, Double> = emptyMap(),
) {
    operator fun plus(other: HistoryData) = HistoryData(
        primary + other.primary,
        secondary + other.secondary,
        labels + other.labels,
        bandLow + other.bandLow,
        bandHigh + other.bandHigh,
        goal + other.goal,
        display + other.display,
        secondaryDisplay + other.secondaryDisplay,
        bodyFat + other.bodyFat,
        muscle + other.muscle,
        bodyWater + other.bodyWater,
        charge + other.charge,
        latest + other.latest,
        nights + other.nights,
        firstPart + other.firstPart,
    )
}

/**
 * Factor from the value the history stores to the one shown in [units] (docs/ux-units.md 4):
 * distance is stored in km (shown in km or mi), weight in kg (kg or lb); every other metric has no
 * unit to convert (1.0).
 */
fun DetailMetric.displayFactor(units: UnitSystem): Double = when (this) {
    DetailMetric.Distance -> units.distance(1000.0)
    DetailMetric.Weight -> units.weight(1.0)
    else -> 1.0
}

/**
 * Every value of the history times [factor] (labels, body fat and body water percent unchanged);
 * the same instance for 1.0.
 */
fun HistoryData.scaled(factor: Double): HistoryData {
    if (factor == 1.0) return this
    fun Map<LocalDate, Double>.times() = mapValues { it.value * factor }
    return copy(
        primary = primary.times(),
        secondary = secondary.times(),
        bandLow = bandLow.times(),
        bandHigh = bandHigh.times(),
        goal = goal.times(),
        display = display.times(),
        muscle = muscle.times(),
    )
}

/**
 * The state with its history in [units]: the hero, change, chart axes, tooltips and min/avg/max
 * all read the converted values, so the screen never converts on its own.
 */
fun MetricDetailUiState.inUnits(units: UnitSystem): MetricDetailUiState {
    val factor = metric.displayFactor(units)
    if (factor == 1.0) return this
    return copy(
        history = history.scaled(factor),
        averageDays = averageDays.copy(history = averageDays.history.scaled(factor)),
    )
}

/**
 * A sparse level series on a day axis (VO2max estimates, fitness-age samples): [points] are (day
 * index from the window start, value) inside the window, oldest first. [carryFrom] is where the
 * dashed "no new estimate since" segment starts (index, value), drawn to the window end; null when
 * the last point is the window's last day.
 */
data class LevelSeries(
    val points: List<Pair<Int, Double>>,
    val carryFrom: Pair<Int, Double>?,
    /**
     * True when the window has no point of its own and only an older value is carried across it.
     */
    val onlyCarried: Boolean,
)

data class RangeStats(val min: Double, val avg: Double, val max: Double)

/** Baseline: 28-day mean before the selected day; valid with at least 14 values. */
data class Baseline(val mean: Double)

/** One plotted bar/point: a day, or (1Y) an ISO week ending on [end]. */
data class HistoryPoint(
    val start: LocalDate,
    val end: LocalDate,
    val value: Double?,
    val secondary: Double?,
    val low: Double?,
    /** The first part of [value]; null for a metric without parts and where they are unknown. */
    val firstPart: Double? = null,
)
