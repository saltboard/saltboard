// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.testing

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.model.Activity
import io.github.saltboard.data.model.ActivityDetails
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.BodyBatteryDay
import io.github.saltboard.data.model.DailySleep
import io.github.saltboard.data.model.DailySummary
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.model.FitnessAge
import io.github.saltboard.data.model.HeartRateDay
import io.github.saltboard.data.model.HeartRateZones
import io.github.saltboard.data.model.HrvDay
import io.github.saltboard.data.model.HrvSummary
import io.github.saltboard.data.model.HydrationDay
import io.github.saltboard.data.model.MaxMetDay
import io.github.saltboard.data.model.RawJson
import io.github.saltboard.data.model.Spo2Day
import io.github.saltboard.data.model.StepsDay
import io.github.saltboard.data.model.StressDay
import io.github.saltboard.data.model.UserSettings
import io.github.saltboard.data.model.WeightEntry
import io.github.saltboard.data.model.WeightHistory
import io.github.saltboard.data.network.GarminException
import io.github.saltboard.data.network.PrefetchRequest
import io.github.saltboard.data.repository.CacheOnlyRequest
import io.github.saltboard.data.repository.DaySnapshot
import io.github.saltboard.data.repository.Fetched
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.PeriodSnapshot
import io.github.saltboard.data.repository.SyncStatus
import io.github.saltboard.data.repository.loadPart
import java.io.File
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * In-memory [GarminRepository] for ViewModel and prefetch tests. Every call is identified by a key made of
 * its name and arguments, like a cache key. A key not yet in [cached] is a "network request": it is recorded
 * in [network] and then cached. Inside [GarminRepository.cachedOnly] a key that is not cached is a miss
 * (recorded in [misses]), as in the real executor; a request made by prefetch is reported to its
 * [PrefetchRequest] first (budget). All data is empty (nulls and empty lists) except the weigh-ins
 * set in [weights] and [weightPrevious].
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

    /** Thrown by the weight calls instead of an answer (a failed request with nothing cached). */
    var weightError: GarminException? = null

    override val syncStatus = MutableStateFlow(SyncStatus())

    private suspend fun <T> call(key: String, value: T): T {
        if (key in cached) return value
        val cacheOnly = currentCoroutineContext()[CacheOnlyRequest]
        if (cacheOnly != null) {
            cacheOnly.onMiss()
            misses += key
            throw GarminException.Network(IOException("Not cached"))
        }
        // Like the executor: a prefetch request reports itself (budget) before it goes out.
        currentCoroutineContext()[PrefetchRequest]?.recordNetworkRequest()
        network += key
        cached += key
        return value
    }

    override suspend fun dailySummary(date: LocalDate, refresh: Boolean): DailySummary? =
        call("summary/$date", null)

    override suspend fun sleep(date: LocalDate, refresh: Boolean): DailySleep? =
        call("sleep/$date", null)

    override suspend fun hrv(date: LocalDate, refresh: Boolean): HrvDay? = call("hrv/$date", null)

    override suspend fun heartRate(date: LocalDate, refresh: Boolean): HeartRateDay? =
        call("hr/$date", null)

    override suspend fun spo2(date: LocalDate, refresh: Boolean): Spo2Day? =
        call("spo2/$date", null)

    override suspend fun fitnessAge(date: LocalDate, refresh: Boolean): FitnessAge? =
        call("fitnessage/$date", null)

    override suspend fun dailySummaries(range: DateRange, refresh: Boolean): List<DailySummaryV2> =
        call("summaries/$range", emptyList())

    override suspend fun sleepSummaries(range: DateRange, refresh: Boolean): List<DailySleep> =
        call("sleeps/$range", emptyList())

    override suspend fun hrvSummaries(range: DateRange, refresh: Boolean): List<HrvSummary> =
        call("hrvs/$range", emptyList())

    override suspend fun bodyBattery(range: DateRange, refresh: Boolean): List<BodyBatteryDay> =
        call("bb/$range", emptyList())

    override suspend fun steps(range: DateRange, refresh: Boolean): List<StepsDay> =
        call("steps/$range", emptyList())

    override suspend fun stress(range: DateRange, refresh: Boolean): List<StressDay> =
        call("stress/$range", emptyList())

    override suspend fun hydration(range: DateRange, refresh: Boolean): List<HydrationDay> =
        call("hydration/$range", emptyList())

    override suspend fun maxMetrics(range: DateRange, refresh: Boolean): List<MaxMetDay> =
        call("maxmet/$range", emptyList())

    override suspend fun weighIns(range: DateRange, refresh: Boolean): List<WeightEntry> =
        weightHistory(range, refresh).entries

    /** Like the real repository: one key per range; [weights] of the range and [weightPrevious]. */
    override suspend fun weightHistory(range: DateRange, refresh: Boolean): WeightHistory {
        weightError?.let { throw it }
        val entries = weights.filter { entry -> entry.localDate?.let { it in range } ?: false }
        return call("weight/$range", WeightHistory(entries, weightPrevious))
    }

    override suspend fun wellnessActivities(range: DateRange, refresh: Boolean): RawJson? =
        call("wellness/$range", null)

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

    override suspend fun downloadActivityFile(id: Long, target: File): Boolean = false

    override suspend fun heartRateZones(refresh: Boolean): List<HeartRateZones> =
        call("hrzones", emptyList())

    override suspend fun userSettings(refresh: Boolean): UserSettings? = call("settings", null)

    /** Like the real repository: the per-part calls, a failing part does not fail the others. */
    override suspend fun day(date: LocalDate, refresh: Boolean): DaySnapshot {
        val day = DateRange.day(date)
        return DaySnapshot(
            date = date,
            summary = loadPart { dailySummary(date, refresh) },
            sleep = loadPart { sleep(date, refresh) },
            hrv = loadPart { hrv(date, refresh) },
            heartRate = loadPart { heartRate(date, refresh) },
            bodyBattery = loadPart { bodyBattery(day, refresh).firstOrNull() },
            activities = loadPart { activitiesIn(day, refresh) },
            weighIns = loadPart { weighIns(day, refresh) },
        )
    }

    /** Like the real repository: the per-part calls, a failing part does not fail the others. */
    override suspend fun period(range: DateRange, refresh: Boolean): PeriodSnapshot =
        PeriodSnapshot(
            range = range,
            days = loadPart { dailySummaries(range, refresh) },
            sleep = loadPart { sleepSummaries(range, refresh) },
            hrv = loadPart { hrvSummaries(range, refresh) },
            activities = loadPart { activitiesIn(range, refresh) },
            maxMetrics = loadPart { maxMetrics(range, refresh) },
            weighIns = loadPart { weighIns(range, refresh) },
        )

    override suspend fun clearCache() = cached.clear()

    override suspend fun <T> withDataAge(block: suspend () -> T): Fetched<T> =
        Fetched(block(), null)

    override fun isStale(updatedAtMillis: Long?, lastDate: LocalDate): Boolean = stale

    private companion object {
        /** Page size of the real `activitiesIn` (one page covers a day or a period here). */
        const val ACTIVITY_PAGE = 100
    }
}
