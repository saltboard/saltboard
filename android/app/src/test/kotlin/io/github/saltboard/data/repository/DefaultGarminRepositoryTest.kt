// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.repository

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.auth.SessionFence
import io.github.saltboard.data.cache.CachePolicy
import io.github.saltboard.data.cache.DiskResponseCache
import io.github.saltboard.data.cache.MemoryResponseCache
import io.github.saltboard.data.cache.ResponseCache
import io.github.saltboard.data.fit.FitLimits
import io.github.saltboard.data.network.GarminApiExecutor
import io.github.saltboard.data.network.GarminException
import io.github.saltboard.data.network.HttpClients
import io.github.saltboard.testing.RecordingDispatcher
import io.github.saltboard.testing.fakeTokens
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Collections
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import okio.BufferedSource
import okio.ForwardingSource
import okio.Source
import okio.Timeout
import okio.buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * [DefaultGarminRepository] end to end over the real Retrofit interface, the real executor and
 * the real OkHttp clients, with a fake transport (an interceptor that answers instead of Garmin):
 * the requests it sends (paths, parameters, headers), range buckets and the cache, paging through
 * activities, snapshots whose parts fail on their own, the data age and the cache-only mode. All
 * bodies are synthetic.
 */
class DefaultGarminRepositoryTest {
    private val today = LocalDate.parse("2026-12-05")
    private val now = Instant.parse("2026-12-05T10:00:00Z").toEpochMilli()

    /** The clock of the executor and the repository; tests move it on when time matters. */
    private var clock = now
    private val requests: MutableList<Request> = Collections.synchronizedList(mutableListOf())

    /** What the fake Garmin answers: a status and a body (null = 204). */
    private data class Answer(val code: Int = 200, val body: String? = "null")

    private fun repository(
        zone: ZoneId = ZoneOffset.UTC,
        respondBody: ((Request) -> ResponseBody)? = null,
        io: CoroutineDispatcher = Dispatchers.IO,
        cache: ResponseCache = MemoryResponseCache(),
        respond: (Request) -> Answer = { Answer() },
    ): DefaultGarminRepository {
        val tokens = fakeTokens()
        val client = HttpClients.api(HttpClients.base(USER_AGENT, debugLogging = true), tokens)
            .newBuilder()
            .addInterceptor { chain ->
                val request = chain.request()
                requests += request
                val answer = respond(request)
                Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(if (answer.body == null && answer.code == 200) 204 else answer.code)
                    .message("HTTP ${answer.code}")
                    .body(respondBody?.invoke(request) ?: answer.body.orEmpty().toResponseBody())
                    .build()
            }
            .build()
        return DefaultGarminRepository(
            api = HttpClients.retrofit(client),
            executor = GarminApiExecutor(
                tokens,
                cache,
                SessionFence(),
                clock = { clock },
                zone = { zone },
            ),
            cache = cache,
            today = { today },
            nowMillis = { clock },
            zone = { zone },
            io = io,
        )
    }

    private val paths: List<String> get() = synchronized(requests) {
        requests.map { it.url.encodedPath }
    }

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

    // ------------------------------------------------------------------ activity details

    /** Details with a two-point track: the body Garmin sends when it has them. */
    private val detailsWithTrack =
        """{"activityId":7,"geoPolylineDTO":{"polyline":[""" +
            """{"lat":-33.05,"lon":68.25},{"lat":-33.04,"lon":68.26}]}}"""

    private val detailsPath = "/activity-service/activity/7/details"

    @Test
    fun aDetails404IsNoDetailsAndAskedOnceUntilTheEntryIsStale() = runBlocking {
        // Garmin answers the details of every activity with 404 (#225).
        val repo = repository { Answer(code = 404, body = "") }
        assertNull("a 404 is no details, not an error", repo.activityDetails(7L))
        clock += CachePolicy.ACTIVITY_MAX_AGE_MILLIS - 60_000L
        assertNull(repo.activityDetails(7L))
        assertEquals("every later open is served from the cache", listOf(detailsPath), paths)
        // Asked again once the activity's data may have changed: after its max age, on a pull.
        clock += 120_000L
        assertNull(repo.activityDetails(7L))
        assertEquals(2, requests.size)
        clock += 1_000L
        assertNull(repo.activityDetails(7L, refresh = true))
        assertEquals(3, requests.size)
        assertNull(repo.activityDetails(7L))
        assertEquals(3, requests.size)
    }

    @Test
    fun aLaterAnswerWithDetailsReplacesACached404() = runBlocking {
        var answer = Answer(code = 404, body = "")
        val repo = repository { answer }
        assertNull(repo.activityDetails(7L))
        answer = Answer(body = detailsWithTrack)
        clock += 1_000L
        assertTrue(requireNotNull(repo.activityDetails(7L, refresh = true)).hasTrack)
        assertTrue(requireNotNull(repo.activityDetails(7L)).hasTrack)
        assertEquals(2, requests.size)
    }

