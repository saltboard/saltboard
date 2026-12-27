// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.repository

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.testing.USER_AGENT
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * [DefaultGarminRepository] end to end over the real Retrofit interface, the real executor and
 * the real OkHttp clients, with a fake transport (an interceptor that answers instead of Garmin):
 * the requests it sends (paths, parameters, headers), range buckets and the cache, weigh-ins,
 * snapshots whose parts fail on their own, the data age and the cache-only mode. Activities are in
 * [DefaultGarminRepositoryActivitiesTest]. All bodies are synthetic.
 */
class DefaultGarminRepositoryTest : DefaultGarminRepositoryTestBase() {
    // ------------------------------------------------------------------ requests

    @Test
    fun requestsCarryTheBearerTokenOnlyInTheHeader() = runBlocking {
        val repo = repository { Answer(body = """{"calendarDate":"$today","totalSteps":1234}""") }
        assertEquals(1234, repo.dailySummary(today)?.totalSteps)
        val request = requests.single()
        assertEquals("/usersummary-service/usersummary/daily", request.url.encodedPath)
        assertEquals("$today", request.url.queryParameter("calendarDate"))
        assertEquals("Bearer t", request.header("Authorization"))
        // Garmin answers 406 to application/json.
        assertEquals("*/*", request.header("Accept"))
        assertEquals(USER_AGENT, request.header("User-Agent"))
        assertFalse(request.url.toString().contains("Bearer"))
    }

    @Test
    fun aQuietReadFailsAtOnceOnA429AndLeavesTheSyncStatus() = runBlocking {
        val repo = repository { Answer(code = 429, body = "") }
        val status = repo.syncStatus.value
        val day = today.minusDays(40)
        val first = runCatching { repo.quietly { repo.maxMetrics(DateRange(day, day)) } }
        assertTrue(first.exceptionOrNull() is GarminException.RateLimited)
        // No retry, and nothing for the sync status to report.
        assertEquals(1, requests.size)
        assertEquals(status, repo.syncStatus.value)
        // The cooldown it started: the next quiet read fails without a request.
        val next = runCatching { repo.quietly { repo.maxMetrics(DateRange(day, day)) } }
        assertTrue(next.exceptionOrNull() is GarminException.RateLimited)
        assertEquals(1, requests.size)
    }

    @Test
    fun aDayIsFetchedOnceAndThenServedFromTheCache() = runBlocking {
        val repo = repository { Answer(body = """{"calendarDate":"$today","totalSteps":1}""") }
        repo.dailySummary(today)
        clock += 60_000L
        repo.dailySummary(today)
        assertEquals(1, requests.size)
        repo.dailySummary(today, refresh = true)
        assertEquals(2, requests.size)
        repo.clearCache()
        repo.dailySummary(today)
        assertEquals(3, requests.size)
    }

    @Test
    fun aNightWithoutSleepIsNoData() = runBlocking {
        val repo =
            repository { Answer(body = """{"calendarDate":"$today","sleepTimeSeconds":0}""") }
        assertNull(repo.sleep(today))
    }

    @Test
    fun everyCallUsesItsEndpoint() = runBlocking {
        val repo = repository()
        val week = DateRange(LocalDate.parse("2026-11-09"), LocalDate.parse("2026-11-15"))
        repo.hrv(today)
        repo.heartRate(today)
        repo.spo2(today)
        repo.fitnessAge(today)
        repo.dailySummaries(week)
        repo.sleepSummaries(week)
        repo.hrvSummaries(week)
        repo.bodyBattery(week)
        repo.stress(week)
        repo.hydration(week)
        repo.maxMetrics(week)
        repo.weighIns(week)
        repo.wellnessActivities(week)
        repo.activity(7L)
        repo.activityDetails(7L)
        repo.heartRateZones()
        repo.userSettings()
        val expected = listOf(
            "/hrv-service/hrv/$today",
            "/wellness-service/wellness/dailyHeartRate",
            "/wellness-service/wellness/daily/spo2acclimation/$today",
            "/fitnessage-service/fitnessage/v2/$today",
            "/usersummary-service/v2/dailysummaries",
            "/sleep-service/sleep/dailySleepSummariesByDate",
            "/hrv-service/hrv/daily/",
            "/wellness-service/wellness/bodyBattery/reports/daily",
            "/usersummary-service/stats/stress/daily/",
            "/usersummary-service/stats/hydration/daily/",
            "/metrics-service/metrics/maxmet/daily/",
            "/weight-service/weight/range/",
            "/wellnessactivity-service/activity/summary/range/2026-11-09/2026-11-15",
            "/activity-service/activity/7",
            "/activity-service/activity/7/details",
            "/biometric-service/heartRateZones/v2",
            "/userprofile-service/userprofile/settings",
        )
        assertEquals(expected.size, paths.size)
        expected.zip(paths).forEach { (prefix, path) ->
            assertTrue("$path should start with $prefix", path.startsWith(prefix))
        }
    }

