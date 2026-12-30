// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.repository

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.cache.MemoryResponseCache
import io.github.saltboard.data.cache.ResponseCache
import io.github.saltboard.data.error.GarminException
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Every bucketed range request of [DefaultGarminRepository], one row each in [calls]: the cache
 * keys it writes, the requests behind them, when a part is asked for again and what is made of the
 * answers. A changed key orphans what is on the phone and asks Garmin again, so the keys stand here
 * as text. [RequestRangesTest] has the cutting of a range, [LeftoverKeysTest] what is pruned.
 */
class RangeRequestsTest : DefaultGarminRepositoryTestBase() {
    /**
     * One range request.
     *
     * @property key the prefix of its cache keys.
     * @property url the request for the days from a start to an end.
     * @property body Garmin's answer with one row per day of the list, in its order; a null day is
     *   a row without a date. A row's number is its place in the list, from 1.
     * @property load the rows the repository returns, as "day number".
     */
    private class Call(
        val key: String,
        val url: (String, String) -> String,
        val body: (List<String?>) -> String,
        val load: suspend GarminRepository.(DateRange, Boolean) -> List<String>,
    )

    private val calls = listOf(
        Call(
            "summary/range",
            { s, e -> "/usersummary-service/v2/dailysummaries?startDate=$s&endDate=$e" },
            { days ->
                rows(days, """{"data":[""", "]}") { day, n ->
                    """{"calendarDate":$day,"movement":{"steps":{"value":$n}}}"""
                }
            },
            { range, refresh ->
                dailySummaries(range, refresh)
                    .map { "${it.calendarDate} ${it.movement?.steps?.value?.toInt()}" }
            },
        ),
        Call(
            "sleep/range",
            { s, e -> "/sleep-service/sleep/dailySleepSummariesByDate?startDate=$s&endDate=$e" },
            { days ->
                rows(days) { day, n -> """{"calendarDate":$day,"sleepTimeSeconds":$n}""" }
            },
            { range, refresh ->
                sleepSummaries(range, refresh).map { "${it.calendarDate} ${it.sleepTimeSeconds}" }
            },
        ),
        Call(
            "hrv/range",
            { s, e -> "/hrv-service/hrv/daily/$s/$e" },
            { days ->
                rows(days, """{"hrvSummaries":[""", "]}") { day, n ->
                    """{"calendarDate":$day,"weeklyAvg":$n}"""
                }
            },
            { range, refresh ->
                hrvSummaries(range, refresh).map { "${it.calendarDate} ${it.weeklyAvg}" }
            },
        ),
        Call(
            "bb/range",
            { s, e ->
                "/wellness-service/wellness/bodyBattery/reports/daily?startDate=$s&endDate=$e"
            },
            { days -> rows(days) { day, n -> """{"date":$day,"charged":$n}""" } },
            { range, refresh ->
                bodyBattery(range, refresh).map { "${it.date} ${it.charged}" }
            },
        ),
        Call(
            "maxmet/range",
            { s, e -> "/metrics-service/metrics/maxmet/daily/$s/$e" },
            { days ->
                // Every second estimate is one of cycling alone.
                rows(days) { day, n ->
                    val sport = if (n % 2 == 0) "cycling" else "generic"
                    """{"$sport":{"calendarDate":$day,"vo2MaxValue":$n}}"""
                }
            },
            { range, refresh ->
                maxMetrics(range, refresh).mapNotNull { it.generic ?: it.cycling }
                    .map { "${it.calendarDate} ${it.vo2MaxValue?.toInt()}" }
            },
        ),
        Call(
            "weight/range",
            { s, e -> "/weight-service/weight/range/$s/$e?includeAll=true" },
            { days ->
                val start = """{"dailyWeightSummaries":[{"allWeightMetrics":["""
                rows(days, start, "]}]}") { day, n ->
                    val date = if (day == "null") day else "${millis(day.trim('"'))}"
                    """{"calendarDate":$day,"date":$date,"weight":$n}"""
                }
            },
            { range, refresh ->
                weighIns(range, refresh).map { "${it.calendarDate} ${it.weight?.toInt()}" }
            },
        ),
    )

    private fun rows(
        days: List<String?>,
        start: String = "[",
        end: String = "]",
        row: (day: String, number: Int) -> String,
    ): String = days.withIndex().joinToString(",", start, end) { (index, day) ->
        row(day?.let { "\"$it\"" } ?: "null", index + 1)
    }

    private fun millis(day: String): Long = Instant.parse("${day}T07:00:00Z").toEpochMilli()

    /** A memory cache that keeps the keys written to it. */
    private class KeyRecorder(private val cache: ResponseCache = MemoryResponseCache()) :
        ResponseCache by cache {
        val written = mutableListOf<String>()

        override suspend fun put(key: String, body: String?, nowMillis: Long) {
            written += key
            cache.put(key, body, nowMillis)
        }
    }

    private fun days(start: String, end: String) =
        DateRange(LocalDate.parse(start), LocalDate.parse(end))

    /** The requests since the last call, as path and query. */
    private fun asked(): List<String> = synchronized(requests) {
        requests.map { it.url.toString().substringAfter(it.url.host) }.also { requests.clear() }
    }

    private fun Call.urls(vararg parts: Pair<String, String>) = parts.map { (s, e) -> url(s, e) }

    @Test
    fun everyRangeTheJanitorPrunesIsHere() {
        val pruned = CacheCuts.leftovers(today).map { leftovers ->
            leftovers.gone.first().substringBeforeLast('/').substringBeforeLast('/')
        }
        // The two long pages are single requests (DefaultGarminRepositoryTest).
        assertEquals(calls.map { it.key } + "weight/block" + "summary/page", pruned)
    }

