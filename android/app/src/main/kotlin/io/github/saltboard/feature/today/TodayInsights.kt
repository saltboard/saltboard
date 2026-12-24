// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.stats.TrendMath
import java.time.LocalDateTime
import java.time.Month

/*
 * Local insight rules of health.md section 4, evaluated for ONE day (the day shown on Today).
 * Pure functions: no Android, no I/O. Unit-tested in TodayInsightsTest.
 *
 * A rule has no card of its own: it is one line in the card it concerns ([DayInsights]). Applied
 * here: R1, R2, R3, R4, R7, R8, R10. Not here: R5 and R6 (the intensity tile shows the minutes, the
 * goal and "Goal met" itself), R9 (activity footnote, belongs to activity detail) and R11 (VO2max
 * over 90 days, a Trends rule). The 3-day cooldown per rule is not applied: Today can show any past
 * day, so the rules are evaluated statelessly for the day on screen.
 */

enum class InsightRule { R1, R2, R3, R4, R7, R8, R10 }

/** [shortNights] is only set for R4 ("3 under 7 hours"). */
data class Insight(val rule: InsightRule, val shortNights: Int = 0)

/** At most one line per card; null = the rules of that card say nothing. */
data class DayInsights(
    /** In the sleep card: a short last night (R3), else several short ones (R4). */
    val sleep: Insight? = null,
    /** Under the resting HR, HRV and stress tiles, which it sums up (R1, R2, R10, R7). */
    val vitals: Insight? = null,
    /** In the card of the day's activity: heat (R8). */
    val activity: Insight? = null,
)

/** A logged activity, reduced to what the heat rule (R8) needs. */
data class InsightActivity(val group: ActivityGroup, val startLocal: LocalDateTime?)

/**
 * Inputs for one day. Lists of "recent" values are ordered oldest first and END with the day itself;
 * null = no data that day (missing is not zero).
 */
data class InsightInput(
    /** Resting HR of the last 3 days (oldest first, the day itself last). */
    val restingHrRecent: List<Int?>,
    /** 28-day resting HR baseline (excluding the day), null when not valid. */
    val restingHrBaseline: Double?,
    val hrvStatus: String?,
    val hrvLastNight: Int?,
    val hrvBalancedLow: Int?,
    /** Sleep of the night that ended on the day, seconds. */
    val sleepSecondsLastNight: Int?,
    /** Sleep of the last 7 nights ending on the day, seconds (nights without data omitted). */
    val sleepSecondsLast7: List<Int>,
    /** Average stress of the last 3 days (oldest first, the day itself last). */
    val stressRecent: List<Int?>,
    val stressBaseline: Double?,
    val activities: List<InsightActivity>,
)

object TodayInsights {
    /** R3: a night under this many hours is short. */
    const val SHORT_SLEEP_HOURS = 6

    /** R4: from this many short nights of the last [NIGHTS] on. */
    private const val SHORT_NIGHTS = 3

    /** R4: how many nights it looks at. */
    const val NIGHTS = 7

    private val LOW_HRV_STATUSES = setOf("UNBALANCED", "LOW", "POOR")
    private val HEAT_MONTHS =
        setOf(Month.MAY, Month.JUNE, Month.JULY, Month.AUGUST, Month.SEPTEMBER)
    private val HEAT_GROUPS = setOf(ActivityGroup.Run, ActivityGroup.Walk, ActivityGroup.Bike)

    /** The most important rule that fires for each card. */
    fun evaluate(input: InsightInput): DayInsights {
        val firing = allFiring(input)
        fun first(vararg rules: InsightRule): Insight? =
            rules.firstNotNullOfOrNull { rule -> firing.firstOrNull { it.rule == rule } }
        return DayInsights(
            sleep = first(InsightRule.R3, InsightRule.R4),
            vitals = first(InsightRule.R1, InsightRule.R2, InsightRule.R10, InsightRule.R7),
            activity = first(InsightRule.R8),
        )
    }

