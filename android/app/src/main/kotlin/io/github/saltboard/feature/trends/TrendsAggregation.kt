// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.MetricChange
import io.github.saltboard.core.metric.activityTotals
import io.github.saltboard.core.stats.TrendMath
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.repository.Part
import java.time.LocalDate

/*
 * Pure aggregation for the Trends screen (health.md section 2). No Android types here so that
 * everything is covered by JVM unit tests (TrendsAggregationTest).
 *
 * Rules:
 * - Missing is not zero: null values (and 0 steps, which means the watch was not worn) are left out
 *   of averages and charts.
 * - Unknown is not empty: a part that failed ([FailedParts]) makes its cards show their failure,
 *   and no comparison or total is built from it.
 * - Averages and comparisons count completed days only ([Headline], [PeriodComparison]): an
 *   unfinished today would read as a fall. Totals and charts show today, and say so.
 * - Baselines ("your usual") are the 28 days before the period and need at least 14 valid days.
 */

internal fun DailySummaryV2.stepsOrNull(): Double? = movement?.steps?.value?.takeIf { it > 0.0 }
internal fun DailySummaryV2.distanceOrNull(): Double? =
    movement?.steps?.distanceInMeters?.takeIf { it > 0.0 }
internal fun DailySummaryV2.activeKcalOrNull(): Double? = calories?.burnedActive
internal fun DailySummaryV2.intensityOrNull(): Double? = intensityMinutes?.total?.toDouble()
internal fun DailySummaryV2.restingHrOrNull(): Double? =
    heartRate?.restingValue?.takeIf { it > 0 }?.toDouble()
internal fun DailySummaryV2.stressOrNull(): Double? =
    stress?.avgLevel?.takeIf { it >= 0 }?.toDouble()
internal fun DailySummaryV2.bbHighOrNull(): Double? = bodyBattery?.maxValue?.toDouble()
internal fun DailySummaryV2.bbLowOrNull(): Double? = bodyBattery?.minValue?.toDouble()

object TrendsAggregator {
    /**
     * The summary of the page of [parts], built from whatever has arrived: a pending part counts
     * as no data and is listed in [TrendsSummary.pending]; the comparison with the period before is
     * built only once all its parts have settled (its rows would jump otherwise).
     */
    fun summarize(period: TrendsPeriod, parts: TrendsParts, today: LocalDate): TrendsSummary {
        val current = parts.current
        val previous = parts.previous
        val pending = parts.pending
        val baselineDays = parts.baseline?.valueOrNull
        val range = current.range
        val days = range.days()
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
        val nights = NightsCompared(comparison, parts)
        val steps = stepsStats(periodDays, cur, days)
        val activities = activityStats(days, current.activities?.valueOrNull)
        val summary = TrendsSummary(
            period = period,
            range = range,
            days = days,
            today = today,
            isComplete = isComplete,
            steps = steps,
            distance = sumStats(periodDays) { it.distanceOrNull() },
            activeKcal = sumStats(periodDays) { it.activeKcalOrNull() },
            intensity = intensityStats(period, periodDays, cur),
            restingHr = meanSeries(periodDays, DetailMetric.HeartRate) { it.restingHrOrNull() },
            stress = meanSeries(periodDays, DetailMetric.Stress) { it.stressOrNull() },
            sleep = sleepStats(days, nights.sleep),
            hrv = hrvStats(days, nights.hrv),
            bodyBattery = BodyBatteryStats(
                meanSeries(periodDays, DetailMetric.BodyBattery) { it.bbHighOrNull() },
                periodDays.headline(periodDays.perDay { it.bbLowOrNull() }),
            ),
            activities = activities,
            weight = weighIn(current.weight?.valueOrNull, minOf(range.endInclusive, today)),
            failed = failedParts(parts),
            baselineHasData = baselineDays?.any { it.hasWellnessData },
            pending = pending,
            hintReady = HINT_INPUTS.none { it in pending },
        )
        val completed = summary.comparedDays ?: return summary
        if (comparedInputs(isComplete).any { it in pending }) {
            return summary.copy(changesPending = true)
        }
        val compared = buildMap {
            put(ComparedKind.Steps, periodDays.compared { it.stepsOrNull() })
            intensityCompared(period, periodDays, isComplete)
                ?.let { put(ComparedKind.Intensity, it) }
            if (isComplete) {
                activityTimeCompared(range, parts)?.let { put(ComparedKind.ActivityTime, it) }
            }
            put(ComparedKind.Sleep, nights.sleepCompared)
            put(ComparedKind.RestingHr, periodDays.compared { it.restingHrOrNull() })
            put(ComparedKind.Hrv, nights.hrvCompared)
            put(ComparedKind.BodyBattery, periodDays.compared { it.bbHighOrNull() })
            put(ComparedKind.Stress, periodDays.compared { it.stressOrNull() })
        }
        // "Much like the week before" is only said when everything was compared.
        val unknown = comparedInputs(isComplete).any { parts.part(it) is Part.Failed }
        // An empty period has its hint card; "0 min of activity" would say nothing more.
        val changes = PeriodChanges.of(compared, completed)
            ?.takeUnless { summary.isEmpty || (unknown && it.rows.isEmpty()) }
        return summary.copy(changes = changes)
    }

