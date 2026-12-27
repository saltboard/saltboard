// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import androidx.compose.ui.input.key.type
import io.github.saltboard.core.time.AppClock
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.time.SystemAppClock
import io.github.saltboard.core.time.localTime
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The app with synthetic data shows one time of day, whatever the real one is (#333). */
class QaClockTest {
    @Test
    fun aRenderShowsTheRealDateAtTheFixedTime() {
        val before = SystemAppClock.today()
        val clock = QaClock.ofToday(QaDataSet.TypicalDay)
        assertTrue(clock.today() in before..SystemAppClock.today())
        assertEquals(LocalTime.of(15, 42), clock.localTime())
        assertEquals(SystemAppClock.zone, clock.zone)
    }

    /** At any time of day the account has the day's numbers so far and no activity to come. */
    @Test
    fun aRenderCanShowAnotherTimeOfDay() = runTest {
        for (time in listOf(LocalTime.MIDNIGHT, LocalTime.of(6, 30), LocalTime.of(23, 59))) {
            val clock = QaClock.ofToday(QaDataSet.TypicalDay, time)
            assertEquals(time, clock.localTime())
            val account = SyntheticAccount(QaDataSet.TypicalDay, clock)
            assertEquals(clock.nowMillis(), account.nowMillis)
            val now = clock.today().atTime(time)
            assertFalse("$time", account.activities.first().start.isAfter(now))
            val repository = SyntheticGarminRepository(account, QaState.Loaded)
            assertNotNull("$time", repository.dailySummary(clock.today()))
            assertNotNull("$time", repository.heartRate(clock.today()))
        }
    }

    @Test
    fun theAccountAndTheAgeOfItsDataFollowTheClock() = runTest {
        for (clock in listOf(
            QaClock.Test,
            QaClock.ofToday(QaDataSet.TypicalDay),
        )) {
            assertFollows(clock)
        }
    }

    /** After midnight the app is ten minutes into its day, and the data is that of the evening. */
    @Test
    fun afterMidnightTheDataIsFromTheEveningBefore() {
        val app = QaClock.inState(QaClock.Test, QaState.AfterMidnight)
        val data = QaClock.ofData(QaClock.Test, QaState.AfterMidnight)
        assertEquals(QaClock.Test.today(), app.today())
        assertEquals(app.today().minusDays(1), data.today())
        assertEquals(90 * 60_000L, app.nowMillis() - data.nowMillis())
        for (state in QaState.entries - QaState.AfterMidnight) {
            assertEquals(QaClock.Test, QaClock.inState(QaClock.Test, state))
            assertEquals(QaClock.Test, QaClock.ofData(QaClock.Test, state))
        }
    }

    @Test
    fun aDataSetAboutADayIsSeenOnThatDay() {
        for (day in DateRange(LocalDate.of(2026, 1, 1), LocalDate.of(2027, 12, 31)).days()) {
            val monday = QaDataSet.FirstDayOfWeek.seenOn(day)
            assertEquals(DateRange.isoWeek(day).start, monday)
            val last = QaDataSet.SixRowMonth.seenOn(day)
            assertFalse("$day", last.isAfter(day))
            val rows = DateRange.month(last).days().map { DateRange.isoWeek(it) }.distinct().size
            assertEquals("$day", 6, rows)
            assertEquals(last, DateRange.month(last).endInclusive)
        }
        val today = LocalDate.of(2026, 12, 17)
        assertEquals(LocalDate.of(2026, 11, 30), QaDataSet.SixRowMonth.seenOn(today))
        assertEquals(today, QaDataSet.TypicalDay.seenOn(today))
    }

    @Test
    fun theNewestActivityOfTheTestDayIsARun() {
        val newest = SyntheticAccount(QaDataSet.TypicalDay, QaClock.Test).activities.first()
        assertEquals(SyntheticActivityKind.Running, newest.type)
    }

    private suspend fun assertFollows(clock: AppClock) {
        val account = SyntheticAccount(QaDataSet.TypicalDay, clock)
        assertEquals(clock.today(), account.today)
        assertEquals(clock.nowMillis(), account.nowMillis)
        // Today's activity is over, so every screen has one to show.
        assertEquals(account.today, account.activities.first().start.toLocalDate())
        val fetched = SyntheticGarminRepository(account, QaState.Loaded)
            .withDataAge { account.today }
        assertEquals(clock.nowMillis() - 2 * 60_000L, fetched.updatedAtMillis)
    }
}
