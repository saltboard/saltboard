// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import io.github.saltboard.core.metric.ActivityTotals
import io.github.saltboard.core.metric.FitnessCardModel
import io.github.saltboard.core.metric.FitnessMath
import io.github.saltboard.core.metric.HotSeason
import io.github.saltboard.core.metric.HrvStatusMath
import io.github.saltboard.core.metric.HrvStatusShare
import io.github.saltboard.core.metric.SleepRegularity
import io.github.saltboard.core.metric.UsualSleepTimes
import io.github.saltboard.core.metric.WeighInAge
import io.github.saltboard.core.metric.toSummaryActivity
import io.github.saltboard.core.stats.Change
import io.github.saltboard.core.stats.Polarity
import io.github.saltboard.core.stats.TrendMath
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.ui.theme.ActivityGroup
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.DailySleep
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.model.FitnessAge
import io.github.saltboard.data.model.HrvSummary
import io.github.saltboard.data.model.MaxMetDay
import io.github.saltboard.data.model.WeightEntry
import io.github.saltboard.data.network.GarminException
import io.github.saltboard.data.repository.LatestWeighIn
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.math.abs

/*
 * Pure aggregation for the Week and Month screens (health.md section 2). No Android types here so that
 * everything is covered by JVM unit tests (TrendsAggregationTest).
 *
 * Rules:
 * - Missing is not zero: null values (and 0 steps, which means the watch was not worn) are left out
 *   of averages and charts.
 * - Unknown is not empty: a part that failed ([FailedParts]) makes its cards show their failure,
 *   and no change line, insight or total is built from it.
 * - Baselines ("your usual") are the 28 days before the period and need at least 14 valid days.
 * - Changes compare the period with the previous one (previous week / previous month).
 */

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
     * The hot-season note of the Resting HR and Sleep cards ([HotSeason.noteShown]): the period's
     * days up to today against the previous period, the comparison their change lines name.
     * It depends on dates only, so the skeletons keep room for it before any data arrives.
     */
    val hotSeasonNote: Boolean
        get() = HotSeason.noteShown(
            days.filter { !it.isAfter(today) },
            period.previous(range).days(),
        )

    private val elapsedDays: Int get() = days.count { !it.isAfter(today) }

    /** Nothing at all to show for this period. */
    val isEmpty: Boolean
        get() = steps.validDays == 0 && distance.total == null && intensity.total == null &&
            !restingHr.hasData &&
            !stress.hasData && !sleep.hasData && !hrv.hasData && !bodyBattery.hasData &&
            activities.count == 0 &&
            vo2max == null && weight == null
}

// ---------------------------------------------------------------- aggregation

/** Day-level values pulled out of [DailySummaryV2] (missing = null; 0 steps = not worn = null). */
internal fun DailySummaryV2.stepsOrNull(): Double? = movement?.steps?.value?.takeIf { it > 0.0 }
internal fun DailySummaryV2.distanceOrNull(): Double? = movement?.steps?.distanceInMeters?.takeIf {
    it >
        0.0
}
internal fun DailySummaryV2.activeKcalOrNull(): Double? = calories?.burnedActive
internal fun DailySummaryV2.intensityOrNull(): Double? = intensityMinutes?.total?.toDouble()
internal fun DailySummaryV2.restingHrOrNull(): Double? = heartRate?.restingValue?.takeIf {
    it > 0
}?.toDouble()
internal fun DailySummaryV2.stressOrNull(): Double? = stress?.avgLevel?.takeIf {
    it >= 0
}?.toDouble()
internal fun DailySummaryV2.bbHighOrNull(): Double? = bodyBattery?.maxValue?.toDouble()
internal fun DailySummaryV2.bbLowOrNull(): Double? = bodyBattery?.minValue?.toDouble()
internal fun DailySummaryV2.bbChargeOrNull(): Double? = bodyBattery?.overnightCharge?.toDouble()