    // ------------------------------------------------------------------ ranges

    @Test
    fun aSettledRangeUsesAlignedBucketsWithoutTheLiveTailAndIsCachedForGood() = runBlocking {
        val repo = repository { request -> Answer(body = stepsFor(request)) }
        val range = DateRange(LocalDate.parse("2026-10-01"), LocalDate.parse("2026-11-30"))
        val steps = repo.steps(range)
        assertEquals(range.days().map { it.toString() }, steps.map { it.calendarDate })
        val asked = requestedRanges()
        asked.forEach { part ->
            assertEquals(0L, Math.floorMod(part.start.toEpochDay(), 28L))
            assertTrue(part.dayCount <= 28)
            // A closed range never asks for yesterday and today.
            assertTrue(part.endInclusive.isBefore(today.minusDays(1)))
        }
        assertTrue(
            asked.first().start <= range.start && asked.last().endInclusive >= range.endInclusive,
        )

        repo.steps(range)
        repo.steps(DateRange(LocalDate.parse("2026-10-10"), LocalDate.parse("2026-10-20")))
        assertEquals(asked.size, requests.size)
    }

    @Test
    fun theCurrentBucketFetchesYesterdayAndTodayOnTheirOwn() = runBlocking {
        val repo = repository { request -> Answer(body = stepsFor(request)) }
        val month = DateRange.month(today)
        val steps = repo.steps(month)
        // Clipped to today: no request and no row after it.
        assertEquals(
            DateRange(month.start, today).days().map {
                it.toString()
            },
            steps.map { it.calendarDate },
        )
        assertEquals(DateRange(today.minusDays(1), today), requestedRanges().last())
    }

    @Test
    fun aRangeAfterTodayAsksNothing() = runBlocking {
        val repo = repository()
        val future = DateRange(today.plusDays(5), today.plusDays(10))
        assertTrue(repo.steps(future).isEmpty())
        assertNull(repo.wellnessActivities(future))
        assertTrue(requests.isEmpty())
    }

    @Test
    fun wellnessActivitiesRejectARangeLongerThanGarminAllows() = runBlocking {
        val repo = repository()
        try {
            repo.wellnessActivities(DateRange(today.minusDays(40), today))
            fail("Expected IllegalArgumentException")
        } catch (e: IllegalArgumentException) {
            assertTrue(requests.isEmpty())
        }
    }

    @Test
    fun rangeItemsAreDeduplicatedAndSortedOldestFirst() = runBlocking {
        val repo = repository {
            Answer(
                body = """[{"calendarDate":"2026-11-03","totalSteps":3},
                    {"calendarDate":"2026-11-02","totalSteps":2},
                    {"calendarDate":"2026-11-03","totalSteps":3},
                    {"calendarDate":"2026-10-01","totalSteps":1}]""",
            )
        }
        val steps = repo.steps(
            DateRange(LocalDate.parse("2026-11-02"), LocalDate.parse("2026-11-03")),
        )
        assertEquals(listOf("2026-11-02", "2026-11-03"), steps.map { it.calendarDate })
    }

