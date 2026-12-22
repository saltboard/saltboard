// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.GuideNumbers
import io.github.saltboard.core.ui.LocalUnitSystem
import io.github.saltboard.core.ui.Measure
import io.github.saltboard.core.ui.components.SaltboardCard
import io.github.saltboard.core.ui.spokenDuration
import io.github.saltboard.core.ui.spokenMeasure
import io.github.saltboard.core.ui.spokenMinuteCount
import io.github.saltboard.core.ui.spokenVo2max
import io.github.saltboard.core.ui.spokenWhole
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import kotlin.math.abs

/**
 * What the metric is, Garmin's sleep-need explanation (sleep; the adjustment notes are on the
 * Sleep coach card) and the footer.
 */
@Composable
internal fun AboutCard(metric: DetailMetric) {
    SaltboardCard {
        Column(
            Modifier.padding(SaltboardSpacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(SaltboardSpacing.xs),
        ) {
            Text(
                stringResource(R.string.metric_about_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(aboutText(metric), style = MaterialTheme.typography.bodyMedium)
            if (metric == DetailMetric.Sleep) {
                Text(
                    stringResource(R.string.metric_about_sleep_need),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (metric == DetailMetric.Weight) {
                Text(
                    stringResource(R.string.composition_about),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Text(
                stringResource(R.string.trends_footer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

// ---------------------------------------------------------------- per-metric text

@StringRes
internal fun DetailMetric.titleRes(): Int = when (this) {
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

@StringRes
private fun DetailMetric.aboutRes(): Int = when (this) {
    DetailMetric.HeartRate -> R.string.metric_about_heart_rate
    DetailMetric.Hrv -> R.string.metric_about_hrv
    DetailMetric.BodyBattery -> R.string.metric_about_body_battery
    DetailMetric.Stress -> R.string.metric_about_stress
    DetailMetric.Spo2 -> R.string.metric_about_spo2
    DetailMetric.Sleep -> R.string.metric_about_sleep
    DetailMetric.Steps -> R.string.metric_about_steps
    DetailMetric.Intensity -> R.string.metric_about_intensity
    DetailMetric.ActiveKcal -> R.string.metric_about_active_kcal
    DetailMetric.Distance -> R.string.metric_about_distance
    DetailMetric.Weight -> R.string.metric_about_weight
    DetailMetric.Vo2Max -> R.string.fitness_about_vo2
    DetailMetric.FitnessAge -> R.string.fitness_about_age
}

/**
 * What [metric] is, with the numbers its text names (scales, bands, guidelines) written by
 * [Format] in the locale's digits.
 */
@Composable
private fun aboutText(metric: DetailMetric): String {
    val res = metric.aboutRes()
    fun n(value: Int) = Format.integer(value)
    return when (metric) {
        DetailMetric.BodyBattery -> stringResource(res, n(0), n(SCALE_MAX))

        // Garmin's stress bands (health.md): 0–25 rest, 26–50 low, 51–75 medium, 76–100 high
        DetailMetric.Stress ->
            stringResource(res, n(0), n(SCALE_MAX), n(25), n(26), n(50), n(51), n(75), n(76))

        DetailMetric.Sleep -> stringResource(res, GuideNumbers.sleepHours())

        DetailMetric.Intensity -> stringResource(res, GuideNumbers.weeklyIntensityMinutes())

        else -> stringResource(res)
    }
}

/** Top of Garmin's 0–100 scales (Body Battery, stress). */
private const val SCALE_MAX = 100

@Composable
internal fun unitOf(metric: DetailMetric): String? = when (metric) {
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
internal fun spokenMetricValue(metric: DetailMetric, value: Double): String =
    if (metric == DetailMetric.Sleep) {
        spokenDuration(value * 3600)
    } else {
        spokenMetricNumber(metric, formatValue(metric, value))
    }

/** A shown [number] of [metric] (any but sleep) with its unit in words ([spokenMetricValue]). */
@Composable
internal fun spokenMetricNumber(metric: DetailMetric, number: String): String = when (metric) {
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
internal fun formatValue(metric: DetailMetric, value: Double): String = when (metric) {
    DetailMetric.Sleep -> Format.duration(value * 3600)

    DetailMetric.Distance, DetailMetric.Weight, DetailMetric.Vo2Max, DetailMetric.FitnessAge -> Format.decimal(
        value,
    )

    else -> Format.integer(value)
}

internal fun signed(delta: Double, magnitude: String): String = when {
    delta > 0 -> "+$magnitude"
    delta < 0 -> "−$magnitude"
    else -> magnitude
}

/**
 * A Body Battery event's [impact] as a signed whole number in the locale's digits: `+12`, `−5`
 * (a true minus sign), `0`.
 */
internal fun eventImpactText(impact: Int): String =
    signed(impact.toDouble(), Format.integer(abs(impact)))
