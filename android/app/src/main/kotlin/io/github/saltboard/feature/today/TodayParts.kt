// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.BodyBatteryDay
import io.github.saltboard.data.model.DailySleep
import io.github.saltboard.data.model.DailySummary
import io.github.saltboard.data.model.HeartRateDay
import io.github.saltboard.data.model.HrvDay
import io.github.saltboard.data.model.WeightEntry
import io.github.saltboard.data.network.GarminException
import io.github.saltboard.data.repository.Fetched
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.Part
import io.github.saltboard.data.repository.ScreenRequests
import io.github.saltboard.data.repository.loadPart
import java.time.LocalDate
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/*
 * Today loads, refreshes and fails per card (android/docs/architecture.md section 3 "Per-card
 * loading"): every request behind the cards is launched on its own, and the cards are rebuilt
 * from whatever has arrived. Pure Kotlin, unit-tested in TodayPartsTest.
 */

/** One request behind Today's cards: a part of the day or its 28-day context. */
enum class DayPart { Summary, Sleep, Hrv, HeartRate, BodyBattery, Activities, WeighIns, Context }

/**
 * The parts of one day as they arrive. A part is null while its request is pending, else its
 * result; a card is built once every part it reads has settled ([settled]).
 */
data class TodayParts(
    val date: LocalDate,
    val summary: Part<DailySummary?>? = null,
    val sleep: Part<DailySleep?>? = null,
    val hrv: Part<HrvDay?>? = null,
    val heartRate: Part<HeartRateDay?>? = null,
    val bodyBattery: Part<BodyBatteryDay?>? = null,
    val activities: Part<List<ActivityListItem>>? = null,
    val weighIns: Part<List<WeightEntry>>? = null,
    val context: Part<TodayContext>? = null,
    /**
     * When the live data of each part on hand was fetched (epoch millis); a part with final data
     * (a settled day) or none yet has no entry.
     */
    val fetchedAt: Map<DayPart, Long> = emptyMap(),
) {
    /** The result of [key]; null while it is pending. */
    fun part(key: DayPart): Part<*>? = when (key) {
        DayPart.Summary -> summary
        DayPart.Sleep -> sleep
        DayPart.Hrv -> hrv
        DayPart.HeartRate -> heartRate
        DayPart.BodyBattery -> bodyBattery
        DayPart.Activities -> activities
        DayPart.WeighIns -> weighIns
        DayPart.Context -> context
    }

    /** True once every part in [keys] has loaded or failed. */
    fun settled(vararg keys: DayPart): Boolean = keys.all { part(it) != null }

    /** Every part has loaded or failed. */
    val allSettled: Boolean get() = DayPart.entries.all { part(it) != null }

    /** At least one part has arrived: the day's cards replace the page skeleton. */
    val anyArrived: Boolean get() = DayPart.entries.any { part(it) != null }

    /** Fetch time of the oldest live data on hand ("Updated 3 min ago"); null when all final. */
    val updatedAtMillis: Long? get() = fetchedAt.values.minOrNull()

    /** Errors of the day's own parts that failed without a cached value (not the context's). */
    val errors: List<GarminException>
        get() = DayPart.entries.filter { it != DayPart.Context }
            .mapNotNull { part(it)?.errorOrNull }

    /**
     * [part] of [key] arrived, fetched at [updatedAtMillis] (null = final data). A failure never
     * replaces a loaded value: the card keeps its cached value and its fetch time, so the day stays
     * stale and the next refresh asks again (architecture.md section 3).
     */
    internal fun <T> merged(
        key: DayPart,
        current: Part<T>?,
        part: Part<T>,
        updatedAtMillis: Long?,
        write: TodayParts.(Part<T>) -> TodayParts,
    ): TodayParts {
        if (part is Part.Failed && current is Part.Loaded) return this
        val ages = updatedAtMillis?.let { fetchedAt + (key to it) } ?: (fetchedAt - key)
        return this.write(part).copy(fetchedAt = ages)
    }
}

/**
 * The request of one [DayPart]: the same repository call as [GarminRepository.day] and the
 * prefetcher make, so the cache keys and the number of requests are the same.
 */
