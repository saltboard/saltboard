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
 * The Fitness card's sources (docs/ux-snapshot-tab.md §1.5): VO2max over the first-paint days and
 * Garmin's fitness age today ([now]) and on the window's start day ([start], 28 or 90 days ago).
 */
data class SnapshotFitness(
    val maxMet: Part<List<MaxMetDay>>,
    val now: Part<FitnessAge?>,
    val start: Part<FitnessAge?>,
) {
    val errors: List<GarminException> get() = listOfNotNull(
        maxMet.errorOrNull,
        now.errorOrNull,
        start.errorOrNull,
    )

    /** These parts, each failed one replaced by its value in [shown] (cached or loaded before). */
    fun keeping(shown: SnapshotFitness?): SnapshotFitness = if (shown == null) {
        this
    } else {
        SnapshotFitness(
            maxMet.orShown(shown.maxMet),
            now.orShown(shown.now),
            start.orShown(shown.start),
        )
    }
}

/** The Recovery card's sources: HRV (Garmin's status) and daily summaries (resting HR). */
data class SnapshotRecovery(
    val hrv: Part<List<HrvSummary>>,
    val days: Part<List<DailySummaryV2>>,
) {
    val errors: List<GarminException> get() = listOfNotNull(hrv.errorOrNull, days.errorOrNull)

    /** These parts, each failed one replaced by its value in [shown] (cached or loaded before). */
    fun keeping(shown: SnapshotRecovery?): SnapshotRecovery = if (shown == null) {
        this
    } else {
        SnapshotRecovery(hrv.orShown(shown.hrv), days.orShown(shown.days))
    }
}

/**
 * Older days the back-fill adds for the 12-point charts (docs/ux-snapshot-tab.md §1.5), one
 * source per back-fill step, so each card's chart grows on its own. Days the cards already have
 * are dropped when the charts are built (the card's own value kept).
 */
data class SnapshotHistory(
    val sleep: List<DailySleep> = emptyList(),
    val hrv: List<HrvSummary> = emptyList(),
    val maxMet: List<MaxMetDay> = emptyList(),
    val days: List<DailySummaryV2> = emptyList(),
    /** Weigh-ins of the back-filled chunks, for the Weight chart only. */
    val weight: List<WeightEntry> = emptyList(),
) {
    /**
     * These days and [other]'s, one entry per day (the first kept): a back-fill that runs again
     * after the tab was hidden reads the same chunks again.
     */
    operator fun plus(other: SnapshotHistory): SnapshotHistory = SnapshotHistory(
        sleep = (sleep + other.sleep).distinctBy { it.calendarDate },
        hrv = (hrv + other.hrv).distinctBy { it.calendarDate },
        maxMet = (maxMet + other.maxMet).distinctBy { (it.generic ?: it.cycling)?.calendarDate },
        days = (days + other.days).distinctBy { it.calendarDate },
        weight = (weight + other.weight).distinctBy { it.date to it.weight },
    )
}

/**
 * The Snapshot tab's inputs, one per card (android/docs/architecture.md §3 "Per-card loading"):
 * each is null while its own first load runs (the card's skeleton) and keeps its failures, so
 * "couldn't load" is never shown as "no data". [history] holds the back-filled older days.
 */
data class SnapshotData(
    val fitness: SnapshotFitness? = null,
    val sleep: Part<List<DailySleep>>? = null,
    val recovery: SnapshotRecovery? = null,
    val weight: SnapshotWeight? = null,
    val history: SnapshotHistory = SnapshotHistory(),
)

/**
 * The Snapshot Weight card's data ([SnapshotRepository.weight]): the weigh-ins of the first-paint
 * days with the one before them, and [older], the backwards search's answer when those have no
 * weigh-in (null when it was not needed).
 */
data class SnapshotWeight(val history: Part<WeightHistory>, val older: WeighInLookup? = null) {
    /** Why the weigh-ins or the backwards search failed; null when both answered. */
    val error: GarminException?
        get() = history.errorOrNull ?: (older as? WeighInLookup.Failed)?.error

    /** The weigh-ins or the backwards search failed. */
    val failed: Boolean get() = error != null

    /** This answer, or [shown] when this one failed and [shown] did not: a reload never blanks. */
    fun keeping(shown: SnapshotWeight?): SnapshotWeight =
        if (failed && shown != null && !shown.failed) shown else this
}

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

    /**
     * Cache keys of the Weight card searches' newest blocks that moved on: the newest block is
     * cut at [weighInSearchEnd], which moves every 28 days, so the cut block of the
     * [lookbackBuckets] ends before is never asked again (unless it is a whole block, still
     * searched as an older one). Keys in use today are never listed. The Weight detail's search
     * ends never move ([WeighInSearch.endBefore]), so it leaves no such keys.
     */
    fun leftoverWeighInBlockKeys(
        today: LocalDate,
        lookbackBuckets: Int = WEIGH_IN_LEFTOVER_LOOKBACK_BUCKETS,
    ): List<String> {
        fun key(block: DateRange) =
            "${DefaultGarminRepository.WEIGHT_BLOCK}/${block.start}/${block.endInclusive}"
        val bucket = DefaultGarminRepository.BUCKET_DAYS.toLong()
        val ends = SnapshotWindow.entries.map { weighInSearchEnd(it, today) }
        val inUse = ends.map { key(WeighInSearch.blockUpTo(it)) }.toSet()
        val moved = ends.flatMap { end ->
            (1..lookbackBuckets).map { back ->
                WeighInSearch.blockUpTo(end.minusDays(back * bucket))
            }
        }
        return moved.filter { it.dayCount < WeighInSearch.BLOCK_DAYS }
            .map(::key)
            .filter { it !in inUse }
            .distinct()
    }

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

    /** How many past newest-block ends per window [leftoverWeighInBlockKeys] looks at. */
    const val WEIGH_IN_LEFTOVER_LOOKBACK_BUCKETS = 3
}

