// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.ui.theme.Topic

/*
 * The name, topic, unit and number of each metric with a detail screen, the same in the detail and in
 * the list of all metrics.
 */

/** The name of the metric, as its detail is titled. */
@StringRes
fun DetailMetric.titleRes(): Int = when (this) {
    DetailMetric.HeartRate -> R.string.metric_title_heart_rate
    DetailMetric.Hrv -> R.string.metric_title_hrv
    DetailMetric.BodyBattery -> R.string.metric_body_battery
    DetailMetric.Stress -> R.string.metric_stress
    DetailMetric.Spo2 -> R.string.metric_title_spo2
    DetailMetric.Sleep -> R.string.trends_sleep_title
    DetailMetric.Steps -> R.string.metric_steps
    DetailMetric.Intensity -> R.string.metric_intensity_minutes
    DetailMetric.ActiveKcal -> R.string.metric_active_kcal
    DetailMetric.Distance -> R.string.metric_distance
    DetailMetric.Weight -> R.string.trends_weight_title
    DetailMetric.Vo2Max -> R.string.fitness_vo2max
    DetailMetric.FitnessAge -> R.string.fitness_age
}

/** What the metric is about: its colours and badge shape. */
val DetailMetric.topic: Topic
    get() = when (this) {
        DetailMetric.Steps, DetailMetric.Distance, DetailMetric.ActiveKcal -> Topic.Activity
        DetailMetric.Intensity, DetailMetric.Vo2Max, DetailMetric.FitnessAge -> Topic.Fitness
        DetailMetric.HeartRate, DetailMetric.Hrv, DetailMetric.Spo2 -> Topic.Heart
        DetailMetric.Sleep -> Topic.Sleep
        DetailMetric.BodyBattery, DetailMetric.Stress -> Topic.Energy
        DetailMetric.Weight -> Topic.Body
    }

/** The unit symbol of [metric]; null for sleep and for metrics without one. */
@Composable
fun unitOf(metric: DetailMetric): String? = when (metric) {
    DetailMetric.HeartRate -> stringResource(R.string.unit_bpm)
    DetailMetric.Hrv -> stringResource(R.string.unit_ms)
    DetailMetric.Spo2 -> "%"
    DetailMetric.Intensity -> stringResource(R.string.unit_min)
    DetailMetric.ActiveKcal -> stringResource(R.string.unit_kcal)
    DetailMetric.Distance -> LocalUnitSystem.current.distanceUnit.symbol
    DetailMetric.Weight -> LocalUnitSystem.current.weightUnit.symbol
    DetailMetric.Vo2Max -> stringResource(R.string.unit_vo2max)
    DetailMetric.FitnessAge -> stringResource(R.string.fitness_unit_years)
    else -> null
}

/**
 * [value] of [metric] for TalkBack (design.md 8): "52 beats per minute", "7 hours 30 minutes",
 * never a symbol, in the grammatical form the shown number needs (docs/ux-i18n.md 4).
 */
@Composable
fun spokenMetricValue(metric: DetailMetric, value: Double): String =
    if (metric == DetailMetric.Sleep) {
        spokenDuration(value * 3600)
    } else {
        spokenMetricNumber(metric, formatValue(metric, value))
    }

/** A shown [number] of [metric] (any but sleep) with its unit in words ([spokenMetricValue]). */
@Composable
fun spokenMetricNumber(metric: DetailMetric, number: String): String = when (metric) {
    DetailMetric.HeartRate -> spokenWhole(R.plurals.unit_spoken_bpm, number)

    DetailMetric.Hrv -> spokenWhole(R.plurals.unit_spoken_ms, number)

    DetailMetric.Spo2 -> spokenWhole(R.plurals.unit_spoken_percent, number)

    DetailMetric.Intensity -> spokenMinuteCount(number)

    DetailMetric.ActiveKcal -> spokenWhole(R.plurals.unit_spoken_kcal, number)

    DetailMetric.Distance ->
        spokenMeasure(Measure(number, LocalUnitSystem.current.distanceUnit))

    DetailMetric.Weight -> spokenMeasure(Measure(number, LocalUnitSystem.current.weightUnit))

    DetailMetric.Vo2Max -> spokenVo2max(number)

    DetailMetric.FitnessAge -> spokenWhole(R.plurals.unit_spoken_years, number)

    DetailMetric.BodyBattery, DetailMetric.Stress, DetailMetric.Sleep, DetailMetric.Steps -> number
}

/** Sleep values are hours -> "7h 32m"; distance and weight 1 decimal; everything else integer. */
fun formatValue(metric: DetailMetric, value: Double): String = when (metric) {
    DetailMetric.Sleep -> Format.duration(value * 3600)

    DetailMetric.Distance, DetailMetric.Weight, DetailMetric.Vo2Max, DetailMetric.FitnessAge -> Format.decimal(
        value,
    )

    else -> Format.integer(value)
}