/** Builds everything the Week/Month screens show. */
object TrendsAggregator {

    /**
     * The summary of the page of [parts], built from whatever has arrived: a pending part counts
     * as no data and is listed in [TrendsSummary.pending]; insights, the Fitness card and the
     * Weight card are built only once all their parts have settled (they would flash otherwise).
     */
    fun summarize(period: TrendsPeriod, parts: TrendsParts, today: LocalDate): TrendsSummary {
        val current = parts.current
        val previous = parts.previous
        val pending = parts.pending
        val baselineDays = parts.baseline?.valueOrNull
        val range = current.range
        val days = range.days()
        val elapsed = days.filter { !it.isAfter(today) }
        val isComplete = range.endInclusive.isBefore(today)
        val previousDaysPending = TrendsInput.PreviousDays in pending
        val baselinePending = TrendsInput.Baseline in pending

        val cur = current.days?.valueOrNull.orEmpty().byDate()
        // A comparison part that failed or is pending gives no values, so every change against it
        // is null (never a comparison with zeros, #144); a pending one keeps its line's place.
        val prev = previous.days?.valueOrNull.orEmpty().byDate()
        val prevValues = prev.values.toList()
        val base = baselineDays.orEmpty()

        // Steps
        val stepsPerDay = TrendMath.perDay(days, cur) { it.stepsOrNull() }
        val stepsAvg = TrendMath.mean(stepsPerDay)
        val stepGoal =
            cur.values.mapNotNull { it.movement?.steps?.goal }.lastOrNull { it > 0 }
                ?: TrendMath.DEFAULT_STEP_GOAL
        val stepsBaseline = TrendMath.baseline(base.map { it.stepsOrNull() })
        val steps = StepsStats(
            perDay = stepsPerDay,
            dailyAverage = stepsAvg,
            total = TrendMath.sum(stepsPerDay),
            goal = stepGoal,
            change = TrendMath.change(
                stepsAvg,
                TrendMath.mean(
                    prevValues.map {
                        it.stepsOrNull()
                    },
                ),
                10.0,
                Polarity.HigherIsBetter,
                percent = true,
            ),
            baseline = stepsBaseline,
            changeVsBaseline = TrendMath.change(
                stepsAvg,
                stepsBaseline,
                10.0,
                Polarity.HigherIsBetter,
                percent = true,
            ),
            daysAtGoal = stepsPerDay.count { it != null && it >= stepGoal },
            validDays = stepsPerDay.count { it != null },
            zeroDays = days.map { cur[it]?.movement?.steps?.value == 0.0 },
        ).pendingOn(previousDaysPending, baselinePending)

        val distance = sumStats(days, cur, prevValues, Polarity.HigherIsBetter) {
            it.distanceOrNull()
        }.pendingOn(previousDaysPending)
        val activeKcal = sumStats(days, cur, prevValues, Polarity.Neutral) {
            it.activeKcalOrNull()
        }.pendingOn(previousDaysPending)

        // Intensity minutes: Week = Mon–Sun total; Month = mean per elapsed week.
        val intensityPerDay = TrendMath.perDay(days, cur) { it.intensityOrNull() }
        val intensityTotal = TrendMath.sum(intensityPerDay)
        val weeklyGoal = cur.values.mapNotNull { it.intensityMinutes?.goal }.lastOrNull { it > 0 }
            ?: TrendMath.WHO_WEEKLY_INTENSITY_MINUTES
        val perWeek = perWeekAverage(intensityTotal, elapsed.size)
        val prevIntensityTotal = TrendMath.sum(prevValues.map { it.intensityOrNull() })
        val intensityChange = when (period) {
            // A running week is not comparable with a full one: compare only finished weeks.
            TrendsPeriod.Week -> if (isComplete) {
                TrendMath.change(
                    intensityTotal,
                    prevIntensityTotal,
                    10.0,
                    Polarity.HigherIsBetter,
                    percent = true,
                )
            } else {
                null
            }

            TrendsPeriod.Month -> TrendMath.change(
                perWeek,
                perWeekAverage(prevIntensityTotal, previous.range.dayCount),
                10.0,
                Polarity.HigherIsBetter,
                percent = true,
            )
        }
        val intensity = IntensityStats(
            intensityPerDay,
            intensityTotal,
            perWeek,
            weeklyGoal,
            intensityChange,
            changePending = previousDaysPending &&
                intensityChangeShown(period, isComplete, intensityTotal, perWeek),
        )

        val restingHr =
            meanSeries(days, cur, prevValues, base, 3.0, Polarity.LowerIsBetter) {
                it.restingHrOrNull()
            }.pendingOn(previousDaysPending, baselinePending)
        val stress =
            meanSeries(days, cur, prevValues, base, 5.0, Polarity.LowerIsBetter) {
                it.stressOrNull()
            }.pendingOn(previousDaysPending, baselinePending)

        // Body Battery
        val bbHigh = TrendMath.perDay(days, cur) { it.bbHighOrNull() }
        val bbLow = TrendMath.perDay(days, cur) { it.bbLowOrNull() }
        val bbMeanHigh = TrendMath.mean(bbHigh)
        val bbCharge = TrendMath.perDay(days, cur) { it.bbChargeOrNull() }
        val bbMeanCharge = TrendMath.mean(bbCharge)
        val bodyBattery = BodyBatteryStats(
            highPerDay = bbHigh,
            lowPerDay = bbLow,
            meanHigh = bbMeanHigh,
            meanLow = TrendMath.mean(bbLow),
            change = TrendMath.change(
                bbMeanHigh,
                TrendMath.mean(
                    prevValues.map {
                        it.bbHighOrNull()
                    },
                ),
                10.0,
                Polarity.HigherIsBetter,
            ),
            chargePerDay = bbCharge,
            meanCharge = bbMeanCharge,
            chargeChange = TrendMath.change(
                bbMeanCharge,
                TrendMath.mean(prevValues.map { it.bbChargeOrNull() }),
                BB_CHARGE_THRESHOLD,
                Polarity.HigherIsBetter,
            ),
        ).pendingOn(previousDaysPending)

        val sleep =
            sleepStats(
                days,
                current.sleep?.valueOrNull.orEmpty(),
                previous.sleep?.valueOrNull.orEmpty(),
            ).pendingOn(TrendsInput.PreviousSleep in pending)
        val hrv =
            hrvStats(
                period,
                days,
                elapsed,
                current.hrv?.valueOrNull.orEmpty(),
                previous.hrv?.valueOrNull.orEmpty(),
            )
                .pendingOn(TrendsInput.PreviousHrv in pending)
        val activities = activityStats(
            current.activities?.valueOrNull,
            previous.activities?.valueOrNull,
            isComplete,
        ).pendingOn(TrendsInput.PreviousActivities in pending, isComplete)
        val vo2 =
            vo2MaxStats(
                days,
                current.maxMetrics?.valueOrNull.orEmpty(),
                previous.maxMetrics?.valueOrNull,
            )
        val weight = if (parts.settled(TrendsInput.Weight, TrendsInput.PreviousWeight)) {
            weightStats(
                current.weight?.valueOrNull?.entries.orEmpty(),
                previous.weight?.valueOrNull?.entries.orEmpty(),
                current.weight?.valueOrNull?.previous,
            )
        } else {
            null
        }
        val earlierWeighIn = earlierWeighIn(parts, today).takeIf { weight == null }

        val failed = failedParts(parts)
        val insightsReady = parts.settled(
            TrendsInput.Days,
            TrendsInput.Sleep,
            TrendsInput.MaxMetrics,
            TrendsInput.PreviousMaxMetrics,
        )
        val fitnessReady = parts.settled(
            TrendsInput.MaxMetrics,
            TrendsInput.PreviousMaxMetrics,
            TrendsInput.FitnessAge,
        )

        return TrendsSummary(
            period = period,
            range = range,
            days = days,
            today = today,
            isComplete = isComplete,
            steps = steps,
            distance = distance,
            activeKcal = activeKcal,
            intensity = intensity,
            restingHr = restingHr,
            stress = stress,
            sleep = sleep,
            hrv = hrv,
            bodyBattery = bodyBattery,
            activities = activities,
            vo2max = vo2,
            weight = weight,
            earlierWeighIn = earlierWeighIn,
            insightsPending = !insightsReady,
            insights = if (insightsReady) {
                // A failed part is unknown, not empty: no insight is read from it.
                insights(
                    period,
                    range,
                    today,
                    intensity.takeIf { !failed.any(TrendsInput.Days) },
                    sleep.takeIf { !failed.any(TrendsInput.Sleep) },
                    vo2,
                )
            } else {
                emptyList()
            },
            failed = failed,
            fitness = if (fitnessReady) {
                fitnessCard(range, today, parts, vo2, parts.fitnessAge?.valueOrNull)
            } else {
                null
            },
            baselineHasData = baselineDays?.any { it.hasWellnessData },
            pending = pending,
            hintReady = HINT_INPUTS.none { it in pending },
        )
    }

