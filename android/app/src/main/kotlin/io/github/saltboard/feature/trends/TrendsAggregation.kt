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
 * - Changes compare completed days only: the period's against the same days of the previous week
 *   or month ([PeriodComparison]), and "your usual" against the same completed days. Totals,
 *   averages and charts still show today.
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
        val comparison = PeriodComparison(range, previous.range, today)

        val cur = current.days?.valueOrNull.orEmpty().byDate()
        val periodDays = PeriodDays(
            comparison,
            shown = cur,
            // A comparison part that failed gives no values, so every change against it is null
            // (never a comparison with zeros, #144); a pending one (null) keeps its line's place.
            before = previous.days?.let { it.valueOrNull.orEmpty().byDate() },
            baseline = baselineDays.orEmpty(),
            baselinePending = TrendsInput.Baseline in pending,
        )

        val steps = stepsStats(periodDays, cur, days)
        val distance = sumStats(periodDays, Polarity.HigherIsBetter) { it.distanceOrNull() }
        val activeKcal = sumStats(periodDays, Polarity.Neutral) { it.activeKcalOrNull() }

        // Intensity minutes: Week = Mon–Sun total; Month = mean per elapsed week.
        val intensityPerDay = periodDays.perDay { it.intensityOrNull() }
        val intensityTotal = TrendMath.sum(intensityPerDay)
        val weeklyGoal = cur.values.mapNotNull { it.intensityMinutes?.goal }.lastOrNull { it > 0 }
            ?: TrendMath.WHO_WEEKLY_INTENSITY_MINUTES
        val intensityCompared = intensityCompared(period, periodDays, isComplete)
        val intensity = IntensityStats(
            intensityPerDay,
            intensityTotal,
            perWeekAverage(intensityTotal, elapsed.size),
            weeklyGoal,
            intensityCompared?.change(10.0, Polarity.HigherIsBetter, percent = true),
            changePending = intensityCompared?.pending == true,
        )

        val restingHr =
            meanSeries(periodDays, 3.0, Polarity.LowerIsBetter) { it.restingHrOrNull() }
        val stress = meanSeries(periodDays, 5.0, Polarity.LowerIsBetter) { it.stressOrNull() }
        val bodyBattery = bodyBatteryStats(periodDays)
        val sleep = sleepStats(
            comparison,
            current.sleep?.valueOrNull.orEmpty(),
            previous.sleep?.let { it.valueOrNull.orEmpty() },
        )
        val hrv = hrvStats(
            period,
            comparison,
            elapsed,
            current.hrv?.valueOrNull.orEmpty(),
            previous.hrv?.let { it.valueOrNull.orEmpty() },
        )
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
     * The intensity minutes a change line compares: the totals of two finished weeks (a running
     * week's total is not comparable with a full one, so it has no change), or a month's average
     * per week over its completed days.
     */
    private fun intensityCompared(
        period: TrendsPeriod,
        days: PeriodDays,
        isComplete: Boolean,
    ): Compared? = when {
        period == TrendsPeriod.Month ->
            days.compared({ perWeekAverage(TrendMath.sum(it), it.size) }) { it.intensityOrNull() }

        isComplete -> days.compared(TrendMath::sum) { it.intensityOrNull() }

        else -> null
    }

    /** Points the overnight charge must move to count as a change (docs/health.md §2). */
    private const val BB_CHARGE_THRESHOLD = 10.0

    /** Only a closed period ([isComplete]) with activities shows an activity-time change. */
    private fun ActivityStats.pendingOn(previous: Boolean, isComplete: Boolean) =
        copy(changePending = previous && isComplete && count > 0)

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

    /** Steps of [days], the period's calendar days, with Garmin's records in [records]. */
    private fun stepsStats(
        periodDays: PeriodDays,
        records: Map<LocalDate, DailySummaryV2>,
        days: List<LocalDate>,
    ): StepsStats {
        val perDay = periodDays.perDay { it.stepsOrNull() }
        val average = TrendMath.mean(perDay)
        val goal = records.values.mapNotNull { it.movement?.steps?.goal }.lastOrNull { it > 0 }
            ?: TrendMath.DEFAULT_STEP_GOAL
        val compared = periodDays.compared { it.stepsOrNull() }
        val usual = periodDays.usual { it.stepsOrNull() }
        return StepsStats(
            perDay = perDay,
            dailyAverage = average,
            total = TrendMath.sum(perDay),
            goal = goal,
            change = compared.change(10.0, Polarity.HigherIsBetter, percent = true),
            baseline = usual,
            changeVsBaseline = TrendMath.change(
                compared.current,
                usual,
                10.0,
                Polarity.HigherIsBetter,
                percent = true,
            ),
            daysAtGoal = perDay.count { it != null && it >= goal },
            validDays = perDay.count { it != null },
            changePending = compared.pending,
            baselinePending = periodDays.baselinePending && average != null,
            zeroDays = days.map { records[it]?.movement?.steps?.value == 0.0 },
        )
    }

    /** The change compares daily averages, so months of different length are comparable. */
    private fun sumStats(
        days: PeriodDays,
        polarity: Polarity,
        value: (DailySummaryV2) -> Double?,
    ): SumStats {
        val perDay = days.perDay(value)
        val compared = days.compared(value = value)
        return SumStats(
            TrendMath.sum(perDay),
            TrendMath.mean(perDay),
            compared.change(10.0, polarity, percent = true),
            changePending = compared.pending,
        )
    }

    private fun meanSeries(
        days: PeriodDays,
        threshold: Double,
        polarity: Polarity,
        value: (DailySummaryV2) -> Double?,
    ): MeanSeries {
        val perDay = days.perDay(value)
        val mean = TrendMath.mean(perDay)
        val compared = days.compared(value = value)
        val usual = days.usual(value)
        return MeanSeries(
            perDay = perDay,
            mean = mean,
            change = compared.change(threshold, polarity),
            baseline = usual,
            changeVsBaseline = TrendMath.change(compared.current, usual, threshold, polarity),
            changePending = compared.pending,
            baselinePending = days.baselinePending && mean != null,
        )
    }

    /** The day's high can still rise until midnight; the overnight charge belongs to the night. */
    private fun bodyBatteryStats(days: PeriodDays): BodyBatteryStats {
        val high = days.perDay { it.bbHighOrNull() }
        val low = days.perDay { it.bbLowOrNull() }
        val charge = days.perDay { it.bbChargeOrNull() }
        val highCompared = days.compared { it.bbHighOrNull() }
        val chargeCompared = days.comparedNights { it.bbChargeOrNull() }
        return BodyBatteryStats(
            highPerDay = high,
            lowPerDay = low,
            meanHigh = TrendMath.mean(high),
            meanLow = TrendMath.mean(low),
            change = highCompared.change(10.0, Polarity.HigherIsBetter),
            changePending = highCompared.pending,
            chargePerDay = charge,
            meanCharge = TrendMath.mean(charge),
            chargeChange = chargeCompared.change(BB_CHARGE_THRESHOLD, Polarity.HigherIsBetter),
            chargeChangePending = chargeCompared.pending,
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
