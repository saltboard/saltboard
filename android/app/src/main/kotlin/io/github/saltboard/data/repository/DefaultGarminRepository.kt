// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.repository

import io.github.saltboard.core.time.AppClock
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.time.SystemAppClock
import io.github.saltboard.data.cache.CachePolicy
import io.github.saltboard.data.cache.Freshness
import io.github.saltboard.data.cache.ResponseCache
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.fit.FitLimits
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
import io.github.saltboard.data.model.HrvRange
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
import io.github.saltboard.data.model.WeightRange
import io.github.saltboard.data.network.GarminApi
import io.github.saltboard.data.network.GarminApiExecutor
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.JsonElement

class DefaultGarminRepository(
    private val api: GarminApi,
    private val executor: GarminApiExecutor,
    private val cache: ResponseCache,
    private val clock: AppClock = SystemAppClock,
    private val statusTracker: SyncStatusTracker = SyncStatusTracker(),
    /** Where the activity file is written to disk; tests pass their own dispatcher. */
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : GarminRepository {

    // ---------------------------------------------------------------- helpers

    private fun maxAge(lastDate: LocalDate): Freshness = Freshness.Days(lastDate)

    private suspend fun <T> single(
        name: String,
        date: LocalDate,
        refresh: Boolean,
        deserializer: DeserializationStrategy<T>,
        call: suspend (LocalDate) -> retrofit2.Response<okhttp3.ResponseBody>,
    ): T? = executor.get("$name/$date", maxAge(date), refresh, deserializer) { call(date) }

    companion object {
        /** Cache bucket size for range calls: small enough to keep payloads light, aligned for stable keys. */
        const val BUCKET_DAYS = 28

        /** Days at the end of a range that are requested on their own: yesterday and today (still changing). */
        const val LIVE_DAYS = 2L

        // Cache key prefixes of the bucketed range calls ([ranged]); [leftoverKeys] prunes their
        // leftovers.
        const val RANGE_SUMMARY = "summary/range"
        const val RANGE_SLEEP = "sleep/range"
        const val RANGE_HRV = "hrv/range"
        const val RANGE_BODY_BATTERY = "bb/range"
        const val RANGE_STEPS = "steps/range"
        const val RANGE_STRESS = "stress/range"
        const val RANGE_HYDRATION = "hydration/range"
        const val RANGE_MAXMET = "maxmet/range"
        const val RANGE_WEIGHT = "weight/range"

        /** Cache key prefix of [weighInBlock]: one key per aligned search block. */
        const val WEIGHT_BLOCK = "weight/block"

        /** Cache key prefix of [dailySummaryPage]: one key per page of [SummaryPages]. */
        const val SUMMARY_PAGE = "summary/page"

        /** Every bucketed range call's key prefix: the calls whose keys follow [requestRanges]. */
        val RANGED_NAMES = listOf(
            RANGE_SUMMARY,
            RANGE_SLEEP,
            RANGE_HRV,
            RANGE_BODY_BATTERY,
            RANGE_STEPS,
            RANGE_STRESS,
            RANGE_HYDRATION,
            RANGE_MAXMET,
            RANGE_WEIGHT,
        )

        /** How many 28-day blocks, the current one included, [leftoverKeys] looks at. */
        const val LEFTOVER_LOOKBACK_BUCKETS = 3

        /**
         * Cache keys of range calls the app will never ask for again, so their cache files can be
         * pruned. While today is inside a 28-day block, its settled part grows by a day and the
         * live tail moves every day, so yesterday's keys (`steps/range/<block start>/<3 days ago>`,
         * `steps/range/<2 days ago>/<yesterday>`, ...) are orphaned once today's are written. For
         * the current block and the [lookbackBuckets] - 1 before it, this lists every key such a
         * block can have had (its start to each day, each two-day tail and each single day) minus
         * the keys [requestRanges] uses for [today]. The weigh-in search's earlier block cuts
         * and the page cuts of the own months follow ([WeighInSearch.leftoverKeys],
         * [SummaryPages.leftoverKeys]). Keys of the current requests are never listed,
         * so pruning costs no extra request.
         */
        fun leftoverKeys(
            today: LocalDate,
            bucketDays: Int = BUCKET_DAYS,
            lookbackBuckets: Int = LEFTOVER_LOOKBACK_BUCKETS,
        ): List<String> {
            val current = DateRange.day(today).alignedChunks(bucketDays).single()
            val dead = mutableSetOf<DateRange>()
            for (back in 0 until lookbackBuckets) {
                val start = current.start.minusDays(back.toLong() * bucketDays)
                val end = minOf(start.plusDays(bucketDays - 1L), today)
                val block = DateRange(start, end)
                val live = requestRanges(block, bucketDays, today).toSet()
                block.days().forEach { day ->
                    dead += DateRange(start, day)
                    dead += DateRange.day(day)
                    if (day.isAfter(start)) dead += DateRange(day.minusDays(1), day)
                }
                dead -= live
            }
            return RANGED_NAMES.flatMap { name ->
                dead.map { "$name/${it.start}/${it.endInclusive}" }
            } + WeighInSearch.leftoverKeys(today, WEIGHT_BLOCK) +
                SummaryPages.leftoverKeys(today, SUMMARY_PAGE)
        }

        /**
         * The requests that cover [clipped] (already clipped to [today]): epoch-aligned buckets of [bucketDays]
         * days, so overlapping ranges share cache keys, cut at today. The bucket holding today is split into its
         * settled days (fetched once, then final) and a live tail of yesterday + today, so the frequent refreshes
         * of the current week/month fetch only those two days ("rebuild from the day cache + today").
         * Parts that do not overlap [clipped] are skipped: a closed week in the bucket holding today must not
         * fetch the live tail, or its (unused) live data would make the screen say "Updated just now".
         */
        fun requestRanges(clipped: DateRange, bucketDays: Int, today: LocalDate): List<DateRange> {
            val liveStart = today.minusDays(LIVE_DAYS - 1)
            return clipped.alignedChunks(bucketDays).flatMap { bucket ->
                val end = if (bucket.endInclusive.isAfter(today)) today else bucket.endInclusive
                if (end.isBefore(liveStart) || !bucket.start.isBefore(liveStart)) {
                    listOf(DateRange(bucket.start, end))
                } else {
                    listOf(
                        DateRange(bucket.start, liveStart.minusDays(1)),
                        DateRange(liveStart, end),
                    )
                }
            }.filter { part ->
                !part.endInclusive.isBefore(clipped.start) &&
                    !part.start.isAfter(clipped.endInclusive)
            }
        }
    }

    /**
     * Fetches [range] in [requestRanges] parts (sequentially, to be gentle with rate limits), takes the items out
     * of each response with [items] and concatenates them, oldest part first, keeping only the items of [range].
     */
    private suspend fun <R, T> ranged(
        name: String,
        range: DateRange,
        maxDays: Int,
        refresh: Boolean,
        deserializer: DeserializationStrategy<R>,
        items: (R) -> List<T>,
        dateOf: (T) -> String?,
        call: suspend (LocalDate, LocalDate) -> retrofit2.Response<okhttp3.ResponseBody>,
    ): List<T> {
        val clipped = range.clipTo(clock.today()) ?: return emptyList()
        val first = clipped.start.toString()
        val last = clipped.endInclusive.toString()
        return rangedResponses(name, clipped, maxDays, refresh, deserializer, call)
            .flatMap { it?.let(items).orEmpty() }
            .filter { item -> dateOf(item)?.let { it.take(10) in first..last } ?: true }
    }

    /**
     * The raw responses of [range]'s [requestRanges] parts, oldest first (null = no body). Items
     * are not filtered: buckets are wider than [range], so a caller can read what lies before it.
     */
    private suspend fun <R> rangedResponses(
        name: String,
        range: DateRange,
        maxDays: Int,
        refresh: Boolean,
        deserializer: DeserializationStrategy<R>,
        call: suspend (LocalDate, LocalDate) -> retrofit2.Response<okhttp3.ResponseBody>,
    ): List<R?> {
        val today = clock.today()
        val clipped = range.clipTo(today) ?: return emptyList()
        // Epoch-aligned buckets give stable cache keys: swiping Today by one day reuses the same
        // chunks instead of refetching a shifted 28-day window. Settled buckets
        // stay cached.
        return requestRanges(clipped, minOf(maxDays, BUCKET_DAYS), today).map { part ->
            executor.get(
                cacheKey = "$name/${part.start}/${part.endInclusive}",
                freshness = maxAge(part.endInclusive),
                refresh = refresh,
                deserializer = deserializer,
            ) { call(part.start, part.endInclusive) }
        }
    }

    private suspend fun <T> chunked(
        name: String,
        range: DateRange,
        maxDays: Int,
        refresh: Boolean,
        deserializer: DeserializationStrategy<List<T>>,
        dateOf: (T) -> String?,
        call: suspend (LocalDate, LocalDate) -> retrofit2.Response<okhttp3.ResponseBody>,
    ): List<T> = ranged(name, range, maxDays, refresh, deserializer, { it }, dateOf, call)

    // ---------------------------------------------------------------- one day

    override suspend fun dailySummary(date: LocalDate, refresh: Boolean) =
        single("summary/day", date, refresh, DailySummary.serializer()) { api.dailySummary(it) }

    override suspend fun sleep(date: LocalDate, refresh: Boolean) =
        single("sleep/day", date, refresh, DailySleep.serializer()) {
            api.dailySleep(it)
        }?.takeIf { it.hasData }

    override suspend fun hrv(date: LocalDate, refresh: Boolean) =
        single("hrv/day", date, refresh, HrvDay.serializer()) { api.hrv(it) }

    override suspend fun heartRate(date: LocalDate, refresh: Boolean) =
        single("hr/day", date, refresh, HeartRateDay.serializer()) { api.dailyHeartRate(it) }

    override suspend fun spo2(date: LocalDate, refresh: Boolean) =
        single("spo2/day", date, refresh, Spo2Day.serializer()) { api.spo2Acclimation(it) }

    /**
     * Garmin answers 404 for a day without a fitness age: cached as no data like a 204, so a
     * settled day is never asked again and a cache-only peek finds it (architecture.md §3).
     */
    override suspend fun fitnessAge(date: LocalDate, refresh: Boolean): FitnessAge? =
        executor.getOrEmpty(
            "fitnessage/day/$date",
            maxAge(date),
            refresh,
            FitnessAge.serializer(),
        ) { api.fitnessAge(date) }

    // ---------------------------------------------------------------- ranges

    override suspend fun dailySummaries(range: DateRange, refresh: Boolean) = chunked(
        RANGE_SUMMARY,
        range,
        GarminLimits.DAILY_SUMMARIES_DAYS,
        refresh,
        ListSerializer(
            DailySummaryV2.serializer(),
        ),
        {
            it.calendarDate
        },
    ) { s, e ->
        api.dailySummaries(s, e)
    }.distinctBy { it.calendarDate }.sortedBy { it.calendarDate.orEmpty() }

    override suspend fun dailySummaryPage(page: DateRange): List<DailySummaryV2> {
        val clipped = page.clipTo(clock.today()) ?: return emptyList()
        require(clipped.dayCount <= SummaryPages.DAYS) { "Page too long for daily summaries" }
        val days: List<DailySummaryV2>? = executor.getOrEmpty(
            "$SUMMARY_PAGE/${clipped.start}/${clipped.endInclusive}",
            maxAge(clipped.endInclusive),
            refresh = false,
            ListSerializer(DailySummaryV2.serializer()),
        ) { api.dailySummaries(clipped.start, clipped.endInclusive) }
        return days.orEmpty()
    }

    override suspend fun sleepSummaries(range: DateRange, refresh: Boolean) = chunked(
        RANGE_SLEEP,
        range,
        GarminLimits.SLEEP_SUMMARIES_DAYS,
        refresh,
        ListSerializer(
            DailySleep.serializer(),
        ),
        {
            it.calendarDate
        },
    ) { s, e ->
        api.sleepSummaries(s, e)
    }.filter {
        it.hasData
    }.distinctBy { it.calendarDate }.sortedBy { it.calendarDate.orEmpty() }

    override suspend fun hrvSummaries(range: DateRange, refresh: Boolean): List<HrvSummary> =
        ranged(RANGE_HRV, range, GarminLimits.HRV_DAYS, refresh, HrvRange.serializer(), {
            it.hrvSummaries.orEmpty()
        }, { it.calendarDate }) { s, e ->
            api.hrvDaily(s, e)
        }.distinctBy { it.calendarDate }.sortedBy { it.calendarDate.orEmpty() }

    override suspend fun bodyBattery(range: DateRange, refresh: Boolean) = chunked(
        RANGE_BODY_BATTERY,
        range,
        GarminLimits.BODY_BATTERY_DAYS,
        refresh,
        ListSerializer(
            BodyBatteryDay.serializer(),
        ),
        {
            it.date
        },
    ) { s, e ->
        api.bodyBattery(s, e)
    }.distinctBy { it.date }.sortedBy { it.date.orEmpty() }

    override suspend fun steps(range: DateRange, refresh: Boolean) = chunked(
        RANGE_STEPS,
        range,
        GarminLimits.STEPS_DAYS,
        refresh,
        ListSerializer(
            StepsDay.serializer(),
        ),
        {
            it.calendarDate
        },
    ) { s, e ->
        api.stepsDaily(s, e)
    }.distinctBy { it.calendarDate }.sortedBy { it.calendarDate.orEmpty() }

    override suspend fun stress(range: DateRange, refresh: Boolean) = chunked(
        RANGE_STRESS,
        range,
        GarminLimits.STRESS_DAYS,
        refresh,
        ListSerializer(
            StressDay.serializer(),
        ),
        {
            it.calendarDate
        },
    ) { s, e ->
        api.stressDaily(s, e)
    }.distinctBy { it.calendarDate }.sortedBy { it.calendarDate.orEmpty() }

    override suspend fun hydration(range: DateRange, refresh: Boolean) = chunked(
        RANGE_HYDRATION,
        range,
        GarminLimits.HYDRATION_DAYS,
        refresh,
        ListSerializer(
            HydrationDay.serializer(),
        ),
        {
            it.calendarDate
        },
    ) { s, e ->
        api.hydrationDaily(s, e)
    }.distinctBy { it.calendarDate }.sortedBy { it.calendarDate.orEmpty() }

    override suspend fun maxMetrics(range: DateRange, refresh: Boolean) = chunked(
        RANGE_MAXMET,
        range,
        GarminLimits.MAXMET_DAYS,
        refresh,
        ListSerializer(
            MaxMetDay.serializer(),
        ),
        {
            (
                it.generic
                    ?: it.cycling
                )?.calendarDate
        },
    ) { s, e ->
        api.maxMet(s, e)
    }.sortedBy { (it.generic ?: it.cycling)?.calendarDate.orEmpty() }

    override suspend fun weighIns(range: DateRange, refresh: Boolean): List<WeightEntry> =
        weightHistory(range, refresh).entries

    override suspend fun weightHistory(range: DateRange, refresh: Boolean): WeightHistory {
        val clipped = range.clipTo(clock.today()) ?: return WeightHistory(emptyList(), null)
        val responses = rangedResponses(
            RANGE_WEIGHT,
            clipped,
            GarminLimits.WEIGHT_DAYS,
            refresh,
            WeightRange.serializer(),
        ) { s, e -> api.weightRange(s, e) }
        // Buckets are wider than the range: filter by the weigh-in's own day (calendarDate, else
        // its local time; WeightEntry.localDate reads `date` as UTC, see there).
        val all = responses.flatMap { it?.entries().orEmpty() }
            .distinctBy { it.date to it.weight }
            .sortedBy { it.date ?: 0L }
        val entries = all.filter { entry -> entry.localDate?.let { it in clipped } ?: true }
        // The latest weigh-in before the range: an earlier one of the first bucket, else Garmin's
        // `previousDateWeight`. Every part's previousDateWeight that lies before the range is a
        // real earlier weigh-in, so the latest of them is right even when the oldest part has no
        // body (204) or names none: an empty part holds no weigh-in to skip. Placeholders (null
        // or 0 weight) are no weigh-in (LatestWeighIn.isReal).
        val before = all + responses.mapNotNull { it?.previousDateWeight }
        val previous = LatestWeighIn.of(before, clipped.start.minusDays(1))
        return WeightHistory(entries, previous)
    }

    override suspend fun weighInBlock(block: DateRange, refresh: Boolean): List<WeightEntry> {
        val clipped = block.clipTo(clock.today()) ?: return emptyList()
        require(clipped.dayCount <= GarminLimits.WEIGHT_DAYS) { "Range too long for weight" }
        // Settled blocks are cached forever (Freshness.Days); a 404 is cached as an empty block.
        val response = executor.getOrEmpty(
            "$WEIGHT_BLOCK/${clipped.start}/${clipped.endInclusive}",
            maxAge(clipped.endInclusive),
            refresh,
            WeightRange.serializer(),
        ) { api.weightRange(clipped.start, clipped.endInclusive) }
        return response?.entries().orEmpty()
            .filter { entry -> entry.localDate?.let { it in clipped } ?: true }
    }

    override suspend fun wellnessActivities(range: DateRange, refresh: Boolean): RawJson? {
        val clipped = range.clipTo(clock.today()) ?: return null
        require(clipped.dayCount <= GarminLimits.WELLNESS_ACTIVITIES_DAYS) {
            "Range too long for wellness activities"
        }
        return executor.get(
            "wellnessactivities/${clipped.start}/${clipped.endInclusive}",
            maxAge(clipped.endInclusive),
            refresh,
            JsonElement.serializer(),
        ) { api.wellnessActivities(clipped.start, clipped.endInclusive) }
    }

    // ---------------------------------------------------------------- activities

    override suspend fun activities(
        start: Int,
        limit: Int,
        range: DateRange?,
        activityType: String?,
        refresh: Boolean,
    ): List<ActivityListItem> {
        val key = "activities/$start/$limit/${range?.start}/${range?.endInclusive}/$activityType"
        val maxAge =
            range?.let { maxAge(it.endInclusive) }
                ?: Freshness.MaxAge(CachePolicy.LIST_MAX_AGE_MILLIS)
        return executor.get(key, maxAge, refresh, ListSerializer(ActivityListItem.serializer())) {
            api.searchActivities(start, limit, range?.start, range?.endInclusive, activityType)
        }.orEmpty()
    }

    override suspend fun activitiesIn(range: DateRange, refresh: Boolean): List<ActivityListItem> {
        val result = mutableListOf<ActivityListItem>()
        var start = 0
        val page = GarminLimits.ACTIVITY_SWEEP_PAGE
        while (start < GarminLimits.ACTIVITY_MAX_PER_PERIOD) {
            val items = activities(start, page, range, null, refresh)
            result += items
            if (GarminLimits.isLastActivityPage(items.size, page)) break
            start += items.size
        }
        // An item without an id cannot be opened or deduplicated.
        return result.filter { it.activityId > 0 }.distinctBy { it.activityId }
    }

    override suspend fun activity(id: Long, refresh: Boolean) = executor.get(
        "activity/$id",
        Freshness.MaxAge(CachePolicy.ACTIVITY_MAX_AGE_MILLIS),
        refresh,
        Activity.serializer(),
    ) {
        api.activity(id)
    }

    // A 404 is cached as "no details" (#225), and the map and charts come from the FIT file; it
    // never replaces details already cached.
    override suspend fun activityDetails(id: Long, refresh: Boolean) =
        executor.getOrEmptyKeepingData(
            "activity/$id/details",
            Freshness.MaxAge(CachePolicy.ACTIVITY_MAX_AGE_MILLIS),
            refresh,
            ActivityDetails.serializer(),
        ) {
            api.activityDetails(id)
        }

    override suspend fun downloadActivityFile(id: Long, target: File): ActivityFileDownload {
        val body = executor.stream("activity/$id/file") { api.activityFile(id) }
            ?: return ActivityFileDownload.NoFile
        val limit = FitLimits.MAX_DOWNLOAD_BYTES
        return withContext(io) {
            try {
                body.use { b ->
                    // A declared length over the cap is refused before a byte is read.
                    if (b.contentLength() > limit) return@withContext ActivityFileDownload.TooLarge
                    target.parentFile?.mkdirs()
                    val complete = target.outputStream().use { out ->
                        copyAtMost(b.byteStream(), out, limit)
                    }
                    if (complete) {
                        ActivityFileDownload.Saved
                    } else {
                        target.delete()
                        ActivityFileDownload.TooLarge
                    }
                }
            } catch (e: IOException) {
                // The connection dropped while the body streamed in: a network error like any
                // other (the contract throws only GarminException), and no half-written file.
                target.delete()
                throw GarminException.Network(e)
            }
        }
    }

    // ---------------------------------------------------------------- profile

    override suspend fun heartRateZones(refresh: Boolean) = executor.get(
        "profile/hrzones",
        Freshness.MaxAge(CachePolicy.PROFILE_MAX_AGE_MILLIS),
        refresh,
        ListSerializer(HeartRateZones.serializer()),
    ) {
        api.heartRateZones()
    }.orEmpty()

    override suspend fun userSettings(refresh: Boolean): UserSettings? = executor.get(
        "profile/settings",
        Freshness.MaxAge(CachePolicy.PROFILE_MAX_AGE_MILLIS),
        refresh,
        UserSettings.serializer(),
    ) {
        api.userSettings()
    }

    // ---------------------------------------------------------------- cache

    override suspend fun clearCache() = cache.clear()

    /** [leftoverKeys] for today: what the cache janitor drops at app start. */
    fun leftoverKeys(): List<String> = leftoverKeys(clock.today())

    // ---------------------------------------------------------------- freshness

    override val syncStatus: StateFlow<SyncStatus> get() = statusTracker.status

    override suspend fun <T> withDataAge(block: suspend () -> T): Fetched<T> {
        val collector = DataAgeCollector()
        val value = withContext(collector) { block() }
        return Fetched(value, collector.oldestMillis, collector.oldestFetchMillis)
    }

    override fun isStale(updatedAtMillis: Long?, lastDate: LocalDate): Boolean =
        updatedAtMillis != null &&
            !CachePolicy.isFresh(
                updatedAtMillis,
                Freshness.Days(lastDate),
                clock.nowMillis(),
                clock.zone,
            )
}

/**
 * Copies [input] to [output] if it is at most [limit] bytes long. False as soon as [input] turns
 * out longer: at most [limit] bytes reach [output] and the rest is never read.
 */
internal fun copyAtMost(input: InputStream, output: OutputStream, limit: Long): Boolean {
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    var copied = 0L
    while (true) {
        val read = input.read(buffer)
        if (read < 0) return true
        if (copied + read > limit) return false
        output.write(buffer, 0, read)
        copied += read
    }
}
