// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.metric

import androidx.compose.runtime.Immutable
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * A night in whole minutes, the same on every screen: the time [asleep] to the nearest minute
 * ([MetricChange.wholeMinutes]) and its stages, of which [deep], [light] and [rem] add up to it
 * ([wholeParts]). The time [awake] is not part of it.
 */
@Immutable
data class NightMinutes(
    val asleep: Int,
    val deep: Int,
    val light: Int,
    val rem: Int,
    val awake: Int,
) {
    companion object {
        /** The night of these seconds. */
        fun of(asleep: Int, deep: Int, light: Int, rem: Int, awake: Int): NightMinutes {
            val total = minutes(asleep)
            val (d, l, r) = wholeParts(listOf(deep, light, rem).map { it / 60.0 }, total)
            return NightMinutes(total, d, l, r, minutes(awake))
        }

        private fun minutes(seconds: Int): Int =
            (MetricChange.wholeMinutes(seconds.toDouble()) / 60).toInt()
    }
}

/**
 * [parts] rounded to whole numbers that add up to [total], so what a card shows can be summed: each
 * is rounded down, then the largest remainders get what is missing. Parts that do not make [total]
 * anyway are only rounded.
 */
internal fun wholeParts(parts: List<Double>, total: Int): List<Int> {
    if (abs(parts.sum() - total) >= 1) return parts.map { it.roundToInt() }
    val floors = parts.map { it.toInt() }
    val missing = (total - floors.sum()).coerceAtLeast(0)
    val raised = parts.indices.sortedByDescending { parts[it] - floors[it] }.take(missing).toSet()
    return floors.mapIndexed { i, floor -> if (i in raised) floor + 1 else floor }
}
