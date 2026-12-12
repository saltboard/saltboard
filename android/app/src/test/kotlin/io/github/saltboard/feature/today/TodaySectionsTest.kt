// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.today

import io.github.saltboard.data.model.DailySleep
import io.github.saltboard.data.model.DailySummary
import io.github.saltboard.data.model.HeartRateDay
import io.github.saltboard.data.model.HrvBaseline
import io.github.saltboard.data.model.HrvDay
import io.github.saltboard.data.model.HrvSummary
import io.github.saltboard.data.model.WeightEntry
import io.github.saltboard.data.model.WeightHistory
import io.github.saltboard.data.network.GarminException
import io.github.saltboard.data.repository.Part
import java.io.IOException
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Today's HRV tile, heart-rate card, weight card and the "unknown" day (synthetic values). */
class TodaySectionsTest {
    private val date = LocalDate.parse("2026-12-03")
    private val midnight = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    private fun snapshot(
        summary: Part<DailySummary?> = Part.Loaded(null),
        hrv: Part<HrvDay?> = Part.Loaded(null),
        heartRate: Part<HeartRateDay?> = Part.Loaded(null),
        weighIns: Part<WeightHistory> = Part.Loaded(WeightHistory(emptyList(), null)),
        weighInSearch: Part<WeightEntry?>? = null,
    ) = TodayParts(
        date = date,
        summary = summary,
        sleep = Part.Loaded<DailySleep?>(null),
        hrv = hrv,
        heartRate = heartRate,
        bodyBattery = Part.Loaded(null),
        activities = Part.Loaded(emptyList()),
        weighIns = weighIns,
        weighInSearch = weighInSearch,
    )

    private fun build(s: TodayParts) = TodayModelBuilder.build(s, null, ZoneOffset.UTC)

    private fun sample(hours: Double, bpm: Int) = JsonArray(
        listOf(JsonPrimitive(midnight + (hours * 3_600_000).toLong()), JsonPrimitive(bpm)),
    )

    @Test
    fun hrvTileShowsLastNightAndTheBalancedRange() {
        val hrv = HrvDay(
            hrvSummary = HrvSummary(
                lastNightAvg = 48,
                weeklyAvg = 51,
                status = "BALANCED",
                baseline = HrvBaseline(balancedLow = 45, balancedUpper = 60),
            ),
        )
        val tile = build(snapshot(hrv = Part.Loaded(hrv))).vitals.hrv!!
        assertEquals(HrvTile(48, 51, "BALANCED", 45, 60), tile)

        // "NONE" means the baseline is still being built: no status.
        val building = HrvDay(hrvSummary = HrvSummary(weeklyAvg = 50, status = "NONE"))
        assertNull(build(snapshot(hrv = Part.Loaded(building))).vitals.hrv!!.status)

        // Neither value: no tile.
        val empty = HrvDay(hrvSummary = HrvSummary(status = "LOW"))
        assertNull(build(snapshot(hrv = Part.Loaded(empty))).vitals.hrv)
    }

    @Test
    fun heartRateCardUsesTheDaysSamples() {
        val day = HeartRateDay(
            restingHeartRate = 51,
            heartRateValues = listOf(
                sample(9.0, 88),
                sample(1.0, 55),
                sample(5.5, 0), // off the wrist
                sample(30.0, 90), // the next day
            ),
        )
        val card = build(snapshot(heartRate = Part.Loaded(day))).heartRate.valueOrNull!!
        assertEquals(listOf(1.0, 9.0), card.hours)
        assertEquals(listOf(55.0, 88.0), card.bpm)
        // No min/max from Garmin: taken from the samples.
        assertEquals(55, card.min)
        assertEquals(88, card.max)
        assertEquals(51, card.resting)

        val one = HeartRateDay(heartRateValues = listOf(sample(2.0, 60)))
        assertEquals(Section.Hidden, build(snapshot(heartRate = Part.Loaded(one))).heartRate)

        val error = GarminException.Network(IOException("synthetic"))
        val failed = build(snapshot(heartRate = Part.Failed(error))).heartRate
        assertEquals(Section.Failed(error), failed)
    }

    /** A weigh-in of [day] at [hour]:00 local time (Garmin's `date` is local time as epoch ms). */
    private fun weighIn(
        day: LocalDate,
        kg: Double?,
        hour: Int = 7,
        bodyFat: Double? = null,
        bmi: Double? = null,
    ) = WeightEntry(
        calendarDate = "$day",
        date = day.atTime(hour, 0).toInstant(ZoneOffset.UTC).toEpochMilli(),
        weight = kg?.times(1_000),
        bodyFat = bodyFat,
        bmi = bmi,
    )

    private fun weightOf(entries: List<WeightEntry>, previous: WeightEntry? = null) =
        build(snapshot(weighIns = Part.Loaded(WeightHistory(entries, previous)))).weight

