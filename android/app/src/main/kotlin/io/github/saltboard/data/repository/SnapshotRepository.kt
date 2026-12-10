// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.repository

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.time.SnapshotWindow
import io.github.saltboard.data.model.DailySleep
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.model.FitnessAge
import io.github.saltboard.data.model.HrvSummary
import io.github.saltboard.data.model.MaxMetDay
import io.github.saltboard.data.model.WeightEntry
import io.github.saltboard.data.model.WeightHistory
import io.github.saltboard.data.network.GarminException
import java.time.LocalDate
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/**
 * Raw inputs of the Snapshot tab (docs/ux-snapshot-tab.md §1.5), oldest first. The lists
 * cover [loadedFrom] to today: the first paint loads the window's recent + baseline days, the
 * back-fill adds older chunks for the 12-point charts. A part that failed is empty and its error is
 * in [errors]. The Weight card loads on its own ([SnapshotRepository.weight]): [weight] is null
 * until it answers, and keeps its failure, so "couldn't load" is never shown as "no weigh-ins".
 */
data class SnapshotData(
    val loadedFrom: LocalDate,
    val sleep: List<DailySleep> = emptyList(),
    val hrv: List<HrvSummary> = emptyList(),
    val maxMet: List<MaxMetDay> = emptyList(),
    val days: List<DailySummaryV2> = emptyList(),
    /** The Weight card's own load; null while it runs. */
    val weight: SnapshotWeight? = null,
    /** Weigh-ins of the back-filled chunks, for the Weight chart only. */
    val weightChart: List<WeightEntry> = emptyList(),
    /** Garmin's fitness age today and on the window's start day (28 or 90 days ago). */
    val fitnessNow: FitnessAge? = null,
    val fitnessStart: FitnessAge? = null,
    val errors: List<GarminException> = emptyList(),
) {
    /** These data plus an [older] chunk (back-fill): lists merged by day, the newer value kept. */
    fun plusOlder(older: SnapshotData): SnapshotData = copy(
        loadedFrom = minOf(loadedFrom, older.loadedFrom),
        sleep = mergeByDate(sleep, older.sleep) { it.calendarDate },
        hrv = mergeByDate(hrv, older.hrv) { it.calendarDate },
        maxMet = mergeByDate(maxMet, older.maxMet) { (it.generic ?: it.cycling)?.calendarDate },
        days = mergeByDate(days, older.days) { it.calendarDate },
        weightChart = (weightChart + older.weightChart).distinctBy { it.date to it.weight },
        errors = errors + older.errors,
    )

    private fun <T> mergeByDate(newer: List<T>, older: List<T>, day: (T) -> String?): List<T> =
        (newer + older).distinctBy(day).sortedBy { day(it).orEmpty() }

    /**
     * True when a part hit Garmin's rate limit: the back-fill stops (prefetch rule: never retry).
     */
    val rateLimited: Boolean get() = errors.any { it is GarminException.RateLimited }
}

/**
 * The Snapshot Weight card's data ([SnapshotRepository.weight]): the weigh-ins of the first-paint
 * days with the one before them, and [older], the backwards search's answer when those have no
 * weigh-in (null when it was not needed).
 */
data class SnapshotWeight(val history: Part<WeightHistory>, val older: WeighInLookup? = null)

/** Which days the Snapshot tab asks for (pure; shared by the loader, prefetch and the tests). */
object SnapshotRequests {
    /**
     * First paint: recent + baseline days ending today (sleep, VO2max, resting HR; the Weight
     * card's own load reads the same days).
     */
    fun firstPaint(window: SnapshotWindow, today: LocalDate): DateRange = window.span(today)

    /**
     * HRV at first paint: Garmin's own status needs no baseline of ours (§D.6.2 3b), so only the
     * recent window and the 28 days before it (for the "since" date of the status run).
     */
    fun firstPaintHrv(window: SnapshotWindow, today: LocalDate): DateRange =
        DateRange(window.recent(today).start.minusDays(HRV_SINCE_LOOKBACK_DAYS), today)

    /**
     * The last day the Weight card's backwards search covers ([WeighInSearch.endBefore]): the
     * first paint's weight reads its days, their first 28-day bucket and ~31 days before it.
     */
    fun weighInSearchEnd(window: SnapshotWindow, today: LocalDate): LocalDate =
        WeighInSearch.endBefore(firstPaint(window, today).start)

    /** The two fitness-age days (one call each): today and the window's start day. */
    fun fitnessDays(window: SnapshotWindow, today: LocalDate): List<LocalDate> =
        listOf(today, today.minusDays(window.baselineDays.toLong()))

    /**
     * Back-fill chunks for the charts, newest first: from the day before [firstPaint] back to the
     * chart's first day, cut at the repository's 28-day buckets so each chunk costs one call per
     * source. Empty when the first paint already covers the chart (Weeks) or when [constrained]
     * (metered network, Battery or Data Saver: the charts then show the loaded 90 days).
     */
    fun backfill(window: SnapshotWindow, today: LocalDate, constrained: Boolean): List<DateRange> {
        if (constrained) return emptyList()
        val firstDay = window.chartStart(today)
        val end = firstPaint(window, today).start.minusDays(1)
        if (end.isBefore(firstDay)) return emptyList()
        val bucket = DefaultGarminRepository.BUCKET_DAYS
        return DateRange(firstDay, end).alignedChunks(bucket).asReversed().map {
            DateRange(maxOf(it.start, firstDay), minOf(it.endInclusive, end))
        }
    }

    /**
     * Days before the recent window the first paint loads HRV for (the status run's "since" date).
     */
    const val HRV_SINCE_LOOKBACK_DAYS = 28L
}

