// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.metric

import io.github.saltboard.core.stats.TrendMath

/**
 * The rule of several short nights (docs/health.md section 4, R4), one for Today and Trends: it
 * looks at the last [NIGHTS] nights, never at a calendar week.
 */
object ShortNights {
    const val NIGHTS = 7

    /** From this many short nights on the rule speaks. */
    private const val MIN_SHORT = 3

    /**
     * Whether a night of [seconds] asleep is under seven hours, in the whole minutes it is shown in:
     * one of 6:59:40 reads "7h 00m" and is not short.
     */
    fun isShort(seconds: Double): Boolean =
        MetricChange.wholeMinutes(seconds) < TrendMath.SHORT_NIGHT_SECONDS

    /**
     * How many of the last nights ([seconds] asleep, the latest last, nights without data left
     * out) were under seven hours; null when they are too few to speak of.
     */
    fun ofLastNights(seconds: List<Int>): Int? = seconds.takeLast(NIGHTS)
        .count { it > 0 && isShort(it.toDouble()) }
        .takeIf { it >= MIN_SHORT }
}
