// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.model.MaxMetDay
import io.github.saltboard.data.model.MaxMetValue
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.PI
import kotlin.math.sin

/**
 * The VO2max estimates of a [SyntheticAccount]: running every third day, [usual] plus the day's
 * [noise] (0 to 1, by day and salt), or [given] on every day; from [firstDay] on.
 *
 * - Without [QaDataSet.hasVo2Max]: none at all.
 * - [QaDataSet.Vo2MaxOlderThan60Days]: none in the last 75 days.
 * - [QaDataSet.Vo2MaxSixYears]: from 1 March five calendar years back, so in six of them, as often
 *   as for a person who runs once or twice a week: about 45 a year, 1 to 15 days apart. They rise
 *   by 6 to the usual value, with better and worse months on the way. Also four cycling estimates
 *   two and a half years back.
 * - [QaDataSet.Vo2MaxUnevenYears]: from December three calendar years back, every third day of the
 *   months in [inUnevenYears].
 */
class SyntheticVo2(
    private val dataSet: QaDataSet,
    private val today: LocalDate,
    firstDay: LocalDate,
    private val usual: Double,
    private val given: Double?,
    private val noise: (LocalDate, Int) -> Double,
) {
    private val changes = SyntheticChanges(dataSet, today)
    private val sixYears = dataSet == QaDataSet.Vo2MaxSixYears
    private val first: LocalDate = when {
        sixYears -> LocalDate.of(today.year - YEARS_BACK, 3, 1)
        dataSet == QaDataSet.Vo2MaxUnevenYears -> LocalDate.of(today.year - 3, 12, 1)
        else -> firstDay
    }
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
        .filter { dataSet.hasVo2Max && !it.isBefore(first) && !it.isAfter(last) }
        .mapNotNull { day ->
            val run = if (hasRun(day)) value(day, given ?: running(day)) else null
            val ride = if (day in rides) {
                value(day, usual + RIDE_RISE + noise(day, SALT_VALUE))
            } else {
                null
            }
            MaxMetDay(generic = run, cycling = ride).takeIf { run != null || ride != null }
        }

    private fun value(day: LocalDate, precise: Double) =
        MaxMetValue("$day", vo2MaxPreciseValue = precise, vo2MaxValue = precise)

    /** One day in each [RUN_BLOCK_DAYS], a different one every time; else every third day. */
    private fun hasRun(day: LocalDate): Boolean {
        if (dataSet == QaDataSet.Vo2MaxUnevenYears && !inUnevenYears(day)) return false
        if (!sixYears) return day.toEpochDay() % EVERY == 0L
        val offset = ChronoUnit.DAYS.between(first, day) % RUN_BLOCK_DAYS
        val block = day.minusDays(offset)
        return offset == (noise(block, SALT_DAY) * RUN_BLOCK_DAYS).toLong() % RUN_BLOCK_DAYS
    }

    /** Three weeks of the first year, and the second one without April to October. */
    private fun inUnevenYears(day: LocalDate): Boolean = when (today.year - day.year) {
        3 -> day.dayOfMonth <= FIRST_WEEKS_DAYS
        2 -> day.monthValue !in BREAK_MONTHS
        else -> true
    }

    private fun running(day: LocalDate): Double {
        if (!sixYears) return usual + changes.vo2Max(day) + noise(day, SALT_VALUE)
        val share = ChronoUnit.DAYS.between(first, day).toDouble() /
            ChronoUnit.DAYS.between(first, today)
        // Zero at both ends, so the whole rise stays [RISE].
        val form = FORM * sin(FORM_WAVES * 2 * PI * share)
        return usual + RISE * (share - 1) + form + SPREAD * noise(day, SALT_VALUE)
    }

    private companion object {
        const val EVERY = 3L
        const val GAP_DAYS = 75L
        const val YEARS_BACK = 5
        const val RISE = 6.0
        const val RUN_BLOCK_DAYS = 8L

        /** Better and worse months: how much and how often over the six years. */
        const val FORM = 0.8
        const val FORM_WAVES = 4.5

        /** How far apart two estimates of the same week can be. */
        const val SPREAD = 0.8
        const val SALT_VALUE = 16
        const val SALT_DAY = 17
        const val FIRST_WEEKS_DAYS = 21
        val BREAK_MONTHS = 4..10
        const val RIDES = 4L
        const val RIDES_BACK_DAYS = 900L
        const val RIDE_EVERY = 9L
        const val RIDE_RISE = 3.0
    }
}