class DayRequest<T> internal constructor(
    val key: DayPart,
    private val call: suspend GarminRepository.(LocalDate, Boolean) -> T,
    private val read: TodayParts.() -> Part<T>?,
    private val write: TodayParts.(Part<T>) -> TodayParts,
) {
    /** Loads the part of [date]: its result (failures captured) and the age of its live data. */
    suspend fun load(
        repository: GarminRepository,
        date: LocalDate,
        refresh: Boolean,
    ): Fetched<Part<T>> = repository.withDataAge { loadPart { repository.call(date, refresh) } }

    /** [parts] with [fetched] merged in by the rule of [TodayParts.merged]. */
    fun merge(parts: TodayParts, fetched: Fetched<Part<T>>): TodayParts =
        parts.merged(key, parts.read(), fetched.value, fetched.updatedAtMillis, write)

    /** Loads the part and returns how it merges into the parts on hand, for any [DayRequest]. */
    suspend fun arrive(repository: GarminRepository, date: LocalDate, refresh: Boolean): Arrival {
        val fetched = load(repository, date, refresh)
        return Arrival(key, fetched.value.errorOrNull) { merge(it, fetched) }
    }

    /**
     * The part of [date] from the cache alone (stale entries included, never the network);
     * null when it is not cached or cannot be read: only the network load decides that a card
     * failed (architecture.md section 10.2 rule 9).
     */
    suspend fun peek(repository: GarminRepository, date: LocalDate): Arrival? =
        repository.cachedOnly { load(repository, date, refresh = false) }
            ?.takeIf { it.value is Part.Loaded }
            ?.let { fetched -> Arrival(key, error = null) { merge(it, fetched) } }
}

/** A part that has arrived: its [error] (null = loaded) and how it merges into the day's parts. */
class Arrival(
    val key: DayPart,
    val error: GarminException?,
    private val apply: (TodayParts) -> TodayParts,
) {
    fun into(parts: TodayParts): TodayParts = apply(parts)
}

/** The requests behind Today's cards, one per [DayPart]. */
object TodayRequests {
    val summary = DayRequest<DailySummary?>(
        DayPart.Summary,
        { d, r -> dailySummary(d, r) },
        { summary },
        { copy(summary = it) },
    )
    val sleep = DayRequest<DailySleep?>(
        DayPart.Sleep,
        { d, r -> sleep(d, r) },
        { sleep },
        { copy(sleep = it) },
    )
    val hrv = DayRequest<HrvDay?>(DayPart.Hrv, { d, r -> hrv(d, r) }, { hrv }, { copy(hrv = it) })
    val heartRate = DayRequest<HeartRateDay?>(
        DayPart.HeartRate,
        { d, r -> heartRate(d, r) },
        { heartRate },
        { copy(heartRate = it) },
    )
    val bodyBattery = DayRequest<BodyBatteryDay?>(
        DayPart.BodyBattery,
        { d, r -> bodyBattery(DateRange.day(d), r).firstOrNull() },
        { bodyBattery },
        { copy(bodyBattery = it) },
    )
    val activities = DayRequest<List<ActivityListItem>>(
        DayPart.Activities,
        { d, r -> activitiesIn(DateRange.day(d), r) },
        { activities },
        { copy(activities = it) },
    )
    val weighIns = DayRequest<List<WeightEntry>>(
        DayPart.WeighIns,
        { d, r -> weighIns(DateRange.day(d), r) },
        { weighIns },
        { copy(weighIns = it) },
    )

    /** The 28-day context ([ScreenRequests.dayContext]): summaries and sleep, in parallel. */
    val context = DayRequest<TodayContext>(
        DayPart.Context,
        { d, r ->
            val range = ScreenRequests.dayContext(d)
            coroutineScope {
                val days = async { dailySummaries(range, r) }
                val nights = async { sleepSummaries(range, r) }
                TodayContext(days.await(), nights.await())
            }
        },
        { context },
        { copy(context = it) },
    )

    /** Every request, in the order of [DayPart]. */
    val all: List<DayRequest<*>> =
        listOf(summary, sleep, hrv, heartRate, bodyBattery, activities, weighIns, context)
}