    /**
     * The summary of the [period] page of [range] before any of its parts has arrived: every
     * card shows its own skeleton (calendar rows, totals grid), so an uncached page looks like
     * the page it turns into (#144).
     */
    fun loading(period: TrendsPeriod, range: DateRange, today: LocalDate): TrendsSummary =
        summarize(period, TrendsParts.of(period, range), today)

    /**
     * The Fitness card of a week or month (ux-fitness-metrics.md section 2.1): the latest VO2max estimate up to
     * the period's end (from this and the previous period) whose change is "this period vs the previous one",
     * as [vo2MaxStats] computes it, and the fitness age at the period's end.
     */
    fun fitnessCard(
        range: DateRange,
        today: LocalDate,
        parts: TrendsParts,
        vo2: Vo2MaxStats?,
        fitnessAge: FitnessAge?,
    ): FitnessCardModel? {
        val end = if (range.endInclusive.isAfter(today)) today else range.endInclusive
        val estimates = FitnessMath.vo2Estimates(
            parts.previous.maxMetrics?.valueOrNull.orEmpty() +
                parts.current.maxMetrics?.valueOrNull.orEmpty(),
        )
        val card = FitnessMath.card(estimates, fitnessAge, end) ?: return null
        val tile = card.vo2?.let { if (it.stale) it else it.copy(change = vo2?.change) }
        return card.copy(vo2 = tile)
    }

