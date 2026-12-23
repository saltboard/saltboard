// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.ActivityType
import io.github.saltboard.data.model.BodyBatteryEventV2
import io.github.saltboard.data.model.BodyBatteryV2
import io.github.saltboard.data.model.CaloriesV2
import io.github.saltboard.data.model.DailySleep
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.model.FitnessAge
import io.github.saltboard.data.model.GoalValueV2
import io.github.saltboard.data.model.HeartRateV2
import io.github.saltboard.data.model.HrvBaseline
import io.github.saltboard.data.model.HrvSummary
import io.github.saltboard.data.model.IntensityMinutesV2
import io.github.saltboard.data.model.MaxMetDay
import io.github.saltboard.data.model.MaxMetValue
import io.github.saltboard.data.model.MovementV2
import io.github.saltboard.data.model.SleepScore
import io.github.saltboard.data.model.SleepScores
import io.github.saltboard.data.model.StressV2
import io.github.saltboard.data.model.WeightEntry
import io.github.saltboard.data.model.WeightHistory
import io.github.saltboard.data.repository.Part
import io.github.saltboard.data.repository.ScreenRequests
import java.io.IOException
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset

/**
 * Synthetic Week/Month pages where every part has data, so every card shows all its lines
 * (change, "usual", legends): the loaded state the skeletons are measured against, and the base
 * the loading-rule tests take parts away from. The totals are more than 10 % higher than in the
 * period before, so their change lines have a number; the other changes are small ("About the same
 * as …"). Values are made up and round.
 */
object TrendsSamples {
    /** A Thursday after [closedWeek]. */
    val today: LocalDate = LocalDate.parse("2026-12-03")

    /** A closed week: totals compare with the week before. */
    val closedWeek: DateRange = DateRange.isoWeek(LocalDate.parse("2026-11-23"))

    /** The week of [today], still running. */
    val runningWeek: DateRange = DateRange.isoWeek(today)

    /** A closed month. */
    val closedMonth: DateRange = DateRange.month(LocalDate.parse("2026-11-01"))

    /** The month of [today], three days in: too early for the Sleep and HRV summary lines. */
    val runningMonth: DateRange = DateRange.month(today)

    /** Every part of the [period] page of [range] with data on each day up to [today]. */
    fun parts(period: TrendsPeriod, range: DateRange, today: LocalDate = this.today): TrendsParts {
        val previous = period.previous(range)
        val baseline = ScreenRequests.periodBaseline(range)
        return TrendsParts(
            current = period(range, shift = 0, today),
            previous = period(previous, shift = 1, today),
            baseline = Part.Loaded(baseline.days().map { day(it, shift = 2) }),
            fitnessAge = Part.Loaded(FitnessAge(fitnessAge = 38.0, chronologicalAge = 42)),
        )
    }

    /** The summary of [parts] as of [today]. */
    fun summary(
        period: TrendsPeriod,
        parts: TrendsParts,
        today: LocalDate = this.today,
    ): TrendsSummary = TrendsAggregator.summarize(period, parts, today)

    /** These parts with the inputs in [pending] still loading. */
    fun TrendsParts.without(vararg pending: TrendsInput): TrendsParts = without(pending.asList())

    /** These parts with the inputs in [pending] still loading. */
    fun TrendsParts.without(pending: Collection<TrendsInput>): TrendsParts =
        pending.fold(this) { p, k ->
            val own = k.periodPart
            if (own == null) {
                when (k) {
                    TrendsInput.Baseline -> p.copy(baseline = null)
                    else -> p.copy(fitnessAge = null)
                }
            } else if (k.ofPrevious) {
                p.copy(previous = p.previous.without(own))
            } else {
                p.copy(current = p.current.without(own))
            }
        }

    /** No connection, as a phone in airplane mode answers a request it has not cached. */
    val offline: GarminException = GarminException.Network(IOException("offline"))

    /** These parts with the inputs in [failed] failed with [error] and nothing cached. */
    fun TrendsParts.failing(
        vararg failed: TrendsInput,
        error: GarminException = offline,
    ): TrendsParts = failed.fold(this) { p, k ->
        val part = Part.Failed(error)
        val own = k.periodPart
        when {
            own == null && k == TrendsInput.Baseline -> p.copy(baseline = part)
            own == null -> p.copy(fitnessAge = part)
            k.ofPrevious -> p.copy(previous = p.previous.failing(own, part))
            else -> p.copy(current = p.current.failing(own, part))
        }
    }

