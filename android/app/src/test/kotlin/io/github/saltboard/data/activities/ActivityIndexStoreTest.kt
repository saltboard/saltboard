// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.activities

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.auth.SessionFence
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.repository.Fetched
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.testing.FakeClock
import io.github.saltboard.testing.FakeGarminRepository
import java.io.File
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Up to which day the index on the phone knows every activity ([ActivityIndex.covers]). */
class ActivityIndexStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private var today = LocalDate.parse("2026-11-30")

    private fun TestScope.store(repository: GarminRepository = FakeGarminRepository()) =
        ActivityIndexStore(
            repository,
            File(folder.root, "index.json"),
            SessionFence(),
            StandardTestDispatcher(testScheduler),
            FakeClock({ today }),
        )

    @Test
    fun theDayOfTheLastReadIsKeptWithTheIndex() = runTest {
        val november = LocalDate.parse("2026-11-30")
        store().sync()
        // November has a few hours left.
        assertFalse(store().apply { load() }.index.value!!.covers(november))
        today = today.plusDays(1)
        store().sync()
        assertTrue(store().apply { load() }.index.value!!.covers(november))
    }

    /** Offline the cache answers without an error, with what Garmin said on an earlier day. */
    @Test
    fun aPageFromTheCacheCountsForTheDayItWasRead() = runTest {
        today = today.plusDays(5)
        val readAt = LocalDate.parse("2026-11-30").atTime(20, 0).toInstant(ZoneOffset.UTC)
        val offline = object : GarminRepository by FakeGarminRepository() {
            override suspend fun <T> withDataAge(block: suspend () -> T): Fetched<T> =
                Fetched(block(), readAt.toEpochMilli())
        }
        val store = store(offline)
        store.sync()
        assertFalse(store.index.value!!.covers(LocalDate.parse("2026-11-30")))
        assertTrue(store.index.value!!.covers(LocalDate.parse("2026-11-29")))
    }

    @Test
    fun aReadThatFailsDoesNotCount() = runTest {
        store().sync()
        today = today.plusDays(5)
        val offline = object : GarminRepository by FakeGarminRepository() {
            override suspend fun activities(
                start: Int,
                limit: Int,
                range: DateRange?,
                activityType: String?,
                refresh: Boolean,
            ): List<ActivityListItem> = throw GarminException.RateLimited(60)
        }
        val store = store(offline)
        assertTrue(runCatching { store.sync() }.isFailure)
        assertFalse(store.index.value!!.covers(LocalDate.parse("2026-11-30")))
    }
}
