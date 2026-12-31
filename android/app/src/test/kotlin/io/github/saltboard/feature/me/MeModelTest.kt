// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.me

import io.github.saltboard.core.metric.Vo2Blocks
import io.github.saltboard.core.metric.Vo2Sport
import io.github.saltboard.core.ui.Section
import io.github.saltboard.core.ui.components.WeightModel
import io.github.saltboard.data.activities.ActivityIndex
import io.github.saltboard.data.activities.IndexedActivity
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.FitnessAge
import io.github.saltboard.data.model.HrvSummary
import io.github.saltboard.data.model.MaxMetDay
import io.github.saltboard.data.repository.Part
import io.github.saltboard.feature.me.MeFixtures.day
import io.github.saltboard.feature.me.MeFixtures.daysUpTo
import io.github.saltboard.feature.me.MeFixtures.hrv
import io.github.saltboard.feature.me.MeFixtures.night
import io.github.saltboard.feature.me.MeFixtures.ride
import io.github.saltboard.feature.me.MeFixtures.run
import io.github.saltboard.feature.me.MeFixtures.weighIn
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What Me shows for accounts of every age ([MeModelBuilder]); synthetic values. */
class MeModelTest {
    private val today = LocalDate.parse("2026-12-21")
    private val yesterday = today.minusDays(1)

    /** An account with [days] full days before today, every request answered. */
    private fun parts(days: Int = 28, vo2: Vo2Read = read(run(yesterday, 48.4))) = MeParts(
        today = today,
        days = Part.Loaded(daysUpTo(today, days + 1).map { day(it) }),
        nights = Part.Loaded(daysUpTo(today, days + 1).map { night(it) }),
        hrv = Part.Loaded(daysUpTo(today, days + 1).map { hrv(it) }),
        vo2 = Part.Loaded(vo2),
        fitnessAge = Part.Loaded(DatedAge(MeFixtures.AGE, today)),
        weighIn = Part.Loaded(weighIn(yesterday, 78.3, bodyFat = 18.2)),
    )

    private fun read(vararg days: MaxMetDay, from: LocalDate = today.minusDays(200)) =
        Vo2Read(days.toList(), from)

    private fun build(parts: MeParts, showWeight: Boolean = true) =
        MeModelBuilder.build(parts, showWeight)

    private fun vo2(read: Vo2Read): Vo2Hero = checkNotNull(MeModelBuilder.vo2(read, today))

    // ------------------------------------------------------------------ VO2max

    @Test
    fun runningIsNeverMixedWithCycling() {
        val hero = vo2(
            read(
                *daysUpTo(today, 180).map { ride(it, 55.0) }.toTypedArray(),
                *daysUpTo(today.minusDays(5), 175).map { run(it, 46.0) }.toTypedArray(),
            ),
        )
        assertEquals(Vo2Sport.Running, hero.latest.sport)
        assertEquals(today.minusDays(5), hero.latest.date)
        assertTrue(hero.history!!.estimates.all { it.precise == 46.0 })
        assertEquals(46.0, hero.recent!!.recent, 0.0)
        assertEquals(46.0, hero.recent.before, 0.0)
    }

    @Test
    fun aCyclistSeesCycling() {
        val hero = vo2(read(run(today.minusDays(500), 44.0), ride(yesterday, 52.6)))
        assertEquals(Vo2Sport.Cycling, hero.latest.sport)
        assertEquals(53, hero.latest.rounded)
    }

    /** The last 90 days against the 90 before, by the typical value of each. */
    @Test
    fun theChangeComparesTwoTimesNinetyDays() {
        val before = daysUpTo(today.minusDays(90), 90).map { run(it, 46.2) }
        val recent = daysUpTo(today, 90).map { run(it, 47.4) }
        val change = vo2(read(*(before + recent).toTypedArray())).recent!!
        assertEquals(1.2, change.change.delta, 1e-9)
        // Two estimates say too little about 90 days.
        val few = before.takeLast(2) + recent
        assertNull(vo2(read(*few.toTypedArray())).recent)
    }

    @Test
    fun anOldEstimateIsStaleAndHasNoChange() {
        val at60 = daysUpTo(today.minusDays(60), 120).map { run(it, 47.0) }
        assertFalse(vo2(read(*at60.toTypedArray())).stale)
        val at61 = daysUpTo(today.minusDays(61), 119).map { run(it, 47.0) }
        val hero = vo2(read(*at61.toTypedArray()))
        assertTrue(hero.stale)
        assertNull(hero.recent)
    }

