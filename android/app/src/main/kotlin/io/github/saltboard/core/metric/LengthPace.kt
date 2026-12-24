// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.metric

import io.github.saltboard.core.units.LengthUnit
import io.github.saltboard.core.units.UnitSystem

/** Garmin's rowing keys without version suffix: on the water (`rowing_v2`) and the machine. */
private val ROWING_KEYS = setOf("rowing", "indoor_rowing")

/** Whether [typeKey] is rowing, on the water (`rowing_v2`) or on a machine (`indoor_rowing`). */
fun isRowing(typeKey: String?): Boolean = normalizedTypeKey(typeKey.orEmpty()) in ROWING_KEYS

/** Whether [typeKey] is a swim in open water, which has no pool to give it a unit. */
fun isOpenWater(typeKey: String?): Boolean = "open_water" in typeKey.orEmpty().lowercase()

/**
 * The length a swim or rowing pace is given per: [count] of [unit]. A pool and rowing keep theirs
 * whatever the measurement system in the settings; a swim in open water follows it.
 */
enum class PaceLength(val count: Long, val unit: LengthUnit) {
    /** Swims in pools measured in meters, and in open water for a person who uses kilometers. */
    Swim100m(100, LengthUnit.Meters),

    /** Swims in pools measured in yards, and in open water for a person who uses miles. */
    Swim100yd(100, LengthUnit.Yards),

    /** The rowing split, which rowers and rowing machines (Concept2 PM5) read (#214). */
    Rowing500m(500, LengthUnit.Meters),
    ;

    /** The length in meters: 100, 91.44 or 500. */
    val meters: Double get() = count * unit.meters

    companion object {
        /** The length of the pace of a swim measured in [unit]. */
        fun swim(unit: LengthUnit): PaceLength = when (unit) {
            LengthUnit.Meters -> Swim100m
            LengthUnit.Yards -> Swim100yd
        }

        /**
         * The length for a type alone, without knowing the pool: [Swim100m] for swims, [Swim100yd]
         * in open water in imperial [units], [Rowing500m] for rowing. Null for other types, which
         * show a pace per km or mile, or a speed.
         */
        fun of(typeKey: String?, units: UnitSystem): PaceLength? = when {
            isOpenWater(typeKey) && units == UnitSystem.Imperial -> Swim100yd
            "swim" in normalizedTypeKey(typeKey.orEmpty()) -> Swim100m
            isRowing(typeKey) -> Rowing500m
            else -> null
        }
    }
}

/**
 * A pace as time per a fixed length: [seconds] per [length] (`3:31 /100 m` or `3:13 /100 yd` for
 * swims, the rowing split `2:05 /500 m`). The list rows, the activity detail, its laps and the
 * share image show it; screens format it with `Format.paceLengthSymbol` and read it to TalkBack
 * with `spokenPacePerLength`.
 */
data class LengthPace(val seconds: Double, val length: PaceLength) {
    companion object {
        /** The pace of [speed] (m/s) per [length]; null without a positive speed. */
        fun of(speed: Double?, length: PaceLength): LengthPace? =
            speed?.takeIf { it > 0.0 }?.let { LengthPace(length.meters / it, length) }
    }
}
