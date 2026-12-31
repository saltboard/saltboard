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
 * every card and its activity is over, or at the day and time that a render asks for. One of them
 * goes to both the [SyntheticAccount] and the [QaContainer], so the data, the ViewModels and the
 * composables agree on the time. In the state [QaState.AfterMidnight] the app has moved on into
 * the next day ([inState]) and the data is that of the evening before ([ofData]).
 */
object QaClock {
    private val TIME: LocalTime = LocalTime.of(15, 42)
    private val AFTER_MIDNIGHT: LocalTime = LocalTime.of(0, 10)
    private val EVENING_BEFORE: LocalTime = LocalTime.of(22, 40)

    /**
     * The clock of tests: a fixed Thursday, so a test sees the same data whenever it runs. The
     * sport of [QaDataSet.TypicalDay]'s newest activity changes with the date; here it is a run.
     */
    val Test: AppClock = at(LocalDate.of(2026, 12, 17), ZoneId.of("UTC"))

    /**
     * The clock of QA renders: [date], or today's real one, so the images show current dates, or
     * the day near it that [dataSet] is about ([seenOn]), at [time] or the usual one.
     */
    fun ofRender(dataSet: QaDataSet, time: LocalTime? = null, date: LocalDate? = null): AppClock =
        at(dataSet.seenOn(date ?: SystemAppClock.today()), SystemAppClock.zone, time ?: TIME)

    /** The app's clock in [state] on the day of the [usual] one. */
    fun inState(usual: AppClock, state: QaState): AppClock = if (state == QaState.AfterMidnight) {
        at(usual.today(), usual.zone, AFTER_MIDNIGHT)
    } else {
        usual
    }

    /** The time the phone read its data at, for an app whose usual clock is [usual]. */
    fun ofData(usual: AppClock, state: QaState): AppClock = if (state == QaState.AfterMidnight) {
        at(usual.today().minusDays(1), usual.zone, EVENING_BEFORE)
    } else {
        usual
    }

    private fun at(date: LocalDate, zone: ZoneId, time: LocalTime = TIME): AppClock =
        FakeClock(date, date.atTime(time).atZone(zone).toInstant().toEpochMilli(), zone)
}