    /**
     * The inputs that decide whether the period is empty ([TrendsSummary.isEmpty]) and whether its
     * user is new: the period's own parts, the baseline and the comparison period's weigh-ins (the
     * Weight card waits for them).
     */
    private val HINT_INPUTS = TrendsInput.own + TrendsInput.Baseline + TrendsInput.PreviousWeight

    /**
     * Whether an intensity change is shown: a running week has none (it is not comparable with a
     * full one), and a period without intensity minutes has nothing to compare.
     */
    private fun intensityChangeShown(
        period: TrendsPeriod,
        isComplete: Boolean,
        total: Double?,
        perWeek: Double?,
    ): Boolean = when (period) {
        TrendsPeriod.Week -> isComplete && total != null
        TrendsPeriod.Month -> perWeek != null
    }

    /*
     * The stats waiting for the comparison period or the baseline: only a known value has a change
     * or a "usual" line to wait for (a card without readings shows "—" and no change line).
     */

    private fun SumStats.pendingOn(previous: Boolean) =
        copy(changePending = previous && dailyAverage != null)

    private fun StepsStats.pendingOn(previous: Boolean, baseline: Boolean) = copy(
        changePending = previous && dailyAverage != null,
        baselinePending = baseline && dailyAverage != null,
    )

    private fun BodyBatteryStats.pendingOn(previous: Boolean) = copy(
        changePending = previous && meanHigh != null,
        chargeChangePending = previous && meanCharge != null,
    )

