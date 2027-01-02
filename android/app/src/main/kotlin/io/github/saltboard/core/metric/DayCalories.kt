// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.metric

import androidx.compose.runtime.Immutable
import kotlin.math.roundToInt

/**
 * Calories of a day (docs/ux-home.md section 5.4), the same whole numbers on every screen. [active]
 * and [resting] are both known or both null, and add up to [total] exactly.
 */
@Immutable
data class DayCalories(val total: Int, val active: Int?, val resting: Int?) {
    /** Both parts are known. */
    val hasParts: Boolean get() = active != null && resting != null

    companion object {
        /**
         * From an answer with all three values: the total is [active] + [resting] when both exist,
         * else [total].
         */
        fun of(active: Double?, resting: Double?, total: Double?): DayCalories? = split(
            total = if (active != null && resting != null) active + resting else total,
            active = active?.takeIf { resting != null && resting > 0.0 },
        )

        /** From an answer without the resting part: it is what [active] leaves of [total]. */
        fun of(active: Double?, total: Double?): DayCalories? = split(total, active)

        /**
         * Resting = round([total]) − round([active]), so the parts add up to the shown total. No
         * parts when the active one is unknown or negative, or leaves nothing for the resting one.
         * Null without a total.
         */
        private fun split(total: Double?, active: Double?): DayCalories? {
            val shown = total?.roundToInt()?.takeIf { it > 0 } ?: return null
            val part = active?.roundToInt()?.takeIf { it in 0 until shown }
            return DayCalories(shown, part, part?.let { shown - it })
        }
    }
}

/** Which calories the metric detail shows. */
enum class CaloriesView {
    /** The day's total, in its active and its resting part. */
    All,

    /** The active part alone. */
    Active,
    ;

    companion object {
        fun fromName(name: String?): CaloriesView = entries.firstOrNull { it.name == name } ?: All
    }
}
