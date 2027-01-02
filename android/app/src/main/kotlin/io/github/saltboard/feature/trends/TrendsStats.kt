// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import io.github.saltboard.core.metric.ChangeRow
import io.github.saltboard.core.metric.SportTotal
import io.github.saltboard.core.stats.Direction
import io.github.saltboard.core.stats.comparableDays
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.ui.components.WeightModel
import io.github.saltboard.data.error.GarminException
import java.time.LocalDate

// ---------------------------------------------------------------- result model

/**
 * The number that stands for a period: the average of its [days] completed days, as an unfinished
 * day would pull it down (docs/health.md section 2). Before any completed day has a value it is
 * today's own number, [soFar], and is named as that.
 */
data class Headline(val value: Double, val days: Int, val soFar: Boolean)

/**
 * @property total every step up to now; [todayInTotal] when it holds an unfinished day.
 * @property goals Garmin's step goal of each day, which can change from day to day: the day's own,
 *   else the latest earlier one, also for days to come; null where none is known.
 * @property daysAtGoal of [goalDays]: the completed days with steps and a goal, and today only once
 *   it has reached its goal ([todayAtGoal]): nothing can take it back, and until then it is not
 *   missed.
 * @property change the completed days against the same days of the period before, and the days it
 *   counts ([changeDays]).
 * @property zeroDays Garmin has a record with exactly 0 steps: not a worn day, so it is left out of
 *   [perDay] and the average, but the chart marks it apart from a day without a record.
 */
data class StepsStats(
    val perDay: List<Double?>,
    val headline: Headline?,
    val total: Double?,
    val todayInTotal: Boolean,
    val goals: List<Double?>,
    val daysAtGoal: Int,
    val goalDays: Int,
    val todayAtGoal: Boolean,
    val change: ChangeRow?,
    val changeDays: ComparedDays? = null,
    /** The comparison period is still loading: the change line keeps its place. */
    val changePending: Boolean = false,
    val zeroDays: List<Boolean> = emptyList(),
) {
    val hasData: Boolean get() = total != null

    /** The goal of every day of the period that has one; null when it changes, or without any. */
    val sharedGoal: Double? = goals.filterNotNull().distinct().singleOrNull()

    val hasGoal: Boolean get() = goals.any { it != null }

    /**
     * How much of its goal the day at [index] reached, 1 = all of it; null without steps or goal.
     */
    fun shareOfGoal(index: Int): Double? {
        val steps = perDay[index]
        val goal = goals[index]
        return if (steps == null || goal == null) null else steps / goal
    }
}

/** Distance or active calories: the [total] up to now and the [headline] a day. */
data class SumStats(val perDay: List<Double?>, val total: Double?, val headline: Headline?)

/**
 * Intensity minutes: a week shows its [total] of [weeklyGoal]. A month shows [perWeek], its
 * completed days as an average week, from its first seven on; before that its total so far.
 *
 * @property vigorous the vigorous minutes of a week as they passed, over the days of [total]; null
 *   when one of these days does not say how many it had, and in a month.
 */
data class IntensityStats(
    val perDay: List<Double?>,
    val total: Double?,
    val perWeek: Headline?,
    val weeklyGoal: Int,
    val vigorous: Int?,
)

/**
 * A daily measurement: its [headline], the person's [usual] (the 28 days before the period) and
 * where the headline lies against it; null without a valid usual or a completed day.
 */
data class MeanSeries(
    val perDay: List<Double?>,
    val headline: Headline?,
    val usual: Double?,
    val againstUsual: Direction?,
    /** The 28-day baseline is still loading: the words about it keep their place. */
    val usualPending: Boolean = false,
)

data class SleepStats(
    val durationPerNight: List<Double?>,
    val meanDurationSeconds: Double?,
    val meanScore: Double?,
    val shortNights: Int,
    val nights: Int,
) {
    val hasData: Boolean get() = nights > 0
}

/**
 * @property weeklyAverage Garmin's 7-day average of the last night with data; [status] is its word
 *   for that average, not for a night.
 * @property balanced Garmin's balanced range of the last night with one.
 */
data class HrvStats(
    val perNight: List<Double?>,
    val mean: Double?,
    val weeklyAverage: Int?,
    val status: String?,
    val balanced: ClosedFloatingPointRange<Double>?,
) {
    val hasData: Boolean get() = mean != null
}

/** Body Battery: the daily highs, which are compared with the usual one, and the mean low. */
data class BodyBatteryStats(val high: MeanSeries, val low: Headline?) {
    val hasData: Boolean get() = high.headline != null && low != null
}

/** The recorded activities of a period; joined sessions count one by one, as Garmin has them. */
data class ActivityStats(
    val count: Int,
    val totalSeconds: Double,
    val byType: List<SportTotal>,
    /** Seconds of activity per day of the period; null = none that day. */
    val secondsPerDay: List<Double?>,
    val activeDays: Set<LocalDate>,
)

/**
 * The shown period's own parts that failed without a cached value ([TrendsParts.failed]): the
 * cards that read them show their own failure, never zeros or "no readings" (#144), and the
 * "partial data" note. [error] is the first one's (the hint card of an empty period names it).
 */
data class FailedParts(val inputs: List<TrendsInput>, val error: GarminException? = null) {
    val any: Boolean get() = inputs.isNotEmpty()

    /** True when one of [inputs] failed: the value built from it is unknown, not empty. */
    fun any(vararg of: TrendsInput): Boolean = of.any { it in inputs }
}

data class TrendsSummary(
    val period: TrendsPeriod,
    val range: DateRange,
    val days: List<LocalDate>,
    val today: LocalDate,
    /** The period has ended (today is after it). */
    val isComplete: Boolean,
    val steps: StepsStats,
    val distance: SumStats,
    val activeKcal: SumStats,
    val intensity: IntensityStats,
    val restingHr: MeanSeries,
    val stress: MeanSeries,
    val sleep: SleepStats,
    val hrv: HrvStats,
    val bodyBattery: BodyBatteryStats,
    val activities: ActivityStats,
    /** The latest weigh-in of the period itself; null = no row. */
    val weight: WeightModel?,
    val failed: FailedParts,
    /**
     * What changed against the period before; null without a completed day or without a period
     * before to compare with, and while [changesPending].
     */
    val changes: PeriodChanges? = null,
    /** A part [changes] reads is still loading. */
    val changesPending: Boolean = false,
    /**
     * Any of the 28 days before the period has watch data ([DailySummaryV2.hasWellnessData]); null
     * when the baseline did not load. False on an empty current period (with no activity ever)
     * means a new user: the Welcome card.
     */
    val baselineHasData: Boolean? = null,
    /**
     * The inputs still loading ([TrendsParts.pending]): a card whose own parts are among them
     * shows its skeleton (android/docs/architecture.md section 3 "Per-card loading").
     */
    val pending: Set<TrendsInput> = emptySet(),
    /**
     * The parts that decide whether the period is empty have settled (its own parts and the
     * baseline), so the hint card ([PeriodHint]), the empty frames and the "partial data" note can
     * be decided without flashing.
     */
    val hintReady: Boolean = true,
) {
    /** The completed days of the period that are compared; null on its first day. */
    val comparedDays: DateRange?
        get() = comparableDays(range, period.previous(range), today)?.current

    /** Nothing at all to show for this period. */
    val isEmpty: Boolean
        get() = !steps.hasData && distance.total == null && intensity.total == null &&
            restingHr.headline == null && stress.headline == null && !sleep.hasData &&
            !hrv.hasData && !bodyBattery.hasData && activities.count == 0 && weight == null
}
