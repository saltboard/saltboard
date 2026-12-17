// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.DailySleep
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.model.FitnessAge
import io.github.saltboard.data.model.HrvSummary
import io.github.saltboard.data.model.MaxMetDay
import io.github.saltboard.data.model.WeightEntry
import io.github.saltboard.data.model.WeightHistory
import io.github.saltboard.data.network.GarminException
import io.github.saltboard.data.repository.Fetched
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.LatestWeighIn
import io.github.saltboard.data.repository.Part
import io.github.saltboard.data.repository.PeriodCall
import io.github.saltboard.data.repository.PeriodCalls
import io.github.saltboard.data.repository.loadPart
import java.time.LocalDate

/*
 * Week and Month load, refresh and fail per card (android/docs/architecture.md section 3
 * "Per-card loading"): every request behind the cards is launched on its own, and the summary is
 * rebuilt from whatever has arrived. Pure Kotlin, unit-tested in TrendsPartsTest.
 */

/** One of a period's own parts (the same six for the shown and the comparison period). */
enum class PeriodPart { Days, Sleep, Hrv, Activities, MaxMetrics, Weight }

/**
 * One request behind a Week/Month page: a [PeriodPart] of the shown period or, [ofPrevious], of
 * its comparison period, or the baseline or the fitness age ([periodPart] null).
 */
enum class TrendsInput(val periodPart: PeriodPart? = null, val ofPrevious: Boolean = false) {
    Days(PeriodPart.Days),
    Sleep(PeriodPart.Sleep),
    Hrv(PeriodPart.Hrv),
    Activities(PeriodPart.Activities),
    MaxMetrics(PeriodPart.MaxMetrics),
    Weight(PeriodPart.Weight),
    PreviousDays(PeriodPart.Days, ofPrevious = true),
    PreviousSleep(PeriodPart.Sleep, ofPrevious = true),
    PreviousHrv(PeriodPart.Hrv, ofPrevious = true),
    PreviousActivities(PeriodPart.Activities, ofPrevious = true),
    PreviousMaxMetrics(PeriodPart.MaxMetrics, ofPrevious = true),
    PreviousWeight(PeriodPart.Weight, ofPrevious = true),
    Baseline,
    FitnessAge,
    ;

    companion object {
        /** The shown period's own parts: the cards and the hint card read them. */
        val own: List<TrendsInput> = listOf(Days, Sleep, Hrv, Activities, MaxMetrics, Weight)
    }
}

/** The own parts of one period as they arrive; a part is null while its request is pending. */
data class PeriodParts(
    val range: DateRange,
    val days: Part<List<DailySummaryV2>>? = null,
    val sleep: Part<List<DailySleep>>? = null,
    val hrv: Part<List<HrvSummary>>? = null,
    val activities: Part<List<ActivityListItem>>? = null,
    val maxMetrics: Part<List<MaxMetDay>>? = null,
    val weight: Part<WeightHistory>? = null,
) {
    /** The result of [key]; null while it is pending. */
    fun part(key: PeriodPart): Part<*>? = when (key) {
        PeriodPart.Days -> days
        PeriodPart.Sleep -> sleep
        PeriodPart.Hrv -> hrv
        PeriodPart.Activities -> activities
        PeriodPart.MaxMetrics -> maxMetrics
        PeriodPart.Weight -> weight
    }
}

/**
 * The parts of one Week/Month page as they arrive: the shown period ([current]), its comparison
 * period ([previous]), the 28-day [baseline] and the [fitnessAge] at the period's end. A part is
 * null while its request is pending, else its result.
 */
