// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.qa

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.auth.SessionFence
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.fit.ActivityRunsStore
import io.github.saltboard.data.repository.ActivityFileDownload
import io.github.saltboard.data.repository.JoinedSession
import io.github.saltboard.data.repository.loadSession
import io.github.saltboard.feature.joined.joinedUi
import java.io.File
import java.nio.file.Files
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Each [QaState] answers, fails or holds the requests the way the screens expect. */
class SyntheticGarminRepositoryTest {
    private val now = LocalDateTime.parse("2031-03-11T12:00:00")
    private val nowMillis = Instant.parse("2031-03-11T12:00:00Z").toEpochMilli()

    private fun repository(state: QaState, set: QaDataSet = QaDataSet.TypicalDay) =
        SyntheticGarminRepository(SyntheticAccount(set, now, ZoneId.of("UTC")), state)

    private val today = now.toLocalDate()

    @Test
    fun loadedAnswersFromTheCache() = runTest {
        val repo = repository(QaState.Loaded)
        assertNotNull(repo.dailySummary(today))
        assertNotNull(repo.cachedOnly { repo.dailySummary(today) })
        val fetched = repo.withDataAge { repo.steps(DateRange(today.minusDays(6), today)) }
        assertEquals(7, fetched.value.size)
        assertEquals(nowMillis - 120_000, fetched.updatedAtMillis)
        assertFalse(repo.isStale(fetched.updatedAtMillis, today))
        assertFalse(repo.syncStatus.value.offline)
    }

    /** Offline the older sessions of an outing are known, but their FIT files are not saved. */
    @Test
    fun offlineAnOlderSessionHasNoFile() = runTest {
        val repo = repository(QaState.Offline, QaDataSet.TwoWakesurfSessions)
        val (newest, older) = repo.activitiesIn(DateRange.day(today)).map { it.activityId }
        val target = File.createTempFile("saltboard", ".zip")
        assertNotNull(repo.activity(older))
        assertEquals(ActivityFileDownload.Saved, repo.downloadActivityFile(newest, target))
        val error = runCatching { repo.downloadActivityFile(older, target) }.exceptionOrNull()
        assertTrue("$error", error is GarminException.Network)
        target.delete()
    }

    /** The renders of the joined view show all of it: numbers, tracks and heart rate. */
    @Test
    fun anOutingFillsTheJoinedView() = runTest {
        val repo = repository(QaState.Loaded, QaDataSet.ThreeWakesurfSessions)
        val io = StandardTestDispatcher(testScheduler)
        val dir = Files.createTempDirectory("qa-joined").toFile()
        val files = ActivityRunsStore(repo, dir, SessionFence(), io, io)
        val parts = repo.activitiesIn(DateRange.day(today)).reversed().map {
            JoinedSession(loadSession(it.activityId, repo, files), it)
        }
        val ui = joinedUi(parts, UnitSystem.Metric)
        assertEquals(3, ui.parts.size)
        assertTrue(ui.hasWaves)
        assertTrue(ui.hasTrack)
        assertTrue(checkNotNull(ui.heartRate).parts.all { it.y.size > 1 })
        dir.deleteRecursively()
    }

    @Test
    fun loadingNeverAnswers() = runTest {
        val repo = repository(QaState.Loading)
        assertNull(repo.cachedOnly { repo.dailySummary(today) })
        assertNull(withTimeoutOrNull(60_000) { repo.dailySummary(today) ?: "no data" })
    }

    @Test
    fun failedThrowsAServerError() = runTest {
        val repo = repository(QaState.Failed)
        assertNull(repo.cachedOnly { repo.sleep(today) })
        val error = runCatching { repo.sleep(today) }.exceptionOrNull()
        assertEquals(500, (error as GarminException.Http).code)
    }

    @Test
    fun rateLimitedThrows429AndCoolsDown() = runTest {
        val repo = repository(QaState.RateLimited)
        val error = runCatching { repo.hrv(today) }.exceptionOrNull()
        assertTrue(error is GarminException.RateLimited)
        assertTrue(repo.syncStatus.value.isRateLimited(nowMillis))
    }

    @Test
    fun offlineShowsOldDataMarkedOffline() = runTest {
        val repo = repository(QaState.Offline)
        assertTrue(repo.syncStatus.value.offline)
        val fetched = repo.withDataAge { repo.dailySummary(today) }
        assertNotNull(fetched.value)
        assertTrue(repo.isStale(fetched.updatedAtMillis, today))
    }

    @Test
    fun coldStartShowsTheCacheWhileTheRefreshHangs() = runTest {
        val repo = repository(QaState.ColdStart)
        assertNotNull(repo.cachedOnly { repo.dailySummary(today) })
        assertNull(withTimeoutOrNull(60_000) { repo.dailySummary(today) })
        assertNotNull(repo.sleep(today))
        assertNull(withTimeoutOrNull(60_000) { repo.sleep(today, refresh = true) })
    }

