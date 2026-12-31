// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.DailySleep
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.model.HrvSummary
import io.github.saltboard.data.model.WeightHistory
import io.github.saltboard.data.repository.Fetched
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.PageParts
import io.github.saltboard.data.repository.Part
import io.github.saltboard.data.repository.PartRequest
import io.github.saltboard.data.repository.PeriodCall
import io.github.saltboard.data.repository.PeriodCalls
import io.github.saltboard.data.repository.loadPart

/*
 * Trends loads, refreshes and fails per card (android/docs/architecture.md section 3
 * "Per-card loading"): every request behind the cards is launched on its own, and the summary is
 * rebuilt from whatever has arrived. Pure Kotlin, unit-tested in TrendsPartsTest.
 */

/** One of a period's own parts (the same five for the shown and the comparison period). */
enum class PeriodPart { Days, Sleep, Hrv, Activities, Weight }

/**
 * One request behind a page of Trends: a [PeriodPart] of the shown period or, [ofPrevious], of
 * its comparison period, or the baseline ([periodPart] null).
 */
enum class TrendsInput(val periodPart: PeriodPart? = null, val ofPrevious: Boolean = false) {
    Days(PeriodPart.Days),
    Sleep(PeriodPart.Sleep),
    Hrv(PeriodPart.Hrv),
    Activities(PeriodPart.Activities),
    Weight(PeriodPart.Weight),
    PreviousDays(PeriodPart.Days, ofPrevious = true),
    PreviousSleep(PeriodPart.Sleep, ofPrevious = true),
    PreviousHrv(PeriodPart.Hrv, ofPrevious = true),
    PreviousActivities(PeriodPart.Activities, ofPrevious = true),
    Baseline,
    ;

    companion object {
        /** The shown period's own parts: the cards and the hint card read them. */
        val own: List<TrendsInput> = listOf(Days, Sleep, Hrv, Activities, Weight)
    }
}

/** The own parts of one period as they arrive; a part is null while its request is pending. */
data class PeriodParts(
    val range: DateRange,
    val days: Part<List<DailySummaryV2>>? = null,
    val sleep: Part<List<DailySleep>>? = null,
    val hrv: Part<List<HrvSummary>>? = null,
    val activities: Part<List<ActivityListItem>>? = null,
    val weight: Part<WeightHistory>? = null,
) {
    /** The result of [key]; null while it is pending. */
    fun part(key: PeriodPart): Part<*>? = when (key) {
        PeriodPart.Days -> days
        PeriodPart.Sleep -> sleep
        PeriodPart.Hrv -> hrv
        PeriodPart.Activities -> activities
        PeriodPart.Weight -> weight
    }
}

/**
 * The parts of one page of Trends as they arrive: the shown period ([current]), its comparison
 * period ([previous]) and the 28-day [baseline]. A part is null while its request is pending, else
 * its result.
 */
data class TrendsParts(
    val current: PeriodParts,
    val previous: PeriodParts,
    val baseline: Part<List<DailySummaryV2>>? = null,
    /** The shown period's own parts only: the other ones bring no age ([RequestScope]). */
    override val fetchedAt: Map<TrendsInput, Long> = emptyMap(),
) : PageParts<TrendsParts, TrendsInput> {
    override fun withAges(ages: Map<TrendsInput, Long>): TrendsParts = copy(fetchedAt = ages)

    val range: DateRange get() = current.range

    /** The result of [key]; null while it is pending. */
    fun part(key: TrendsInput): Part<*>? {
        val own = key.periodPart
        return when {
            own == null -> baseline
            key.ofPrevious -> previous.part(own)
            else -> current.part(own)
        }
    }

    /** True once every part in [keys] has loaded or failed. */
    fun settled(vararg keys: TrendsInput): Boolean = keys.all { part(it) != null }

    /** The parts still pending. */
    val pending: Set<TrendsInput>
        get() = TrendsInput.entries.filterTo(mutableSetOf()) { part(it) == null }

    /** Every part has loaded or failed. */
    val allSettled: Boolean get() = TrendsInput.entries.all { part(it) != null }

    /** One of the shown period's parts has arrived: the cards replace the page skeleton. */
    val anyArrived: Boolean get() = TrendsInput.own.any { part(it) != null }

    /** Fetch time of the oldest live data on hand ("as of 14:05"); null when all final. */
    val updatedAtMillis: Long? get() = fetchedAt.values.minOrNull()

    /**
     * The shown period's own parts that failed without a cached value: their cards show no data,
     * and the next automatic refresh asks for them again.
     */
    val failed: List<TrendsInput>
        get() = TrendsInput.own.filter { part(it) is Part.Failed }

    companion object {
        /** Nothing of the [period] page of [range] has arrived yet. */
        fun of(period: TrendsPeriod, range: DateRange): TrendsParts =
            TrendsParts(PeriodParts(range), PeriodParts(period.previous(range)))
    }
}

