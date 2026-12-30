// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/** The minutes between two heart rate samples of a [SyntheticAccount]. */
internal const val SAMPLE_MINUTES = 2L

/** How far the heart rate of a waking hour lies over the resting one: at least, and the spread. */
internal const val AWAKE_RISE = 20
internal const val AWAKE_SPREAD = 25

/**
 * What raises the heart rate most on a day: its activity, else a brisk walk at noon. It climbs
 * from the resting heart rate ([rest]) to [peak] in the middle, above every other awake sample
 * whatever `resting_hr` is given, and its average is about that of the activity.
 */
internal class SyntheticEffort(
    activity: SyntheticActivity?,
    date: LocalDate,
    private val rest: Int,
) {
    private val start = activity?.start ?: date.atTime(WALK_START)
    private val samples =
        // At least one in the middle, also in an activity of seconds.
        ((activity?.durationSeconds ?: WALK_SECONDS) / 60 / SAMPLE_MINUTES).toInt()
            .coerceAtLeast(2)
    val peak: Int = maxOf(activity?.maxHr ?: (rest + WALK_RISE), rest + AWAKE_RISE + AWAKE_SPREAD)

    /** How far the effort lies over the resting heart rate at its ends, as a share of [peak]. */
    private val base: Double = activity?.let {
        val average = (it.averageHr - rest).toDouble() / (peak - rest)
        ((average - CURVE_MEAN) / (1 - CURVE_MEAN)).coerceIn(LOWEST_BASE, HIGHEST_BASE)
    } ?: WALK_BASE

    fun isOver(now: LocalDateTime): Boolean =
        !now.isBefore(start.plusMinutes(samples * SAMPLE_MINUTES))

    /** The heart rate at [time], null outside the effort. */
    fun at(time: LocalDateTime): Int? {
        val i = Duration.between(start, time).toMinutes() / SAMPLE_MINUTES.toDouble()
        if (i < 0 || i >= samples) return null
        val share = sin(PI / 2 * i / (samples / 2)).pow(4)
        return (rest + (peak - rest) * (base + (1 - base) * share)).roundToInt()
    }

    private companion object {
        const val WALK_RISE = 65
        const val WALK_SECONDS = 1_800.0
        val WALK_START: LocalTime = LocalTime.of(12, 30)

        const val WALK_BASE = 0.55
        const val LOWEST_BASE = 0.3
        const val HIGHEST_BASE = 0.9

        /** The mean of the fourth power of a sine. */
        const val CURVE_MEAN = 0.375
    }
}
