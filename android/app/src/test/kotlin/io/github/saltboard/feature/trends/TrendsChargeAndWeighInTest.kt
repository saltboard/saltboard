// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.trends

import io.github.saltboard.core.stats.Direction
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.model.BodyBatteryEventV2
import io.github.saltboard.data.model.BodyBatteryV2
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.model.WeightEntry
import io.github.saltboard.data.model.WeightHistory
import io.github.saltboard.data.network.GarminException
import io.github.saltboard.data.repository.Part
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The Week/Month Body Battery overnight charge (#48) and the Weight card of a period without
 * weigh-ins (#143), from [TrendsAggregator]. Synthetic values.
 */
class TrendsChargeAndWeighInTest {
    private fun d(s: String) = LocalDate.parse(s)
    private val eps = 1e-9

    private fun day(date: String, bbHigh: Int, bbLow: Int, charge: Int? = null) = DailySummaryV2(
        calendarDate = date,
        bodyBattery = BodyBatteryV2(
            maxValue = bbHigh,
            minValue = bbLow,
            activityEvents = charge?.let { listOf(BodyBatteryEventV2("SLEEP", it)) },
        ),
    )

    private fun snapshot(
        range: DateRange,
        days: List<DailySummaryV2> = emptyList(),
        weights: List<WeightEntry> = emptyList(),
        before: WeightEntry? = null,
    ) = PeriodParts(
        range = range,
        days = Part.Loaded(days),
        sleep = Part.Loaded(emptyList()),
        hrv = Part.Loaded(emptyList()),
        activities = Part.Loaded(emptyList()),
        maxMetrics = Part.Loaded(emptyList()),
        weight = Part.Loaded(WeightHistory(weights, before)),
    )

    private val unavailable = Part.Failed(GarminException.Network(java.io.IOException("none")))

    private fun summarize(
        period: TrendsPeriod,
        current: PeriodParts,
        previous: PeriodParts,
        baselineDays: List<DailySummaryV2>?,
        today: LocalDate,
    ) = TrendsAggregator.summarize(
        period,
        TrendsParts(
            current = current,
            previous = previous,
            baseline = Part.Loaded(baselineDays.orEmpty()),
            fitnessAge = Part.Loaded(null),
        ),
        today,
    )

    private val week = DateRange.isoWeek(d("2026-11-23")) // Mon 23 .. Sun 29 Nov
    private val prevWeek = DateRange.isoWeek(d("2026-11-16"))
    private val afterWeek = d("2026-12-03")

    /**
     * #48: the average overnight charge of the nights with one (a night without one is missing,
     * not 0) and its change against the previous period, ± 10.
     */
    @Test
    fun bodyBatteryOvernightChargeAveragesItsNightsAndComparesWithThePreviousPeriod() {
        val days = week.days().mapIndexed { i, date ->
            day("$date", bbHigh = 80, bbLow = 20, charge = if (i < 4) 50 + 2 * i else null)
        }
        val previous = prevWeek.days().map { day("$it", bbHigh = 80, bbLow = 20, charge = 40) }
        val bb = summarize(
            TrendsPeriod.Week,
            snapshot(week, days),
            snapshot(prevWeek, previous),
            null,
            afterWeek,
        ).bodyBattery
        assertEquals(53.0, bb.meanCharge!!, eps)
        assertEquals(listOf(50.0, 52.0, 54.0, 56.0, null, null, null), bb.chargePerDay)
        assertEquals(Direction.Up, bb.chargeChange!!.direction)
        assertEquals(13.0, bb.chargeChange!!.delta, eps)
        assertFalse(bb.chargeChangePending)
        // Within ± 10: about the same.
        val close = prevWeek.days().map { day("$it", bbHigh = 80, bbLow = 20, charge = 47) }
        val same = summarize(
            TrendsPeriod.Week,
            snapshot(week, days),
            snapshot(prevWeek, close),
            null,
            afterWeek,
        ).bodyBattery.chargeChange!!
        assertEquals(Direction.Same, same.direction)
        // A watch without sleep events: no charge line at all.
        val none = summarize(
            TrendsPeriod.Week,
            snapshot(week, week.days().map { day("$it", bbHigh = 80, bbLow = 20) }),
            snapshot(prevWeek, previous),
            null,
            afterWeek,
        ).bodyBattery
        assertNull(none.meanCharge)
        assertNull(none.chargeChange)
    }

    @Test
    fun bodyBatteryChargeChangeWaitsForThePreviousPeriod() {
        val days = week.days().map { day("$it", bbHigh = 80, bbLow = 20, charge = 50) }
        val parts = TrendsParts(
            current = snapshot(week, days),
            previous = PeriodParts(prevWeek),
            baseline = Part.Loaded(emptyList()),
            fitnessAge = Part.Loaded(null),
        )
        val bb = TrendsAggregator.summarize(TrendsPeriod.Week, parts, afterWeek).bodyBattery
        assertTrue(bb.chargeChangePending)
        assertNull(bb.chargeChange)
    }

    /**
     * #143: a period without weigh-ins shows the latest one before it, from the period's weight
     * request or the backwards search; a period with weigh-ins never does.
     */
    @Test
    fun aPeriodWithoutWeighInsShowsTheLatestEarlierOne() {
        fun weighIn(day: String, kg: Double, fat: Double? = null) =
            WeightEntry(calendarDate = day, date = 1L, weight = kg * 1000, bodyFat = fat)
        fun parts(
            current: PeriodParts,
            search: Part<WeightEntry?>? = null,
        ) = TrendsParts(
            current = current,
            previous = snapshot(prevWeek),
            baseline = Part.Loaded(emptyList()),
            fitnessAge = Part.Loaded(null),
            weighInSearch = search,
        )
        // Garmin's previousDateWeight names one 20 days before.
        val recent = TrendsAggregator.summarize(
            TrendsPeriod.Week,
            parts(snapshot(week, before = weighIn("2026-11-03", 81.2, fat = 21.0))),
            afterWeek,
        )
        assertNull(recent.weight)
        val shown = recent.earlierWeighIn!!
        assertEquals(d("2026-11-03"), shown.date)
        assertEquals(81.2, shown.kg, eps)
        assertEquals(21.0, shown.bodyFat!!, eps)
        assertFalse(shown.outOfDate)
        // Months old: from the search, out of date.
        val search = Part.Loaded<WeightEntry?>(weighIn("2026-03-14", 83.0, fat = 0.0))
        val old = TrendsAggregator.summarize(
            TrendsPeriod.Week,
            parts(snapshot(week), search),
            afterWeek,
        ).earlierWeighIn!!
        assertEquals(d("2026-03-14"), old.date)
        assertTrue(old.outOfDate)
        assertNull(old.bodyFat)
        // Nothing yet, nothing found, or a failed search: no card.
        val waiting = parts(snapshot(week))
        assertNull(TrendsAggregator.summarize(TrendsPeriod.Week, waiting, afterWeek).earlierWeighIn)
        assertTrue(waiting.needsWeighInSearch)
        val none = parts(snapshot(week), Part.Loaded(null))
        assertNull(TrendsAggregator.summarize(TrendsPeriod.Week, none, afterWeek).earlierWeighIn)
        assertFalse(none.needsWeighInSearch)
        val failed = parts(snapshot(week), unavailable)
        assertNull(TrendsAggregator.summarize(TrendsPeriod.Week, failed, afterWeek).earlierWeighIn)
        assertTrue(failed.needsWeighInSearch)
        // A period with weigh-ins: its own card, no search.
        val own = parts(snapshot(week, weights = listOf(weighIn("2026-11-25", 80.0))), search)
        val ownSummary = TrendsAggregator.summarize(TrendsPeriod.Week, own, afterWeek)
        assertEquals(80.0, ownSummary.weight!!.latestKg, eps)
        assertNull(ownSummary.earlierWeighIn)
        assertFalse(own.needsWeighInSearch)
        assertFalse(parts(snapshot(week, before = weighIn("2026-11-03", 81.2))).needsWeighInSearch)
    }
}
