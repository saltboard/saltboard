// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.vibe

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.saltboard.R
import io.github.saltboard.core.metric.DetailMetric

/*
 * The surf-vibe metric icon family (android/docs/design.md section 10.1): which glyph each metric gets,
 * and the one composable that draws it. The art is generated into MetricIcons.kt by
 * tools/generate_metric_icons.py.
 */

/** The icon of each metric with a detail screen: the same glyph on Home, in Trends and in the detail hero. */
val DetailMetric.glyph: MetricGlyph
    get() = when (this) {
        DetailMetric.HeartRate -> MetricGlyph.HeartRate
        DetailMetric.Hrv -> MetricGlyph.Hrv
        DetailMetric.BodyBattery -> MetricGlyph.BodyBattery
        DetailMetric.Stress -> MetricGlyph.Stress
        DetailMetric.Spo2 -> MetricGlyph.Spo2
        DetailMetric.Sleep -> MetricGlyph.Sleep
        DetailMetric.Steps -> MetricGlyph.Steps
        DetailMetric.Intensity -> MetricGlyph.Intensity
        DetailMetric.ActiveKcal -> MetricGlyph.Calories
        DetailMetric.Distance -> MetricGlyph.Distance
        DetailMetric.Weight -> MetricGlyph.Weight
        DetailMetric.Vo2Max -> MetricGlyph.Vo2Max
        DetailMetric.FitnessAge -> MetricGlyph.FitnessAge
    }

/**
 * What the glyph shows, for TalkBack where an icon stands alone. Next to its label the icon is
 * decorative (`contentDescription = null`), so the label is not read twice.
 */
@get:StringRes
val MetricGlyph.contentDescriptionRes: Int
    get() = when (this) {
        MetricGlyph.Steps -> R.string.metric_icon_steps
        MetricGlyph.Distance -> R.string.metric_icon_distance
        MetricGlyph.Calories -> R.string.metric_icon_calories
        MetricGlyph.Intensity -> R.string.metric_icon_intensity
        MetricGlyph.BodyBattery -> R.string.metric_icon_body_battery
        MetricGlyph.Sleep -> R.string.metric_icon_sleep
        MetricGlyph.HeartRate -> R.string.metric_icon_heart_rate
        MetricGlyph.Hrv -> R.string.metric_icon_hrv
        MetricGlyph.Stress -> R.string.metric_icon_stress
        MetricGlyph.Spo2 -> R.string.metric_icon_spo2
        MetricGlyph.Weight -> R.string.metric_icon_weight
        MetricGlyph.Vo2Max -> R.string.metric_icon_vo2max
        MetricGlyph.FitnessAge -> R.string.metric_icon_fitness_age
        MetricGlyph.Duration -> R.string.metric_icon_duration
        MetricGlyph.Speed -> R.string.metric_icon_speed
        MetricGlyph.Elevation -> R.string.metric_icon_elevation
        MetricGlyph.Power -> R.string.metric_icon_power
        MetricGlyph.Training -> R.string.metric_icon_training
        MetricGlyph.Swim -> R.string.metric_icon_swim
        MetricGlyph.WaterTemp -> R.string.metric_icon_water_temp
        MetricGlyph.Waves -> R.string.metric_icon_waves
        MetricGlyph.SweatLoss -> R.string.metric_icon_sweat_loss
    }

/**
 * A metric glyph in an M3E icon slot, drawn for 18 to 24 dp (design.md 10.1). [duo] draws the surf detail at reduced alpha (rings and card
 * headers that already use colour); otherwise one colour. Decorative by default: pass
 * [contentDescription] only where no label sits next to it.
 *
 * @param tint the theme colour (e.g. `onSurfaceVariant`, a series colour); never a fixed colour.
 */
@Composable
fun MetricIcon(
    glyph: MetricGlyph,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    tint: Color = LocalContentColor.current,
    duo: Boolean = false,
    contentDescription: String? = null,
) {
    Icon(
        if (duo) glyph.duo else glyph.mono,
        contentDescription = contentDescription,
        tint = tint,
        modifier = modifier.size(size),
    )
}