    fun allFiring(input: InsightInput): List<Insight> = buildList {
        val rhrToday = input.restingHrRecent.lastOrNull()
        val rhrBase = input.restingHrBaseline
        val hrvLow = input.hrvStatus?.uppercase() in LOW_HRV_STATUSES ||
            (
                input.hrvLastNight != null && input.hrvBalancedLow != null &&
                    input.hrvLastNight < input.hrvBalancedLow
                )
        val rhrUpToday = rhrToday != null && rhrBase != null && rhrToday >= rhrBase + 5

        // R1: RHR up and HRV low.
        if (rhrUpToday && hrvLow) add(Insight(InsightRule.R1))

        // R2: RHR up 3 days in a row, HRV not low.
        if (!hrvLow && rhrBase != null &&
            lastNAll(input.restingHrRecent, 3) { it >= rhrBase + 5 }
        ) {
            add(Insight(InsightRule.R2))
        }

        // R3: under 6 h last night.
        val sleep = input.sleepSecondsLastNight
        if (sleep != null && sleep > 0 &&
            sleep < SHORT_SLEEP_HOURS * 3600
        ) {
            add(Insight(InsightRule.R3))
        }

        // R4: 3+ of the last 7 nights under 7 h.
        val shortNights = input.sleepSecondsLast7.takeLast(NIGHTS)
            .count { it in 1 until TrendMath.SHORT_NIGHT_SECONDS }
        if (shortNights >= SHORT_NIGHTS) add(Insight(InsightRule.R4, shortNights))

        // R7: HRV balanced and RHR at or below usual for 3+ days.
        if (input.hrvStatus?.uppercase() == "BALANCED" && rhrBase != null &&
            lastNAll(input.restingHrRecent, 3) { it <= rhrBase }
        ) {
            add(Insight(InsightRule.R7))
        }

        // R8: run / walk / ride in the hot season between 10:00 and 17:00 (water sports excluded).
        val hot = input.activities.any { a ->
            val start = a.startLocal
            a.group in HEAT_GROUPS && start != null && start.month in HEAT_MONTHS &&
                start.hour in 10 until 17
        }
        if (hot) add(Insight(InsightRule.R8))

        // R10: stress average at least 10 above usual for 3 days.
        val stressBase = input.stressBaseline
        if (stressBase != null && lastNAll(input.stressRecent, 3) { it >= stressBase + 10 }) {
            add(Insight(InsightRule.R10))
        }
    }

    /** True when the last [n] values all exist and satisfy [predicate]. */
    private fun lastNAll(values: List<Int?>, n: Int, predicate: (Int) -> Boolean): Boolean {
        if (values.size < n) return false
        return values.takeLast(n).all { it != null && predicate(it) }
    }
}

/** Personal baselines (health.md section 1). */
object Baselines {
    const val WINDOW_DAYS = 28
    const val MIN_VALID_DAYS = 14

    /** Mean of the valid values, or null when fewer than [MIN_VALID_DAYS] of them exist. */
    fun mean(values: List<Double?>): Double? {
        val valid = values.filterNotNull()
        return if (valid.size >= MIN_VALID_DAYS) valid.average() else null
    }
}

/** Direction of a change compared with the usual value. */
enum class TrendDirection { Up, Down, Same }

/** How far a value is from the usual, and in which direction; never whether that is good or bad. */
data class Trend(val direction: TrendDirection, val delta: Double)

object Trends {
    /** Compares [value] with [baseline]. Within [threshold] the trend is [TrendDirection.Same]. */
    fun compare(value: Double?, baseline: Double?, threshold: Double): Trend? {
        if (value == null || baseline == null) return null
        val delta = value - baseline
        val direction = when {
            delta >= threshold -> TrendDirection.Up
            delta <= -threshold -> TrendDirection.Down
            else -> TrendDirection.Same
        }
        return Trend(direction, delta)
    }
}
