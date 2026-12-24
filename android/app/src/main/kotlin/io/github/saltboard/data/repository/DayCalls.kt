// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.repository

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.BodyBatteryDay
import io.github.saltboard.data.model.DailySleep
import io.github.saltboard.data.model.DailySummary
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.model.FitnessAge
import io.github.saltboard.data.model.HeartRateDay
import io.github.saltboard.data.model.HrvDay
import io.github.saltboard.data.model.MaxMetDay
import io.github.saltboard.data.model.TodayCard
import io.github.saltboard.data.model.WeightHistory
import java.time.LocalDate

/**
 * One request behind a day (the Today screen, a metric detail's day). [name] names it in
 * prefetch keys (`day/<date>/<name>`).
 */
class DayCall<T> internal constructor(
    val name: String,
    private val call: suspend GarminRepository.(LocalDate, Boolean) -> T,
) {
    /** Asks [repository] for this part of [date] (from the cache when it is fresh, else Garmin). */
    suspend fun load(repository: GarminRepository, date: LocalDate, refresh: Boolean = false): T =
        repository.call(date, refresh)
}

/**
 * The requests behind one day, defined once: Today, prefetch (`RepositoryPrefetchTarget`) and the
 * background refresh (`FreshDataRefresher`) ask for the same cache keys (architecture.md section
 * 10.1). Each one is loaded on its own, so one slow or failing request holds only its own card
 * (section 3 "Per-card loading").
 */
object DayCalls {
    val summary = DayCall<DailySummary?>("summary") { d, r -> dailySummary(d, r) }
    val sleep = DayCall<DailySleep?>("sleep") { d, r -> this.sleep(d, r) }
    val hrv = DayCall<HrvDay?>("hrv") { d, r -> this.hrv(d, r) }
    val heartRate = DayCall<HeartRateDay?>("hr") { d, r -> this.heartRate(d, r) }
    val bodyBattery = DayCall<BodyBatteryDay?>("bb") { d, r ->
        this.bodyBattery(DateRange.day(d), r).firstOrNull()
    }
    val activities = DayCall<List<ActivityListItem>>("activities") { d, r ->
        activitiesIn(DateRange.day(d), r)
    }

    /** The day's VO2max estimates; for today from the live tail every range up to today reads. */
    val vo2Max = DayCall<List<MaxMetDay>>("vo2") { d, r -> maxMetrics(DateRange.day(d), r) }

    /**
     * The day's weigh-ins and the latest one before it ([WeightHistory.previous]), from the same
     * request as [GarminRepository.weighIns]: the weight row of Me, not one of Today's parts.
     */
    val weighIns = DayCall<WeightHistory>("weight") { d, r ->
        weightHistory(DateRange.day(d), r)
    }

    /** The daily summaries of the day's 28-day context ([ScreenRequests.dayContext]). */
    val contextDays = DayCall<List<DailySummaryV2>>("context-days") { d, r ->
        dailySummaries(ScreenRequests.dayContext(d), r)
    }

    /** The nights of the day's 28-day context ([ScreenRequests.dayContext]). */
    val contextSleep = DayCall<List<DailySleep>>("context-sleep") { d, r ->
        sleepSummaries(ScreenRequests.dayContext(d), r)
    }

    /**
     * The fitness age on the day: a request of Me and of the fitness age detail (its sample), not
     * one of Today's parts.
     */
    val fitnessAge = DayCall<FitnessAge?>("fitness-age") { d, r -> this.fitnessAge(d, r) }

    /** The day's own parts. */
    val day: List<DayCall<*>> =
        listOf(summary, sleep, hrv, heartRate, bodyBattery, activities, vo2Max)

    /** The 28-day context (baselines, weekly intensity, insights). */
    val context: List<DayCall<*>> = listOf(contextDays, contextSleep)

    /** Everything a day needs with every card shown. */
    val all: List<DayCall<*>> = day + context

    /**
     * What Today asks for on every day, whichever cards are hidden: the steps and the day's
     * activity always show, and the hint card reads the same three (and the night, while the sleep
     * card asks for it). The 28 days hold the step goal of a day without its own.
     */
    private val always: Set<DayCall<*>> = setOf(summary, activities, contextDays)

    /** The requests of a day with only [cards] shown, in the order of [all]. */
    fun forCards(cards: Collection<TodayCard>): List<DayCall<*>> {
        val read = always + cards.flatMap(::of)
        return all.filter { it in read }
    }

    /** The requests [card] is built from; most serve other cards as well. */
    private fun of(card: TodayCard): List<DayCall<*>> = when (card) {
        TodayCard.BodyBattery, TodayCard.ChangeAndStress -> listOf(summary, bodyBattery)
        TodayCard.Intensity -> listOf(summary, contextDays)
        TodayCard.Calories, TodayCard.Spo2 -> listOf(summary)
        TodayCard.Sleep -> listOf(sleep, contextSleep)
        TodayCard.Vitals -> listOf(summary, hrv, heartRate, contextDays)
        TodayCard.HeartRate -> listOf(summary, heartRate)
        TodayCard.NewVo2Max -> listOf(vo2Max)
    }
}
