// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.stats.TrendMath
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.Month

/*
 * Local insight rules of health.md section 4, evaluated for ONE day (the day shown on Today).
 * Pure functions: no Android, no I/O. Unit-tested in TodayInsightsTest.
 *
 * Applied here: R1, R2, R3, R4, R5, R6, R7, R8, R10.
 * Not applied on Today: R9 (activity footnote, belongs to activity detail) and R11 (VO2max over
 * 90 days, a Trends rule). The 3-day cooldown per rule is not applied: Today can show any past day,
 * so the rules are evaluated statelessly for the day on screen.
 */

enum class InsightSeverity { Attention, Info, Positive }

enum class InsightRule { R1, R2, R3, R4, R5, R6, R7, R8, R10 }

/** [minutesToGo] is only set for R6 ("{n} intensity minutes to go"). */
data class Insight(
    val rule: InsightRule,
    val severity: InsightSeverity,
    val minutesToGo: Int? = null,
)

/** A logged activity, reduced to what the heat rule (R8) needs. */
data class InsightActivity(val group: ActivityGroup, val startLocal: LocalDateTime?)

/**
 * Inputs for one day. Lists of "recent" values are ordered oldest first and END with the day itself;
 * null = no data that day (missing is not zero).
 */
data class InsightInput(
    val date: LocalDate,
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
    /** Intensity minutes of the ISO week (Monday .. the day), null when unknown. */
    val weekIntensityMinutes: Int?,
    /** Average stress of the last 3 days (oldest first, the day itself last). */
    val stressRecent: List<Int?>,
    val stressBaseline: Double?,
    val activities: List<InsightActivity>,
)

object TodayInsights {
    const val MAX_SHOWN = 2

    /** R3: a night under this many hours is short. */
    const val SHORT_SLEEP_HOURS = 6

    /** Upper bound used for "150 is still reachable" (R6): a realistic daily maximum. */
    private const val REACHABLE_MINUTES_PER_DAY = 90

    private val LOW_HRV_STATUSES = setOf("UNBALANCED", "LOW", "POOR")
    private val HEAT_MONTHS =
        setOf(Month.MAY, Month.JUNE, Month.JULY, Month.AUGUST, Month.SEPTEMBER)
    private val HEAT_GROUPS = setOf(ActivityGroup.Run, ActivityGroup.Walk, ActivityGroup.Bike)

    /** All rules that fire, highest severity first, at most [MAX_SHOWN]. */
    fun evaluate(input: InsightInput): List<Insight> = allFiring(input)
        .sortedBy { severityRank(it.severity) }
        .take(MAX_SHOWN)

    /** Attention first, then positive news, then general info. */
    private fun severityRank(s: InsightSeverity): Int = when (s) {
        InsightSeverity.Attention -> 0
        InsightSeverity.Positive -> 1
        InsightSeverity.Info -> 2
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
        if (rhrUpToday && hrvLow) add(Insight(InsightRule.R1, InsightSeverity.Attention))

        // R2: RHR up 3 days in a row, HRV not low.
        if (!hrvLow && rhrBase != null &&
            lastNAll(input.restingHrRecent, 3) { it >= rhrBase + 5 }
        ) {
            add(Insight(InsightRule.R2, InsightSeverity.Info))
        }

        // R3: under 6 h last night.
        val sleep = input.sleepSecondsLastNight
        if (sleep != null && sleep > 0 &&
            sleep < SHORT_SLEEP_HOURS * 3600
        ) {
            add(Insight(InsightRule.R3, InsightSeverity.Attention))
        }

        // R4: 3+ of the last 7 nights under 7 h.
        val shortNights = input.sleepSecondsLast7.takeLast(7)
            .count { it in 1 until TrendMath.SHORT_NIGHT_SECONDS }
        if (shortNights >= 3) {
            add(Insight(InsightRule.R4, InsightSeverity.Info))
        }

        // R5 / R6: weekly intensity minutes.
        val week = input.weekIntensityMinutes
        if (week != null) {
            if (week >= TrendMath.WHO_WEEKLY_INTENSITY_MINUTES) {
                add(Insight(InsightRule.R5, InsightSeverity.Positive))
            } else {
                val dow = input.date.dayOfWeek
                val daysLeft = DayOfWeek.SUNDAY.value - dow.value + 1 // including the day itself
                val toGo = TrendMath.WHO_WEEKLY_INTENSITY_MINUTES - week
                if (dow.value >= DayOfWeek.THURSDAY.value && week < 75 &&
                    toGo <= daysLeft * REACHABLE_MINUTES_PER_DAY
                ) {
                    add(Insight(InsightRule.R6, InsightSeverity.Info, minutesToGo = toGo))
                }
            }
        }

        // R7: HRV balanced and RHR at or below usual for 3+ days.
        if (input.hrvStatus?.uppercase() == "BALANCED" && rhrBase != null &&
            lastNAll(input.restingHrRecent, 3) { it <= rhrBase }
        ) {
            add(Insight(InsightRule.R7, InsightSeverity.Positive))
        }

        // R8: run / walk / ride in the hot season between 10:00 and 17:00 (water sports excluded).
        val hot = input.activities.any { a ->
            val start = a.startLocal
            a.group in HEAT_GROUPS && start != null && start.month in HEAT_MONTHS &&
                start.hour in 10 until 17
        }
        if (hot) add(Insight(InsightRule.R8, InsightSeverity.Info))

        // R10: stress average at least 10 above usual for 3 days.
        val stressBase = input.stressBaseline
        if (stressBase != null && lastNAll(input.stressRecent, 3) { it >= stressBase + 10 }) {
            add(Insight(InsightRule.R10, InsightSeverity.Info))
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

/** Whether the change is favorable for the metric; null = neutral metric (arrow and number only). */
data class Trend(val direction: TrendDirection, val delta: Double, val favorable: Boolean?)

object Trends {
    /**
     * Compares [value] with [baseline]. Within [threshold] the trend is [TrendDirection.Same].
     * [higherIsBetter] null = neutral metric.
     */
    fun compare(
        value: Double?,
        baseline: Double?,
        threshold: Double,
        higherIsBetter: Boolean?,
    ): Trend? {
        if (value == null || baseline == null) return null
        val delta = value - baseline
        val direction = when {
            delta >= threshold -> TrendDirection.Up
            delta <= -threshold -> TrendDirection.Down
            else -> TrendDirection.Same
        }
        val favorable = when {
            direction == TrendDirection.Same || higherIsBetter == null -> null
            else -> (direction == TrendDirection.Up) == higherIsBetter
        }
        return Trend(direction, delta, favorable)
    }

    /** Relative comparison (e.g. steps, ±10%): [Trend.delta] is the change in percent. */
    fun comparePercent(
        value: Double?,
        baseline: Double?,
        thresholdPercent: Double,
        higherIsBetter: Boolean?,
    ): Trend? {
        if (value == null || baseline == null || baseline <= 0.0) return null
        val percent = (value - baseline) / baseline * 100.0
        return compare(percent, 0.0, thresholdPercent, higherIsBetter)
    }
}
