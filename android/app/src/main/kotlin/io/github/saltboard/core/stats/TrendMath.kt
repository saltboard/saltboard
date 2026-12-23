// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.stats

import java.time.LocalDate
import kotlin.math.abs

/*
 * Shared statistics of the app (health.md): means that skip missing values, the 28-day baseline
 * rule (at least 14 valid days) and the change of a value against a reference with a threshold and
 * polarity. Pure Kotlin, used by Week/Month and the metric detail screen.
 */

/** Which way of a metric is favorable (health.md "Δ-color"). */
enum class Polarity { HigherIsBetter, LowerIsBetter, Neutral }

enum class Direction { Up, Down, Same }

/** Semantic tone of a change: drives the color, always shown together with an arrow and a word. */
enum class Tone { Good, Attention, Neutral }

/**
 * A change of a metric against a reference (previous period or baseline).
 * [delta] is absolute (in the metric's unit) unless [isPercent], then it is a percentage.
 */
data class Change(
    val delta: Double,
    val direction: Direction,
    val tone: Tone,
    val isPercent: Boolean = false,
)

object TrendMath {
    const val BASELINE_DAYS = 28
    const val BASELINE_MIN_VALID_DAYS = 14
    const val SHORT_NIGHT_SECONDS = 7 * 3600
    const val LONG_NIGHT_SECONDS = 9 * 3600
    const val WHO_WEEKLY_INTENSITY_MINUTES = 150

    /** Days in Garmin's HRV average, the dashed line next to the nightly values. */
    const val HRV_AVERAGE_DAYS = 7
    const val DEFAULT_STEP_GOAL = 10_000.0

    /** Mean of the non-null values, null when there are none. */
    fun mean(values: List<Double?>): Double? {
        val valid = values.filterNotNull()
        return if (valid.isEmpty()) null else valid.average()
    }

    /** Median of [values] (the mean of the middle two for an even count), null when empty. */
    fun median(values: List<Double>): Double? {
        if (values.isEmpty()) return null
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2
    }

    /** Sum of the non-null values, null when there are none (no data is not 0). */
    fun sum(values: List<Double?>): Double? {
        val valid = values.filterNotNull()
        return if (valid.isEmpty()) null else valid.sum()
    }

    /** Baseline mean: null unless at least [minValidDays] values are present. */
    fun baseline(values: List<Double?>, minValidDays: Int = BASELINE_MIN_VALID_DAYS): Double? {
        val valid = values.filterNotNull()
        return if (valid.size < minValidDays) null else valid.average()
    }

    /**
     * Change of [current] against [reference]. Within [threshold] it is "about the same" and uncolored.
     * With [percent] the delta and the threshold are percentages of [reference].
     */
    fun change(
        current: Double?,
        reference: Double?,
        threshold: Double,
        polarity: Polarity,
        percent: Boolean = false,
    ): Change? {
        if (current == null || reference == null) return null
        val delta = if (percent) {
            if (reference == 0.0) return null
            (current - reference) / reference * 100.0
        } else {
            current - reference
        }
        val direction = when {
            abs(delta) < threshold -> Direction.Same
            delta > 0 -> Direction.Up
            else -> Direction.Down
        }
        val tone = when {
            direction == Direction.Same || polarity == Polarity.Neutral -> Tone.Neutral
            (direction == Direction.Up) == (polarity == Polarity.HigherIsBetter) -> Tone.Good
            else -> Tone.Attention
        }
        return Change(delta, direction, tone, percent)
    }

    /** One value per day of [days], null where the map has none. */
    fun <T> perDay(
        days: List<LocalDate>,
        byDate: Map<LocalDate, T>,
        value: (T) -> Double?,
    ): List<Double?> = days.map { day -> byDate[day]?.let(value) }

    /**
     * Heat-grid level 0..4 of a day by steps vs goal (design.md: 5 alpha steps), null without data.
     * < 25 %, < 50 %, < 75 %, < 100 %, goal reached.
     */
    fun heatLevel(steps: Double?, goal: Double): Int? {
        if (steps == null || goal <= 0.0) return null
        val ratio = steps / goal
        return when {
            ratio < 0.25 -> 0
            ratio < 0.5 -> 1
            ratio < 0.75 -> 2
            ratio < 1.0 -> 3
            else -> 4
        }
    }

    fun parseDate(text: String?): LocalDate? = text?.take(10)?.let {
        runCatching { LocalDate.parse(it) }.getOrNull()
    }
}