    @Test
    fun aDetails404NeverReplacesCachedDetails() = runBlocking {
        var answer = Answer(body = detailsWithTrack)
        val repo = repository { answer }
        assertTrue(requireNotNull(repo.activityDetails(7L)).hasTrack)
        answer = Answer(code = 404, body = "")
        // A pull and a stale entry both ask, and both keep the track already on the phone.
        clock += 1_000L
        assertTrue(requireNotNull(repo.activityDetails(7L, refresh = true)).hasTrack)
        clock += CachePolicy.ACTIVITY_MAX_AGE_MILLIS + 60_000L
        assertTrue(requireNotNull(repo.activityDetails(7L)).hasTrack)
        assertEquals(3, requests.size)
        // The kept details count as fresh again: the next open asks nothing.
        assertTrue(requireNotNull(repo.activityDetails(7L)).hasTrack)
        assertEquals(3, requests.size)
    }

    @Test
    fun aCachedDetails404SurvivesARestartAndSignOutClearsIt() = runBlocking {
        val dir = Files.createTempDirectory("details-404").toFile()
        try {
            val first = repository(cache = DiskResponseCache(dir)) { Answer(code = 404, body = "") }
            assertNull(first.activityDetails(7L))
            // A new process: a new repository over the same files asks nothing.
            val restarted =
                repository(cache = DiskResponseCache(dir)) { Answer(code = 404, body = "") }
            assertNull(restarted.activityDetails(7L))
            assertEquals(1, requests.size)
            // Sign-out wipes the response cache (AppContainer's wipers): asked again.
            restarted.clearCache()
            assertNull(restarted.activityDetails(7L))
            assertEquals(2, requests.size)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun otherDetailsErrorsAreStillErrorsAndNotCached() = runBlocking {
        val repo = repository { Answer(code = 500, body = "") }
        val error = runCatching { repo.activityDetails(7L) }.exceptionOrNull()
        assertTrue(error is GarminException.Http)
        runCatching { repo.activityDetails(7L) }
        assertEquals(2, requests.size)
    }

    @Test
    fun theActivitysOwn404IsStillNotFound() = runBlocking {
        // Only the activity's own 404 says "Not available for this account" (#223).
        val repo = repository { Answer(code = 404, body = "") }
        val error = runCatching { repo.activity(7L) }.exceptionOrNull()
        assertTrue(error is GarminException.NotFound)
    }

    // ------------------------------------------------------------------ activities

    @Test
    fun anActivityPageSendsOffsetLimitAndFilters() = runBlocking {
        val repo = repository { Answer(body = "[]") }
        val week = DateRange(LocalDate.parse("2026-11-09"), LocalDate.parse("2026-11-15"))
        repo.activities(start = 40, limit = 20, range = week, activityType = "running")
        repo.activities(start = 0, limit = 20)
        val (filtered, open) = requests.map { it.url }
        assertEquals("40", filtered.queryParameter("start"))
        assertEquals("20", filtered.queryParameter("limit"))
        assertEquals("2026-11-09", filtered.queryParameter("startDate"))
        assertEquals("2026-11-15", filtered.queryParameter("endDate"))
        assertEquals("running", filtered.queryParameter("activityType"))
        assertNull(open.queryParameter("startDate"))
        assertNull(open.queryParameter("activityType"))
    }

    @Test
    fun activitiesInPagesThroughTheSearchUntilAShortPage() = runBlocking {
        val total = 230
        val repo = repository { request ->
            val start = request.url.queryParameter("start")!!.toInt()
            val limit = request.url.queryParameter("limit")!!.toInt()
            val ids = (start until minOf(start + limit, total)).map { total - it }
            Answer(body = ids.joinToString(",", "[", "]") { """{"activityId":$it}""" })
        }
        val all = repo.activitiesIn(DateRange(today.minusDays(400), today))
        assertEquals((230L downTo 1L).toList(), all.map { it.activityId })
        assertEquals(listOf("0", "100", "200"), requests.map { it.url.queryParameter("start") })
        assertTrue(requests.all { it.url.queryParameter("limit") == "100" })
    }

    @Test
    fun activitiesInKeepsPagingWhenGarminCapsThePageSilently() = runBlocking {
        // Only limit=40 is verified: a Garmin that returns at most 50 rows must not end the sweep.
        val total = 120
        val repo = repository { request ->
            val start = request.url.queryParameter("start")!!.toInt()
            val ids = (start until minOf(start + 50, total)).map { total - it }
            Answer(body = ids.joinToString(",", "[", "]") { """{"activityId":$it}""" })
        }
        val all = repo.activitiesIn(DateRange(today.minusDays(400), today))
        assertEquals((120L downTo 1L).toList(), all.map { it.activityId })
        assertEquals(listOf("0", "50", "100"), requests.map { it.url.queryParameter("start") })
    }

    @Test
    fun oneActivityWithoutAnIdDoesNotFailThePage() = runBlocking {
        val repo = repository {
            Answer(body = """[{"activityId":2},{"activityName":"broken"},{"activityId":1}]""")
        }
        val all = repo.activitiesIn(DateRange(today.minusDays(7), today))
        assertEquals(listOf(2L, 1L), all.map { it.activityId })
    }

    @Test
    fun theActivityFileIsStreamedToTheTargetOnTheIoDispatcher() = runBlocking {
        val dir = Files.createTempDirectory("saltboard-download").toFile()
        try {
            val target = File(dir, "nested/1.zip")
            val io = RecordingDispatcher(Dispatchers.IO)
            val repo = repository(io = io) { Answer(body = "PK-synthetic") }
            assertEquals(ActivityFileDownload.Saved, repo.downloadActivityFile(1L, target))
            assertEquals("PK-synthetic", target.readText())
            assertTrue(io.dispatches > 0)
            assertEquals("/download-service/files/activity/1", requests.single().url.encodedPath)

            val none = repository { Answer(body = null) }
            assertEquals(
                ActivityFileDownload.NoFile,
                none.downloadActivityFile(2L, File(dir, "2.zip")),
            )
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun aDownloadCutOffMidwayIsANetworkErrorAndLeavesNoFile() = runBlocking {
        val dir = Files.createTempDirectory("saltboard-download").toFile()
        try {
            val target = File(dir, "1.zip")
            val repo = repository(respondBody = { cutOffBody() })
            try {
                repo.downloadActivityFile(1L, target)
                fail("Expected a network error")
            } catch (e: GarminException.Network) {
                assertFalse(target.exists())
            }
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun aDownloadOverTheCapStopsThereAndLeavesNoFile() = runBlocking {
        val dir = Files.createTempDirectory("saltboard-download").toFile()
        try {
            val target = File(dir, "1.zip")
            val zeros = EndlessZeros(declaredLength = -1L)
            val repo = repository(respondBody = { zeros })
            assertEquals(ActivityFileDownload.TooLarge, repo.downloadActivityFile(1L, target))
            assertFalse(target.exists())
            // It stopped at the cap instead of reading the endless body.
            assertTrue(zeros.served <= FitLimits.MAX_DOWNLOAD_BYTES + 2 * 64 * 1024)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun aDeclaredLengthOverTheCapIsRefusedBeforeReading() = runBlocking {
        val dir = Files.createTempDirectory("saltboard-download").toFile()
        try {
            val target = File(dir, "1.zip")
            val zeros = EndlessZeros(declaredLength = FitLimits.MAX_DOWNLOAD_BYTES + 1)
            val repo = repository(respondBody = { zeros })
            assertEquals(ActivityFileDownload.TooLarge, repo.downloadActivityFile(1L, target))
            assertFalse(target.exists())
            assertEquals(0L, zeros.served)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun aLargeActivityFileUnderTheCapIsSavedWhole() = runBlocking {
        val dir = Files.createTempDirectory("saltboard-download").toFile()
        try {
            val target = File(dir, "1.zip")
            // A 24-hour activity recorded every second is well under 10 MB; twice that is kept.
            val size = 20L * 1024 * 1024
            val repo =
                repository(respondBody = { EndlessZeros(declaredLength = -1L, limit = size) })
            assertEquals(ActivityFileDownload.Saved, repo.downloadActivityFile(1L, target))
            assertEquals(size, target.length())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun copyAtMostCopiesUpToTheLimitAndRefusesOneByteMore() {
        val exact = ByteArrayOutputStream()
        assertTrue(copyAtMost(ByteArray(10).inputStream(), exact, 10))
        assertEquals(10, exact.size())
        val over = ByteArrayOutputStream()
        assertFalse(copyAtMost(ByteArray(11).inputStream(), over, 10))
        assertTrue(over.size() <= 10)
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
        val parts = PeriodCalls.own.associateWith { call ->
            loadPart { call.load(repo, week, today) }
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

    /** A body whose first bytes arrive, then the connection resets. */
    private fun cutOffBody(): ResponseBody = object : ResponseBody() {
        override fun contentType(): MediaType? = null

        override fun contentLength(): Long = -1L

        override fun source(): BufferedSource {
            val firstBytes = Buffer().writeUtf8("PK")
            return object : ForwardingSource(firstBytes) {
                private var sent = false

                override fun read(sink: Buffer, byteCount: Long): Long {
                    if (sent) throw IOException("connection reset")
                    sent = true
                    return super.read(sink, byteCount)
                }
            }.buffer()
        }
    }

    /**
     * A body of zeros: endless, or [limit] bytes long; [declaredLength] is its Content-Length
     * (-1 for none). [served] counts the bytes read from it.
     */
    private class EndlessZeros(
        private val declaredLength: Long,
        private val limit: Long = Long.MAX_VALUE,
    ) : ResponseBody() {
        var served = 0L
            private set

        override fun contentType(): MediaType? = null

        override fun contentLength(): Long = declaredLength

        override fun source(): BufferedSource = object : Source {
            override fun read(sink: Buffer, byteCount: Long): Long {
                if (served >= limit) return -1L
                val n = minOf(byteCount, CHUNK, limit - served)
                sink.write(ByteArray(n.toInt()))
                served += n
                return n
            }

            override fun timeout(): Timeout = Timeout.NONE

            override fun close() = Unit
        }.buffer()

        private companion object {
            const val CHUNK = 64L * 1024
        }
    }

    private companion object {
        const val USER_AGENT = "Saltboard-test"
    }
}
