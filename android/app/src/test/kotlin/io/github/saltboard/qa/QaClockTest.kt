// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import io.github.saltboard.core.time.AppClock
import io.github.saltboard.core.time.SystemAppClock
import io.github.saltboard.core.time.localTime
import java.time.LocalTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The app with synthetic data shows one time of day, whatever the real one is (#333). */
class QaClockTest {
    @Test
    fun aRenderShowsTheRealDateAtTheFixedTime() {
        val before = SystemAppClock.today()
        val clock = QaClock.ofToday()
        assertTrue(clock.today() in before..SystemAppClock.today())
        assertEquals(LocalTime.of(15, 42), clock.localTime())
        assertEquals(SystemAppClock.zone, clock.zone)
    }

    @Test
    fun theAccountAndTheAgeOfItsDataFollowTheClock() = runTest {
        for (clock in listOf(QaClock.Test, QaClock.ofToday())) assertFollows(clock)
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
