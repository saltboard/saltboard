// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.me

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.DailySleep
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.model.FitnessAge
import io.github.saltboard.data.model.HrvSummary
import io.github.saltboard.data.model.MaxMetDay
import io.github.saltboard.data.model.WeightEntry
import io.github.saltboard.data.network.QuietRequest
import io.github.saltboard.data.prefs.Vo2HistoryDepth
import io.github.saltboard.data.repository.CacheOnlyRequest
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.feature.me.MeFixtures.day
import io.github.saltboard.feature.me.MeFixtures.hrv
import io.github.saltboard.feature.me.MeFixtures.night
import io.github.saltboard.feature.me.MeFixtures.run
import io.github.saltboard.testing.FakeGarminRepository
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.currentCoroutineContext

/**
 * An account with wellness data on every day from [firstDay] on. Every call goes through [fake], so
 * the cache and the request log stay real; each request can be held or fail.
 */
internal class MeRepository(
    private val firstDay: LocalDate,
    val fake: FakeGarminRepository = FakeGarminRepository(),
) : GarminRepository by fake {
    /** Days with a VO2max estimate. */
    var vo2Days: Set<LocalDate> = emptySet()
    var vo2Error: GarminException? = null

    /** Holds the VO2max requests that go to Garmin; the cache answers at once. */
    var vo2Gate: CompletableDeferred<Unit>? = null

    /** Days with a fitness age; null = every day. */
    var ageDays: Set<LocalDate>? = null
    var ageError: GarminException? = null
    var hrvStatus: String? = "BALANCED"
    var restingHr = 50
    var daysError: GarminException? = null
    var pagesError: GarminException? = null

    /** Thrown by a block of the weigh-in search that goes to Garmin. */
    var blockError: GarminException? = null

    /** The blocks of the weigh-in search that went to Garmin, and whether each was a quiet read. */
    val blocks = mutableListOf<Pair<DateRange, Boolean>>()

    /** What a pull asked for past the cache. */
    val refreshed = mutableListOf<String>()

    fun requests(prefix: String): List<String> = fake.network.filter { it.startsWith(prefix) }

    private fun note(key: String, refresh: Boolean) {
        if (refresh) refreshed += key
    }

    private fun DateRange.known() = days().filter { !it.isBefore(firstDay) }

    override suspend fun dailySummaries(range: DateRange, refresh: Boolean): List<DailySummaryV2> {
        note("summaries/$range", refresh)
        daysError?.let { throw it }
        fake.dailySummaries(range, refresh)
        return range.known().map { day(it, restingHr = restingHr) }
    }

    /** The pages of the own months that went to Garmin. */
    val pages: List<String> get() = requests("page/")

    override suspend fun dailySummaryPage(page: DateRange): List<DailySummaryV2> {
        if (currentCoroutineContext()[CacheOnlyRequest] == null) pagesError?.let { throw it }
        fake.dailySummaryPage(page)
        return page.known().map { day(it) }
    }

    override suspend fun sleepSummaries(range: DateRange, refresh: Boolean): List<DailySleep> {
        note("sleeps/$range", refresh)
        fake.sleepSummaries(range, refresh)
        return range.known().map { night(it) }
    }

    override suspend fun hrvSummaries(range: DateRange, refresh: Boolean): List<HrvSummary> {
        note("hrvs/$range", refresh)
        fake.hrvSummaries(range, refresh)
        return range.known().map { hrv(it, status = hrvStatus) }
    }

    override suspend fun maxMetrics(range: DateRange, refresh: Boolean): List<MaxMetDay> {
        note("maxmet/$range", refresh)
        if (currentCoroutineContext()[CacheOnlyRequest] == null) {
            vo2Gate?.await()
            vo2Error?.let { throw it }
        }
        fake.maxMetrics(range, refresh)
        return range.days().filter { it in vo2Days }.map { run(it, 47.0) }
    }

    override suspend fun fitnessAge(date: LocalDate, refresh: Boolean): FitnessAge? {
        note("fitnessage/$date", refresh)
        ageError?.let { throw it }
        fake.fitnessAge(date, refresh)
        return MeFixtures.AGE.takeIf { ageDays?.contains(date) != false }
    }

    override suspend fun weighInBlock(block: DateRange, refresh: Boolean): List<WeightEntry> {
        val context = currentCoroutineContext()
        if (context[CacheOnlyRequest] == null && "weight/block/$block" !in fake.cached) {
            blocks += block to (context[QuietRequest] != null)
            blockError?.let { throw it }
        }
        return fake.weighInBlock(block, refresh)
    }
}

/** How far back "Show earlier" of the VO2max detail went: [day]. */
internal class FixedDepth(private val day: LocalDate? = null) : Vo2HistoryDepth {
    override suspend fun oldestRead(): LocalDate? = day

    override fun session(): Long = 0

    override suspend fun remember(day: LocalDate, session: Long) = Unit

    override suspend fun wipe() = Unit
}
