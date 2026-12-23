// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.metric.ActivityTotals
import io.github.saltboard.core.metric.FitnessCardModel
import io.github.saltboard.core.metric.HotSeason
import io.github.saltboard.core.metric.HrvStatusShare
import io.github.saltboard.core.metric.SleepRegularity
import io.github.saltboard.core.metric.UsualSleepTimes
import io.github.saltboard.core.metric.WeighInAge
import io.github.saltboard.core.stats.Change
import io.github.saltboard.core.stats.comparableDays
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.DailySummaryV2
import java.time.LocalDate

// ---------------------------------------------------------------- result model

data class StepsStats(
    val perDay: List<Double?>,
    val dailyAverage: Double?,
    val total: Double?,
    val goal: Double,
    val change: Change?,
    val baseline: Double?,
    val changeVsBaseline: Change?,
    val daysAtGoal: Int,
    val validDays: Int,
    /** The comparison period is still loading: the change line keeps its place. */
    val changePending: Boolean = false,
    /** The 28-day baseline is still loading: the "usual" line keeps its place. */
    val baselinePending: Boolean = false,
    /**
     * Per day: Garmin has a record with exactly 0 steps. Such a day is left out of [perDay] and the
     * averages (not worn), but the chart draws it as a 2 dp baseline tick instead of an empty
     * column (docs/ux-empty-states.md section 5). Empty = no such day.
     */
    val zeroDays: List<Boolean> = emptyList(),
)

data class SumStats(
    val total: Double?,
    val dailyAverage: Double?,
    val change: Change?,
    /** The comparison period is still loading: the change line keeps its place. */
    val changePending: Boolean = false,
)

data class IntensityStats(
    val perDay: List<Double?>,
    val total: Double?,
    /** Month only: total divided by the number of elapsed weeks. */
    val perWeekAverage: Double?,
    val weeklyGoal: Int,
    val change: Change?,
    /** The comparison period is still loading and a change will be shown: it keeps its place. */
    val changePending: Boolean = false,
)

data class MeanSeries(
    val perDay: List<Double?>,
    val mean: Double?,
    val change: Change?,
    val baseline: Double?,
    val changeVsBaseline: Change?,
    /** The comparison period is still loading: the change line keeps its place. */
    val changePending: Boolean = false,
    /** The 28-day baseline is still loading: the "usual" line keeps its place. */
    val baselinePending: Boolean = false,
) {
    val hasData: Boolean get() = mean != null
}

data class SleepStats(
    val durationPerNight: List<Double?>,
    val scorePerNight: List<Double?>,
    val qualifierPerNight: List<String?>,
    val meanDurationSeconds: Double?,
    val meanScore: Double?,
    val shortNights: Int,
    val nights: Int,
    val durationChange: Change?,
    val scoreChange: Change?,
    /**
     * When the person usually sleeps in the period; null below
     * [SleepRegularity.minNights] nights with both times (missing is not zero).
     */
    val usualTimes: UsualSleepTimes?,
    /** The comparison period is still loading: the change lines keep their place. */
    val changePending: Boolean = false,
) {
    val hasData: Boolean get() = nights > 0
}

data class HrvStats(
    val perNight: List<Double?>,
    val bandLow: List<Double?>,
    val bandHigh: List<Double?>,
    val mean: Double?,
    /** Garmin's 7-day average and status of the last night with data in the period. */
    val latestWeeklyAverage: Int?,
    val latestStatus: String?,
    /**
     * How many of the period's days up to today had [latestStatus]; null without a status or
     * below [TrendsAggregator.minStatusDays] days with one.
     */
    val statusShare: HrvStatusShare?,
    val change: Change?,
    /** The comparison period is still loading: the change line keeps its place. */
    val changePending: Boolean = false,
) {
    val hasData: Boolean get() = mean != null
}

/**
 * Body Battery of a period: the daily high/low range bars with the mean high's change, and the
 * overnight charge ([io.github.saltboard.data.model.BodyBatteryV2.overnightCharge] per wake-up
 * day, #48) with its own change against the previous period (± 10, docs/health.md §2). Nights
 * without a charge are missing, never 0.
 */
data class BodyBatteryStats(
    val highPerDay: List<Double?>,
    val lowPerDay: List<Double?>,
    val meanHigh: Double?,
    val meanLow: Double?,
    val change: Change?,
    /** The comparison period is still loading: the change line keeps its place. */
    val changePending: Boolean = false,
    val chargePerDay: List<Double?> = emptyList(),
    /** Mean overnight charge of the nights with one; null when no night has one (line hidden). */
    val meanCharge: Double? = null,
    val chargeChange: Change? = null,
    /** The comparison period is still loading: the charge's change line keeps its place. */
    val chargeChangePending: Boolean = false,
) {
    val hasData: Boolean get() = meanHigh != null || meanLow != null
}

data class ActivityTypeTotal(val group: ActivityGroup, val count: Int, val seconds: Double)

/**
 * Activities of a Week/Month period.
 *
 * @property totals distance, time, water time and active kcal for the line above "Activities by
 *   type" (docs/ux-activity-summaries.md).
 */
data class ActivityStats(
    val count: Int,
    val totalSeconds: Double,
    val byType: List<ActivityTypeTotal>,
    val activeDays: Set<LocalDate>,
    val timeChange: Change?,
    val totals: ActivityTotals = ActivityTotals.of(emptyList()),
    /** The comparison period is still loading and a change will be shown: it keeps its place. */
    val changePending: Boolean = false,
)

