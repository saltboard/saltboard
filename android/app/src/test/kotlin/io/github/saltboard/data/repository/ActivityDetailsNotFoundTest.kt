// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.repository

import io.github.saltboard.data.auth.SessionFence
import io.github.saltboard.data.cache.CachePolicy
import io.github.saltboard.data.cache.DiskResponseCache
import io.github.saltboard.data.cache.MemoryResponseCache
import io.github.saltboard.data.cache.ResponseCache
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.network.GarminApiExecutor
import io.github.saltboard.data.network.HttpClients
import io.github.saltboard.testing.FakeClock
import io.github.saltboard.testing.fakeTokens
import java.nio.file.Files
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Collections
import kotlinx.coroutines.runBlocking
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Garmin answers the activity details with 404 for every activity of an account (#225): the 404
 * is cached as no details, asked again only when the entry is stale or on a pull, never replaces
 * cached details with data, survives a restart and is wiped on sign-out. End to end over Retrofit,
 * the real executor and OkHttp, with a fake transport; all bodies are synthetic.
 */
class ActivityDetailsNotFoundTest {
    private val today = LocalDate.parse("2026-12-05")
    private var clock = Instant.parse("2026-12-05T10:00:00Z").toEpochMilli()
    private val requests: MutableList<Request> = Collections.synchronizedList(mutableListOf())

    /** What the fake Garmin answers: a status and a body. */
    private data class Answer(val code: Int = 200, val body: String = "")

    private val notFound = Answer(code = 404)

    /** Details with a two-point track: the body Garmin sends when it has them. */
    private val withTrack = Answer(
        body = """{"activityId":7,"geoPolylineDTO":{"polyline":[""" +
            """{"lat":-33.05,"lon":68.25},{"lat":-33.04,"lon":68.26}]}}""",
    )

    private fun repository(
        cache: ResponseCache = MemoryResponseCache(),
        respond: (Request) -> Answer,
    ): DefaultGarminRepository {
        val tokens = fakeTokens()
        val client = HttpClients.api(
            HttpClients.base("Saltboard-test", debugLogging = false),
            tokens,
        )
            .newBuilder()
            .addInterceptor { chain ->
                val request = chain.request()
                requests += request
                val answer = respond(request)
                Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(answer.code)
                    .message("HTTP ${answer.code}")
                    .body(answer.body.toResponseBody())
                    .build()
            }
            .build()
        return DefaultGarminRepository(
            api = HttpClients.retrofit(client),
            executor = GarminApiExecutor(
                tokens,
                cache,
                SessionFence(),
                clock = FakeClock(millisAt = { clock }, zoneAt = { ZoneOffset.UTC }),
            ),
            cache = cache,
            clock = FakeClock({ today }, { clock }, { ZoneOffset.UTC }),
        )
    }

    @Test
    fun aDetails404IsNoDetailsAndAskedOnceUntilTheEntryIsStale() = runBlocking {
        val repo = repository { notFound }
        assertNull("a 404 is no details, not an error", repo.activityDetails(7L))
        clock += CachePolicy.ACTIVITY_MAX_AGE_MILLIS - 60_000L
        assertNull(repo.activityDetails(7L))
        assertEquals(
            "every later open is served from the cache",
            listOf("/activity-service/activity/7/details"),
            requests.map { it.url.encodedPath },
        )
        // Asked again when the activity may have changed: after its max age, and on a pull.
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
        var answer = notFound
        val repo = repository { answer }
        assertNull(repo.activityDetails(7L))
        answer = withTrack
        clock += 1_000L
        assertTrue(requireNotNull(repo.activityDetails(7L, refresh = true)).hasTrack)
        assertTrue(requireNotNull(repo.activityDetails(7L)).hasTrack)
        assertEquals(2, requests.size)
    }

    @Test
    fun aDetails404NeverReplacesCachedDetails() = runBlocking {
        var answer = withTrack
        val repo = repository { answer }
        assertTrue(requireNotNull(repo.activityDetails(7L)).hasTrack)
        answer = notFound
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
            assertNull(repository(DiskResponseCache(dir)) { notFound }.activityDetails(7L))
            // A new process: a new repository over the same files asks nothing.
            val restarted = repository(DiskResponseCache(dir)) { notFound }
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
        val repo = repository { Answer(code = 500) }
        assertTrue(
            runCatching {
                repo.activityDetails(7L)
            }.exceptionOrNull() is GarminException.Http,
        )
        runCatching { repo.activityDetails(7L) }
        assertEquals(2, requests.size)
    }

    @Test
    fun theActivitysOwn404IsStillNotFound() = runBlocking {
        // Only the activity's own 404 says "Not available for this account" (#223).
        val repo = repository { notFound }
        assertTrue(runCatching { repo.activity(7L) }.exceptionOrNull() is GarminException.NotFound)
    }
}