    @Test
    fun anEstimateOfMoreThanAYearAgoIsNoHeroAnyMore() =
        assertNull(MeModelBuilder.vo2(read(run(today.minusDays(400), 47.0)), today))

    @Test
    fun aFewWeeksOfEstimatesAreANumberWithoutAChart() {
        val days = daysUpTo(today, 90).map { run(it, 47.0) }
        assertNull(vo2(read(*days.toTypedArray())).history)
        val more = daysUpTo(today, 91).map { run(it, 47.0) }
        assertNotNull(vo2(read(*more.toTypedArray())).history)
    }

    /**
     * A year read from its middle has no typical value; the chart still starts at its first dot.
     */
    @Test
    fun theFirstYearHasDotsAndNoTypicalValueYet() {
        val first = LocalDate.parse("2026-01-20")
        val days = daysUpTo(today, 336).map { run(it, 45.0) }
        assertEquals("$first", days.first().generic!!.calendarDate)
        val history = vo2(
            read(*days.toTypedArray(), from = LocalDate.parse("2025-12-20")),
        ).history!!
        assertEquals(first, history.window.start)
        assertEquals(listOf(2026), history.years.map { it.year })
        assertNull(history.change)
        val fromMarch = days.filter { it.generic!!.calendarDate!! >= "2026-03-01" }
        val late = read(*fromMarch.toTypedArray(), from = LocalDate.parse("2026-03-01"))
        assertTrue(vo2(late).history!!.years.isEmpty())
    }

    @Test
    fun theFirstYearIsComparedWithTheLast() {
        val from = LocalDate.parse("2020-12-20")
        val days = (2022..2026).flatMap { year ->
            daysUpTo(LocalDate.of(year, 12, 1), 200).map { run(it, 44.3 + (year - 2022) * 0.9) }
        }
        val history = vo2(read(*days.toTypedArray(), from = from)).history!!
        assertEquals((2022..2026).toList(), history.years.map { it.year })
        val change = history.change!!
        assertEquals(listOf(2022, 2026), listOf(change.first.year, change.last.year))
        assertEquals(3.6, change.change.delta, 1e-9)
        // A year without an estimate was read before the first one: there is nothing earlier.
        assertFalse(history.hasEarlier)
    }

    @Test
    fun showEarlierIsThereUntilTheFirstEstimateOrTheEndOfTheSearch() {
        val days = daysUpTo(today, 300).map { run(it, 45.0) }.toTypedArray()
        val start = today.minusDays(299)
        fun hasEarlier(from: LocalDate) = vo2(read(*days, from = from)).history!!.hasEarlier
        assertTrue(hasEarlier(start))
        assertTrue(hasEarlier(start.minusDays(Vo2Blocks.EMPTY_YEAR_DAYS - 1)))
        assertFalse(hasEarlier(start.minusDays(Vo2Blocks.EMPTY_YEAR_DAYS)))
        val old = daysUpTo(today, 6_000).map { run(it, 45.0) }.toTypedArray()
        assertFalse(vo2(read(*old, from = Vo2Blocks.OLDEST)).history!!.hasEarlier)
    }

    // ------------------------------------------------------------------ first weeks

    @Test
    fun withoutAnEstimateTheStepsOfTheFullDaysLead() {
        val days = listOf(day(today, steps = 90)) +
            daysUpTo(yesterday, 20).map {
                day(
                    it,
                    steps = if (it >=
                        today.minusDays(14)
                    ) {
                        6_000
                    } else {
                        1
                    },
                )
            }
        val model = build(parts(vo2 = read()).copy(days = Part.Loaded(days)))
        val hero = model.hero.valueOrNull as StepsHero
        assertEquals("today is not over", 6_000.0, hero.steps.mean, 0.0)
        assertEquals(14, hero.steps.count)
        // Without VO2max the sleep takes a place among the tiles.
        assertTrue(model.sleep is Section.Shown)
        assertTrue(build(parts()).sleep is Section.Hidden)
    }

