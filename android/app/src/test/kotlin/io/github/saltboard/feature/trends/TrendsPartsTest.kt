// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.model.HrvSummary
import io.github.saltboard.data.repository.Fetched
import io.github.saltboard.data.repository.Part
import io.github.saltboard.testing.FakeGarminRepository
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** The parts of a page of Trends as they arrive (pure; synthetic values). */
class TrendsPartsTest {
    private val today = LocalDate.parse("2026-12-03")
    private val week = DateRange.isoWeek(today)
    private val empty = TrendsParts.of(TrendsPeriod.Week, week)
    private val offline = GarminException.Network(IOException("offline"))
    private val hrv = Part.Loaded(listOf(HrvSummary(calendarDate = "$today", lastNightAvg = 40)))

    private fun request(key: TrendsInput) = TrendsRequests.all.single { it.key == key }

    @Suppress("UNCHECKED_CAST")
    private fun <T> TrendsParts.with(key: TrendsInput, part: Part<T>, at: Long? = null) =
        (request(key) as TrendsRequest<T>).merge(this, Fetched(part, at))

    @Suppress("UNCHECKED_CAST")
    private fun <T> arrival(key: TrendsInput, part: Part<T>, at: Long) =
        (request(key) as TrendsRequest<T>).arrival(Fetched(part, at))

    @Test
    fun theComparisonWeekIsTheWeekBefore() {
        assertEquals(week, empty.range)
        assertEquals(DateRange.isoWeek(today.minusWeeks(1)), empty.previous.range)
        assertEquals(TrendsInput.entries.toSet(), empty.pending)
        assertFalse(empty.anyArrived)
        assertFalse(empty.allSettled)
    }

    @Test
    fun everyInputHasOneRequestAndReadsItsOwnSlot() {
        assertEquals(TrendsInput.entries, TrendsRequests.all.map { it.key })
        for (key in TrendsInput.entries) {
            val parts = empty.with(key, Part.Failed(offline))
            assertEquals(key.name, setOf(key), TrendsInput.entries.toSet() - parts.pending)
            assertTrue(parts.settled(key))
        }
    }

    @Test
    fun onlyTheShownWeeksOwnPartsReplaceThePageSkeleton() {
        assertFalse(empty.with(TrendsInput.PreviousDays, Part.Loaded(emptyList<Any>())).anyArrived)
        assertFalse(empty.with(TrendsInput.Baseline, Part.Loaded(emptyList<Any>())).anyArrived)
        assertTrue(empty.with(TrendsInput.Hrv, hrv).anyArrived)
    }

    @Test
    fun aFailureNeverReplacesALoadedPart() {
        val loaded = empty.with(TrendsInput.Hrv, hrv, at = 1_000L)
        val failed = loaded.with(TrendsInput.Hrv, Part.Failed(offline), at = 2_000L)
        assertSame(loaded, failed)
        assertEquals(hrv, failed.current.hrv)
        assertEquals(1_000L, failed.updatedAtMillis)
        assertTrue(failed.failed.isEmpty())
    }

    @Test
    fun aFailureWithNothingCachedIsListedForTheRetry() {
        val parts = empty
            .with(TrendsInput.Hrv, Part.Failed(offline))
            .with(TrendsInput.PreviousSleep, Part.Failed(offline))
        // Only the shown week's own parts are retried.
        assertEquals(listOf(TrendsInput.Hrv), parts.failed)
    }

    @Test
    fun theOldestLiveFetchTimeCountsAndFinalDataHasNone() {
        val days = Part.Loaded(emptyList<DailySummaryV2>())
        val parts = empty
            .with(TrendsInput.Days, days, at = 5_000L)
            .with(TrendsInput.Hrv, hrv, at = 3_000L)
        assertEquals(3_000L, parts.updatedAtMillis)
        // The days are fetched again and are final now (the week closed).
        assertEquals(3_000L, parts.with(TrendsInput.Days, days, at = null).updatedAtMillis)
        assertNull(empty.updatedAtMillis)
    }

    @Test
    fun aCachePeekFillsOnlyTheGaps() {
        val shown = empty.with(TrendsInput.Hrv, Part.Failed(offline))
        val cached = listOf(
            arrival(TrendsInput.Hrv, hrv, at = 1L),
            arrival(TrendsInput.Days, Part.Loaded(emptyList<DailySummaryV2>()), at = 2L),
        )
        val filled = cached.fold(shown) { parts, arrival -> arrival.intoGap(parts) }
        // The failed part on hand stays; the missing days come from the cache with their age.
        assertTrue(filled.current.hrv is Part.Failed)
        assertTrue(filled.current.days is Part.Loaded)
        assertEquals(2L, filled.updatedAtMillis)
    }

    @Test
    fun theRequestsAskForTheShownAndTheComparisonWeek() = runTest {
        val repo = FakeGarminRepository()
        for (request in TrendsRequests.all) request.load(repo, empty, refresh = false)
        val previous = empty.previous.range
        assertTrue(repo.network.contains("summaries/$week"))
        assertTrue(repo.network.contains("summaries/$previous"))
        assertEquals(TrendsRequests.all.size, repo.network.distinct().size)
    }
}
