// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.BodyBatteryDay
import io.github.saltboard.data.model.DailySleep
import io.github.saltboard.data.model.DailySummary
import io.github.saltboard.data.model.HeartRateDay
import io.github.saltboard.data.model.HrvDay
import io.github.saltboard.data.model.WeightEntry
import io.github.saltboard.data.model.WeightHistory
import io.github.saltboard.data.network.GarminException
import io.github.saltboard.data.repository.DayCall
import io.github.saltboard.data.repository.DayCalls
import io.github.saltboard.data.repository.Fetched
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.LatestWeighIn
import io.github.saltboard.data.repository.Part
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
    val weighIns: Part<WeightHistory>? = null,
    val context: Part<TodayContext>? = null,
    /**
     * The Weight card's backwards search ([io.github.saltboard.data.repository.WeighInSearch]),
     * run only when [weighIns] names no weigh-in on or before the day: the weigh-in it found, a
     * loaded null when there is none in its look-back, or its failure; null while it has not
     * answered. Not a [DayPart]: the day never waits for it.
     */
    val weighInSearch: Part<WeightEntry?>? = null,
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

    /**
     * True when the Weight card needs the backwards search
     * ([io.github.saltboard.data.repository.QuietWeighInSearch]): the day's
     * weight part loaded without a weigh-in on or before the day (its own or Garmin's
     * `previousDateWeight`, which reach back to
     * [io.github.saltboard.data.repository.WeighInSearch.endBefore] of the day), and the search
     * has not answered.
     */
    val needsWeighInSearch: Boolean
        get() {
            val history = weighIns?.valueOrNull ?: return false
            return weighInSearch !is Part.Loaded && LatestWeighIn.of(history, date) == null
        }

    /** Every part has loaded or failed. */
    val allSettled: Boolean get() = DayPart.entries.all { part(it) != null }

    /** At least one part has arrived: the day's cards replace the page skeleton. */
    val anyArrived: Boolean get() = DayPart.entries.any { part(it) != null }

    /** Fetch time of the oldest live data on hand ("Updated 3 min ago"); null when all final. */
    val updatedAtMillis: Long? get() = fetchedAt.values.minOrNull()

    /**
     * Errors of the day's own parts that failed without a cached value (not the context's): their
     * cards show Retry, and the next automatic refresh asks for them again.
     */
    val errors: List<GarminException>
        get() = DayPart.entries.filter { it != DayPart.Context }
            .mapNotNull { part(it)?.errorOrNull }

    /**
     * These parts with the gaps filled from [cached] (a cache peek): a part already on hand, newer
     * or failed, is never replaced.
     */
    fun filledFrom(cached: TodayParts): TodayParts = copy(
        summary = summary ?: cached.summary,
        sleep = sleep ?: cached.sleep,
        hrv = hrv ?: cached.hrv,
        heartRate = heartRate ?: cached.heartRate,
        bodyBattery = bodyBattery ?: cached.bodyBattery,
        activities = activities ?: cached.activities,
        weighIns = weighIns ?: cached.weighIns,
        context = context ?: cached.context,
        fetchedAt = cached.fetchedAt.filterKeys { part(it) == null } + fetchedAt,
    )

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
 * The request of one [DayPart], made through the shared [DayCalls], so Today, prefetch and the
 * background refresh (`FreshDataRefresher`) ask for the same cache keys.
 */
class DayRequest<T> internal constructor(
    val key: DayPart,
    private val call: suspend (GarminRepository, LocalDate, Boolean) -> T,
    private val read: TodayParts.() -> Part<T>?,
    private val write: TodayParts.(Part<T>) -> TodayParts,
) {
    /** Loads the part of [date]: its result (failures captured) and the age of its live data. */
    suspend fun load(
        repository: GarminRepository,
        date: LocalDate,
        refresh: Boolean,
    ): Fetched<Part<T>> = repository.withDataAge { loadPart { call(repository, date, refresh) } }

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

/**
 * The requests behind Today's cards, one per [DayPart]: the shared [DayCalls], with the two
 * context calls loaded together as one part.
 */
object TodayRequests {
    val summary: DayRequest<DailySummary?> =
        request(DayPart.Summary, DayCalls.summary, { summary }) { copy(summary = it) }
    val sleep: DayRequest<DailySleep?> =
        request(DayPart.Sleep, DayCalls.sleep, { sleep }) { copy(sleep = it) }
    val hrv: DayRequest<HrvDay?> =
        request(DayPart.Hrv, DayCalls.hrv, { hrv }) { copy(hrv = it) }
    val heartRate: DayRequest<HeartRateDay?> =
        request(DayPart.HeartRate, DayCalls.heartRate, { heartRate }) { copy(heartRate = it) }
    val bodyBattery: DayRequest<BodyBatteryDay?> =
        request(DayPart.BodyBattery, DayCalls.bodyBattery, { bodyBattery }) {
            copy(bodyBattery = it)
        }
    val activities: DayRequest<List<ActivityListItem>> =
        request(DayPart.Activities, DayCalls.activities, { activities }) { copy(activities = it) }
    val weighIns: DayRequest<WeightHistory> =
        request(DayPart.WeighIns, DayCalls.weighIns, { weighIns }) { copy(weighIns = it) }

    /** The 28-day context: its summaries and nights, in parallel. */
    val context: DayRequest<TodayContext> = DayRequest(
        DayPart.Context,
        { repository, d, r ->
            coroutineScope {
                val days = async { DayCalls.contextDays.load(repository, d, r) }
                val nights = async { DayCalls.contextSleep.load(repository, d, r) }
                TodayContext(days.await(), nights.await())
            }
        },
        { context },
    ) { copy(context = it) }

    /** Every request, in the order of [DayPart]. */
    val all: List<DayRequest<*>> =
        listOf(summary, sleep, hrv, heartRate, bodyBattery, activities, weighIns, context)

    /** The request of [key] made through the shared [call]. */
    private fun <T> request(
        key: DayPart,
        call: DayCall<T>,
        read: TodayParts.() -> Part<T>?,
        write: TodayParts.(Part<T>) -> TodayParts,
    ): DayRequest<T> =
        DayRequest(key, { repository, d, r -> call.load(repository, d, r) }, read, write)
}