    @Test
    fun oldShowsTheCacheFromTwoDaysAgoAndNothingIsStale() = runTest {
        val repo = repository(QaState.Old)
        assertNotNull(repo.cachedOnly { repo.dailySummary(today) })
        val fetched = repo.withDataAge { repo.dailySummary(today, refresh = true) }
        assertNotNull(fetched.value)
        assertEquals(nowMillis - 48 * 3_600_000L, fetched.updatedAtMillis)
        assertFalse(repo.isStale(fetched.updatedAtMillis, today))
    }

    /** The account is seen in the evening; the app asks for the day after it. */
    @Test
    fun afterMidnightOnlyTheDayBeforeIsOnThePhone() = runTest {
        val repo = repository(QaState.AfterMidnight)
        val tomorrow = today.plusDays(1)
        assertTrue(repo.syncStatus.value.offline)
        assertNull(repo.cachedOnly { repo.dailySummaries(DateRange.lastDays(tomorrow, 7)) })
        assertNull(repo.cachedOnly { repo.dailySummary(tomorrow) })
        assertNotNull(repo.cachedOnly { repo.fitnessAge(today) })
        assertNotNull(repo.cachedOnly { repo.activities(0, 5) })
        val found = repo.newestCached(tomorrow) { day ->
            repo.withDataAge { repo.dailySummaries(DateRange.lastDays(day, 7)) }
        }
        assertEquals("$today", found!!.value.last().calendarDate)
        assertEquals(nowMillis, found.updatedAtMillis)
        assertTrue(repo.isStale(found.updatedAtMillis, tomorrow))
        val error = runCatching { repo.dailySummary(tomorrow) }.exceptionOrNull()
        assertTrue("$error", error is GarminException.Network)
    }

    @Test
    fun aFailedRefreshKeepsTheCache() = runTest {
        for (state in listOf(QaState.RefreshFailed, QaState.RefreshRateLimited)) {
            val repo = repository(state)
            assertTrue(state.refreshes)
            assertNotNull(repo.dailySummary(today))
            assertNotNull(repo.cachedOnly { repo.dailySummary(today) })
            val error = runCatching { repo.dailySummary(today, refresh = true) }.exceptionOrNull()
            when (state) {
                QaState.RefreshFailed -> assertEquals(500, (error as GarminException.Http).code)
                else -> assertTrue(error is GarminException.RateLimited)
            }
        }
    }

    @Test
    fun partlyLoadedPeriodHoldsOnlySleepAndHrv() = runTest {
        val repo = repository(QaState.Loaded, QaDataSet.PartlyLoadedPeriod)
        assertNotNull(repo.dailySummary(today))
        assertNull(withTimeoutOrNull(60_000) { repo.sleep(today) ?: "no data" })
        assertNull(withTimeoutOrNull(60_000) { repo.hrvSummaries(DateRange(today, today)) })
        assertNull(repo.cachedOnly { repo.sleep(today) })
    }

    @Test
    fun partlyLoadedPeriodOfflineFailsSleepAndHrvWithNoConnection() = runTest {
        val repo = repository(QaState.Offline, QaDataSet.PartlyLoadedPeriod)
        assertNotNull(repo.dailySummary(today))
        assertNull(repo.cachedOnly { repo.sleep(today) })
        val sleep = runCatching { repo.sleep(today) }.exceptionOrNull()
        assertTrue(sleep is GarminException.Network)
        val hrv = runCatching { repo.hrvSummaries(DateRange(today, today)) }.exceptionOrNull()
        assertTrue(hrv is GarminException.Network)
    }

    @Test
    fun activitiesPageAndFilter() = runTest {
        val repo = repository(QaState.Loaded)
        val first = repo.activities(0, 5)
        val second = repo.activities(5, 5)
        assertEquals(5, first.size)
        assertTrue(first.last().activityId > second.first().activityId)
        assertTrue(
            repo.activities(0, 50, activityType = "running").all {
                it.activityType?.typeKey ==
                    "running"
            },
        )
        val week = DateRange(today.minusDays(6), today)
        assertEquals(4, repo.activitiesIn(week).size)
    }

    @Test
    fun fitFileIsTheSyntheticFixture() = runTest {
        val repo = repository(QaState.Loaded, QaDataSet.RunWithLaps)
        val id = repo.activities(0, 1).single().activityId
        val target = File(Files.createTempDirectory("qa-fit").toFile(), "run.zip")
        assertEquals(ActivityFileDownload.Saved, repo.downloadActivityFile(id, target))
        val fixture = javaClass.classLoader!!.getResource("fixtures/fit_run_laps_synthetic.zip")!!
        assertTrue(target.readBytes().contentEquals(fixture.readBytes()))
        assertEquals(ActivityFileDownload.NoFile, repo.downloadActivityFile(1L, target))
        assertNull(repo.activityDetails(id))
    }
}
