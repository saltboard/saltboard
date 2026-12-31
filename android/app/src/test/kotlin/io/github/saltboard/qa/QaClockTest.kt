// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import androidx.compose.ui.input.key.type
import io.github.saltboard.core.metric.Vo2Blocks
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
        val clock = QaClock.ofRender(QaDataSet.TypicalDay)
        assertTrue(clock.today() in before..SystemAppClock.today())
        assertEquals(LocalTime.of(15, 42), clock.localTime())
        assertEquals(SystemAppClock.zone, clock.zone)
    }

    @Test
    fun aRenderCanShowAnotherDay() {
        val date = LocalDate.of(2026, 11, 28)
        val clock = QaClock.ofRender(QaDataSet.TypicalDay, date = date)
        assertEquals(date, clock.today())
        assertEquals(LocalTime.of(15, 42), clock.localTime())
        val early = QaClock.ofRender(QaDataSet.TypicalDay, LocalTime.of(6, 30), date)
        assertEquals(date.atTime(6, 30), early.today().atTime(early.localTime()))
        // The day a data set is about is the one near the chosen date.
        val monday = QaClock.ofRender(QaDataSet.FirstDayOfWeek, date = date)
        assertEquals(LocalDate.of(2026, 11, 23), monday.today())
    }

    /** The first `date` keeps every data set inside the years that the app reads. */
    @Test
    fun noDataIsOlderThanTheAppReads() {
        val day = QaSystemSettings.EARLIEST_DATE
        for (dataSet in QaDataSet.entries) {
            val account = SyntheticAccount(dataSet, QaClock.ofRender(dataSet, date = day))
            val before = DateRange(day.minusYears(10), Vo2Blocks.OLDEST.minusDays(1))
            assertTrue(dataSet.key, account.maxMetrics(before).isEmpty())
            assertFalse(dataSet.key, account.firstDay.isBefore(Vo2Blocks.OLDEST))
        }
    }

    /** At any time of day the account has the day's numbers so far and no activity to come. */
    @Test
    fun aRenderCanShowAnotherTimeOfDay() = runTest {
        for (time in listOf(LocalTime.MIDNIGHT, LocalTime.of(6, 30), LocalTime.of(23, 59))) {
            val clock = QaClock.ofRender(QaDataSet.TypicalDay, time)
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
            QaClock.ofRender(QaDataSet.TypicalDay),
            QaClock.ofRender(QaDataSet.TypicalDay, date = LocalDate.of(2024, 2, 29)),
            QaClock.ofRender(QaDataSet.TypicalDay, date = QaSystemSettings.EARLIEST_DATE),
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