data class TrendsParts(
    val current: PeriodParts,
    val previous: PeriodParts,
    val baseline: Part<List<DailySummaryV2>>? = null,
    val fitnessAge: Part<FitnessAge?>? = null,
    /**
     * The Weight card's backwards search
     * ([io.github.saltboard.data.repository.QuietWeighInSearch]), run only when the period's
     * weight request names no weigh-in on or before its end ([needsWeighInSearch]): the weigh-in it found, a loaded null when there is none in its
     * look-back, or its failure; null while it has not answered. Not a [TrendsInput]: nothing
     * waits for it (#143).
     */
    val weighInSearch: Part<WeightEntry?>? = null,
    /**
     * When the live data of each of the shown period's parts on hand was fetched (epoch millis);
     * a part with final data (a closed period) or none yet has no entry.
     */
    val fetchedAt: Map<TrendsInput, Long> = emptyMap(),
) {
    val range: DateRange get() = current.range

    /** The result of [key]; null while it is pending. */
    fun part(key: TrendsInput): Part<*>? {
        val own = key.periodPart
        return when {
            own == null -> if (key == TrendsInput.Baseline) baseline else fitnessAge
            key.ofPrevious -> previous.part(own)
            else -> current.part(own)
        }
    }

    /** True once every part in [keys] has loaded or failed. */
    fun settled(vararg keys: TrendsInput): Boolean = keys.all { part(it) != null }

    /**
     * True when the Weight card needs the backwards search: the period's weight request loaded
     * without a weigh-in on or before the period's end (its own or Garmin's `previousDateWeight`,
     * which reach back to [io.github.saltboard.data.repository.WeighInSearch.endBefore] of its
     * first day), and the search has not answered.
     */
    val needsWeighInSearch: Boolean
        get() {
            val history = current.weight?.valueOrNull ?: return false
            return weighInSearch !is Part.Loaded &&
                LatestWeighIn.of(history, range.endInclusive) == null
        }

    /** The parts still pending. */
    val pending: Set<TrendsInput>
        get() = TrendsInput.entries.filterTo(mutableSetOf()) { part(it) == null }

    /** Every part has loaded or failed. */
    val allSettled: Boolean get() = TrendsInput.entries.all { part(it) != null }

    /** One of the shown period's parts has arrived: the cards replace the page skeleton. */
    val anyArrived: Boolean get() = TrendsInput.own.any { part(it) != null }

    /** Fetch time of the oldest live data on hand ("Updated 3 min ago"); null when all final. */
    val updatedAtMillis: Long? get() = fetchedAt.values.minOrNull()

    /**
     * The shown period's own parts that failed without a cached value: their cards show no data,
     * and the next automatic refresh asks for them again.
     */
    val failed: List<TrendsInput>
        get() = TrendsInput.own.filter { part(it) is Part.Failed }

    /**
     * These parts with the gaps filled from [cached] (a cache peek): a part already on hand, newer
     * or failed, is never replaced.
     */
    fun filledFrom(cached: TrendsParts): TrendsParts = copy(
        current = current.filledFrom(cached.current),
        previous = previous.filledFrom(cached.previous),
        baseline = baseline ?: cached.baseline,
        fitnessAge = fitnessAge ?: cached.fitnessAge,
        weighInSearch = weighInSearch ?: cached.weighInSearch,
        fetchedAt = cached.fetchedAt.filterKeys { part(it) == null } + fetchedAt,
    )

    /**
     * [part] of [key] arrived, fetched at [updatedAtMillis] (null = final data). A failure never
     * replaces a loaded value: the card keeps its cached value and its fetch time, so the period
     * stays stale and the next refresh asks again (architecture.md section 3).
     */
    internal fun <T> merged(
        key: TrendsInput,
        current: Part<T>?,
        part: Part<T>,
        updatedAtMillis: Long?,
        write: TrendsParts.(Part<T>) -> TrendsParts,
    ): TrendsParts {
        if (part is Part.Failed && current is Part.Loaded) return this
        val ages = updatedAtMillis?.let { fetchedAt + (key to it) } ?: (fetchedAt - key)
        return this.write(part).copy(fetchedAt = ages)
    }

    companion object {
        /** Nothing of the [period] page of [range] has arrived yet. */
        fun of(period: TrendsPeriod, range: DateRange): TrendsParts =
            TrendsParts(PeriodParts(range), PeriodParts(period.previous(range)))
    }
}

private fun PeriodParts.filledFrom(cached: PeriodParts): PeriodParts = copy(
    days = days ?: cached.days,
    sleep = sleep ?: cached.sleep,
    hrv = hrv ?: cached.hrv,
    activities = activities ?: cached.activities,
    maxMetrics = maxMetrics ?: cached.maxMetrics,
    weight = weight ?: cached.weight,
)

/** Which period a request is made for and how it follows a pull-to-refresh. */
internal enum class RequestScope {
    /** The shown period's own part: refetched on a pull; its data age counts for "Updated". */
    Shown,

    /** The comparison period's part: a closed period, read from the cache when it is there. */
    Previous,

