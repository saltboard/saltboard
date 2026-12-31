// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.cache

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Staleness policy of the smart auto-refresh: today 5 min, yesterday 30 min until noon, older days
 * final.
 */
class CachePolicyTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val zone: ZoneId = ZoneOffset.ofHours(4) // Dubai, no DST
    private val today = LocalDate.parse("2026-12-03")
    private val yesterday = today.minusDays(1)

    private fun at(text: String): Long =
        LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()
    private fun fresh(storedAt: String, lastDate: LocalDate, now: String) =
        CachePolicy.isFresh(at(storedAt), Freshness.Days(lastDate), at(now), zone)

    @Test
    fun todayIsFreshForFiveMinutes() {
        assertTrue(fresh("2026-12-03T10:00:00", today, now = "2026-12-03T10:04:59"))
        assertTrue(fresh("2026-12-03T10:00:00", today, now = "2026-12-03T10:05:00"))
        assertFalse(fresh("2026-12-03T10:00:00", today, now = "2026-12-03T10:05:01"))
    }

    @Test
    fun rangesEndingInTheFutureAreLiveLikeToday() {
        val sunday = LocalDate.parse("2026-12-06") // the current ISO week ends on Sunday
        assertTrue(fresh("2026-12-03T10:00:00", sunday, now = "2026-12-03T10:04:00"))
        assertFalse(fresh("2026-12-03T10:00:00", sunday, now = "2026-12-03T10:06:00"))
    }

    @Test
    fun yesterdayIsFreshForThirtyMinutesUntilNoon() {
        assertTrue(fresh("2026-12-03T08:00:00", yesterday, now = "2026-12-03T08:29:00"))
        assertFalse(fresh("2026-12-03T08:00:00", yesterday, now = "2026-12-03T08:31:00"))
        // Fetched at 11:50: still fresh at 11:59, but noon finalises the day, so it is fetched once
        // more.
        assertTrue(fresh("2026-12-03T11:50:00", yesterday, now = "2026-12-03T11:59:00"))
        assertFalse(fresh("2026-12-03T11:50:00", yesterday, now = "2026-12-03T12:00:00"))
    }

    @Test
    fun yesterdayFetchedLateYesterdayIsStaleThisMorning() {
        // Stored on its own day (as "today"): this morning yesterday's max age is 30 min, long
        // over.
        assertFalse(fresh("2026-12-02T23:50:00", yesterday, now = "2026-12-03T07:00:00"))
    }

    @Test
    fun settledDaysAreCachedForGood() {
        assertTrue(CachePolicy.isSettled(yesterday, LocalDateTime.parse("2026-12-03T12:00:00")))
        assertFalse(CachePolicy.isSettled(yesterday, LocalDateTime.parse("2026-12-03T11:59:59")))
        // Stored after noon of the next day: final, never refetched (only a pull bypasses the
        // cache).
        assertTrue(fresh("2026-12-03T12:00:00", yesterday, now = "2030-01-01T00:00:00"))
        assertTrue(fresh("2026-12-03T09:00:00", today.minusDays(5), now = "2027-06-01T00:00:00"))
        assertTrue(CachePolicy.isFinal(at("2026-12-03T12:00:00"), Freshness.Days(yesterday), zone))
        assertFalse(CachePolicy.isFinal(at("2026-12-03T11:00:00"), Freshness.Days(yesterday), zone))
    }

    @Test
    fun dataStoredBeforeItsDaySettledIsFetchedOnceMore() {
        // A day last seen as "today" (Nov 20, fetched that evening) is refetched once, then final.
        val day = LocalDate.parse("2026-11-20")
        assertFalse(fresh("2026-11-20T21:00:00", day, now = "2026-12-03T10:00:00"))
        assertTrue(fresh("2026-12-03T10:00:01", day, now = "2026-12-03T10:30:00"))
    }

    @Test
    fun liveMaxAge() {
        val morning = LocalDateTime.parse("2026-12-03T09:00:00")
        assertEquals(CachePolicy.TODAY_MAX_AGE_MILLIS, CachePolicy.liveMaxAgeMillis(today, morning))
        assertEquals(
            CachePolicy.YESTERDAY_MAX_AGE_MILLIS,
            CachePolicy.liveMaxAgeMillis(yesterday, morning),
        )
    }

    @Test
    fun maxAgeFreshness() {
        val entry = CachedResponse("{}", storedAtMillis = 1_000)
        assertTrue(
            CachePolicy.isFresh(entry, Freshness.MaxAge(500), nowMillis = 1_400, zone = zone),
        )
        assertFalse(
            CachePolicy.isFresh(entry, Freshness.MaxAge(500), nowMillis = 1_600, zone = zone),
        )
        // Never final, so it never counts towards "Updated … ago".
        assertFalse(CachePolicy.isFinal(1_000, Freshness.MaxAge(500), zone))
    }

    @Test
    fun diskCacheRoundTripIncludingNoData() = runTest {
        val cache = DiskResponseCache(folder.root)
        cache.put("a", """{"x":1}""", 1_000)
        cache.put("b", null, 1_000)
        assertEquals("""{"x":1}""", cache.get("a")?.body)
        val noData = cache.get("b")
        assertTrue(noData != null && noData.body == null)
        assertNull(cache.get("c"))
        cache.clear()
        assertNull(cache.get("a"))
    }
}