    /**
     * The summary of the [period] page of [range] before any of its parts has arrived: every
     * card shows its own skeleton (the calendar with the month's rows), so an uncached page looks
     * like the page it turns into (#144).
     */
    fun loading(period: TrendsPeriod, range: DateRange, today: LocalDate): TrendsSummary =
        summarize(period, TrendsParts.of(period, range), today)

    /**
     * The inputs that decide whether the period is empty ([TrendsSummary.isEmpty]) and whether its
     * user is new.
     */
    private val HINT_INPUTS = TrendsInput.own + TrendsInput.Baseline

    /** The parts the comparison card reads; the activities only of a closed period. */
    private fun comparedInputs(isComplete: Boolean): List<TrendsInput> = listOf(
        TrendsInput.Days,
        TrendsInput.PreviousDays,
        TrendsInput.Sleep,
        TrendsInput.PreviousSleep,
        TrendsInput.Hrv,
        TrendsInput.PreviousHrv,
    ) + if (isComplete) {
        listOf(TrendsInput.Activities, TrendsInput.PreviousActivities)
    } else {
        emptyList()
    }

    /**
     * The intensity minutes that are compared: the totals of two finished weeks (a running week's
     * total is not comparable with a full one), or a month's average per week over its completed
     * days, from the first seven on, when the tile shows it too.
     */
    private fun intensityCompared(
        period: TrendsPeriod,
        days: PeriodDays,
        isComplete: Boolean,
    ): Compared? = when {
        period == TrendsPeriod.Month ->
            days.compared({ perWeekAverage(TrendMath.sum(it), it.size) }) { it.intensityOrNull() }
                .takeIf { it.days != null && it.days.range.dayCount >= DAYS_A_WEEK }

        isComplete -> days.compared(TrendMath::sum) { it.intensityOrNull() }

        else -> null
    }

    /** The time of the activities of two finished periods; null when either list failed. */
    private fun activityTimeCompared(range: DateRange, parts: TrendsParts): Compared? {
        val shown = parts.current.activities?.valueOrNull ?: return null
        val before = parts.previous.activities?.valueOrNull ?: return null
        return Compared(
            shown.activityTotals().durationS,
            before.activityTotals().durationS,
            ComparedDays(range),
        )
    }

    /** The shown period's parts that failed: their cards, the "partial data" note, the hint. */
    private fun failedParts(parts: TrendsParts): FailedParts = FailedParts(
        parts.failed,
        error = TrendsInput.own.firstNotNullOfOrNull { parts.part(it)?.errorOrNull },
    )

    /** Total divided by the number of weeks in [dayCount] days; null without data or days. */
    fun perWeekAverage(total: Double?, dayCount: Int): Double? =
        if (total == null || dayCount <= 0) null else total / (dayCount / DAYS_A_WEEK)

    private fun List<DailySummaryV2>.byDate(): Map<LocalDate, DailySummaryV2> =
        mapNotNull { d -> TrendMath.parseDate(d.calendarDate)?.let { it to d } }.toMap()