/**
 * Loads the Snapshot tab through the normal repository (cache first; settled chunks are cached
 * forever, android/docs/architecture.md §10.1), one card at a time (§3 "Per-card loading"): each
 * card's loader runs its own parts in parallel and answers as soon as they have, so a slow source
 * holds only its card; each has a cache-only peek. The back-fill goes one request at a time, newest
 * chunk first, and stops on a 429.
 */
class SnapshotRepository(
    private val repository: GarminRepository,
    private val today: () -> LocalDate = { LocalDate.now() },
) {
    /** The Fitness card of [window]: VO2max of the first-paint days and the two fitness ages. */
    suspend fun fitness(window: SnapshotWindow, refresh: Boolean = false): SnapshotFitness =
        coroutineScope {
            val day = today()
            val span = SnapshotRequests.firstPaint(window, day)
            val (nowDay, startDay) = SnapshotRequests.fitnessDays(window, day)
            val maxMet = async { loadPart { repository.maxMetrics(span, refresh) } }
            val now = async { loadPart { repository.fitnessAge(nowDay, refresh) } }
            val start = async { loadPart { repository.fitnessAge(startDay, refresh) } }
            SnapshotFitness(maxMet.await(), now.await(), start.await())
        }

    /** The Sleep card of [window]: the first-paint days' nights. */
    suspend fun sleep(window: SnapshotWindow, refresh: Boolean = false): Part<List<DailySleep>> {
        val span = SnapshotRequests.firstPaint(window, today())
        return loadPart { repository.sleepSummaries(span, refresh) }
    }

    /** The Recovery card of [window]: HRV ([SnapshotRequests.firstPaintHrv]) and resting HR. */
    suspend fun recovery(window: SnapshotWindow, refresh: Boolean = false): SnapshotRecovery =
        coroutineScope {
            val day = today()
            val span = SnapshotRequests.firstPaint(window, day)
            val hrvRange = SnapshotRequests.firstPaintHrv(window, day)
            val hrv = async { loadPart { repository.hrvSummaries(hrvRange, refresh) } }
            val days = async { loadPart { repository.dailySummaries(span, refresh) } }
            SnapshotRecovery(hrv.await(), days.await())
        }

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

    /** [fitness] answered only from the cache (stale included); null when a call is not cached. */
    suspend fun cachedFitness(window: SnapshotWindow): SnapshotFitness? =
        repository.cachedOnly { fitness(window) }

    /** [sleep] answered only from the cache (stale included); null when it is not cached. */
    suspend fun cachedSleep(window: SnapshotWindow): Part<List<DailySleep>>? =
        repository.cachedOnly { sleep(window) }

    /** [recovery] answered only from the cache (stale included); null when a call is not cached. */
    suspend fun cachedRecovery(window: SnapshotWindow): SnapshotRecovery? =
        repository.cachedOnly { recovery(window) }

    /** [weight] answered only from the cache (stale included); null when a call is not cached. */
    suspend fun cachedWeight(window: SnapshotWindow): SnapshotWeight? =
        repository.cachedOnly { weight(window) }

    /**
     * Back-fills the charts of [window], newest chunk first and one request at a time, calling
     * [onPart] with each source's older days as soon as they arrive, so each card's chart updates
     * on its own. A failed part is skipped; a 429 stops the back-fill (prefetch rule: never retry).
     * Nothing when [constrained] (§D.6.5). The weigh-ins only [withWeight] ("Show weight" on: a
     * hidden card costs no request).
     */
    suspend fun backfill(
        window: SnapshotWindow,
        constrained: Boolean,
        withWeight: Boolean = true,
        onPart: suspend (SnapshotHistory) -> Unit,
    ) {
        val parts = SnapshotRequests.backfill(window, today(), constrained)
            .flatMap { backfillParts(it, withWeight) }
        for (part in parts) {
            when (val result = loadPart { part() }) {
                is Part.Loaded -> onPart(result.value)
                is Part.Failed -> if (result.error is GarminException.RateLimited) return
            }
        }
    }

    /** The back-fill requests of one [chunk], one per source, in the order they are sent. */
    private fun backfillParts(chunk: DateRange, withWeight: Boolean) =
        buildList<suspend () -> SnapshotHistory> {
            add { SnapshotHistory(sleep = repository.sleepSummaries(chunk)) }
            add { SnapshotHistory(hrv = repository.hrvSummaries(chunk)) }
            add { SnapshotHistory(maxMet = repository.maxMetrics(chunk)) }
            add { SnapshotHistory(days = repository.dailySummaries(chunk)) }
            if (withWeight) {
                add { SnapshotHistory(weight = repository.weightHistory(chunk).entries) }
            }
        }
}