    @Test
    fun theLearningCardCountsWhatIsThere() {
        val young = parts(days = 9, vo2 = read()).copy(
            hrv = Part.Loaded(daysUpTo(today, 9).map { hrv(it, status = "NONE") }),
            fitnessAge = Part.Loaded(DatedAge(null, today)),
        )
        val expected = Learning(
            usual = Progress(9, 14),
            hrvStatus = Progress(9, 21),
            vo2Max = true,
            fitnessAge = true,
        )
        assertEquals(expected, build(young).learning)
        // What has not answered or has failed is not known to be missing.
        val error = GarminException.Http(500, "/maxmet")
        val unknown = build(young.copy(hrv = null, vo2 = Part.Failed(error), fitnessAge = null))
        assertEquals(
            Learning(Progress(9, 14), null, vo2Max = false, fitnessAge = false),
            unknown.learning,
        )
    }

    @Test
    fun theLearningCardGoesWithTheUsualAndTheHrvStatus() {
        val noStatus = Part.Loaded(daysUpTo(today, 20).map { hrv(it, status = "NONE") })
        val threeWeeks = build(parts(days = 20).copy(hrv = noStatus)).learning!!
        assertNull(threeWeeks.usual)
        assertEquals(Progress(20, 21), threeWeeks.hrvStatus)
        // A watch without VO2max keeps no card for it alone.
        assertNull(build(parts(vo2 = read())).learning)
        // More nights than Garmin usually needs never read as "28 of 21".
        val many = Part.Loaded(daysUpTo(today, 28).map { hrv(it, status = "NONE") })
        assertEquals(Progress(21, 21), build(parts().copy(hrv = many)).learning!!.hrvStatus)
    }

    /** Three nights without one HRV value: this watch never measures it. */
    @Test
    fun aWatchWithoutHrvGetsNoRowForIt() {
        val none = Part.Loaded(emptyList<HrvSummary>())
        assertNull(build(parts().copy(hrv = none)).learning)
        assertNull(build(parts(days = 2).copy(hrv = none)).learning!!.hrvStatus)
        assertEquals(
            Progress(0, 21),
            build(parts(days = 1).copy(hrv = none)).learning!!.hrvStatus,
        )
        // Without the nights nothing says whether it can: no row that comes and goes.
        val error = GarminException.Http(500, "/sleep")
        listOf(null, Part.Failed(error)).forEach { nights ->
            val unknown = parts(days = 1).copy(hrv = none, nights = nights)
            assertNull(build(unknown).learning!!.hrvStatus)
        }
    }

    @Test
    fun anEmptyAccountHasOnlyTheLearningCard() {
        val model = build(
            MeParts(
                today = today,
                days = Part.Loaded(emptyList()),
                nights = Part.Loaded(emptyList()),
                hrv = Part.Loaded(emptyList()),
                vo2 = Part.Loaded(read()),
                fitnessAge = Part.Loaded(DatedAge(null, today)),
                weighIn = Part.Loaded(null),
            ),
        )
        val cards = with(model) { listOf(hero, fitnessAge, restingHr, sleep, weight) }
        assertTrue("$cards", cards.all { it is Section.Hidden })
        assertEquals(Learning(Progress(0, 14), Progress(0, 21), true, true), model.learning)
        assertNull(model.unreachable)
    }

    // ------------------------------------------------------------------ tiles and weight

    @Test
    fun theRestingHeartRateIsTheMeanOfTheFullDays() {
        val days = daysUpTo(yesterday, 40).map {
            day(
                it,
                restingHr = if (it <
                    today.minusDays(28)
                ) {
                    90
                } else {
                    52
                },
            )
        }
        val hr = build(parts().copy(days = Part.Loaded(days + day(today, restingHr = 70))))
            .restingHr.valueOrNull!!
        assertEquals(52.0, hr.mean, 0.0)
        assertEquals(28, hr.count)
        assertEquals(today.minusDays(28) to 52.0, hr.first)
        assertEquals(yesterday to 52.0, hr.last)
    }

    @Test
    fun theFitnessAgeOfAnEarlierDayIsDated() {
        fun from(date: LocalDate) =
            build(parts().copy(fitnessAge = Part.Loaded(DatedAge(MeFixtures.AGE, date))))
                .fitnessAge.valueOrNull!!.from
        assertNull(from(today))
        assertEquals(yesterday, from(yesterday))
        val none = parts().copy(fitnessAge = Part.Loaded(DatedAge(FitnessAge(), today)))
        assertTrue(build(none).fitnessAge is Section.Hidden)
    }

