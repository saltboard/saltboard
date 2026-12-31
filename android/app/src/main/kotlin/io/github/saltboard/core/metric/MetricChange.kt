// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.metric

import androidx.compose.runtime.Immutable
import io.github.saltboard.core.stats.Change
import io.github.saltboard.core.stats.Polarity
import io.github.saltboard.core.stats.TrendMath
import kotlin.math.floor

/**
 * One metric over some days ([recent]) and [before], both rounded as they are shown, so the
 * [change] is what a reader gets from the two numbers. Sleep in seconds, intensity in minutes.
 */
@Immutable
data class ChangeRow(
    val metric: DetailMetric,
    val recent: Double,
    val before: Double,
    val change: Change,
) {
    /** The range of the detail that shows the days this row speaks of. */
    val range: DetailRange
        get() = if (metric.isFitnessEstimate) DetailRange.D90 else DetailRange.D30
}

/**
 * The one comparison of a metric with an earlier time: Trends, Me and the metric detail name the
 * same change "about the same" (docs/health.md section 2).
 */
object MetricChange {
    /**
     * [recent] against [before], both rounded as they are shown, by the threshold of [metric]
     * (exactly at it counts). Without a verdict. Null without one of them, and for a percentage of
     * nothing.
     */
    fun of(metric: DetailMetric, recent: Double?, before: Double?): ChangeRow? {
        if (recent == null || before == null) return null
        val threshold =
            if (metric == DetailMetric.Sleep) UsualBand.SLEEP_SECONDS else metric.threshold
        val change = if (metric.percentChange) {
            TrendMath.change(recent, before, threshold, Polarity.Neutral, percent = true)
        } else {
            // Decimals do not add up in binary: exactly at the threshold must count.
            TrendMath.change(tenths(recent - before), 0.0, threshold, Polarity.Neutral)
        }
        return change?.let { ChangeRow(metric, recent, before, it) }
    }

    /**
     * [value] as [metric] shows it: whole, sleep (seconds) in whole minutes, distance in tenths.
     */
    fun shown(metric: DetailMetric, value: Double): Double = when (metric) {
        DetailMetric.Sleep -> wholeMinutes(value)
        DetailMetric.Distance -> tenths(value)
        else -> whole(value)
    }

    fun whole(value: Double): Double = floor(value + 0.5)

    fun tenths(value: Double): Double = whole(value * 10) / 10

    /**
     * Seconds to the nearest minute: a sleep time, a stage or an average as `Format.duration` shows
     * it. First to whole seconds, so a time that was computed in hours rounds like its seconds.
     */
    fun wholeMinutes(seconds: Double): Double = whole(whole(seconds) / 60) * 60

    /** The full minutes of an activity's time, as `Format.activityDuration` shows it. */
    fun fullMinutes(seconds: Double): Double = floor(whole(seconds) / 60) * 60
}