    @Test
    fun aRangeUpToTodayIsItsBucketsItsSettledDaysAndTheLiveTail() = runBlocking {
        for (call in calls) {
            val cache = KeyRecorder()
            val repo = repository(cache = cache)
            // Clipped to today, 5 December.
            val _ = call.load(repo, days("2026-11-10", "2026-12-20"), false)
            val parts = arrayOf(
                "2026-10-22" to "2026-11-18",
                "2026-11-19" to "2026-12-03",
                "2026-12-04" to "2026-12-05",
            )
            assertEquals(call.key, call.urls(*parts), asked())
            assertEquals(parts.map { (s, e) -> "${call.key}/$s/$e" }, cache.written)
        }
    }

    @Test
    fun onlyTheLiveTailGetsOldAndAPullAsksForEverything() = runBlocking {
        for (call in calls) {
            clock = now
            val repo = repository()
            val range = days("2026-11-10", "2026-12-05")
            suspend fun load(refresh: Boolean = false): List<String> {
                val _ = call.load(repo, range, refresh)
                return asked()
            }
            val all = load()
            assertEquals(call.key, 3, all.size)
            clock = now + 5 * MINUTE
            assertEquals(call.key, emptyList<String>(), load())
            clock += 1
            assertEquals(call.key, call.urls("2026-12-04" to "2026-12-05"), load())
            assertEquals(call.key, emptyList<String>(), load())
            clock += 1
            assertEquals(call.key, all, load(refresh = true))
        }
    }

    /**
     * Where a bucket starts today, yesterday is a part of its own: half an hour old at most until
     * noon, then asked for once more and kept for good.
     */
    @Test
    fun yesterdayIsAskedForAgainUntilItHasSettled() = runBlocking {
        for (call in calls) {
            today = LocalDate.parse("2026-11-19")
            val ten = Instant.parse("2026-11-19T10:00:00Z").toEpochMilli()
            val repo = repository()
            suspend fun loadAt(millis: Long): List<String> {
                clock = millis
                val _ = call.load(repo, days("2026-11-18", "2026-11-18"), false)
                return asked()
            }
            val yesterday = call.urls("2026-11-18" to "2026-11-18")
            assertEquals(call.key, yesterday, loadAt(ten))
            assertEquals(call.key, emptyList<String>(), loadAt(ten + 30 * MINUTE))
            assertEquals(call.key, yesterday, loadAt(ten + 30 * MINUTE + 1))
            assertEquals(call.key, yesterday, loadAt(ten + 120 * MINUTE))
            assertEquals(call.key, emptyList<String>(), loadAt(ten + 13 * 60 * MINUTE))
        }
    }

    @Test
    fun aPartWithoutDataIsKeptAndANotFoundIsNot() = runBlocking {
        val range = days("2026-11-02", "2026-11-03")
        for (call in calls) {
            val part = call.urls("2026-10-22" to "2026-11-18")
            val empty = repository { Answer(body = null) }
            assertEquals(call.key, emptyList<String>(), call.load(empty, range, false))
            assertEquals(call.key, part, asked())
            assertEquals(call.key, emptyList<String>(), call.load(empty, range, false))
            assertEquals(call.key, emptyList<String>(), asked())

            val missing = repository { Answer(code = 404, body = "") }
            repeat(2) {
                val result = runCatching { call.load(missing, range, false) }
                assertTrue(call.key, result.exceptionOrNull() is GarminException.NotFound)
                assertEquals(call.key, part, asked())
            }
        }
    }

    /** The day after, before Garmin has answered: the keys are those of the day it was read on. */
    @Test
    fun yesterdaysRangeIsFoundTheDayAfter() = runBlocking {
        for (call in calls) {
            today = LocalDate.parse("2026-12-05")
            val repo = repository()
            val start = LocalDate.parse("2026-11-30")
            val _ = call.load(repo, DateRange(start, today), false)
            asked()
            today = today.plusDays(1)
            val read = repo.newestCached(today) { day ->
                val _ = call.load(repo, DateRange(start, day), false)
                day
            }
            assertEquals(call.key, LocalDate.parse("2026-12-05"), read)
            assertEquals(call.key, emptyList<String>(), asked())
        }
    }

    /**
     * Rows out of order, twice, outside the range and without a date: oldest first, a row without
     * a date is kept, and the first row of a day stands for it. VO2max keeps every row of a day,
     * weight every weigh-in.
     */
    @Test
    fun rowsAreSortedAndThoseOutsideTheRangeLeftOut() = runBlocking {
        val body = listOf("2026-11-03", "2026-11-02", "2026-11-03", "2026-11-01", null, null)
        for (call in calls) {
            val repo = repository { Answer(body = call.body(body)) }
            val once = listOf("null 5", "2026-11-02 2", "2026-11-03 1")
            val every = listOf("null 5", "null 6", "2026-11-02 2", "2026-11-03 1", "2026-11-03 3")
            val expected = if (call.key in listOf("maxmet/range", "weight/range")) every else once
            assertEquals(
                call.key,
                expected,
                call.load(repo, days("2026-11-02", "2026-11-03"), false),
            )
        }
    }

    /** A night Garmin has no sleep for does not stand in for the real one of the same day. */
    @Test
    fun aNightWithoutSleepIsLeftOut() = runBlocking {
        val repo = repository {
            Answer(
                body = """[{"calendarDate":"2026-11-02","sleepTimeSeconds":0},
                    {"calendarDate":"2026-11-02","sleepTimeSeconds":60},
                    {"calendarDate":"2026-11-03"}]""",
            )
        }
        val nights = repo.sleepSummaries(days("2026-11-02", "2026-11-03"))
        assertEquals(listOf(60), nights.map { it.sleepTimeSeconds })
    }

    private companion object {
        const val MINUTE = 60_000L
    }
}