/** Which period a request is made for and how it follows a pull-to-refresh. */
internal enum class RequestScope {
    /** The shown period's own part: refetched on a pull; its data age counts for "Updated". */
    Shown,

    /** The comparison period's part: a closed period, read from the cache when it is there. */
    Previous,

    /** The 28 days before the shown period: closed days, read from the cache when there. */
    Baseline,
}

/**
 * The request of one [TrendsInput], made through the shared [PeriodCalls], so Trends and
 * prefetch ask for the same cache keys.
 */
class TrendsRequest<T> internal constructor(
    key: TrendsInput,
    private val call: PeriodCall<T>,
    private val scope: RequestScope,
    read: TrendsParts.() -> Part<T>?,
    write: TrendsParts.(Part<T>) -> TrendsParts,
) : PartRequest<TrendsParts, TrendsInput, T>(key, read, write) {
    /** The age of the live data comes with the shown period's own parts only. */
    override suspend fun load(
        repository: GarminRepository,
        parts: TrendsParts,
        refresh: Boolean,
    ): Fetched<Part<T>> {
        val range = if (scope == RequestScope.Previous) parts.previous.range else parts.range
        val again = refresh && scope == RequestScope.Shown
        val load = suspend { loadPart { call.load(repository, range, again) } }
        return if (scope == RequestScope.Shown) {
            repository.withDataAge { load() }
        } else {
            Fetched(load(), null)
        }
    }
}

/** The requests behind a page of Trends, one per [TrendsInput], through [PeriodCalls]. */
object TrendsRequests {
    val all: List<TrendsRequest<*>> = listOf(
        request(TrendsInput.Days, PeriodCalls.days, RequestScope.Shown, { current.days }) {
            copy(current = current.copy(days = it))
        },
        request(TrendsInput.Sleep, PeriodCalls.sleep, RequestScope.Shown, { current.sleep }) {
            copy(current = current.copy(sleep = it))
        },
        request(TrendsInput.Hrv, PeriodCalls.hrv, RequestScope.Shown, { current.hrv }) {
            copy(current = current.copy(hrv = it))
        },
        request(
            TrendsInput.Activities,
            PeriodCalls.activities,
            RequestScope.Shown,
            { current.activities },
        ) { copy(current = current.copy(activities = it)) },
        request(TrendsInput.Weight, PeriodCalls.weight, RequestScope.Shown, { current.weight }) {
            copy(current = current.copy(weight = it))
        },
        request(
            TrendsInput.PreviousDays,
            PeriodCalls.days,
            RequestScope.Previous,
            { previous.days },
        ) { copy(previous = previous.copy(days = it)) },
        request(
            TrendsInput.PreviousSleep,
            PeriodCalls.sleep,
            RequestScope.Previous,
            { previous.sleep },
        ) { copy(previous = previous.copy(sleep = it)) },
        request(TrendsInput.PreviousHrv, PeriodCalls.hrv, RequestScope.Previous, { previous.hrv }) {
            copy(previous = previous.copy(hrv = it))
        },
        request(
            TrendsInput.PreviousActivities,
            PeriodCalls.activities,
            RequestScope.Previous,
            { previous.activities },
        ) { copy(previous = previous.copy(activities = it)) },
        request(TrendsInput.Baseline, PeriodCalls.baseline, RequestScope.Baseline, { baseline }) {
            copy(baseline = it)
        },
    )

    private fun <T> request(
        key: TrendsInput,
        call: PeriodCall<T>,
        scope: RequestScope,
        read: TrendsParts.() -> Part<T>?,
        write: TrendsParts.(Part<T>) -> TrendsParts,
    ): TrendsRequest<T> = TrendsRequest(key, call, scope, read, write)
}
