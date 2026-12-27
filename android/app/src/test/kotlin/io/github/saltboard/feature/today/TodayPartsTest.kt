// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.DailySummary
import io.github.saltboard.data.model.HrvDay
import io.github.saltboard.data.model.HrvSummary
import io.github.saltboard.data.repository.Fetched
import io.github.saltboard.data.repository.Part
import io.github.saltboard.data.repository.PartArrival
import java.io.IOException
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** How the parts of a day merge as they arrive (architecture.md section 3, synthetic values). */
class TodayPartsTest {
    private val date = LocalDate.parse("2026-12-03")
    private val error = GarminException.Http(500, "/synthetic")

    private fun summary(steps: Int) = Part.Loaded<DailySummary?>(DailySummary(totalSteps = steps))

    @Test
    fun anArrivalReplacesTheValueAndItsFetchTime() {
        val first = TodayRequests.summary.merge(TodayParts(date), Fetched(summary(100), 1_000L))
        assertEquals(summary(100), first.summary)
        assertEquals(1_000L, first.updatedAtMillis)
        val second = TodayRequests.summary.merge(first, Fetched(summary(900), 5_000L))
        assertEquals(summary(900), second.summary)
        assertEquals(5_000L, second.updatedAtMillis)
        // Final data (a settled day) has no fetch time.
        val final = TodayRequests.summary.merge(second, Fetched(summary(900), null))
        assertNull(final.updatedAtMillis)
    }

    @Test
    fun aFailureKeepsTheCachedValueAndItsAge() {
        val cached = TodayRequests.summary.merge(TodayParts(date), Fetched(summary(100), 1_000L))
        val failed = TodayRequests.summary.merge(cached, Fetched(Part.Failed(error), null))
        assertEquals(summary(100), failed.summary)
        // The old fetch time stays: the day is still stale, the next refresh asks again.
        assertEquals(1_000L, failed.updatedAtMillis)
        assertTrue(failed.errors.isEmpty())
    }

    @Test
    fun aFailureWithoutACachedValueIsTheCardsError() {
        val failed = TodayRequests.hrv.merge(TodayParts(date), Fetched(Part.Failed(error), null))
        assertEquals(Part.Failed(error), failed.hrv)
        assertEquals(listOf(error), failed.errors)
        // A later success replaces the failure.
        val hrv = Part.Loaded<HrvDay?>(HrvDay(hrvSummary = HrvSummary(lastNightAvg = 40)))
        assertEquals(hrv, TodayRequests.hrv.merge(failed, Fetched(hrv, null)).hrv)
    }

    @Test
    fun theContextFailsSilently() {
        val days =
            TodayRequests.context.merge(TodayParts(date), Fetched(Part.Failed(error), null))
        val failed = TodayRequests.nights.merge(days, Fetched(Part.Failed(error), null))
        assertTrue(failed.settled(DayPart.Context, DayPart.Nights))
        assertTrue(failed.errors.isEmpty())
    }

    /** A hidden card's part holds nothing up, and what is still on hand of it says nothing. */
    @Test
    fun aPartNobodyWantsNeitherWaitsNorFailsNorAges() {
        val wanted = setOf(DayPart.Summary, DayPart.Activities, DayPart.Context)
        val old = TodayRequests.heartRate
            .merge(TodayParts(date), Fetched(Part.Loaded(null), 1_000L))
            .let { TodayRequests.hrv.merge(it, Fetched(Part.Failed(error), null)) }
            .let { TodayRequests.summary.merge(it, Fetched(summary(100), 5_000L)) }
        assertEquals(1_000L, old.updatedAtMillis)
        assertEquals(listOf(error), old.errors)
        val hidden = old.copy(wanted = wanted)
        assertEquals(5_000L, hidden.updatedAtMillis)
        assertTrue(hidden.errors.isEmpty())
        assertTrue(hidden.settled(DayPart.Sleep, DayPart.Summary))
        assertFalse(hidden.allSettled)
        val rest = listOf(DayPart.Activities, DayPart.Context)
            .fold(hidden) { parts, key -> parts.copyFailed(key, error) }
        assertTrue(rest.allSettled)
        // Shown again, the card has what was on hand.
        assertEquals(Part.Loaded(null), rest.copy(wanted = DayPart.entries.toSet()).heartRate)
    }

    @Test
    fun settledAndArrived() {
        val empty = TodayParts(date)
        assertFalse(empty.anyArrived)
        assertFalse(empty.allSettled)
        val one = TodayRequests.summary.merge(empty, Fetched(summary(1), null))
        assertTrue(one.anyArrived)
        assertTrue(one.settled(DayPart.Summary))
        assertFalse(one.settled(DayPart.Summary, DayPart.Sleep))
        val offline = GarminException.Network(IOException("synthetic"))
        val all = TodayRequests.all.fold(one) { parts, request ->
            if (parts.part(request.key) != null) {
                parts
            } else {
                parts.copyFailed(request.key, offline)
            }
        }
        assertTrue(all.allSettled)
    }

    @Test
    fun aCachePeekOnlyFillsTheGaps() {
        val inMemory = TodayRequests.summary.merge(TodayParts(date), Fetched(summary(900), 5_000L))
        val cached = listOf(
            TodayRequests.summary.arrival(Fetched(summary(100), 1_000L)),
            TodayRequests.hrv.arrival(Fetched(Part.Loaded(null), 2_000L)),
        )
        val filled = inMemory.filledFrom(cached)
        // The newer summary and its fetch time stay; the missing HRV comes from the cache.
        assertEquals(summary(900), filled.summary)
        assertEquals(Part.Loaded(null), filled.hrv)
        assertEquals(mapOf(DayPart.Summary to 5_000L, DayPart.Hrv to 2_000L), filled.fetchedAt)
        // A failed part is never replaced by a peek either.
        val failed = TodayRequests.hrv.merge(TodayParts(date), Fetched(Part.Failed(error), null))
        assertEquals(Part.Failed(error), failed.filledFrom(cached).hrv)
    }

    @Test
    fun everyPartHasOneRequestAndItsOwnPlace() {
        assertEquals(DayPart.entries, TodayRequests.all.map { it.key })
        for (request in TodayRequests.all) {
            val parts = request.merge(TodayParts(date), Fetched(Part.Failed(error), null))
            val arrived = DayPart.entries.filter { parts.part(it) != null }
            assertEquals(listOf(request.key), arrived)
        }
    }

    private fun TodayParts.filledFrom(cached: List<PartArrival<TodayParts>>) =
        cached.fold(this) { parts, arrival -> arrival.intoGap(parts) }

    /** [this] with [key] failed with [error] (only for parts not yet arrived). */
    private fun TodayParts.copyFailed(key: DayPart, error: GarminException): TodayParts {
        val failed = Part.Failed(error)
        return when (key) {
            DayPart.Summary -> copy(summary = failed)
            DayPart.Sleep -> copy(sleep = failed)
            DayPart.Hrv -> copy(hrv = failed)
            DayPart.HeartRate -> copy(heartRate = failed)
            DayPart.BodyBattery -> copy(bodyBattery = failed)
            DayPart.Activities -> copy(activities = failed)
            DayPart.Vo2Max -> copy(vo2Max = failed)
            DayPart.Context -> copy(context = failed)
            DayPart.Nights -> copy(nights = failed)
        }
    }
}
