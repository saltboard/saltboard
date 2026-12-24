// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.me

import io.github.saltboard.data.model.DailySleep
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.model.FitnessAge
import io.github.saltboard.data.model.GoalValueV2
import io.github.saltboard.data.model.HeartRateV2
import io.github.saltboard.data.model.HrvSummary
import io.github.saltboard.data.model.MaxMetDay
import io.github.saltboard.data.model.MaxMetValue
import io.github.saltboard.data.model.MovementV2
import io.github.saltboard.data.model.WeightEntry
import java.time.LocalDate
import java.time.ZoneOffset

/** Synthetic answers of Garmin for the tests of Me. */
internal object MeFixtures {
    /** The [count] days up to [last], oldest first. */
    fun daysUpTo(last: LocalDate, count: Int): List<LocalDate> =
        (count - 1L downTo 0L).map { last.minusDays(it) }

    fun day(date: LocalDate, steps: Int = 6_000, restingHr: Int = 50) = DailySummaryV2(
        calendarDate = "$date",
        heartRate = HeartRateV2(restingValue = restingHr),
        movement = MovementV2(steps = GoalValueV2(value = steps.toDouble())),
        includesWellnessData = true,
    )

    fun night(date: LocalDate, seconds: Int = 27_000) =
        DailySleep(calendarDate = "$date", sleepTimeSeconds = seconds)

    fun hrv(date: LocalDate, status: String? = "BALANCED", ms: Int? = 44) =
        HrvSummary(calendarDate = "$date", lastNightAvg = ms, status = status)

    fun run(date: LocalDate, vo2Max: Double) = MaxMetDay(generic = estimate(date, vo2Max))

    fun ride(date: LocalDate, vo2Max: Double) = MaxMetDay(cycling = estimate(date, vo2Max))

    private fun estimate(date: LocalDate, vo2Max: Double) =
        MaxMetValue("$date", vo2MaxPreciseValue = vo2Max)

    val AGE = FitnessAge(fitnessAge = 35.4, chronologicalAge = 41, achievableFitnessAge = 32.0)

    fun weighIn(date: LocalDate, kg: Double, bodyFat: Double? = null) = WeightEntry(
        calendarDate = "$date",
        date = date.atTime(7, 0).toInstant(ZoneOffset.UTC).toEpochMilli(),
        weight = kg * 1_000,
        bodyFat = bodyFat,
    )
}
