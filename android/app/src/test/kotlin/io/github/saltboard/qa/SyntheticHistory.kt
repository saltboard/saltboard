// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import java.time.LocalDate

/*
 * How long the account of a data set has existed, and what its watch cannot say yet or at all.
 */

/** The first day with data on [today]: after it for an account without any. */
internal fun QaDataSet.firstDay(today: LocalDate): LocalDate = when (this) {
    QaDataSet.EmptyAccount -> today.plusDays(1)
    QaDataSet.NineDays -> today.minusDays(NINE_DAYS)
    QaDataSet.ThreeWeeks -> today.minusDays(THREE_WEEKS - 1)
    QaDataSet.FiveMonths -> today.minusMonths(FIVE_MONTHS)
    QaDataSet.OneYear -> today.minusYears(1)
    QaDataSet.FourteenMonths -> today.minusMonths(FOURTEEN_MONTHS)
    QaDataSet.ChangingMonths -> today.minusMonths(OVER_THREE_YEARS)
    else -> today.minusYears(HISTORY_YEARS)
}

/** An account in its first weeks: Garmin gives no fitness age yet. */
internal val QaDataSet.isNew: Boolean
    get() = this == QaDataSet.NineDays || this == QaDataSet.ThreeWeeks

/** Whether the account has VO2max estimates: not before the first run, nor on every watch. */
internal val QaDataSet.hasVo2Max: Boolean
    get() = this != QaDataSet.NineDays && this != QaDataSet.NoVo2Max

/** Whether the watch measures the HRV, and Garmin answers for it. */
internal val QaDataSet.hasHrv: Boolean
    get() = this != QaDataSet.PartlyLoadedPeriod && this != QaDataSet.NoHrv

/** A pool swim of 1,500 m; 1,500 yd for the [newest] one of [QaDataSet.YardPoolSwim]. */
internal fun QaDataSet.poolSwimMeters(newest: Boolean): Double =
    if (newest && this == QaDataSet.YardPoolSwim) 1_371.6 else 1_500.0

private const val FIVE_MONTHS = 5L
private const val FOURTEEN_MONTHS = 14L

/** 36 completed months, all of them whole. */
private const val OVER_THREE_YEARS = 38L

/** Full days before today. */
private const val NINE_DAYS = 9L

/** Days with today: one night short of the HRV status. */
private const val THREE_WEEKS = 20L
private const val HISTORY_YEARS = 3L