    private fun PeriodParts.failing(part: PeriodPart, failed: Part.Failed): PeriodParts =
        when (part) {
            PeriodPart.Days -> copy(days = failed)
            PeriodPart.Sleep -> copy(sleep = failed)
            PeriodPart.Hrv -> copy(hrv = failed)
            PeriodPart.Activities -> copy(activities = failed)
            PeriodPart.MaxMetrics -> copy(maxMetrics = failed)
            PeriodPart.Weight -> copy(weight = failed)
        }

    private fun PeriodParts.without(part: PeriodPart): PeriodParts = when (part) {
        PeriodPart.Days -> copy(days = null)
        PeriodPart.Sleep -> copy(sleep = null)
        PeriodPart.Hrv -> copy(hrv = null)
        PeriodPart.Activities -> copy(activities = null)
        PeriodPart.MaxMetrics -> copy(maxMetrics = null)
        PeriodPart.Weight -> copy(weight = null)
    }

    /** One period with data on every day up to [today]; [shift] varies the values. */
    private fun period(range: DateRange, shift: Int, today: LocalDate): PeriodParts {
        val days = range.days().filter { !it.isAfter(today) }
        return PeriodParts(
            range = range,
            days = Part.Loaded(days.map { day(it, shift) }),
            sleep = Part.Loaded(days.map { night(it, shift) }),
            hrv = Part.Loaded(days.map { hrv(it, shift) }),
            activities = Part.Loaded(days.take(3).mapIndexed { i, d -> activity(d, i, shift) }),
            maxMetrics = Part.Loaded(listOf(vo2(days.last(), 50.0 - shift))),
            weight = Part.Loaded(WeightHistory(listOf(weighIn(days.last(), shift)), null)),
        )
    }

    private fun vo2(date: LocalDate, value: Double) =
        MaxMetDay(MaxMetValue(calendarDate = "$date", vo2MaxPreciseValue = value))

    private fun weighIn(date: LocalDate, shift: Int) =
        WeightEntry(calendarDate = "$date", date = 1L, weight = 80_000.0 + shift * 500)

    private fun day(date: LocalDate, shift: Int) = DailySummaryV2(
        calendarDate = "$date",
        movement = MovementV2(
            steps = GoalValueV2(
                value = 9_000.0 - shift * 1_500,
                goal = 8_000.0,
                distanceInMeters = 7_000.0 - shift * 1_000,
            ),
        ),
        calories = CaloriesV2(burnedActive = 600.0 - shift * 80),
        heartRate = HeartRateV2(restingValue = 52 + shift),
        intensityMinutes = IntensityMinutesV2(goal = 150, moderate = 20, vigorous = 10 - shift * 2),
        stress = StressV2(avgLevel = 30 + shift),
        bodyBattery = BodyBatteryV2(
            maxValue = 80 - shift,
            minValue = 20 + shift,
            activityEvents = listOf(BodyBatteryEventV2("SLEEP", 50 - shift * 12)),
        ),
        includesWellnessData = true,
    )

    /** A night ending on [date]: in bed at 23:00 the evening before, half an hour awake. */
    private fun night(date: LocalDate, shift: Int): DailySleep {
        val seconds = 7 * 3600 + 600 - shift * 300
        val bed = date.minusDays(1).atTime(23, 0)
        return DailySleep(
            calendarDate = "$date",
            sleepTimeSeconds = seconds,
            sleepScores = SleepScores(
                overall = SleepScore(value = 80 - shift, qualifierKey = "GOOD"),
            ),
            sleepStartTimestampLocal = localMillis(bed),
            sleepEndTimestampLocal = localMillis(bed.plusSeconds(seconds + 1800L)),
        )
    }

    /** Garmin's local timestamps: the wall-clock time written as if it were UTC. */
    private fun localMillis(time: LocalDateTime): Long =
        time.toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun hrv(date: LocalDate, shift: Int) = HrvSummary(
        calendarDate = "$date",
        weeklyAvg = 45 - shift,
        lastNightAvg = 46 - shift,
        status = "BALANCED",
        baseline = HrvBaseline(balancedLow = 38, balancedUpper = 52),
    )

    private fun activity(date: LocalDate, index: Int, shift: Int) = ActivityListItem(
        activityId = 1_000L + index + shift * 10,
        activityType = ActivityType(typeKey = if (index == 0) "running" else "cycling"),
        duration = 1_800.0 + index * 600 - shift * 300,
        startTimeLocal = "$date 07:00:00",
    )
}