    /** Points the overnight charge must move to count as a change (docs/health.md §2). */
    private const val BB_CHARGE_THRESHOLD = 10.0

    private fun SleepStats.pendingOn(previous: Boolean) = copy(changePending = previous && hasData)

    private fun HrvStats.pendingOn(previous: Boolean) = copy(changePending = previous && hasData)

    /** Only a closed period ([isComplete]) with activities shows an activity-time change. */
    private fun ActivityStats.pendingOn(previous: Boolean, isComplete: Boolean) =
        copy(changePending = previous && isComplete && count > 0)

    private fun MeanSeries.pendingOn(previous: Boolean, baseline: Boolean) =
        copy(changePending = previous && hasData, baselinePending = baseline && hasData)

    /** The shown period's parts that failed: their cards, the "partial data" note, the hint. */
    private fun failedParts(parts: TrendsParts): FailedParts = FailedParts(
        parts.failed,
        error = TrendsInput.own.firstNotNullOfOrNull { parts.part(it)?.errorOrNull },
    )

    /** Total divided by the number of (elapsed) weeks; null without data or days. */
    fun perWeekAverage(total: Double?, dayCount: Int): Double? =
        if (total == null || dayCount <= 0) null else total / (dayCount / 7.0)

    private fun List<DailySummaryV2>.byDate(): Map<LocalDate, DailySummaryV2> =
        mapNotNull { d -> TrendMath.parseDate(d.calendarDate)?.let { it to d } }.toMap()

    private fun sumStats(
        days: List<LocalDate>,
        cur: Map<LocalDate, DailySummaryV2>,
        prev: List<DailySummaryV2>,
        polarity: Polarity,
        value: (DailySummaryV2) -> Double?,
    ): SumStats {
        val perDay = TrendMath.perDay(days, cur, value)
        val avg = TrendMath.mean(perDay)
        // Compare daily averages so that a running period is comparable with a full one.
        return SumStats(
            TrendMath.sum(perDay),
            avg,
            TrendMath.change(avg, TrendMath.mean(prev.map(value)), 10.0, polarity, percent = true),
        )
    }

    private fun meanSeries(
        days: List<LocalDate>,
        cur: Map<LocalDate, DailySummaryV2>,
        prev: List<DailySummaryV2>,
        base: List<DailySummaryV2>,
        threshold: Double,
        polarity: Polarity,
        value: (DailySummaryV2) -> Double?,
    ): MeanSeries {
        val perDay = TrendMath.perDay(days, cur, value)
        val mean = TrendMath.mean(perDay)
        val baseline = TrendMath.baseline(base.map(value))
        return MeanSeries(
            perDay = perDay,
            mean = mean,
            change = TrendMath.change(mean, TrendMath.mean(prev.map(value)), threshold, polarity),
            baseline = baseline,
            changeVsBaseline = TrendMath.change(mean, baseline, threshold, polarity),
        )
    }

