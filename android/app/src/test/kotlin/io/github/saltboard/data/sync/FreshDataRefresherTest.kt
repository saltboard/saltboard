// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.sync

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.BodyBatteryDay
import io.github.saltboard.data.model.DailySleep
import io.github.saltboard.data.model.DailySummary
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.model.HeartRateDay
import io.github.saltboard.data.model.HrvDay
import io.github.saltboard.data.model.MaxMetDay
import io.github.saltboard.data.model.TodayCard
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.sync.FreshDataRefresher.Outcome
import io.github.saltboard.testing.FakeClock
import io.github.saltboard.testing.FakeGarminRepository
import io.github.saltboard.testing.InMemoryCredentialStore
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The hourly background refresh: what it requests (today, yesterday and today's 28-day context,
 * never forced) and what it tells WorkManager (retry on no connection or a 429, done otherwise,
 * after waiting for the sign-out when the login is lost).
 */
class FreshDataRefresherTest {
    private val today = LocalDate.of(2026, 5, 10)
    private val repository = RecordingRepository()
    private var signOutWaits = 0
    private var shown: List<TodayCard> = TodayCard.entries

    private fun refresher(signedIn: Boolean = true) = FreshDataRefresher(
        credentials = InMemoryCredentialStore(signedIn),
        repository = repository,
        awaitAuthSignOut = { signOutWaits++ },
        shownCards = { shown },
        clock = FakeClock({ today }),
    )

    @Test
    fun signedOutRequestsNothing() = runTest {
        assertEquals(Outcome.Done, refresher(signedIn = false).refresh())
        assertEquals(emptyList<String>(), repository.requests)
        assertEquals(0, signOutWaits)
    }

    @Test
    fun signedInRequestsTodayYesterdayAndTodaysContextWithoutForcing() = runTest {
        assertEquals(Outcome.Done, refresher().refresh())
        val expected = listOf(
            "summary 2026-05-10",
            "sleep 2026-05-10",
            "hrv 2026-05-10",
            "hr 2026-05-10",
            "bb 2026-05-10..2026-05-10",
            "activities 2026-05-10..2026-05-10",
            "vo2 2026-05-10..2026-05-10",
            "summary 2026-05-09",
            "sleep 2026-05-09",
            "hrv 2026-05-09",
            "hr 2026-05-09",
            "bb 2026-05-09..2026-05-09",
            "activities 2026-05-09..2026-05-09",
            "vo2 2026-05-09..2026-05-09",
            "context-days 2026-04-12..2026-05-10",
            "context-sleep 2026-04-12..2026-05-10",
        ).map { "$it refresh=false" }
        assertEquals(expected.sorted(), repository.requests.sorted())
        assertEquals(0, signOutWaits)
    }

    @Test
    fun requestsAreTheDayCallsOfTodayAndYesterdayThenTodaysContext() {
        val yesterday = today.minusDays(1)
        val names = listOf("summary", "sleep", "hrv", "hr", "bb", "activities", "vo2")
        assertEquals(
            names.map { it to today } + names.map { it to yesterday } +
                listOf("context-days" to today, "context-sleep" to today),
            FreshDataRefresher.requests(today, shown).map { it.call.name to it.date },
        )
    }