    /** Steps of [days], the period's calendar days, with Garmin's records in [records]. */
    private fun stepsStats(
        periodDays: PeriodDays,
        records: Map<LocalDate, DailySummaryV2>,
        days: List<LocalDate>,
    ): StepsStats {
        val perDay = periodDays.perDay { it.stepsOrNull() }
        // Garmin can change the goal from day to day: each day counts against its own.
        val goals = periodDays.holding { it.movement?.steps?.goal?.takeIf { goal -> goal > 0 } }
        val atGoal = perDay.zip(goals) { steps, goal ->
            if (steps == null || goal == null) null else steps >= goal
        }
        val completed = periodDays.completed(atGoal).filterNotNull()
        val todayAtGoal = periodDays.today(atGoal) == true
        val compared = periodDays.compared { it.stepsOrNull() }
        return StepsStats(
            perDay = perDay,
            headline = periodDays.headline(perDay),
            total = TrendMath.sum(perDay),
            todayInTotal = periodDays.today(perDay) != null,
            goals = goals,
            daysAtGoal = completed.count { it } + if (todayAtGoal) 1 else 0,
            goalDays = completed.size + if (todayAtGoal) 1 else 0,
            todayAtGoal = todayAtGoal,
            change = compared.change(DetailMetric.Steps),
            changeDays = compared.days,
            changePending = compared.pending,
            zeroDays = days.map { records[it]?.movement?.steps?.value == 0.0 },
        )
    }

    private fun sumStats(days: PeriodDays, value: (DailySummaryV2) -> Double?): SumStats {
        val perDay = days.perDay(value)
        return SumStats(perDay, TrendMath.sum(perDay), days.headline(perDay))
    }

    private fun intensityStats(
        period: TrendsPeriod,
        days: PeriodDays,
        records: Map<LocalDate, DailySummaryV2>,
    ): IntensityStats {
        val perDay = days.perDay { it.intensityOrNull() }
        val completed = days.completed(perDay)
        val total = TrendMath.sum(perDay)
        val aWeek = perWeekAverage(TrendMath.sum(completed), completed.size)
        val perWeek = when {
            period == TrendsPeriod.Week -> null
            aWeek != null && completed.size >= DAYS_A_WEEK -> Headline(aWeek, completed.size, false)
            else -> total?.let { Headline(it, completed.size, soFar = true) }
        }
        return IntensityStats(
            perDay,
            total,
            perWeek,
            weeklyGoal = records.toSortedMap().values.mapNotNull { it.intensityMinutes?.goal }
                .lastOrNull { it > 0 } ?: TrendMath.WHO_WEEKLY_INTENSITY_MINUTES,
            vigorous = if (period == TrendsPeriod.Week) vigorousMinutes(days, perDay) else null,
        )
    }

    /**
     * The vigorous minutes of the days that have a total in [totals]; null when one of them does
     * not say how many it had, as a part of the sum would pass for all of it.
     */
    private fun vigorousMinutes(days: PeriodDays, totals: List<Double?>): Int? {
        val counted = days.perDay { it.intensityMinutes?.vigorous?.toDouble() }
            .filterIndexed { i, _ -> totals[i] != null }
        return if (null in counted) null else TrendMath.sum(counted)?.toInt()
    }

    /** A daily measurement against the person's usual, by the threshold of [metric]. */
    private fun meanSeries(
        days: PeriodDays,
        metric: DetailMetric,
        value: (DailySummaryV2) -> Double?,
    ): MeanSeries {
        val perDay = days.perDay(value)
        val headline = days.headline(perDay)
        val average = headline?.takeIf { !it.soFar }?.value
        val usual = days.usual(value)
        return MeanSeries(
            perDay = perDay,
            headline = headline,
            usual = usual,
            againstUsual = MetricChange.of(
                metric,
                average?.let { MetricChange.shown(metric, it) },
                usual?.let { MetricChange.shown(metric, it) },
            )?.change?.direction,
            usualPending = days.baselinePending && average != null,
        )
    }

    private const val DAYS_A_WEEK = 7.0
}