    /** The 28 days before the shown period: closed days, read from the cache when there. */
    Baseline,

    /** The fitness age at the shown period's end: refetched on a pull. */
    Fitness,
}

/**
 * The request of one [TrendsInput], made through the shared [PeriodCalls], so Week/Month and
 * prefetch ask for the same cache keys.
 */
class TrendsRequest<T> internal constructor(
    val key: TrendsInput,
    private val call: PeriodCall<T>,
    private val scope: RequestScope,
    private val read: TrendsParts.() -> Part<T>?,
    private val write: TrendsParts.(Part<T>) -> TrendsParts,
) {
    /**
     * Loads the part of the page of [parts] ([today] places a running period's fitness age): its
     * result (failures captured) and, for the shown period's own parts, the age of its live data.
     */
    suspend fun load(
        repository: GarminRepository,
        parts: TrendsParts,
        today: LocalDate,
        refresh: Boolean,
    ): Fetched<Part<T>> {
        val range = if (scope == RequestScope.Previous) parts.previous.range else parts.range
        val again = refresh && (scope == RequestScope.Shown || scope == RequestScope.Fitness)
        val load = suspend { loadPart { call.load(repository, range, today, again) } }
        return if (scope == RequestScope.Shown) {
            repository.withDataAge { load() }
        } else {
            Fetched(load(), null)
        }
    }

    /** [parts] with [fetched] merged in by the rule of [TrendsParts.merged]. */
    fun merge(parts: TrendsParts, fetched: Fetched<Part<T>>): TrendsParts =
        parts.merged(key, parts.read(), fetched.value, fetched.updatedAtMillis, write)

    /** Loads the part and returns how it merges into the parts on hand. */
    suspend fun arrive(
        repository: GarminRepository,
        parts: TrendsParts,
        today: LocalDate,
        refresh: Boolean,
    ): TrendsArrival {
        val fetched = load(repository, parts, today, refresh)
        return TrendsArrival(key, fetched.value.errorOrNull) { merge(it, fetched) }
    }

    /**
     * The part from the cache alone (stale entries included, never the network); null when it is
     * not cached or cannot be read: only the network load decides that a card failed
     * (architecture.md section 10.2 rule 9).
     */
    suspend fun peek(
        repository: GarminRepository,
        parts: TrendsParts,
        today: LocalDate,
    ): TrendsArrival? {
        val fetched = repository.cachedOnly { load(repository, parts, today, refresh = false) }
            ?.takeIf { it.value is Part.Loaded }
            ?: return null
        return TrendsArrival(key, error = null) { merge(it, fetched) }
    }
}

/** A part that has arrived: its [error] (null = loaded) and how it merges into the page's parts. */
class TrendsArrival(
    val key: TrendsInput,
    val error: GarminException?,
    private val apply: (TrendsParts) -> TrendsParts,
) {
    fun into(parts: TrendsParts): TrendsParts = apply(parts)
}

/** The requests behind a Week/Month page, one per [TrendsInput], through [PeriodCalls]. */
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
        request(
            TrendsInput.MaxMetrics,
            PeriodCalls.maxMetrics,
            RequestScope.Shown,
            { current.maxMetrics },
        ) { copy(current = current.copy(maxMetrics = it)) },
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
        request(
            TrendsInput.PreviousMaxMetrics,
            PeriodCalls.maxMetrics,
            RequestScope.Previous,
            { previous.maxMetrics },
        ) { copy(previous = previous.copy(maxMetrics = it)) },
        request(
            TrendsInput.PreviousWeight,
            PeriodCalls.weight,
            RequestScope.Previous,
            { previous.weight },
        ) { copy(previous = previous.copy(weight = it)) },
        request(TrendsInput.Baseline, PeriodCalls.baseline, RequestScope.Baseline, { baseline }) {
            copy(baseline = it)
        },
        request(
            TrendsInput.FitnessAge,
            PeriodCalls.fitnessAge,
            RequestScope.Fitness,
            { fitnessAge },
        ) { copy(fitnessAge = it) },
    )

    private fun <T> request(
        key: TrendsInput,
        call: PeriodCall<T>,
        scope: RequestScope,
        read: TrendsParts.() -> Part<T>?,
        write: TrendsParts.(Part<T>) -> TrendsParts,
    ): TrendsRequest<T> = TrendsRequest(key, call, scope, read, write)
}
