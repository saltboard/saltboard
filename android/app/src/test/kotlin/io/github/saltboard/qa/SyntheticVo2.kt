// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.model.MaxMetDay
import io.github.saltboard.data.model.MaxMetValue
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * The VO2max estimates of a [SyntheticAccount]: running every third day, [usual] plus the day's
 * [noise] (0 to 1), or [given] on every day; from [firstDay] on.
 *
 * - [QaDataSet.Vo2MaxOlderThan60Days]: none in the last 75 days.
 * - [QaDataSet.Vo2MaxSixYears]: from 1 March five calendar years back, so in six of them, starting 6
 *   below the usual value and rising to it, and four cycling estimates two and a half years back.
 */
class SyntheticVo2(
    private val dataSet: QaDataSet,
    private val today: LocalDate,
    firstDay: LocalDate,
    private val usual: Double,
    private val given: Double?,
    private val noise: (LocalDate) -> Double,
) {
    private val sixYears = dataSet == QaDataSet.Vo2MaxSixYears
    private val first: LocalDate =
        if (sixYears) LocalDate.of(today.year - YEARS_BACK, 3, 1) else firstDay
    private val last: LocalDate = if (dataSet == QaDataSet.Vo2MaxOlderThan60Days) {
        today.minusDays(GAP_DAYS + 1)
    } else {
        today
    }

    private val rides: Set<LocalDate> = if (sixYears) {
        (0L until RIDES).map { today.minusDays(RIDES_BACK_DAYS + it * RIDE_EVERY) }.toSet()
    } else {
        emptySet()
    }

    /** The days of [range] with an estimate, oldest first. */
    fun days(range: DateRange): List<MaxMetDay> = range.days()
        .filter { !it.isBefore(first) && !it.isAfter(last) }
        .mapNotNull { day ->
            val run = if (day.toEpochDay() % EVERY ==
                0L
            ) {
                value(day, given ?: running(day))
            } else {
                null
            }
            val ride = if (day in rides) value(day, usual + RIDE_RISE + noise(day)) else null
            MaxMetDay(generic = run, cycling = ride).takeIf { run != null || ride != null }
        }

    private fun value(day: LocalDate, precise: Double) =
        MaxMetValue("$day", vo2MaxPreciseValue = precise, vo2MaxValue = precise)

    private fun running(day: LocalDate): Double {
        val rise = if (sixYears) {
            val share = ChronoUnit.DAYS.between(first, day).toDouble() /
                ChronoUnit.DAYS.between(first, today)
            RISE * (share - 1)
        } else {
            0.0
        }
        return usual + rise + noise(day)
    }

    private companion object {
        const val EVERY = 3L
        const val GAP_DAYS = 75L
        const val YEARS_BACK = 5
        const val RISE = 6.0
        const val RIDES = 4L
        const val RIDES_BACK_DAYS = 900L
        const val RIDE_EVERY = 9L
        const val RIDE_RISE = 3.0
    }
}