    fun sleepStats(
        days: List<LocalDate>,
        nights: List<DailySleep>,
        previousNights: List<DailySleep>,
    ): SleepStats {
        val byDate = nights.filter { it.hasData }.mapNotNull { n ->
            TrendMath.parseDate(n.calendarDate)?.let {
                it to
                    n
            }
        }.toMap()
        val duration = TrendMath.perDay(days, byDate) { it.sleepTimeSeconds?.toDouble() }
        val score = TrendMath.perDay(days, byDate) { it.score?.toDouble() }
        val qualifiers = days.map { byDate[it]?.scoreQualifier }
        val meanDuration = TrendMath.mean(duration)
        val prevValid = previousNights.filter { it.hasData }
        val prevDuration = TrendMath.mean(prevValid.map { it.sleepTimeSeconds?.toDouble() })
        val durationPolarity = if (meanDuration != null &&
            meanDuration > TrendMath.LONG_NIGHT_SECONDS
        ) {
            Polarity.Neutral
        } else {
            Polarity.HigherIsBetter
        }
        val meanScore = TrendMath.mean(score)
        return SleepStats(
            durationPerNight = duration,
            scorePerNight = score,
            qualifierPerNight = qualifiers,
            meanDurationSeconds = meanDuration,
            meanScore = meanScore,
            shortNights = duration.count { it != null && it < TrendMath.SHORT_NIGHT_SECONDS },
            nights = duration.count { it != null },
            // 15 minutes counts as "about the same".
            durationChange = TrendMath.change(
                meanDuration,
                prevDuration,
                15 * 60.0,
                durationPolarity,
            ),
            scoreChange = TrendMath.change(
                meanScore,
                TrendMath.mean(
                    prevValid.map {
                        it.score?.toDouble()
                    },
                ),
                5.0,
                Polarity.HigherIsBetter,
            ),
            usualTimes = SleepRegularity.usualTimes(
                days.mapNotNull { byDate[it] },
                SleepRegularity.minNights(days.size),
            ),
        )
    }

    /**
     * Days with a Garmin HRV status a [TrendsPeriod] needs before the status share is shown: 4 of
     * a week, 15 of a month (docs/health.md §2, HRV).
     */
    fun minStatusDays(period: TrendsPeriod): Int = when (period) {
        TrendsPeriod.Week -> 4
        TrendsPeriod.Month -> 15
    }

    /**
     * HRV of the period's [days]; the status share counts the [elapsed] days (those up to today).
     */
    fun hrvStats(
        period: TrendsPeriod,
        days: List<LocalDate>,
        elapsed: List<LocalDate>,
        summaries: List<HrvSummary>,
        previous: List<HrvSummary>,
    ): HrvStats {
        val byDate = summaries.mapNotNull { s ->
            TrendMath.parseDate(s.calendarDate)?.let { it to s }
        }.toMap()
        val nightly = TrendMath.perDay(days, byDate) {
            it.lastNightAvg?.takeIf { v -> v > 0 }?.toDouble()
        }
        val mean = TrendMath.mean(nightly)
        val latest = days.asReversed().firstNotNullOfOrNull { d ->
            byDate[d]?.takeIf {
                it.lastNightAvg !=
                    null
            }
        }
        val latestStatus = HrvStatusMath.known(latest?.status)
        val statusDays = elapsed.count { HrvStatusMath.known(byDate[it]?.status) != null }
        val statusShare = if (statusDays >= minStatusDays(period)) {
            HrvStatusMath.share(latestStatus, elapsed) { byDate[it]?.status }
        } else {
            null
        }
        return HrvStats(
            perNight = nightly,
            bandLow = TrendMath.perDay(days, byDate) { it.baseline?.balancedLow?.toDouble() },
            bandHigh = TrendMath.perDay(days, byDate) { it.baseline?.balancedUpper?.toDouble() },
            mean = mean,
            latestWeeklyAverage = latest?.weeklyAvg,
            latestStatus = latestStatus,
            statusShare = statusShare,
            // HRV is judged by Garmin's status, so the change is shown without a color.
            change = TrendMath.change(
                mean,
                TrendMath.mean(
                    previous.map {
                        it.lastNightAvg?.takeIf { v ->
                            v >
                                0
                        }?.toDouble()
                    },
                ),
                3.0,
                Polarity.Neutral,
            ),
        )
    }

