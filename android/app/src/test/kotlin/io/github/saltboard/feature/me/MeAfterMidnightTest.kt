// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.me

import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.cache.CacheJanitor
import io.github.saltboard.data.cache.DiskResponseCache
import io.github.saltboard.data.cache.MemoryResponseCache
import io.github.saltboard.data.repository.CacheCuts
import io.github.saltboard.data.repository.DefaultGarminRepository
import io.github.saltboard.data.repository.DefaultGarminRepositoryTestBase
import io.github.saltboard.testing.FakeClock
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Me and the list of all metrics on the first opening of a day, over the real repository and cache:
 * without a network they show the last day that was read, with its age, until it is a week old, and
 * the cache janitor leaves it there until today's is stored (#345). All bodies are synthetic.
 */
class MeAfterMidnightTest : DefaultGarminRepositoryTestBase() {
    @get:Rule
    val folder = TemporaryFolder()

    private val firstDay = today
    private val cache = MemoryResponseCache()
    private var online = true

    private val repo: DefaultGarminRepository = repository(cache = cache) { request ->
        if (!online) throw IOException("offline")
        Answer(body = bodyOf(request))
    }
    private val loader = MeLoader(repo, FixedDepth())
    private val asked get() = MeRequests.always + MeRequests.weighIn + MeRequests.compared

    /** Garmin's answer for the days of [request]: a resting heart rate, an estimate, an age. */
    private fun bodyOf(request: Request): String? {
        val path = request.url.encodedPath
        val dates = DATE.findAll(request.url.toString()).map { LocalDate.parse(it.value) }.toList()
        fun perDay(item: (LocalDate) -> String) = DateRange(dates.first(), dates.last()).days()
            .joinToString(",", "[", "]", transform = item)
        return when {
            "dailysummaries" in path -> perDay {
                """{"calendarDate":"$it","heartRate":{"restingValue":52},""" +
                    """"bodyBattery":{"latestValue":55},"includesWellnessData":true}"""
            }

            "maxmet" in path -> perDay {
                """{"generic":{"calendarDate":"$it",""" +
                    """"vo2MaxPreciseValue":47.6,"vo2MaxValue":48.0}}"""
            }

            "fitnessage" in path -> """{"fitnessAge":35.2,"chronologicalAge":41}"""

            else -> null
        }
    }

    private fun load() = runBlocking {
        val read = asked.fold(MeParts(today)) { loaded, request ->
            request.load(repo, loader, today, refresh = false).into(loaded)
        }
        assertEquals(emptyList<Any>(), read.errors)
    }

    /** What the cache alone gives today. */
    private fun peek(): MeParts = runBlocking {
        asked.fold(MeParts(today)) { found, request ->
            request.peek(repo, loader, today)?.into(found) ?: found
        }
    }

    private fun moveOn(days: Long) {
        today = firstDay.plusDays(days)
        clock = now + days * DAY_MILLIS
    }

    private fun runJanitor() = runBlocking {
        val dir = folder.newFolder()
        CacheJanitor(
            cache = cache,
            responses = DiskResponseCache(File(dir, "garmin-cache")),
            fitExtrasDir = File(dir, "missing"),
            leftovers = { CacheCuts.leftovers(today) },
            clock = FakeClock(millisAt = { clock }),
        ).run()
    }

    private fun assertShowsTheFirstDay() {
        val parts = peek()
        val model = MeModelBuilder.build(parts, showWeight = true)
        assertEquals("$today", firstDay, (model.hero.valueOrNull as Vo2Hero).latest.date)
        assertEquals(52.0, model.restingHr.valueOrNull!!.mean, 0.0)
        assertEquals("dated, as it is not today's", firstDay, model.fitnessAge.valueOrNull!!.from)
        assertEquals("with the age of that day", now, parts.updatedAtMillis)
        val battery = AllMetrics.readings(parts).getValue(DetailMetric.BodyBattery)
        assertEquals(MetricReading(55.0, firstDay), battery)
    }

    @Test
    fun withoutANetworkTheLastDayShowsWithItsAge() {
        load()
        online = false
        val sent = requests.size
        for (days in listOf(1L, 2L, 3L, 7L)) {
            moveOn(days)
            assertShowsTheFirstDay()
            runJanitor()
            assertShowsTheFirstDay()
        }
        assertEquals("the cache alone", sent, requests.size)
        moveOn(8)
        assertNull(peek().vo2)
        assertNull(peek().days)
    }

    /** Every day of a block, so every way a range is cut in two comes up. */
    @Test
    fun theDayBeforeIsFoundOnEveryDayOfABlock() {
        for (day in 0L until DefaultGarminRepository.BUCKET_DAYS) {
            runBlocking { repo.clearCache() }
            online = true
            moveOn(day)
            load()
            online = false
            moveOn(day + 1)
            runJanitor()
            val estimate = MeModelBuilder.build(peek(), showWeight = true).hero.valueOrNull
            assertEquals(today.minusDays(1), (estimate as Vo2Hero).latest.date)
        }
    }

    /** Once today is read, the cuts of the days before are leftovers like any other. */
    @Test
    fun todaysAnswersReplaceTheEarlierOnes() {
        load()
        moveOn(1)
        load()
        val today = peek()
        runJanitor()
        assertEquals(today, peek())
        assertEquals(clock, today.updatedAtMillis)
        val left = CacheCuts.leftovers(this.today)
            .flatMap { it.gone + it.earlierCuts }
            .filter { it.startsWith("summary/range") }
        assertTrue(left.isNotEmpty())
        assertTrue(runBlocking { left.all { cache.get(it) == null } })
    }

    private companion object {
        const val DAY_MILLIS = 24 * 3_600_000L
        val DATE = Regex("""\d{4}-\d{2}-\d{2}""")
    }
}
