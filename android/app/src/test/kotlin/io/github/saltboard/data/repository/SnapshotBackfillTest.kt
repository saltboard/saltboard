// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.repository

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.time.SnapshotWindow
import io.github.saltboard.data.model.DailySleep
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.model.HrvSummary
import io.github.saltboard.data.model.MaxMetDay
import io.github.saltboard.data.network.GarminException
import io.github.saltboard.testing.FakeGarminRepository
import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The Snapshot back-fill (docs/ux-snapshot-tab.md §1.5): one request at a time, newest chunk
 * first, each source reported as it arrives; a 429 stops it (no further request), any other
 * failure skips that part and the next one runs.
 */
class SnapshotBackfillTest {
    private val today = LocalDate.parse("2026-12-05")
    private val window = SnapshotWindow.MONTHS
    private val chunks = SnapshotRequests.backfill(window, today, constrained = false)

    /** Answers like [FakeGarminRepository]; the HRV call of the newest chunk throws [error]. */
    private class FailingHrv(val error: GarminException, val chunk: DateRange) :
        GarminRepository by FakeGarminRepository() {
        val calls = mutableListOf<String>()

        override suspend fun sleepSummaries(range: DateRange, refresh: Boolean): List<DailySleep> {
            calls += "sleep/$range"
            return emptyList()
        }

        override suspend fun hrvSummaries(range: DateRange, refresh: Boolean): List<HrvSummary> {
            calls += "hrv/$range"
            if (range == chunk) throw error
            return emptyList()
        }

        override suspend fun maxMetrics(range: DateRange, refresh: Boolean): List<MaxMetDay> {
            calls += "maxmet/$range"
            return emptyList()
        }

        override suspend fun dailySummaries(
            range: DateRange,
            refresh: Boolean,
        ): List<DailySummaryV2> {
            calls += "days/$range"
            return emptyList()
        }
    }

    @Test
    fun aRateLimitStopsTheBackFill() = runTest {
        val repo = FailingHrv(GarminException.RateLimited(30), chunks.first())
        var parts = 0
        val snapshots = SnapshotRepository(repo) { today }
        snapshots.backfill(window, constrained = false, withWeight = false) { parts++ }
        // The newest chunk's sleep arrived, its HRV hit the 429: nothing more is asked.
        assertEquals(1, parts)
        assertEquals(listOf("sleep/${chunks.first()}", "hrv/${chunks.first()}"), repo.calls)
    }

    @Test
    fun anotherFailureSkipsOnlyThatPart() = runTest {
        val repo = FailingHrv(GarminException.Http(500, "hrv"), chunks.first())
        var parts = 0
        val snapshots = SnapshotRepository(repo) { today }
        snapshots.backfill(window, constrained = false, withWeight = false) { parts++ }
        // Every part of every chunk is asked; only the failed one is not reported.
        assertTrue(chunks.size > 1)
        assertEquals(chunks.size * 4, repo.calls.size)
        assertEquals(chunks.size * 4 - 1, parts)
        assertEquals("maxmet/${chunks.first()}", repo.calls[2])
    }
}