    /**
     * Activities of the period ([shown]) and the change of their time against the [previous]
     * period's. Either list is null when it did not load (pending or failed): it is unknown, so
     * there is no change against or from it (#144).
     */
    fun activityStats(
        shown: List<ActivityListItem>?,
        previous: List<ActivityListItem>?,
        isComplete: Boolean,
    ): ActivityStats {
        val current = shown.orEmpty()
        val total = current.sumOf { it.duration ?: 0.0 }
        val byType = current
            .groupBy { ActivityGroup.fromTypeKey(it.typeKey) }
            .map { (group, items) ->
                ActivityTypeTotal(
                    group,
                    items.size,
                    items.sumOf {
                        it.duration
                            ?: 0.0
                    },
                )
            }
            .sortedWith(
                compareByDescending<ActivityTypeTotal> {
                    it.seconds
                }.thenByDescending { it.count },
            )
        val previousTotal = previous?.sumOf { it.duration ?: 0.0 }
        return ActivityStats(
            count = current.size,
            totalSeconds = total,
            byType = byType,
            activeDays = current.mapNotNull {
                it.startLocalDateTime?.toLocalDate()
                    ?: TrendMath.parseDate(it.startTimeLocal)
            }.toSet(),
            // Totals of a running period are not comparable with a full one.
            timeChange = if (isComplete && shown != null && previous != null) {
                TrendMath.change(total, previousTotal, 10.0, Polarity.Neutral, percent = true)
            } else {
                null
            },
            totals = ActivityTotals.of(current.map { it.toSummaryActivity() }),
        )
    }

    /**
     * VO2max: latest value of the period and its change vs the last value of the [previous]
     * period, or the first of the period when the previous one has none. [previous] is null when
     * it did not load (pending or failed): it is unknown, so there is no change (#144).
     */
    fun vo2MaxStats(
        days: List<LocalDate>,
        current: List<MaxMetDay>,
        previous: List<MaxMetDay>?,
    ): Vo2MaxStats? {
        fun List<MaxMetDay>.points() = mapNotNull { m ->
            val v = m.generic ?: return@mapNotNull null
            val value = v.vo2MaxPreciseValue ?: v.vo2MaxValue ?: return@mapNotNull null
            if (value <= 0.0) return@mapNotNull null
            (TrendMath.parseDate(v.calendarDate) ?: return@mapNotNull null) to value
        }.sortedBy { it.first }

        val points = current.points()
        val latest = points.lastOrNull() ?: return null
        val reference = previous?.let {
            it.points().lastOrNull()?.second ?: points.first().second.takeIf { points.size > 1 }
        }
        val byDate = points.toMap()
        return Vo2MaxStats(
            latest = latest.second,
            latestDate = latest.first,
            change = TrendMath.change(latest.second, reference, 1.0, Polarity.HigherIsBetter),
            points = days.map { byDate[it] },
        )
    }

    /**
     * Weight: latest + mean of the period's weigh-ins. The change compares the latest weigh-in with
     * the previous period's last weigh-in, else with [before] (the latest weigh-in before the
     * period, Garmin's `previousDateWeight`), and carries that weigh-in's day for "vs ‹date›".
     * Never with the period's own first weigh-in: that silently changed what "previous" meant.
     * Body fat ≤ 0 means the scale sent none (as on Today).
     */
    fun weightStats(
        current: List<WeightEntry>,
        previous: List<WeightEntry>,
        before: WeightEntry? = null,
    ): WeightStats? {
        fun WeightEntry.order() = date ?: timestampGMT ?: 0L
        val entries = current.filter { (it.weightKg ?: 0.0) > 0.0 }.sortedBy { it.order() }
        if (entries.isEmpty()) return null
        val kg = entries.map { it.weightKg!! }
        val reference = previous.filter { (it.weightKg ?: 0.0) > 0.0 }.maxByOrNull { it.order() }
            ?: before?.takeIf { (it.weightKg ?: 0.0) > 0.0 }
        return WeightStats(
            latestKg = kg.last(),
            meanKg = kg.average(),
            firstKg = kg.first(),
            count = kg.size,
            change = TrendMath.change(kg.last(), reference?.weightKg, 0.1, Polarity.Neutral),
            latestBodyFat = entries.last().bodyFat?.takeIf { it > 0.0 },
            referenceDate = reference?.localDate,
        )
    }

