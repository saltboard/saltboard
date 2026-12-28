// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.session

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import io.github.saltboard.R
import io.github.saltboard.core.metric.PaceLength
import io.github.saltboard.core.metric.SessionNumbers
import io.github.saltboard.core.ui.Format
import io.github.saltboard.core.ui.spokenActivityDuration
import io.github.saltboard.core.ui.spokenPacePerLength
import io.github.saltboard.core.ui.spokenValue

/** [name] with the number of joined sessions, "Wakesurf, 2 parts"; the name alone for one. */
@Composable
fun sessionTitle(name: String, parts: Int): String = if (parts < 2) {
    name
} else {
    pluralStringResource(R.plurals.share_title_parts, parts, name, Format.integer(parts))
}

/** The unit after a number: the symbol, or a word for counts ("waves"). */
@Composable
fun metricUnit(metric: SessionMetric): String = when (metric.kind) {
    SessionMetricKind.Waves -> pluralStringResource(
        R.plurals.share_unit_waves,
        metric.count,
        metric.count,
    )

    else -> metric.unit
}

/** The label of a metric ("Max speed"). */
@get:StringRes
val SessionMetricKind.label: Int
    get() = when (this) {
        SessionMetricKind.Distance -> R.string.act_stat_distance
        SessionMetricKind.Duration -> R.string.act_stat_duration
        SessionMetricKind.AvgPace -> R.string.act_stat_avg_pace
        SessionMetricKind.AvgSpeed -> R.string.act_stat_avg_speed
        SessionMetricKind.AvgHr -> R.string.act_stat_avg_hr
        SessionMetricKind.MaxHr -> R.string.act_stat_max_hr
        SessionMetricKind.ElevGain -> R.string.act_stat_elevation_gain
        SessionMetricKind.Calories -> R.string.act_stat_calories
        SessionMetricKind.Pace100 -> R.string.act_stat_avg_pace
        SessionMetricKind.Pace500 -> R.string.act_stat_avg_split
        SessionMetricKind.Intervals -> R.string.act_intervals_title
        SessionMetricKind.Waves -> R.string.share_metric_waves
        SessionMetricKind.LongestWave -> R.string.share_metric_longest_wave
        SessionMetricKind.MaxSpeed -> R.string.act_stat_max_speed
        SessionMetricKind.RidingTime -> R.string.share_metric_riding_time
        SessionMetricKind.MovingTime -> R.string.act_stat_moving_time
    }

/**
 * [label] in a session with [waves] or without: with them the top speed is the best one on a wave
 * and says so, as the "Max speed" of the whole recording can be the boat's.
 */
@StringRes
fun SessionMetricKind.labelWith(waves: Boolean): Int =
    if (waves && this == SessionMetricKind.MaxSpeed) R.string.joined_fastest_wave else label

/**
 * [metric] for screen readers, units in words: "22.4 kilometers per hour", "44 minutes 5 seconds",
 * "9 waves". A time and a pace are read from the [numbers] behind the metric, as "44:05" would be
 * read as a time of day.
 */
@Composable
fun spokenMetric(metric: SessionMetric, numbers: SessionNumbers): String {
    val seconds = when (metric.kind) {
        SessionMetricKind.Duration -> numbers.durationSeconds
        SessionMetricKind.RidingTime -> numbers.activeSeconds
        SessionMetricKind.MovingTime -> numbers.movingSeconds
        else -> null
    }
    if (seconds != null) return spokenActivityDuration(seconds, withSeconds = true)
    val length = PaceLength.entries.firstOrNull { Format.paceLengthSymbol(it) == metric.unit }
    if (length != null) return spokenPacePerLength(metric.number, length)
    return spokenValue(metric.number, metricUnit(metric))
}
