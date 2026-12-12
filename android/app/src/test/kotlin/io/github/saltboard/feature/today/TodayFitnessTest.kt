// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import io.github.saltboard.core.metric.FitnessCardModel
import io.github.saltboard.core.metric.FitnessMath
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.model.FitnessAge
import io.github.saltboard.data.model.MaxMetDay
import io.github.saltboard.data.model.MaxMetValue
import io.github.saltboard.data.network.GarminException
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.testing.FakeGarminRepository
import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Today's Fitness card every day (#107, docs/ux-fitness-metrics.md §2.1): the latest VO2max
 * estimate on or before the day and its fitness age (an earlier day's, dated, when Garmin has none
 * for the day), from the cache first, and a failure never blanks a card already shown. Synthetic
 * values, fake repository.
 */
class TodayFitnessTest {
    private val day = LocalDate.parse("2026-12-03")

    /**
     * The fake with VO2max estimates on [vo2Dates] and a fitness age on every day, or only on
     * [ageDates] when set.
     */
    private class Repo(val fake: FakeGarminRepository = FakeGarminRepository()) :
        GarminRepository by fake {
        var vo2Dates: List<LocalDate> = emptyList()
        var vo2Error: GarminException? = null
        var ageError: GarminException? = null
        var ageDates: Set<LocalDate>? = null

        override suspend fun maxMetrics(range: DateRange, refresh: Boolean): List<MaxMetDay> {
            vo2Error?.let { throw it }
            fake.maxMetrics(range, refresh)
            return vo2Dates.filter { it in range.start..range.endInclusive }.map {
                MaxMetDay(MaxMetValue(calendarDate = "$it", vo2MaxPreciseValue = 42.3))
            }
        }

        override suspend fun fitnessAge(date: LocalDate, refresh: Boolean): FitnessAge? {
            ageError?.let { throw it }
            fake.fitnessAge(date, refresh)
            if (ageDates?.contains(date) == false) return null
            return FitnessAge(fitnessAge = 35.4, chronologicalAge = 40)
        }
    }

    private val Section<FitnessCardModel>?.card: FitnessCardModel
        get() = (this as Section.Shown).value

    @Test
    fun anOrdinaryDayShowsTheLatestEstimateAndTheDaysFitnessAge() = runTest {
        val repo = Repo().apply { vo2Dates = listOf(day.minusDays(10)) }
        val loaded = TodayFitness(repo).load(day, refresh = false)
        assertNull(loaded.failure)
        val card = TodayFitness.resolve(loaded, shown = null).card
        assertEquals(day.minusDays(10), card.vo2!!.estimate.date)
        assertFalse(card.vo2!!.stale)
        assertEquals(35, card.fitnessAge!!.age)
        // Only the shown day's fitness age: no extra request for the day before.
        val ages = repo.fake.network.filter { it.startsWith("fitnessage/") }
        assertEquals(listOf("fitnessage/$day"), ages)
        // The recent days hold an estimate: the year before them is not read.
        assertEquals(1, repo.fake.network.count { it.startsWith("maxmet/") })
    }

    @Test
    fun withoutARecentEstimateTheYearBeforeIsSearchedAndTheTileIsStale() = runTest {
        val old = day.minusDays(FitnessMath.CHANGE_DAYS + 40L)
        val repo = Repo().apply { vo2Dates = listOf(old) }
        val card = TodayFitness.resolve(TodayFitness(repo).load(day, false), null).card
        assertEquals(old, card.vo2!!.estimate.date)
        assertTrue(card.vo2!!.stale)
        assertEquals(2, repo.fake.network.count { it.startsWith("maxmet/") })
    }

    @Test
    fun noEstimateAndNoAgeHidesTheCard() = runTest {
        val repo = object : GarminRepository by FakeGarminRepository() {}
        val loaded = TodayFitness(repo).load(day, refresh = false)
        assertNull(loaded.card)
        assertEquals(Section.Hidden, TodayFitness.resolve(loaded, shown = null))
    }

    @Test
    fun theCachedCardShowsWithoutARequest() = runTest {
        val repo = Repo().apply { vo2Dates = listOf(day.minusDays(3)) }
        assertNull(TodayFitness(repo).cached(day))
        assertTrue(repo.fake.network.isEmpty())

        TodayFitness(repo).load(day, refresh = false)
        val asked = repo.fake.network.size
        val cached = TodayFitness(repo).cached(day).card
        assertEquals(day.minusDays(3), cached.vo2!!.estimate.date)
        assertEquals(asked, repo.fake.network.size)
    }

    @Test
    fun aFailureKeepsTheCardShownAndOtherwiseOffersRetry() = runTest {
        val repo = Repo().apply { vo2Dates = listOf(day.minusDays(3)) }
        val shown = TodayFitness.resolve(TodayFitness(repo).load(day, false), null)

        val rateLimited = GarminException.RateLimited(60)
        repo.ageError = rateLimited
        val failed = TodayFitness(repo).load(day, refresh = true)
        assertEquals(rateLimited, failed.failure?.error)
        // A 429 never blanks the card on screen.
        assertEquals(shown, TodayFitness.resolve(failed, shown))
        // Nothing on screen: the card fails with Retry instead of dropping a tile silently.
        assertEquals(Section.Failed(rateLimited), TodayFitness.resolve(failed, null))
        assertEquals(Section.Failed(rateLimited), TodayFitness.resolve(failed, Section.Loading))

        repo.ageError = null
        repo.vo2Error = GarminException.Http(500, "/maxmet")
        assertTrue(TodayFitness.resolve(TodayFitness(repo).load(day, true), null) is Section.Failed)
    }

    private fun Repo.ageRequests() = fake.network.filter { it.startsWith("fitnessage/") }

    @Test
    fun withoutTheDaysFitnessAgeTheLatestEarlierOneShowsWithItsDay() = runTest {
        val repo = Repo().apply { ageDates = setOf(day.minusDays(2), day.minusDays(5)) }
        val card = TodayFitness.resolve(TodayFitness(repo).load(day, false), null).card
        assertEquals(35, card.fitnessAge!!.age)
        assertEquals(day.minusDays(2), card.fitnessAge!!.from)
        // Newest first, stopping at the first value: nothing older is asked for.
        assertEquals((0L..2L).map { "fitnessage/${day.minusDays(it)}" }, repo.ageRequests())
    }

    @Test
    fun theDaysOwnFitnessAgeHasNoDate() = runTest {
        val card = TodayFitness.resolve(TodayFitness(Repo()).load(day, false), null).card
        assertNull(card.fitnessAge!!.from)
    }

    @Test
    fun theLookBackReadsCachedDaysAndIsBounded() = runTest {
        val repo = Repo().apply { ageDates = emptySet() }
        // The day before is cached already (seen on Today before): it costs no request.
        repo.fitnessAge(day.minusDays(1), refresh = false)
        repo.fake.network.clear()
        val loaded = TodayFitness(repo).load(day, refresh = false)
        // No fitness age in the look-back: the tile is left out, nothing older is asked for.
        assertNull(loaded.card)
        val asked = listOf(day) + (2..FitnessMath.AGE_LOOK_BACK_DAYS).map {
            day.minusDays(it.toLong())
        }
        assertEquals(asked.map { "fitnessage/$it" }, repo.ageRequests())
        // A second load asks nothing: every day of the look-back is cached.
        repo.fake.network.clear()
        TodayFitness(repo).load(day, refresh = false)
        assertTrue(repo.ageRequests().isEmpty())
    }
}
