// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.BodyBatteryDay
import io.github.saltboard.data.model.DailySleep
import io.github.saltboard.data.model.DailySummary
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.model.HeartRateDay
import io.github.saltboard.data.model.HrvDay
import io.github.saltboard.data.model.MaxMetDay
import io.github.saltboard.data.repository.DayCall
import io.github.saltboard.data.repository.DayCalls
import io.github.saltboard.data.repository.Fetched
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.PageParts
import io.github.saltboard.data.repository.Part
import io.github.saltboard.data.repository.PartRequest
import io.github.saltboard.data.repository.loadPart
import java.time.LocalDate

/*
 * Today loads, refreshes and fails per card (android/docs/architecture.md section 3 "Per-card
 * loading"): every request behind the cards is launched on its own, and the cards are rebuilt
 * from whatever has arrived. Pure Kotlin, unit-tested in TodayPartsTest.
 */

/**
 * One request behind Today's cards: a part of the day, or one of the two of its 28-day context (the
 * daily summaries, [Context], and the [Nights]).
 */
enum class DayPart {
    Summary,
    Sleep,
    Hrv,
    HeartRate,
    BodyBattery,
    Activities,
    Vo2Max,
    Context,
    Nights,
}

/**
 * The parts of one day as they arrive. A part is null while its request is pending, else its
 * result; a card is built once every part it reads has settled ([settled]).
 *
 * @property wanted the parts the shown cards read ([TodayRequests.wantedBy]). Another one is never
 *   asked for, so nothing waits for it, its age says nothing about the page and its failure is
 *   none; what is on hand of it is kept for the day its card is shown again.
 */
data class TodayParts(
    val date: LocalDate,
    val summary: Part<DailySummary?>? = null,
    val sleep: Part<DailySleep?>? = null,
    val hrv: Part<HrvDay?>? = null,
    val heartRate: Part<HeartRateDay?>? = null,
    val bodyBattery: Part<BodyBatteryDay?>? = null,
    val activities: Part<List<ActivityListItem>>? = null,
    val vo2Max: Part<List<MaxMetDay>>? = null,
    val context: Part<List<DailySummaryV2>>? = null,
    val nights: Part<List<DailySleep>>? = null,
    override val fetchedAt: Map<DayPart, Long> = emptyMap(),
    val wanted: Set<DayPart> = DayPart.entries.toSet(),
) : PageParts<TodayParts, DayPart> {
    override fun withAges(ages: Map<DayPart, Long>): TodayParts = copy(fetchedAt = ages)

    /** The result of [key]; null while it is pending. */
    fun part(key: DayPart): Part<*>? = when (key) {
        DayPart.Summary -> summary
        DayPart.Sleep -> sleep
        DayPart.Hrv -> hrv
        DayPart.HeartRate -> heartRate
        DayPart.BodyBattery -> bodyBattery
        DayPart.Activities -> activities
        DayPart.Vo2Max -> vo2Max
        DayPart.Context -> context
        DayPart.Nights -> nights
    }

    /** True once every [wanted] part in [keys] has loaded or failed. */
    fun settled(vararg keys: DayPart): Boolean = keys.all { it !in wanted || part(it) != null }

    /** Every [wanted] part has loaded or failed. */
    val allSettled: Boolean get() = wanted.all { part(it) != null }

    /** At least one part has arrived: the day's cards replace the page skeleton. */
    val anyArrived: Boolean get() = DayPart.entries.any { part(it) != null }

    /** Fetch time of the oldest live data shown ("as of 14:05"); null when all final. */
    val updatedAtMillis: Long? get() = fetchedAt.filterKeys { it in wanted }.values.minOrNull()

    /**
     * Errors of the day's own parts that failed without a cached value (not of the parts in
     * [SILENT]): their cards show Retry, and the next automatic refresh asks for them again.
     */
    val errors: List<GarminException>
        get() = DayPart.entries.filter { it in wanted && it !in SILENT }
            .mapNotNull { part(it)?.errorOrNull }

    companion object {
        /**
         * Parts whose failure nothing on the screen names: the baselines of the context, and the
         * row of a new VO2max estimate, which is missing on most days anyway.
         */
        val SILENT = setOf(DayPart.Context, DayPart.Nights, DayPart.Vo2Max)
    }
}

/**
 * The request of one [DayPart], made through the shared [call], so Today, prefetch and the
 * background refresh (`FreshDataRefresher`) ask for the same cache keys.
 */
class DayRequest<T> internal constructor(
    key: DayPart,
    val call: DayCall<T>,
    read: TodayParts.() -> Part<T>?,
    write: TodayParts.(Part<T>) -> TodayParts,
) : PartRequest<TodayParts, DayPart, T>(key, read, write) {
    override suspend fun load(
        repository: GarminRepository,
        parts: TodayParts,
        refresh: Boolean,
    ): Fetched<Part<T>> = repository.withDataAge {
        loadPart { call.load(repository, parts.date, refresh) }
    }
}

/**
 * The requests behind Today's cards, one per [DayPart], each through its shared [DayCalls] call.
 */
object TodayRequests {
    val summary: DayRequest<DailySummary?> =
        DayRequest(DayPart.Summary, DayCalls.summary, { summary }) { copy(summary = it) }
    val sleep: DayRequest<DailySleep?> =
        DayRequest(DayPart.Sleep, DayCalls.sleep, { sleep }) { copy(sleep = it) }
    val hrv: DayRequest<HrvDay?> =
        DayRequest(DayPart.Hrv, DayCalls.hrv, { hrv }) { copy(hrv = it) }
    val heartRate: DayRequest<HeartRateDay?> =
        DayRequest(DayPart.HeartRate, DayCalls.heartRate, { heartRate }) { copy(heartRate = it) }
    val bodyBattery: DayRequest<BodyBatteryDay?> =
        DayRequest(DayPart.BodyBattery, DayCalls.bodyBattery, { bodyBattery }) {
            copy(bodyBattery = it)
        }
    val activities: DayRequest<List<ActivityListItem>> =
        DayRequest(DayPart.Activities, DayCalls.activities, { activities }) {
            copy(activities = it)
        }
    val vo2Max: DayRequest<List<MaxMetDay>> =
        DayRequest(DayPart.Vo2Max, DayCalls.vo2Max, { vo2Max }) { copy(vo2Max = it) }

    /** The daily summaries of the 28-day context: the week's intensity, the usual, a step goal. */
    val context: DayRequest<List<DailySummaryV2>> =
        DayRequest(DayPart.Context, DayCalls.contextDays, { context }) { copy(context = it) }

    /** The nights of the 28-day context, which only the insight of the sleep card reads. */
    val nights: DayRequest<List<DailySleep>> =
        DayRequest(DayPart.Nights, DayCalls.contextSleep, { nights }) { copy(nights = it) }

    /** Every request, in the order of [DayPart]. */
    val all: List<DayRequest<*>> =
        listOf(summary, sleep, hrv, heartRate, bodyBattery, activities, vo2Max, context, nights)

    /** The parts that the shown cards read, by their [calls] ([DayCalls.forCards]). */
    fun wantedBy(calls: List<DayCall<*>>): Set<DayPart> =
        all.filter { it.call in calls }.map { it.key }.toSet()
}
