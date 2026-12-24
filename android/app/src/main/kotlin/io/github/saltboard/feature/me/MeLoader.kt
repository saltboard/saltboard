// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.me

import io.github.saltboard.core.metric.FitnessMath
import io.github.saltboard.core.metric.Vo2Blocks
import io.github.saltboard.core.metric.Vo2Sport
import io.github.saltboard.core.metric.Vo2Trend
import io.github.saltboard.core.stats.TrendMath
import io.github.saltboard.core.time.AppClock
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.model.DailySleep
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.model.FitnessAge
import io.github.saltboard.data.model.HrvSummary
import io.github.saltboard.data.model.MaxMetDay
import io.github.saltboard.data.model.WeightEntry
import io.github.saltboard.data.prefs.Vo2HistoryDepth
import io.github.saltboard.data.repository.DayCalls
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.LatestWeighIn
import io.github.saltboard.data.repository.Part
import io.github.saltboard.data.repository.QuietWeighInSearch
import io.github.saltboard.data.repository.ScreenRequests
import io.github.saltboard.data.repository.SummaryPages
import java.time.LocalDate

/** The VO2max history as far as it was read: every day from [readFrom] on. */
data class Vo2Read(val days: List<MaxMetDay>, val readFrom: LocalDate) {
    /** This newer read with the days before it from an [earlier] one that reaches further back. */
    fun over(earlier: Vo2Read?): Vo2Read {
        if (earlier == null || !earlier.readFrom.isBefore(readFrom)) return this
        val before = earlier.days.filter { day ->
            val date = (day.generic ?: day.cycling)?.calendarDate?.take(ISO_DATE)
            date != null && date < "$readFrom"
        }
        return Vo2Read(before + days, earlier.readFrom)
    }

    /** True with an estimate of either sport. */
    val hasEstimate: Boolean
        get() = firstEstimate != null

    /** The day of the oldest estimate of either sport. */
    val firstEstimate: LocalDate?
        get() = Vo2Sport.entries
            .mapNotNull { FitnessMath.vo2Estimates(days, it).firstOrNull()?.date }.minOrNull()

    /** A year without an estimate was read before the [first] one: it is the first ever. */
    fun isFirstEver(first: LocalDate): Boolean =
        !readFrom.plusDays(Vo2Blocks.EMPTY_YEAR_DAYS).isAfter(first)

    private companion object {
        /** The length of `YYYY-MM-DD`. */
        const val ISO_DATE = 10
    }
}

/** The compared fitness [ages] on the phone; [complete] once every one of them was read. */
data class PastAges(val ages: Map<LocalDate, Double>, val complete: Boolean)

/**
 * Garmin's fitness age [age] and the day it is from; null when no day of the look-back has one.
 * [actualAge] is the person's age in years, which Garmin can give without a fitness age; null when
 * it does not.
 */
data class DatedAge(val age: FitnessAge?, val date: LocalDate, val actualAge: Int? = null)

/**
 * The requests behind Me and the list of all metrics (android/docs/architecture.md section 10.1),
 * each on its own. They ask for the cache keys that Today, Trends and the metric details use, so a
 * number that was shown anywhere costs nothing here. A pull ([refresh][days]) reads only yesterday
 * and today from Garmin again; settled days are final.
 */