    @Test
    fun aWeighInWithoutCalendarDateBelongsToItsLocalDay() = runBlocking {
        // 22:30 in Dubai on 20 November: Garmin's `date` is that wall-clock time as epoch millis.
        val local = Instant.parse("2026-11-20T22:30:00Z").toEpochMilli()
        val gmt = Instant.parse("2026-11-20T18:30:00Z").toEpochMilli()
        val metric = """{"date":$local,"timestampGMT":$gmt,"weight":80000.0}"""
        val repo = repository(zone = ZoneId.of("Asia/Dubai")) {
            Answer(body = """{"dailyWeightSummaries":[{"allWeightMetrics":[$metric]}]}""")
        }
        val day = LocalDate.parse("2026-11-20")
        assertEquals(listOf(80.0), repo.weighIns(DateRange.day(day)).map { it.weightKg })
        assertTrue(repo.weighIns(DateRange.day(day.plusDays(1))).isEmpty())
    }

    @Test
    fun weightHistoryNamesTheWeighInBeforeTheRange() = runBlocking {
        // An earlier weigh-in of the same bucket wins over Garmin's older previousDateWeight.
        fun metric(day: String, grams: Int) = """{"calendarDate":"$day","date":${Instant.parse(
            "${day}T07:00:00Z",
        ).toEpochMilli()},"weight":$grams.0}"""
        val repo = repository {
            Answer(
                body = """{"dailyWeightSummaries":[{"allWeightMetrics":[${metric(
                    "2026-11-02",
                    81000,
                )},
                    ${metric("2026-11-20", 80000)}]}],
                    "previousDateWeight":${metric("2026-09-01", 82000)}}""",
            )
        }
        val history = repo.weightHistory(
            DateRange(LocalDate.parse("2026-11-16"), LocalDate.parse("2026-11-22")),
        )
        assertEquals(listOf(80.0), history.entries.map { it.weightKg })
        assertEquals(LocalDate.parse("2026-11-02"), history.previous?.localDate)

        val nothingInBucket = repository {
            Answer(
                body = """{"dailyWeightSummaries":[],"previousDateWeight":${metric(
                    "2026-09-01",
                    82000,
                )}}""",
            )
        }
        val previous = nothingInBucket.weightHistory(
            DateRange.day(LocalDate.parse("2026-11-20")),
        ).previous
        assertEquals(82.0, previous?.weightKg)
        assertEquals(LocalDate.parse("2026-09-01"), previous?.localDate)
    }

    /** A synthetic weigh-in at 07:00 local time on [day] as Garmin writes it. */
    private fun weightMetric(day: String, grams: Int) =
        """{"calendarDate":"$day","date":${Instant.parse("${day}T07:00:00Z").toEpochMilli()},""" +
            """"weight":$grams.0}"""

    @Test
    fun weightHistoryKeepsThePreviousWeighInWhenTheOldestPartIsEmpty() = runBlocking {
        // Regression (#46): an oldest part that answers 204 or names no previousDateWeight keeps
        // the previous weigh-in of a newer part.
        val range = DateRange(LocalDate.parse("2026-10-20"), LocalDate.parse("2026-11-20"))
        val parts = DefaultGarminRepository.requestRanges(
            range,
            DefaultGarminRepository.BUCKET_DAYS,
            today,
        )
        assertTrue("parts: $parts", parts.size >= 2)
        val oldest = "/${parts.first().start}/"
        val newer = """{"dailyWeightSummaries":[],
            "previousDateWeight":${weightMetric("2026-09-01", 82000)}}"""
        for (emptyOldest in listOf(null, """{"dailyWeightSummaries":[]}""")) {
            val repo = repository { request ->
                if (oldest in request.url.encodedPath) {
                    Answer(body = emptyOldest)
                } else {
                    Answer(body = newer)
                }
            }
            val previous = repo.weightHistory(range).previous
            assertEquals("oldest: $emptyOldest", 82.0, previous?.weightKg)
            assertEquals(LocalDate.parse("2026-09-01"), previous?.localDate)
        }
    }

    @Test
    fun aPlaceholderPreviousWeighInIsNoWeighIn() = runBlocking {
        val placeholders = listOf(
            """{"calendarDate":null,"date":null,"weight":null}""",
            """{"calendarDate":"2026-09-01","weight":0.0}""",
        )
        for (placeholder in placeholders) {
            val repo = repository {
                Answer(
                    body = """{"dailyWeightSummaries":[],"previousDateWeight":$placeholder}""",
                )
            }
            val history = repo.weightHistory(DateRange.day(LocalDate.parse("2026-11-20")))
            assertNull(placeholder, history.previous)
            assertTrue(history.entries.isEmpty())
        }
    }

