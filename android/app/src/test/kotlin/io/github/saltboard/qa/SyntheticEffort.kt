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
 * whatever `resting_hr` is given.
 */
internal class SyntheticEffort(
    activity: SyntheticActivity?,
    date: LocalDate,
    private val rest: Int,
) {
    private val start = activity?.start ?: date.atTime(WALK_START)
    private val samples =
        ((activity?.durationSeconds ?: WALK_SECONDS) / 60 / SAMPLE_MINUTES).toInt()
    val peak: Int = maxOf(
        if (activity != null) ACTIVITY_MAX_HR else rest + WALK_RISE,
        rest + AWAKE_RISE + AWAKE_SPREAD,
    )

    fun isOver(now: LocalDateTime): Boolean =
        !now.isBefore(start.plusMinutes(samples * SAMPLE_MINUTES))

    /** The heart rate at [time], null outside the effort. */
    fun at(time: LocalDateTime): Int? {
        val i = Duration.between(start, time).toMinutes() / SAMPLE_MINUTES.toDouble()
        if (i < 0 || i >= samples) return null
        val share = sin(PI / 2 * i / (samples / 2)).pow(4)
        return (rest + (peak - rest) * (EFFORT_BASE + (1 - EFFORT_BASE) * share)).roundToInt()
    }

    private companion object {
        const val WALK_RISE = 65
        const val WALK_SECONDS = 1_800.0
        val WALK_START: LocalTime = LocalTime.of(12, 30)

        /** How far an effort lies over the resting heart rate at its ends. */
        const val EFFORT_BASE = 0.55
    }
}