    /** What nobody sees is not kept fresh either; the steps and the activity always are. */
    @Test
    fun hiddenCardsAreNotRefreshed() = runTest {
        shown = emptyList()
        assertEquals(Outcome.Done, refresher().refresh())
        val expected = listOf(
            "summary 2026-05-10",
            "activities 2026-05-10..2026-05-10",
            "summary 2026-05-09",
            "activities 2026-05-09..2026-05-09",
            "context-days 2026-04-12..2026-05-10",
        ).map { "$it refresh=false" }
        assertEquals(expected.sorted(), repository.requests.sorted())
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun requestsRunInParallel() = runTest {
        refresher().refresh()
        // 16 requests of REQUEST_MILLIS each take REQUEST_MILLIS in all, not 16 times as long.
        assertEquals(REQUEST_MILLIS, testScheduler.currentTime)
    }

    @Test
    fun rateLimitedRetriesAfterAskingForEveryPart() = runTest {
        repository.failures["hrv"] = GarminException.RateLimited(retryAfterSeconds = 60)
        assertEquals(Outcome.Retry, refresher().refresh())
        // One failing part does not stop the others.
        assertEquals(16, repository.requests.size)
        assertEquals(0, signOutWaits)
    }

    @Test
    fun noConnectionRetries() = runTest {
        repository.failures["summary"] = GarminException.Network(IOException("offline"))
        assertEquals(Outcome.Retry, refresher().refresh())
    }

    @Test
    fun requiresLoginWaitsForTheSignOutAndDoesNotRetry() = runTest {
        val lostLogins = listOf(
            GarminException.Unauthorized(),
            GarminException.InvalidApiKey(401),
            GarminException.NoApiKey(),
        )
        for (lost in lostLogins) {
            repository.failures["sleep"] = lost
            // A 429 alongside does not make it retry: the session is gone.
            repository.failures["context-days"] = GarminException.RateLimited(null)
            signOutWaits = 0
            assertEquals(Outcome.Done, refresher().refresh())
            assertEquals(1, signOutWaits)
        }
    }

    @Test
    fun otherErrorsAreDoneUntilTheNextRun() = runTest {
        repository.failures["bb"] = GarminException.Http(500, "/wellness-api/rest/dailies")
        repository.failures["vo2"] = GarminException.Parse("/maxmet", IllegalStateException())
        repository.failures["activities"] = GarminException.NotFound("/activities")
        assertEquals(Outcome.Done, refresher().refresh())
        assertEquals(0, signOutWaits)
        assertEquals(16, repository.requests.size)
    }

    private companion object {
        /** How long each request of [RecordingRepository] takes. */
        const val REQUEST_MILLIS = 1_000L
    }

    /**
     * Records each call the refresh makes as "<DayCall name> <date or range> refresh=<flag>" and
     * throws the error set in [failures] for that name; everything else answers like
     * [FakeGarminRepository].
     */
    private class RecordingRepository(
        private val fake: FakeGarminRepository = FakeGarminRepository(),
    ) : GarminRepository by fake {
        val requests = mutableListOf<String>()
        val failures = mutableMapOf<String, GarminException>()

        /** Records the call, then answers after [REQUEST_MILLIS] of virtual time. */
        private suspend fun record(name: String, arg: Any, refresh: Boolean) {
            requests += "$name $arg refresh=$refresh"
            delay(REQUEST_MILLIS)
            failures[name]?.let { throw it }
        }

        override suspend fun dailySummary(date: LocalDate, refresh: Boolean): DailySummary? {
            record("summary", date, refresh)
            return fake.dailySummary(date, refresh)
        }

        override suspend fun sleep(date: LocalDate, refresh: Boolean): DailySleep? {
            record("sleep", date, refresh)
            return fake.sleep(date, refresh)
        }

        override suspend fun hrv(date: LocalDate, refresh: Boolean): HrvDay? {
            record("hrv", date, refresh)
            return fake.hrv(date, refresh)
        }

        override suspend fun heartRate(date: LocalDate, refresh: Boolean): HeartRateDay? {
            record("hr", date, refresh)
            return fake.heartRate(date, refresh)
        }

        override suspend fun bodyBattery(range: DateRange, refresh: Boolean): List<BodyBatteryDay> {
            record("bb", range, refresh)
            return fake.bodyBattery(range, refresh)
        }

        override suspend fun activitiesIn(
            range: DateRange,
            refresh: Boolean,
        ): List<ActivityListItem> {
            record("activities", range, refresh)
            return fake.activitiesIn(range, refresh)
        }

        override suspend fun maxMetrics(range: DateRange, refresh: Boolean): List<MaxMetDay> {
            record("vo2", range, refresh)
            return fake.maxMetrics(range, refresh)
        }

        override suspend fun dailySummaries(
            range: DateRange,
            refresh: Boolean,
        ): List<DailySummaryV2> {
            record("context-days", range, refresh)
            return fake.dailySummaries(range, refresh)
        }

        override suspend fun sleepSummaries(range: DateRange, refresh: Boolean): List<DailySleep> {
            record("context-sleep", range, refresh)
            return fake.sleepSummaries(range, refresh)
        }
    }
}
