// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import androidx.annotation.StringRes
import io.github.saltboard.R
import io.github.saltboard.core.ui.art.MetricGlyph

/**
 * The metric icon of a stat tile, by its label (design.md 10.1): every `act_stat_*` label and the
 * sweat-loss tile have one, so the stats grid, the runs summary and the lap scope all show the same
 * glyphs. Null only for a
 * label that is not a stat (never shown with an icon).
 */
fun statGlyph(@StringRes label: Int): MetricGlyph? = when (label) {
    R.string.act_stat_duration,
    R.string.act_stat_session_time,
    R.string.act_stat_moving_time,
    R.string.act_stat_active_time,
    -> MetricGlyph.Duration

    R.string.act_stat_distance,
    R.string.act_stat_distance_approx,
    R.string.act_stat_longest_run,
    -> MetricGlyph.Distance

    R.string.act_stat_avg_pace,
    R.string.act_stat_avg_split,
    R.string.act_stat_avg_speed,
    R.string.act_stat_max_speed,
    -> MetricGlyph.Speed

    R.string.act_stat_avg_hr, R.string.act_stat_max_hr -> MetricGlyph.HeartRate

    R.string.act_stat_cadence,
    R.string.act_stat_stride,
    R.string.act_stat_steps,
    -> MetricGlyph.Steps

    R.string.act_stat_elevation_gain -> MetricGlyph.Elevation

    R.string.act_stat_power -> MetricGlyph.Power

    R.string.act_stat_training_effect -> MetricGlyph.Training

    R.string.act_stat_calories, R.string.act_stat_lap_calories -> MetricGlyph.Calories

    R.string.act_stat_intensity_minutes -> MetricGlyph.Intensity

    R.string.act_stat_swolf,
    R.string.act_stat_strokes,
    R.string.act_stat_stroke_rate,
    R.string.act_stat_stroke_distance,
    -> MetricGlyph.Swim

    R.string.act_stat_water_temp -> MetricGlyph.WaterTemp

    R.string.act_stat_total_runs -> MetricGlyph.Waves

    R.string.act_sweat_loss -> MetricGlyph.SweatLoss

    else -> null
}