class MeLoader(
    private val repository: GarminRepository,
    private val vo2Depth: Vo2HistoryDepth,
    clock: AppClock,
) {
    private val weighIns = QuietWeighInSearch(repository, clock)

    /** The 28 days before [today] and today: Today's context. */
    suspend fun days(today: LocalDate, refresh: Boolean): List<DailySummaryV2> {
        if (refresh) repository.dailySummaries(DateRange.day(today), refresh = true)
        return DayCalls.contextDays.load(repository, today)
    }

    /** The nights of the same days. */
    suspend fun nights(today: LocalDate, refresh: Boolean): List<DailySleep> {
        if (refresh) repository.sleepSummaries(DateRange.day(today), refresh = true)
        return DayCalls.contextSleep.load(repository, today)
    }

    /** The 90 days before those of [days]; all of them settled. */
    suspend fun daysBefore(today: LocalDate): List<DailySummaryV2> =
        repository.dailySummaries(ScreenRequests.comparedBefore(today))

    /** The nights of the days before. */
    suspend fun nightsBefore(today: LocalDate): List<DailySleep> =
        repository.sleepSummaries(ScreenRequests.comparedBefore(today))

    /**
     * The person's own months ([SummaryPages]), newest page first and no further than a page without
     * any worn day: nothing older is expected then. The newest page can be as short as a month, so
     * it ends the reading only when it holds every month that the card could name.
     */
    suspend fun months(today: LocalDate): MonthsRead {
        val shown = SummaryPages.months(today)
        val oldestNamed = OwnMonthsBuilder.oldestNamed(shown.endInclusive)
        val days = mutableListOf<DailySummaryV2>()
        for (page in SummaryPages.of(today)) {
            val read = repository.dailySummaryPage(page)
            if (read.none { it.hasWellnessData } && !page.start.isAfter(oldestNamed)) break
            days += read.filter { day ->
                TrendMath.parseDate(day.calendarDate)?.let { it in shown } == true
            }
        }
        return MonthsRead(shown.endInclusive, OwnMonthsBuilder.months(days))
    }

    /**
     * The compared fitness ages of half a year, from the cache alone: one request each, so only
     * prefetch and the detail ask Garmin for them.
     */
    suspend fun pastAges(today: LocalDate): PastAges {
        val dates = FitnessMath.comparedSampleDates(today)
        val read = dates.mapNotNull { day ->
            repository.cachedOnly { day to repository.fitnessAge(day) }
        }
        val ages = read.mapNotNull { (day, age) ->
            age?.fitnessAge?.takeIf { it > 0 }?.let { day to it }
        }
        return PastAges(ages.toMap(), complete = read.size == dates.size)
    }

    /**
     * The HRV of the same days as [days]: how often Garmin called it balanced, and whether there is
     * a status yet. Once the cache knows that of the last night, nothing can change any more and
     * Garmin is not asked again.
     */
    suspend fun hrv(today: LocalDate, refresh: Boolean): List<HrvSummary> {
        val range = ScreenRequests.dayContext(today)
        repository.cachedOnly { repository.hrvSummaries(range) }
            ?.takeIf { days -> days.any { it.calendarDate == "$today" && it.hasStatus } }
            ?.let { return it }
        if (refresh) repository.hrvSummaries(DateRange.day(today), refresh = true)
        return repository.hrvSummaries(range)
    }

    /**
     * The estimates of the last [Vo2Trend.COMPARED_DAYS] days, and only without one the rest of the
     * last [Vo2Trend.CURRENT_DAYS]; before them the years that are cached already ([withCached]).
     */
    suspend fun vo2(today: LocalDate, refresh: Boolean): Vo2Read {
        if (refresh) repository.maxMetrics(DateRange.day(today), refresh = true)
        val from = Vo2Blocks.startOf(DateRange.lastDays(today, Vo2Trend.COMPARED_DAYS).start)
        val recent = Vo2Read(repository.maxMetrics(DateRange(from, today)), from)
        if (recent.hasEstimate) return withCached(recent, today)
        val yearStart =
            Vo2Blocks.startOf(DateRange.lastDays(today, Vo2Trend.CURRENT_DAYS).start)
        val before = repository.maxMetrics(DateRange(yearStart, from.minusDays(1)))
        return withCached(Vo2Read(before + recent.days, yearStart), today)
    }

    /**
     * [read] with the blocks before it that are on the phone, newest first up to the first that is
     * not: back to the start of the usual history, or as far as "Show earlier" of the detail went.
     * Never asks Garmin.
     */
    private suspend fun withCached(read: Vo2Read, today: LocalDate): Vo2Read {
        val usual = Vo2Blocks.usualStart(today)
        val oldest = minOf(usual, vo2Depth.oldestRead() ?: usual)
        val found = mutableListOf<MaxMetDay>()
        var from = read.readFrom
        for (block in Vo2Blocks.between(oldest, read.readFrom)) {
            found += repository.cachedOnly { repository.maxMetrics(block) } ?: break
            from = block.start
        }
        return Vo2Read(found + read.days, from)
    }

    /**
     * Garmin's fitness age of [today] and the day it is from: today's own, else the latest of the
     * [FitnessMath.AGE_LOOK_BACK_DAYS] days before it, read newest first (a day already read costs
     * nothing) and stopping at the first value. Garmin answers one day per request.
     */
    suspend fun fitnessAge(today: LocalDate, refresh: Boolean): DatedAge {
        var actualAge: Int? = null
        for (back in 0L..FitnessMath.AGE_LOOK_BACK_DAYS) {
            val day = today.minusDays(back)
            val age = DayCalls.fitnessAge.load(repository, day, refresh && back == 0L)
            actualAge = actualAge ?: age?.chronologicalAge?.takeIf { it > 0 }
            if (FitnessMath.fitnessAgeTile(age) != null) return DatedAge(age, day, actualAge)
        }
        return DatedAge(null, today, actualAge)
    }

    /**
     * The latest weigh-in of any age, null without one in five years: from the 28-day block of
     * [today] and what Garmin names before it, else found by the backwards search of the Weight
     * detail, whose blocks settle and are read once.
     */
    suspend fun weighIn(today: LocalDate, refresh: Boolean): WeightEntry? {
        val near = DayCalls.weighIns.load(repository, today, refresh)
        LatestWeighIn.of(near, today)?.let { return it }
        return when (val found = weighIns.search(today, network = true)) {
            is Part.Failed -> throw found.error
            is Part.Loaded -> found.value
            null -> null
        }
    }
}

/** Garmin gives the person's HRV a status: it knows their usual. */
internal val HrvSummary.hasStatus: Boolean
    get() = status != null && !status.equals("NONE", ignoreCase = true)