data class Vo2MaxStats(
    val latest: Double,
    val latestDate: LocalDate?,
    val change: Change?,
    val points: List<Double?>,
)

data class WeightStats(
    val latestKg: Double,
    val meanKg: Double,
    val firstKg: Double,
    val count: Int,
    val change: Change?,
    /** Body fat of the latest weigh-in in percent; null when the scale sent none (Garmin: 0). */
    val latestBodyFat: Double?,
    /** Day of the weigh-in [change] compares with ("vs ‹date›"); null without a change. */
    val referenceDate: LocalDate? = null,
)

/**
 * The latest weigh-in on or before the end of a period that has none of its own (#143), as Today
 * shows an earlier one: [kg], body fat in percent (null when the scale sent none) and its own
 * [date] ("Last weigh-in 3 Mar"). [outOfDate] ([io.github.saltboard.core.metric.WeighInAge]) adds
 * the history icon. Never compared: comparing it would describe the past as now.
 */
data class EarlierWeighIn(
    val date: LocalDate,
    val kg: Double,
    val bodyFat: Double?,
    val outOfDate: Boolean,
)

enum class InsightSeverity { Attention, Info, Positive }

sealed interface TrendInsight {
    val severity: InsightSeverity

    /** R5: the week reached 150 intensity minutes. */
    data class IntensityGoalReached(val minutes: Int) : TrendInsight {
        override val severity get() = InsightSeverity.Positive
    }

    /** R6: Thursday or later, under 75 minutes and 150 still reachable. */
    data class IntensityToGo(val minutesToGo: Int) : TrendInsight {
        override val severity get() = InsightSeverity.Info
    }

    /** Month: average week reached 150 intensity minutes. */
    data class IntensityMonthAverageReached(val perWeek: Int) : TrendInsight {
        override val severity get() = InsightSeverity.Positive
    }

    /** R4: at least 3 nights under 7 h. */
    data class ShortNights(val count: Int, val nights: Int) : TrendInsight {
        override val severity get() = InsightSeverity.Info
    }

    /** VO2max went up by at least 1 compared with the previous period. */
    data class Vo2MaxUp(val delta: Double) : TrendInsight {
        override val severity get() = InsightSeverity.Positive
    }
}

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
    /** The period has ended (today is after it), so totals can be compared with the previous period. */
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
    val vo2max: Vo2MaxStats?,
    val weight: WeightStats?,
    val insights: List<TrendInsight>,
    val failed: FailedParts,
    /** The shared Fitness card (VO2max + fitness age at the period's end); null = hidden. */
    val fitness: FitnessCardModel? = null,
    /**
     * The Weight card of a period without weigh-ins: the latest one before it, when the period's
     * weight request or the backwards search ([TrendsParts.weighInSearch]) found one; null
     * otherwise and whenever [weight] is shown.
     */
    val earlierWeighIn: EarlierWeighIn? = null,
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
     * The parts that decide whether the period is empty have settled (its own parts, the baseline
     * and the comparison period's weigh-ins), so the hint card ([PeriodHint]), the empty frames
     * and the "partial data" note can be decided without flashing.
     */
    val hintReady: Boolean = true,
    /**
     * The insights still wait for their parts: their slot shows a skeleton until then, so they
     * never push the cards below them down ([insights] is empty meanwhile).
     */
    val insightsPending: Boolean = false,
) {
    /** True while any of [inputs] is loading: the card that reads them shows its skeleton. */
    fun loading(vararg inputs: TrendsInput): Boolean = inputs.any { it in pending }

    /**
     * Index of the first day after today, or null when the whole period has happened. Days from
     * here on keep their chart label at 45 % and are never counted as missing.
     */
    val futureFrom: Int?
        get() = days.indexOfFirst { it.isAfter(today) }.takeIf { it >= 0 }

    /**
     * The period has enough days up to today for the HRV status share
     * ([TrendsAggregator.minStatusDays]): before that the HRV skeleton keeps no room for it.
     */
    val statusShareFits: Boolean
        get() = elapsedDays >= TrendsAggregator.minStatusDays(period)

    /**
     * The period has enough nights up to today for the usual sleep times
     * ([SleepRegularity.minNights]): before that the Sleep skeleton keeps no room for them.
     */
    val usualTimesFit: Boolean
        get() = elapsedDays >= SleepRegularity.minNights(days.size)

    /**
     * The day metrics have a change line: the period has a completed day ([comparableDays]).
     * Those of the night can have one without it, for the night that ends today.
     */
    val comparesDays: Boolean
        get() = comparableDays(range, period.previous(range), today) != null

    /**
     * The hot-season note of the Resting HR and Sleep cards ([HotSeason.noteShown]): the period's
     * days up to today against the same days of the previous period ([comparableDays] with today
     * counted, as the Sleep card does). It depends on dates only, so the skeletons keep room for
     * it before any data arrives.
     */
    val hotSeasonNote: Boolean
        get() {
            val compared = comparableDays(range, period.previous(range), today, todayIsFinal = true)
                ?: return false
            return HotSeason.noteShown(compared.current.days(), compared.previous.days())
        }

    private val elapsedDays: Int get() = days.count { !it.isAfter(today) }

    /** Nothing at all to show for this period. */
    val isEmpty: Boolean
        get() = steps.validDays == 0 && distance.total == null && intensity.total == null &&
            !restingHr.hasData &&
            !stress.hasData && !sleep.hasData && !hrv.hasData && !bodyBattery.hasData &&
            activities.count == 0 &&
            vo2max == null && weight == null
}