    /**
     * The latest weigh-in on or before the end of a period without weigh-ins (#143): from the
     * period's weight request (Garmin's `previousDateWeight`, about 31 days back) or else from the
     * backwards search; null while neither has it (the card appears when one answers).
     */
    fun earlierWeighIn(parts: TrendsParts, today: LocalDate): EarlierWeighIn? {
        val history = parts.current.weight?.valueOrNull
        // A period with weigh-ins shows its own card ([weightStats]), never this one.
        if (history == null || history.entries.any { LatestWeighIn.isReal(it) }) return null
        val end = minOf(parts.range.endInclusive, today)
        val entry = LatestWeighIn.of(history, end)
            ?: parts.weighInSearch?.valueOrNull?.takeIf { LatestWeighIn.isReal(it) }
        return entry?.let {
            // A real weigh-in has a day and a weight (LatestWeighIn.isReal).
            val day = it.localDate!!
            EarlierWeighIn(
                date = day,
                kg = it.weightKg!!,
                bodyFat = it.bodyFat?.takeIf { fat -> fat > 0.0 },
                outOfDate = WeighInAge.isOutOfDate(day, end),
            )
        }
    }

    /**
     * Weekly/monthly insights (health.md section 4), at most 2, highest severity first. A null
     * [intensity] or [sleep] is unknown (its part failed): no insight is read from it.
     */
    fun insights(
        period: TrendsPeriod,
        range: DateRange,
        today: LocalDate,
        intensity: IntensityStats?,
        sleep: SleepStats?,
        vo2: Vo2MaxStats?,
    ): List<TrendInsight> {
        val out = mutableListOf<TrendInsight>()
        if (intensity != null) out += intensityInsights(period, range, today, intensity)
        if (sleep != null && shortNights(period, sleep)) {
            out += TrendInsight.ShortNights(sleep.shortNights, sleep.nights)
        }
        val vo2Change = vo2?.change
        if (vo2Change != null &&
            vo2Change.delta >= 1.0
        ) {
            out += TrendInsight.Vo2MaxUp(vo2Change.delta)
        }
        return out.sortedBy { it.severity.ordinal }.take(2)
    }

    private fun intensityInsights(
        period: TrendsPeriod,
        range: DateRange,
        today: LocalDate,
        intensity: IntensityStats,
    ): List<TrendInsight> {
        val out = mutableListOf<TrendInsight>()
        val total = intensity.total?.toInt() ?: 0
        val goal = intensity.weeklyGoal
        when (period) {
            TrendsPeriod.Week -> {
                if (intensity.total != null && total >= goal) {
                    out += TrendInsight.IntensityGoalReached(total)
                } else if (today in range && today.dayOfWeek >= DayOfWeek.THURSDAY &&
                    total < goal / 2
                ) {
                    // Still reachable: at most 4 days left (Thu–Sun) and up to ~100 vigorous-weighted minutes a day.
                    val toGo = goal - total
                    val daysLeft = range.endInclusive.toEpochDay() - today.toEpochDay() + 1
                    if (toGo <= daysLeft * 100) out += TrendInsight.IntensityToGo(toGo)
                }
            }

            TrendsPeriod.Month -> {
                val perWeek = intensity.perWeekAverage
                if (perWeek != null &&
                    perWeek >= goal
                ) {
                    out +=
                        TrendInsight.IntensityMonthAverageReached(perWeek.toInt())
                }
            }
        }
        return out
    }

    /** R4: at least 3 short nights of a week; the same ratio (3 of 7 nights) for a month. */
    private fun shortNights(period: TrendsPeriod, sleep: SleepStats): Boolean = when (period) {
        TrendsPeriod.Week -> sleep.shortNights >= 3
        TrendsPeriod.Month -> sleep.nights >= 7 && sleep.shortNights * 7 >= sleep.nights * 3
    }
}
