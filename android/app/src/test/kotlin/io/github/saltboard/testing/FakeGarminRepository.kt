// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.testing

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.Activity
import io.github.saltboard.data.model.ActivityDetails
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.BodyBatteryDay
import io.github.saltboard.data.model.DailySleep
import io.github.saltboard.data.model.DailySummary
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.model.FitnessAge
import io.github.saltboard.data.model.HeartRateDay
import io.github.saltboard.data.model.HrvDay
import io.github.saltboard.data.model.HrvSummary
import io.github.saltboard.data.model.MaxMetDay
import io.github.saltboard.data.model.WeightEntry
import io.github.saltboard.data.model.WeightHistory
import io.github.saltboard.data.repository.ActivityFileDownload
import io.github.saltboard.data.repository.Fetched
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.request.CacheOnlyRequest
import io.github.saltboard.data.request.DataAgeCollector
import io.github.saltboard.data.request.SyncStatus
import java.io.File
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext

/**
 * In-memory [GarminRepository] for ViewModel and prefetch tests. Every call is identified by a key
 * made of its name and arguments, like a cache key. A key not yet in [cached] is a "network
 * request": it is recorded in [network] and then cached. Inside [GarminRepository.cachedOnly] a key
 * that is not cached is a miss (recorded in [misses]), as in the real executor. All data is empty
 * (nulls and empty lists) except the weigh-ins set in [weights] and [weightPrevious] and the
 * [answers] a test sets by key. A test can also hold a request ([held]), fail it ([errors]) and
 * give an answer an age ([ageOf]).
 */
class FakeGarminRepository : GarminRepository {
    /** Keys answered from the cache. */
    val cached = mutableSetOf<String>()

    /** Keys that went to "Garmin", in order. */
    val network = mutableListOf<String>()

    /** Keys a cache-only call asked for but did not find. */
    val misses = mutableListOf<String>()

    /** What [isStale] answers. */
    var stale = false

    /** Weigh-ins the weight calls answer, each in the ranges that hold its day. */
    var weights: List<WeightEntry> = emptyList()

    /** The weigh-in [weightHistory] names before every range (Garmin's `previousDateWeight`). */
    var weightPrevious: WeightEntry? = null

    /** What a key answers instead of nothing. */
    val answers = mutableMapOf<String, Any?>()

    /** Requests that wait until the test completes them; a cache-only read answers at once. */
    val held = mutableMapOf<String, CompletableDeferred<Unit>>()

    /** Requests that fail, cached or not, as a refresh does; a cache-only read still answers. */
    val errors = mutableMapOf<String, GarminException>()

    /** When the live data of a key was fetched; null = final. [withDataAge] reports the oldest. */
    var ageOf: (String) -> Long? = { null }

    override val syncStatus = MutableStateFlow(SyncStatus())

    private suspend fun <T> call(key: String, value: T): T {
        val cacheOnly = currentCoroutineContext()[CacheOnlyRequest]
        if (cacheOnly == null) {
            held[key]?.await()
            errors[key]?.let { throw it }
        }
        if (key !in cached) {
            if (cacheOnly != null) {
                cacheOnly.onMiss()
                misses += key
                throw GarminException.Network(IOException("Not cached"))
            }
            network += key
            cached += key
        }
        ageOf(key)?.let { currentCoroutineContext()[DataAgeCollector]?.report(it) }
        @Suppress("UNCHECKED_CAST")
        return if (key in answers) answers[key] as T else value
    }

    override suspend fun dailySummary(date: LocalDate, refresh: Boolean): DailySummary? =
        call("summary/$date", null)

    override suspend fun sleep(date: LocalDate, refresh: Boolean): DailySleep? =
        call("sleep/$date", null)

    override suspend fun hrv(date: LocalDate, refresh: Boolean): HrvDay? = call("hrv/$date", null)

    override suspend fun heartRate(date: LocalDate, refresh: Boolean): HeartRateDay? =
        call("hr/$date", null)

    override suspend fun fitnessAge(date: LocalDate, refresh: Boolean): FitnessAge? =
        call("fitnessage/$date", null)

    override suspend fun dailySummaries(range: DateRange, refresh: Boolean): List<DailySummaryV2> =
        call("summaries/$range", emptyList())

    override suspend fun dailySummaryPage(page: DateRange): List<DailySummaryV2> =
        call("page/$page", emptyList())

    override suspend fun sleepSummaries(range: DateRange, refresh: Boolean): List<DailySleep> =
        call("sleeps/$range", emptyList())

    override suspend fun hrvSummaries(range: DateRange, refresh: Boolean): List<HrvSummary> =
        call("hrvs/$range", emptyList())

    override suspend fun bodyBattery(range: DateRange, refresh: Boolean): List<BodyBatteryDay> =
        call("bb/$range", emptyList())

    override suspend fun maxMetrics(range: DateRange, refresh: Boolean): List<MaxMetDay> =
        call("maxmet/$range", emptyList())

    override suspend fun weighIns(range: DateRange, refresh: Boolean): List<WeightEntry> =
        weightHistory(range, refresh).entries

    /** Like the real repository: one key per range; [weights] of the range and [weightPrevious]. */
    override suspend fun weightHistory(range: DateRange, refresh: Boolean): WeightHistory {
        val entries = weights.filter { entry -> entry.localDate?.let { it in range } ?: false }
        return call("weight/$range", WeightHistory(entries, weightPrevious))
    }

    /** Like the real repository: one key per search block; the [weights] of the block. */
    override suspend fun weighInBlock(block: DateRange, refresh: Boolean): List<WeightEntry> {
        val entries = weights.filter { entry -> entry.localDate?.let { it in block } ?: false }
        return call("weight/block/$block", entries)
    }

    override suspend fun activities(
        start: Int,
        limit: Int,
        range: DateRange?,
        activityType: String?,
        refresh: Boolean,
    ): List<ActivityListItem> = call("activities/$start/$limit/$range/$activityType", emptyList())

    override suspend fun activitiesIn(range: DateRange, refresh: Boolean): List<ActivityListItem> =
        activities(0, ACTIVITY_PAGE, range, null, refresh)

    override suspend fun activity(id: Long, refresh: Boolean): Activity? =
        call("activity/$id", null)

    override suspend fun activityDetails(id: Long, refresh: Boolean): ActivityDetails? =
        call("details/$id", null)

    override suspend fun downloadActivityFile(id: Long, target: File) = ActivityFileDownload.NoFile

    override suspend fun clearCache() = cached.clear()

    override suspend fun <T> withDataAge(block: suspend () -> T): Fetched<T> {
        val age = DataAgeCollector(currentCoroutineContext()[DataAgeCollector])
        return Fetched(withContext(age) { block() }, age.oldestMillis)
    }

    override fun isStale(updatedAtMillis: Long?, lastDate: LocalDate): Boolean = stale

    private companion object {
        /** Page size of the real `activitiesIn` (one page covers a day or a period here). */
        const val ACTIVITY_PAGE = 100
    }
}

/**
 * For fakes that answer a call without a cache: inside [GarminRepository.cachedOnly] the call is a
 * miss, as in the real executor for a key that is not cached, so a cache-only read never counts as
 * a request.
 */
suspend fun missIfCacheOnly() {
    val cacheOnly = currentCoroutineContext()[CacheOnlyRequest] ?: return
    cacheOnly.onMiss()
    throw GarminException.Network(IOException("Not cached"))
}