    @Test
    fun showWeightOffHidesTheWeight() {
        assertEquals(
            WeightModel(78.3, 18.2, yesterday, outOfDate = false),
            build(parts()).weight.valueOrNull,
        )
        assertTrue(build(parts(), showWeight = false).weight is Section.Hidden)
        val old = parts().copy(weighIn = Part.Loaded(weighIn(today.minusDays(31), 80.0)))
        assertTrue(build(old).weight.valueOrNull!!.outOfDate)
    }

    // ------------------------------------------------------------------ since, failures

    /**
     * "Since" needs a history that is known to its start: the oldest day on the phone is not it.
     */
    @Test
    fun theFirstDayShowsOnlyWhereItIsKnown() {
        fun index(complete: Boolean) = ActivityIndex(
            complete = complete,
            entries = listOf(
                IndexedActivity(1, "running", "2022-05-07"),
                IndexedActivity(2, "yoga"),
            ),
        )
        assertNull(build(parts()).since)
        assertNull(build(parts().copy(activities = index(complete = false))).since)
        assertEquals(
            LocalDate.parse("2022-05-07"),
            build(parts().copy(activities = index(complete = true))).since,
        )
        // An older watch may have made no estimates: the first one is not the start.
        val first = LocalDate.parse("2022-03-02")
        val estimates = read(run(first, 44.0), run(yesterday, 48.0), from = first.minusDays(364))
        assertNull(build(parts(vo2 = estimates)).since)
        val both = parts(vo2 = estimates).copy(activities = index(complete = true))
        assertEquals(first, build(both).since)
    }

    /** A start within the last weeks counts only after days that were read and had no data. */
    @Test
    fun aStartInTheLastWeeksNeedsEmptyDaysBeforeIt() {
        fun since(days: Int, vararg activities: IndexedActivity) = build(
            parts(days = days, vo2 = read()).copy(
                activities = ActivityIndex(complete = true, entries = activities.toList()),
            ),
        ).since
        assertEquals(today.minusDays(9), since(days = 9))
        assertEquals(today.minusDays(21), since(days = 21))
        // Worn on every day that was read: it may have been worn for years.
        assertNull(since(days = 22))
        assertNull(since(days = 28))
        // The watch was worn before the first activity.
        val yoga = IndexedActivity(1, "yoga", "$yesterday")
        assertEquals(today.minusDays(9), since(days = 9, yoga))
        assertNull(since(days = 28, yoga))
        // Days that failed say nothing about a start among them.
        val error = GarminException.Http(500, "/summaries")
        val index = ActivityIndex(complete = true, entries = listOf(yoga))
        val failed = parts(vo2 = read()).copy(days = Part.Failed(error), activities = index)
        assertNull(build(failed).since)
    }

    @Test
    fun aFailedPartFailsOnlyItsOwnCard() {
        val error = GarminException.RateLimited(60)
        val model = build(parts().copy(vo2 = Part.Failed(error)))
        assertEquals(Section.Failed(error), model.hero)
        assertTrue(model.restingHr is Section.Shown)
        assertNull(model.unreachable)
        val nothing = MeParts(
            today = today,
            days = Part.Failed(error),
            nights = Part.Failed(error),
            hrv = Part.Failed(error),
            vo2 = Part.Failed(error),
            fitnessAge = Part.Failed(error),
            weighIn = Part.Failed(error),
        )
        assertEquals(error, build(nothing).unreachable)
        assertEquals(error, build(nothing, showWeight = false).unreachable)
        assertNull("still loading", build(nothing.copy(vo2 = null)).unreachable)
    }

    /** A new read of the last months keeps the years that an earlier one found. */
    @Test
    fun aNewerReadKeepsTheYearsBeforeIt() {
        val years =
            read(
                run(today.minusDays(900), 44.0),
                run(yesterday, 47.0),
                from = today.minusDays(1_000),
            )
        val recent = read(run(yesterday, 47.0), run(today, 48.0), from = today.minusDays(180))
        val both = recent.over(years)
        assertEquals(years.readFrom, both.readFrom)
        assertEquals(
            listOf(today.minusDays(900), yesterday, today).map { "$it" },
            both.days.map { it.generic!!.calendarDate },
        )
        assertEquals(years, years.over(recent))
        assertEquals(recent, recent.over(null))
    }
}
