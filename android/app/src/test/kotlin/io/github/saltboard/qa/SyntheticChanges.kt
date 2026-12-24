// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import io.github.saltboard.data.model.GoalValueV2
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * What makes the last weeks of [QaDataSet.ChangingMonths] differ from the time before, so that Me
 * has every group of "Over the last months" and both references; the other data sets stay level.
 *
 * - better: VO2max and fitness age over 90 days, the intensity minutes of the last weeks, which
 *   still are below the reference;
 * - higher: the steps; lower: the sleep, below its reference;
 * - steady: the resting heart rate; the HRV is not balanced on every fifth day.
 */
class SyntheticChanges(private val dataSet: QaDataSet, private val today: LocalDate) {
    private val changes = dataSet == QaDataSet.ChangingMonths

    /** Five weeks: the 28 days, and the four full weeks before the running one. */
    private fun isRecent(date: LocalDate) =
        ChronoUnit.DAYS.between(date, today) < RECENT_WEEKS * DAYS_A_WEEK

    private fun isLastQuarter(date: LocalDate) = ChronoUnit.DAYS.between(date, today) < QUARTER

    /** Factor of the steps: more in the last weeks, and in summer more than in winter. */
    fun steps(date: LocalDate): Double = when {
        !changes -> 1.0
        isRecent(date) -> 1.3
        else -> 0.9 + SEASON * (6 - kotlin.math.abs(date.monthValue - 6))
    }

    /** Factor of the intensity minutes: under 150 a week, but more than before. */
    fun intensity(date: LocalDate): Double = when {
        !changes -> 1.0
        isRecent(date) -> 0.42
        else -> 0.28
    }

    /** Seconds of sleep more or less. */
    fun sleep(date: LocalDate): Int = if (changes && isRecent(date)) -SHORTER_NIGHT else 0

    /** Added to the VO2max of a day. */
    fun vo2Max(date: LocalDate): Double = if (changes && !isLastQuarter(date)) -1.6 else 0.0

    /** Added to Garmin's fitness age. */
    fun fitnessAge(date: LocalDate): Double = if (changes && !isLastQuarter(date)) 1.4 else 0.0

    /** Garmin's [status] of the day. */
    fun hrvStatus(date: LocalDate, status: String): String =
        if (changes && date.toEpochDay() % 5 == 0L) "UNBALANCED" else status

    /** 3 to 13 floors by the day's [noise]; null for a watch without a barometer. */
    fun floors(noise: Double): GoalValueV2? = if (dataSet == QaDataSet.NoFloors) {
        null
    } else {
        GoalValueV2(value = 3.0 + (10 * noise).toInt(), goal = 10.0)
    }

    private companion object {
        const val RECENT_WEEKS = 5
        const val DAYS_A_WEEK = 7
        const val QUARTER = 90
        const val SHORTER_NIGHT = 35 * 60
        const val SEASON = 0.03
    }
}
