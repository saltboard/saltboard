// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.metric

/** Garmin's rowing keys without version suffix: on the water (`rowing_v2`) and the machine. */
private val ROWING_KEYS = setOf("rowing", "indoor_rowing")

/** Meters of a rowing split, the pace rowers and rowing machines (Concept2 PM5) read (#214). */
const val ROWING_SPLIT_METERS: Long = 500L

/** Meters of a swim pace: the pool sets the unit, so meters in both unit systems. */
const val SWIM_PACE_METERS: Long = 100L

/** Whether [typeKey] is rowing, on the water (`rowing_v2`) or on a machine (`indoor_rowing`). */
fun isRowing(typeKey: String?): Boolean = normalizedTypeKey(typeKey.orEmpty()) in ROWING_KEYS

/**
 * The meters a pace of [typeKey] is shown per, in both unit systems: [SWIM_PACE_METERS] for swims,
 * [ROWING_SPLIT_METERS] for rowing (the split). Null for other types, which show a pace per km or
 * mile, or a speed.
 */
fun paceMeters(typeKey: String?): Long? = when {
    "swim" in normalizedTypeKey(typeKey.orEmpty()) -> SWIM_PACE_METERS
    isRowing(typeKey) -> ROWING_SPLIT_METERS
    else -> null
}

/**
 * A pace as time per a fixed distance in meters: [seconds] per [meters] (`3:31 /100 m` for swims,
 * the rowing split `2:05 /500 m`). The list rows, the activity detail, its laps and the share
 * image show it; screens format it with `Format.perMetersSymbol` and read it to TalkBack with
 * `spokenPacePerMeters`.
 */
data class MetersPace(val seconds: Double, val meters: Long) {
    companion object {
        /** The pace of [speed] (m/s) per [meters]; null without a positive speed. */
        fun of(speed: Double?, meters: Long): MetersPace? =
            speed?.takeIf { it > 0.0 }?.let { MetersPace(meters / it, meters) }
    }
}
