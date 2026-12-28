// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import io.github.saltboard.R
import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.metric.LengthPace
import io.github.saltboard.core.metric.PaceLength
import io.github.saltboard.core.metric.averageSpeedMps
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.model.ActivityListItem
import kotlin.math.roundToLong

/*
 * The one key value of an activity in a list (Activities, Today): which one its sport has, how it is
 * written and how TalkBack reads it.
 */

/** Seconds -> `m:ss`, rounding whole seconds first. */
private fun paceClock(seconds: Double): String = Format.minutesSeconds(seconds.roundToLong())

/**
 * The [LengthPace] of a swim or a rowing session ([PaceLength.of]); null for other types and
 * without a speed.
 */
internal fun lengthPace(
    typeKey: String,
    averageSpeed: Double?,
    units: UnitSystem = UnitSystem.Metric,
): LengthPace? = PaceLength.of(typeKey, units)?.let { LengthPace.of(averageSpeed, it) }

/**
 * The key value of an activity: [text] as drawn in one size, or its [number] and [unit] in two, the
 * name of the value, and what TalkBack reads instead ([spokenRowMetric]).
 */
internal sealed interface RowMetric {
    val number: String
    val unit: String
    val text: String get() = Bidi.isolate("$number $unit")

    /** "Avg pace", "Max speed": said where the row has the room for it. */
    @get:StringRes
    val label: Int

    /** `3:31 /100 m`, `2:05 /500 m`. */
    data class PerLength(val pace: LengthPace) : RowMetric {
        override val label: Int get() = R.string.act_stat_avg_pace
        override val number: String get() = paceClock(pace.seconds)
        override val unit: String get() = Format.paceLengthSymbol(pace.length)
    }

    /** `5:32 /km`, `21.4 km/h`. */
    data class Value(val measure: Measure, @StringRes override val label: Int) : RowMetric {
        override val number: String get() = measure.number
        override val unit: String get() = measure.unit.symbol
    }

    /** `154 bpm`. */
    data class HeartRate(val bpm: Double) : RowMetric {
        override val label: Int get() = R.string.act_stat_avg_hr
        override val number: String get() = Format.integer(bpm)
        override val unit: String get() = Format.bpmSymbol()
    }
}

/** The key value of [item] in the list, in [units]. */
internal fun rowMetric(item: ActivityListItem, units: UnitSystem = UnitSystem.Metric): RowMetric? =
    rowMetric(item.typeKey, item.averageSpeedMps, item.maxSpeed, item.averageHR, units)

/**
 * The key value by type, in [units]: a [LengthPace] for swims (`/100 m`, `/100 yd`) and rowing (`/500 m`), pace
 * for runs and walks, max speed for water sports ([ActivityGroup.WaterSports]) and average speed for
 * rides, otherwise average HR (indoor cardio machines, and a swim or rowing session without a
 * speed). Speeds in m/s. Null when not available.
 */
internal fun rowMetric(
    typeKey: String,
    averageSpeed: Double?,
    maxSpeed: Double?,
    averageHr: Double?,
    units: UnitSystem,
): RowMetric? {
    val key = typeKey.lowercase()
    val value = when {
        PaceLength.of(key, units) != null -> null

        ActivityGroup.fromTypeKey(key) == ActivityGroup.WaterSports ->
            maxSpeed.speed(units)?.let { RowMetric.Value(it, R.string.act_stat_max_speed) }

        RIDE_KEYS.any { it in key } ->
            averageSpeed.speed(units)?.let { RowMetric.Value(it, R.string.act_stat_avg_speed) }

        FOOT_KEYS.any { it in key } ->
            averageSpeed?.let { Format.paceMeasure(it, units) }
                ?.let { RowMetric.Value(it, R.string.act_stat_avg_pace) }

        else -> null
    }
    return lengthPace(typeKey, averageSpeed, units)?.let(RowMetric::PerLength)
        ?: value
        ?: averageHr?.takeIf { it > 0.0 }?.let(RowMetric::HeartRate)
}

/** [metric] in words: "3:31 per 100 meters", "21.4 kilometers per hour", "154 beats per minute". */
@Composable
internal fun spokenRowMetric(metric: RowMetric): String = when (metric) {
    is RowMetric.PerLength ->
        spokenPacePerLength(paceClock(metric.pace.seconds), metric.pace.length)

    is RowMetric.Value -> spokenMeasure(metric.measure)

    is RowMetric.HeartRate -> spokenBpm(metric.bpm)
}

/** Parts of Garmin's type keys whose rows show a speed, and those that show a pace. */
private val RIDE_KEYS = listOf("cycl", "bik", "ride")
private val FOOT_KEYS = listOf("run", "walk", "hik")

/** A speed (m/s) in [units]; null for a missing or non-positive one. */
private fun Double?.speed(units: UnitSystem): Measure? =
    this?.takeIf { it > 0.0 }?.let { Format.speedMeasure(it, units) }