    @Test
    fun theWeighInSearchCostsOneRequestPerBlockAndStopsAtTheFirstWeighIn() = runBlocking {
        val end = WeighInSearch.endBefore(today.minusDays(119))
        val cover = WeighInSearch.lookBackStart(today)
        val blocks = WeighInSearch.blocks(end, cover, today)
        // The second block holds two weigh-ins; the newest wins.
        val repo = repository { request ->
            val path = request.url.encodedPath
            if ("/${blocks[1].start}/" in path) {
                Answer(
                    body = """{"dailyWeightSummaries":[{"allWeightMetrics":[
                        ${weightMetric(blocks[1].start.plusDays(40).toString(), 81000)},
                        ${weightMetric(blocks[1].start.plusDays(90).toString(), 80500)}]}]}""",
                )
            } else {
                Answer(body = """{"dailyWeightSummaries":[]}""")
            }
        }
        val search = WeighInSearch(repo)
        val found = search.latestUpTo(end, cover, today) as WeighInLookup.Found
        assertEquals(blocks[1].start.plusDays(90), found.weighIn.localDate)
        assertEquals(2, requests.size)
        // One request per block, the whole block (≤ 365 days), aligned with the 28-day buckets.
        assertEquals(
            blocks.take(2).map { "/weight-service/weight/range/${it.start}/${it.endInclusive}" },
            paths,
        )
        assertTrue(blocks.all { it.dayCount <= 365 && it.start.toEpochDay() % 28 == 0L })
        // Settled blocks are cached forever: the second search asks nothing.
        requests.clear()
        assertTrue(search.latestUpTo(end, cover, today) is WeighInLookup.Found)
        assertEquals(0, requests.size)
    }

    @Test
    fun theWeighInSearchEndsAfterFiveEmptyBlocks() = runBlocking {
        val end = WeighInSearch.endBefore(today.minusDays(119))
        val cover = WeighInSearch.lookBackStart(today)
        val blocks = WeighInSearch.blocks(end, cover, today)
        // Nothing anywhere (an empty range is 200 with an empty list; 404 counts as empty too).
        val empty = repository { request ->
            if ("/${blocks[2].start}/" in request.url.encodedPath) {
                Answer(code = 404, body = "")
            } else {
                Answer(body = """{"dailyWeightSummaries":[],"previousDateWeight":null}""")
            }
        }
        val none = WeighInSearch(empty).latestUpTo(end, cover, today)
        assertEquals(WeighInLookup.None, none)
        assertEquals(blocks.size, requests.size)
        assertTrue(blocks.size <= WeighInSearch.MAX_BLOCKS)
        // Every block is settled, the 404 one too: a second search asks nothing.
        requests.clear()
        assertEquals(none, WeighInSearch(empty).latestUpTo(end, cover, today))
        assertEquals(0, requests.size)
    }

    /** The own months: a whole page in one request, kept for good, also where Garmin has nothing. */
    @Test
    fun aPageOfDailySummariesIsOneRequestOnce() = runBlocking {
        val pages = SummaryPages.of(today)
        val repo = repository { request ->
            if (request.url.queryParameter("startDate") == "${pages.last().start}") {
                Answer(code = 404, body = "")
            } else {
                val day = request.url.queryParameter("startDate")
                Answer(body = """{"data":[{"calendarDate":"$day"}]}""")
            }
        }
        repeat(2) {
            assertEquals(
                listOf("${pages.first().start}"),
                repo.dailySummaryPage(pages.first()).map { it.calendarDate },
            )
            assertEquals(emptyList<Any>(), repo.dailySummaryPage(pages.last()))
        }
        assertEquals(
            listOf(pages.first(), pages.last()).map { "${it.start}..${it.endInclusive}" },
            requests.map {
                "${it.url.queryParameter("startDate")}..${it.url.queryParameter("endDate")}"
            },
        )
    }

    // ------------------------------------------------------------------ snapshots

