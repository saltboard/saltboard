// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import io.github.saltboard.core.time.AppClock
import io.github.saltboard.core.time.SystemAppClock
import io.github.saltboard.testing.FakeClock
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * The clocks of the app with synthetic data: they stand still at 15:42, when today has data for
 * every card and its activity is over. One of them goes to both the [SyntheticAccount] and the
 * [QaContainer], so the data, the ViewModels and the composables agree on the time.
 */
object QaClock {
    private val TIME: LocalTime = LocalTime.of(15, 42)

    /**
     * The clock of tests: a fixed Thursday, so a test sees the same data whenever it runs. The
     * sport of [QaDataSet.TypicalDay]'s newest activity changes with the date; here it is a run.
     */
    val Test: AppClock = at(LocalDate.of(2026, 12, 17), ZoneId.of("UTC"))

    /**
     * The clock of QA renders: today's real date, so the images show current dates, or the day near
     * it that [dataSet] is about ([seenOn]).
     */
    fun ofToday(dataSet: QaDataSet): AppClock =
        at(dataSet.seenOn(SystemAppClock.today()), SystemAppClock.zone)

    private fun at(date: LocalDate, zone: ZoneId): AppClock =
        FakeClock(date, date.atTime(TIME).atZone(zone).toInstant().toEpochMilli(), zone)
}
