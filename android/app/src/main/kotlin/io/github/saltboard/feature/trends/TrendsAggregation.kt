// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import io.github.saltboard.core.metric.FitnessCardModel
import io.github.saltboard.core.metric.FitnessMath
import io.github.saltboard.core.stats.Polarity
import io.github.saltboard.core.stats.TrendMath
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.model.FitnessAge
import java.time.DayOfWeek
import java.time.LocalDate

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