/**
 * Loads the Snapshot tab through the normal repository (cache first; settled chunks are cached
 * forever, android/docs/architecture.md §10.1). The first paint runs its parts in parallel like the
 * other tabs; the back-fill goes one chunk at a time, newest first, and stops on a 429.
 */
class SnapshotRepository(
    private val repository: GarminRepository,
    private val today: () -> LocalDate = { LocalDate.now() },
) {
    /**
     * The first-paint set of [window] answered only from the cache, stale entries included, or null
     * when any part is not cached: the tab shows it at once while [firstPaint] refreshes behind it.
     */
    suspend fun cachedFirstPaint(window: SnapshotWindow): SnapshotData? =
        repository.cachedOnly { firstPaint(window) }

    /**
     * The Weight card of [window], loaded on its own so a backwards search never holds up the other
     * cards: the first-paint days' weigh-ins and the one before them, and only when those have no
     * real weigh-in the [WeighInSearch] further back (stops at the first hit or failure).
     */
    suspend fun weight(window: SnapshotWindow, refresh: Boolean = false): SnapshotWeight {
        val day = today()
        val span = SnapshotRequests.firstPaint(window, day)
        val history = loadPart { repository.weightHistory(span, refresh) }
        val loaded = history.valueOrNull ?: return SnapshotWeight(history)
        if (LatestWeighIn.of(loaded, day) != null) return SnapshotWeight(history)
        val end = SnapshotRequests.weighInSearchEnd(window, day)
        // Settled blocks: never refetched, also on a pull-to-refresh (latestUpTo).
        val coverFrom = WeighInSearch.lookBackStart(day)
        return SnapshotWeight(history, WeighInSearch(repository).latestUpTo(end, coverFrom))
    }

    /** [weight] answered only from the cache (stale included); null when a call is not cached. */
    suspend fun cachedWeight(window: SnapshotWindow): SnapshotWeight? =
        repository.cachedOnly { weight(window) }

    /** The first-paint set of [window] (§D.6.5): what [firstPaint] costs is what prefetch warms. */
    suspend fun firstPaint(window: SnapshotWindow, refresh: Boolean = false): SnapshotData =
        coroutineScope {
            val day = today()
            val span = SnapshotRequests.firstPaint(window, day)
            val hrvRange = SnapshotRequests.firstPaintHrv(window, day)
            val (nowDay, startDay) = SnapshotRequests.fitnessDays(window, day)
            val sleep = async { loadPart { repository.sleepSummaries(span, refresh) } }
            val hrv = async { loadPart { repository.hrvSummaries(hrvRange, refresh) } }
            val maxMet = async { loadPart { repository.maxMetrics(span, refresh) } }
            val days = async { loadPart { repository.dailySummaries(span, refresh) } }
            val fitnessNow = async { loadPart { repository.fitnessAge(nowDay, refresh) } }
            val fitnessStart = async { loadPart { repository.fitnessAge(startDay, refresh) } }
            val parts = listOf(sleep, hrv, maxMet, days, fitnessNow, fitnessStart)
                .map { it.await() }
            SnapshotData(
                loadedFrom = span.start,
                sleep = sleep.await().valueOrNull.orEmpty(),
                hrv = hrv.await().valueOrNull.orEmpty(),
                maxMet = maxMet.await().valueOrNull.orEmpty(),
                days = days.await().valueOrNull.orEmpty(),
                fitnessNow = fitnessNow.await().valueOrNull,
                fitnessStart = fitnessStart.await().valueOrNull,
                errors = parts.mapNotNull { it.errorOrNull },
            )
        }

    /**
     * One back-fill [chunk]: the chart sources, one request at a time, the weigh-ins only
     * [withWeight] ("Show weight" on). Stops at the first 429 (the remaining parts are skipped);
     * the caller stops the back-fill on [SnapshotData.rateLimited].
     */
    suspend fun backfillChunk(chunk: DateRange, withWeight: Boolean = true): SnapshotData {
        val errors = mutableListOf<GarminException>()

        suspend fun <T> part(empty: T, block: suspend () -> T): T {
            if (errors.any { it is GarminException.RateLimited }) return empty
            return when (val result = loadPart { block() }) {
                is Part.Loaded -> result.value
                is Part.Failed -> empty.also { errors += result.error }
            }
        }

        val sleep = part(emptyList()) { repository.sleepSummaries(chunk) }
        val hrv = part(emptyList()) { repository.hrvSummaries(chunk) }
        val maxMet = part(emptyList()) { repository.maxMetrics(chunk) }
        val days = part(emptyList()) { repository.dailySummaries(chunk) }
        val none = WeightHistory(emptyList(), null)
        val weight = if (withWeight) part(none) { repository.weightHistory(chunk) } else none
        return SnapshotData(
            loadedFrom = chunk.start,
            sleep = sleep,
            hrv = hrv,
            maxMet = maxMet,
            days = days,
            weightChart = weight.entries,
            errors = errors,
        )
    }

    /**
     * Back-fills the charts of [window] after [data], newest chunk first, calling [onChunk] with
     * the merged data after each one. Stops on a 429. Nothing when [constrained] (§D.6.5). The
     * weigh-ins only [withWeight] ("Show weight" on: a hidden card costs no request).
     */
    suspend fun backfill(
        window: SnapshotWindow,
        data: SnapshotData,
        constrained: Boolean,
        withWeight: Boolean = true,
        onChunk: suspend (SnapshotData) -> Unit,
    ): SnapshotData {
        var merged = data
        for (chunk in SnapshotRequests.backfill(window, today(), constrained)) {
            val older = backfillChunk(chunk, withWeight)
            merged = merged.plusOlder(older)
            onChunk(merged)
            if (older.rateLimited) break
        }
        return merged
    }
}
