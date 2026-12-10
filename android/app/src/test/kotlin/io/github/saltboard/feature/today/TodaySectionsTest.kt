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
import io.github.saltboard.data.network.GarminException
import io.github.saltboard.data.repository.DaySnapshot
import io.github.saltboard.data.repository.Part
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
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
        weighIns: Part<List<WeightEntry>> = Part.Loaded(emptyList()),
    ) = DaySnapshot(
        date = date,
        summary = summary,
        sleep = Part.Loaded<DailySleep?>(null),
        hrv = hrv,
        heartRate = heartRate,
        bodyBattery = Part.Loaded(null),
        activities = Part.Loaded(emptyList()),
        weighIns = weighIns,
    )

    private fun build(s: DaySnapshot) = TodayModelBuilder.build(s, null, ZoneOffset.UTC)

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

    @Test
    fun weightCardShowsTheLastWeighInAndDropsZeroes() {
        val weighIns = listOf(
            WeightEntry(date = 1L, weight = 81_000.0, bodyFat = 20.0, bmi = 24.0),
            WeightEntry(date = 2L, weight = 80_500.0, bodyFat = 0.0, bmi = 23.8),
            WeightEntry(date = 3L, weight = null),
        )
        val card = build(snapshot(weighIns = Part.Loaded(weighIns))).weight.valueOrNull!!
        assertEquals(80.5, card.kg, 1e-9)
        assertNull(card.bodyFatPercent)
        assertEquals(23.8, card.bmi!!, 1e-9)
        // Two or more weigh-ins that day: the card names the time of the one it shows.
        assertEquals(java.time.LocalTime.ofSecondOfDay(0), card.time)
        val one = listOf(WeightEntry(date = 1L, weight = 81_000.0))
        assertNull(build(snapshot(weighIns = Part.Loaded(one))).weight.valueOrNull!!.time)

        val error = GarminException.Http(500, "/weight")
        assertEquals(
            Section.Failed(error),
            build(snapshot(weighIns = Part.Failed(error))).weight,
        )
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