    @Test
    fun weightCardShowsTheLastWeighInAndDropsZeroes() {
        val weighIns = listOf(
            weighIn(date, 81.0, hour = 6, bodyFat = 20.0, bmi = 24.0),
            weighIn(date, 80.5, hour = 8, bodyFat = 0.0, bmi = 23.8),
            weighIn(date, null, hour = 9),
        )
        val card = weightOf(weighIns).valueOrNull!!
        assertEquals(80.5, card.kg, 1e-9)
        assertNull(card.bodyFatPercent)
        assertEquals(23.8, card.bmi!!, 1e-9)
        assertEquals(date, card.date)
        assertFalse(card.earlier)
        // Two or more weigh-ins that day: the card names the time of the one it shows.
        assertEquals(LocalTime.of(8, 0), card.time)
        assertNull(weightOf(listOf(weighIn(date, 81.0))).valueOrNull!!.time)

        val error = GarminException.Http(500, "/weight")
        assertEquals(
            Section.Failed(error),
            build(snapshot(weighIns = Part.Failed(error))).weight,
        )
    }

    /** Without a weigh-in that day, the latest earlier one the same request names (#107). */
    @Test
    fun weightCardFallsBackToTheLatestEarlierWeighIn() {
        val earlier = weighIn(date.minusDays(9), 79.6, bodyFat = 21.0)
        val card = weightOf(emptyList(), previous = earlier).valueOrNull!!
        assertEquals(79.6, card.kg, 1e-9)
        assertEquals(21.0, card.bodyFatPercent!!, 1e-9)
        assertEquals(date.minusDays(9), card.date)
        assertTrue(card.earlier)
        assertFalse(card.outOfDate)
        // Never the clock time of an earlier day's weigh-in.
        assertNull(card.time)
        // The day's own weigh-in wins over an earlier one.
        assertFalse(weightOf(listOf(weighIn(date, 80.0)), earlier).valueOrNull!!.earlier)
        // Nothing in the request, and no search answer: hidden.
        assertEquals(Section.Hidden, weightOf(emptyList()))
        // A placeholder previousDateWeight (no weight) is no weigh-in.
        assertEquals(Section.Hidden, weightOf(emptyList(), weighIn(date.minusDays(3), null)))
    }

    /** The out-of-date rule of the Weight detail (WeighInAge): more than 30 days before the day. */
    @Test
    fun anEarlierWeighInIsOutOfDateAfter30Days() {
        val thirty = weightOf(emptyList(), weighIn(date.minusDays(30), 80.0)).valueOrNull!!
        assertTrue(thirty.earlier)
        assertFalse(thirty.outOfDate)
        val thirtyOne = weightOf(emptyList(), weighIn(date.minusDays(31), 80.0)).valueOrNull!!
        assertTrue(thirtyOne.outOfDate)
    }

    /**
     * Without a weigh-in in the day's request, the backwards search's (#107): the weigh-in it
     * found, months old, dated and out of date; hidden until it answers and when it found none.
     */
    @Test
    fun weightCardShowsTheWeighInTheSearchFound() {
        val search = weighIn(date.minusDays(330), 82.4, bodyFat = 22.0)
        val found = build(snapshot(weighInSearch = Part.Loaded(search))).weight.valueOrNull!!
        assertEquals(82.4, found.kg, 1e-9)
        assertEquals(22.0, found.bodyFatPercent!!, 1e-9)
        assertEquals(date.minusDays(330), found.date)
        assertTrue(found.earlier)
        assertTrue(found.outOfDate)
        assertNull(found.time)
        // Not answered yet: no card (it appears in its slot); none in five years: hidden.
        assertEquals(Section.Hidden, build(snapshot()).weight)
        assertEquals(Section.Hidden, build(snapshot(weighInSearch = Part.Loaded(null))).weight)
        // The day's request wins over the search.
        val own = Part.Loaded(WeightHistory(listOf(weighIn(date, 80.0)), null))
        val shown = build(snapshot(weighIns = own, weighInSearch = Part.Loaded(search))).weight
        assertEquals(date, shown.valueOrNull!!.date)
    }

    /** A failed search with nothing found offers Retry; never "no weigh-in". */
    @Test
    fun aFailedSearchShowsRetry() {
        val error = GarminException.RateLimited(60)
        assertEquals(
            Section.Failed(error),
            build(snapshot(weighInSearch = Part.Failed(error))).weight,
        )
        // An earlier weigh-in the day's request names needs no search.
        val previous = Part.Loaded(WeightHistory(emptyList(), weighIn(date.minusDays(9), 80.0)))
        val shown = build(snapshot(weighIns = previous, weighInSearch = Part.Failed(error)))
        assertTrue(shown.weight is Section.Shown)
    }

    /** "Latest" means as of the shown day: a later weigh-in never shows on an earlier day. */
    @Test
    fun aPastDayNeverShowsALaterWeighIn() {
        val later = weighIn(date.plusDays(2), 78.0)
        assertEquals(Section.Hidden, weightOf(listOf(later)))
    }

    @Test
    fun unknownDayKeepsTheLayoutWithEveryValueMissing() {
        val error = GarminException.Network(IOException("synthetic"))
        val model = TodayModelBuilder.unknown(date, error)
        assertEquals(date, model.date)
        assertNull(model.hero.steps)
        assertTrue(model.hero.intensityIsWeekly)
        assertTrue(model.vitals.failed)
        assertEquals(Section.Hidden, model.sleep)
        assertEquals(Section.Hidden, model.weight)
        assertTrue(model.insights.isEmpty())
        assertEquals(error, model.summaryError)
    }
}