    @Test
    fun aFailingDayPartKeepsTheOtherParts() = runBlocking {
        val repo = repository { request ->
            when {
                request.url.encodedPath.startsWith("/hrv-service/") -> Answer(code = 500, body = "")

                request.url.encodedPath.endsWith("/usersummary/daily") ->
                    Answer(body = """{"calendarDate":"$today","totalSteps":42}""")

                else -> Answer()
            }
        }
        // Each part of the day is its own request (DayCalls), loaded on its own.
        val summary = loadPart { DayCalls.summary.load(repo, today) }
        val hrv = loadPart { DayCalls.hrv.load(repo, today) }
        val activities = loadPart { DayCalls.activities.load(repo, today) }
        val others = DayCalls.day
            .filter { it !in listOf(DayCalls.summary, DayCalls.hrv, DayCalls.activities) }
            .map { call -> loadPart { call.load(repo, today) } }
        assertEquals(42, summary.valueOrNull?.totalSteps)
        assertTrue(hrv.errorOrNull is GarminException.Http)
        assertFalse(hrv.errorOrNull?.requiresLogin == true)
        assertEquals(emptyList<Any>(), activities.valueOrNull)
        assertTrue(others.none { it is Part.Failed })
        assertEquals(7, requests.size)
    }

    @Test
    fun aPeriodPartWithALostLoginKeepsTheOtherParts() = runBlocking {
        val repo = repository { request ->
            if (request.url.encodedPath.startsWith(
                    "/sleep-service/",
                )
            ) {
                Answer(code = 401, body = "")
            } else {
                Answer()
            }
        }
        val week = DateRange(LocalDate.parse("2026-11-09"), LocalDate.parse("2026-11-15"))
        // Each part of a week is its own request (PeriodCalls), loaded on its own.
        val parts = (PeriodCalls.compared + PeriodCalls.shownOnly).associateWith { call ->
            loadPart { call.load(repo, week) }
        }
        assertTrue(parts.getValue(PeriodCalls.sleep).errorOrNull is GarminException.Unauthorized)
        assertEquals(emptyList<Any>(), parts.getValue(PeriodCalls.days).valueOrNull)
        assertEquals(1, parts.values.count { it is Part.Failed })
    }

    // ------------------------------------------------------------------ freshness

    @Test
    fun theDataAgeCountsLiveDaysOnly() = runBlocking {
        val repo = repository { Answer(body = """{"totalSteps":1}""") }
        val live = repo.withDataAge { repo.dailySummary(today) }
        assertEquals(now, live.updatedAtMillis)
        assertEquals(now, live.fetchedAtMillis)
        val settled = repo.withDataAge { repo.dailySummary(today.minusDays(10)) }
        assertNull(settled.updatedAtMillis)
        assertEquals(now, settled.fetchedAtMillis)

        assertTrue(repo.isStale(now - 6 * 60_000L, today))
        assertFalse(repo.isStale(now - 60_000L, today))
        assertFalse(repo.isStale(null, today))
        assertFalse(repo.isStale(now - 6 * 60_000L, today.minusDays(10)))
    }

    @Test
    fun aCacheOnlyPeekNeverAsksGarmin() = runBlocking {
        val repo = repository { Answer(body = """{"totalSteps":5}""") }
        assertNull(repo.cachedOnly { repo.dailySummary(today) })
        assertTrue(requests.isEmpty())
        repo.dailySummary(today)
        assertEquals(5, repo.cachedOnly { repo.dailySummary(today) }?.totalSteps)
        assertEquals(1, requests.size)
    }

    /** The ranges of the step requests, from their paths (`…/daily/{start}/{end}`). */
    private fun requestedRanges(): List<DateRange> = paths.map { path ->
        val (start, end) = path.split('/').takeLast(2)
        DateRange(LocalDate.parse(start), LocalDate.parse(end))
    }

    /** One synthetic step row for every day of the requested range. */
    private fun stepsFor(request: Request): String {
        val (start, end) = request.url.encodedPath.split('/').takeLast(2)
        return DateRange(LocalDate.parse(start), LocalDate.parse(end)).days()
            .joinToString(",", "[", "]") {
                """{"calendarDate":"$it","totalSteps":${it.dayOfMonth}}"""
            }
    }
}
