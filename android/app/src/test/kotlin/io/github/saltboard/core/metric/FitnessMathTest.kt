// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.metric

import io.github.saltboard.core.stats.Direction
import io.github.saltboard.core.stats.Tone
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.json.GarminJson
import io.github.saltboard.data.json.decodeGarmin
import io.github.saltboard.data.model.FitnessAge
import io.github.saltboard.data.model.FitnessAgeComponent
import io.github.saltboard.data.model.MaxMetDay
import io.github.saltboard.data.model.MaxMetValue
import java.time.DayOfWeek
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FitnessMathTest {
    private val today = LocalDate.parse("2026-12-03") // Thursday
    private val eps = 1e-9

    private fun run(date: String, precise: Double, rounded: Double? = null) = MaxMetDay(
        generic = MaxMetValue(
            calendarDate = date,
            sport = "RUNNING",
            vo2MaxPreciseValue = precise,
            vo2MaxValue = rounded,
        ),
    )

    @Test
    fun estimatesAreSortedDedupedAndUseGarminsRounding() {
        val days = listOf(
            run("2026-11-26", 42.3, 42.0),
            run("2026-09-05", 40.6, 41.0),
            run("2026-11-26", 42.3, 42.0),
            MaxMetDay(
                cycling = MaxMetValue(calendarDate = "2026-10-01", vo2MaxPreciseValue = 45.5),
            ),
            run("2026-10-10", 0.0),
        )
        val running = FitnessMath.vo2Estimates(days)
        assertEquals(
            listOf(LocalDate.parse("2026-09-05"), LocalDate.parse("2026-11-26")),
            running.map {
                it.date
            },
        )
        assertEquals(41, running.first().rounded) // Garmin's own integer, not round(40.6)
        val cycling = FitnessMath.vo2Estimates(days, Vo2Sport.Cycling)
        assertEquals(1, cycling.size)
        assertEquals(46, cycling.single().rounded) // no integer from Garmin: rounded half up
    }

    @Test
    fun changeOver90DaysUsesTheLastValueOnOrBefore90DaysAgo() {
        val estimates = FitnessMath.vo2Estimates(
            listOf(run("2026-08-20", 40.0), run("2026-09-04", 40.6), run("2026-11-26", 42.3)),
        )
        // 90 days before 3 Dec = 4 Sep: that estimate is the reference.
        val change = FitnessMath.vo2Change(estimates, today)!!
        assertEquals(1.7, change.delta, 1e-6)
        assertEquals(Direction.Up, change.direction)
        assertEquals(Tone.Good, change.tone)
    }

    @Test
    fun smallChangeIsAboutTheSameAndNoReferenceMeansNoChange() {
        val same = FitnessMath.vo2Estimates(
            listOf(run("2026-08-01", 42.0), run("2026-11-26", 42.6)),
        )
        assertEquals(Direction.Same, FitnessMath.vo2Change(same, today)!!.direction)
        val recentOnly = FitnessMath.vo2Estimates(
            listOf(run("2026-11-01", 41.0), run("2026-11-26", 42.6)),
        )
        assertNull(FitnessMath.vo2Change(recentOnly, today))
    }

    @Test
    fun staleTileHasNoChange() {
        val estimates = FitnessMath.vo2Estimates(
            listOf(run("2026-06-01", 40.0), run("2026-09-20", 42.0)),
        )
        val tile = FitnessMath.vo2Tile(estimates, today)!!
        assertTrue(tile.stale)
        assertEquals(LocalDate.parse("2026-09-20"), tile.estimate.date)
        assertNull(tile.change)
        val fresh = FitnessMath.vo2Tile(estimates, LocalDate.parse("2026-10-01"))!!
        assertFalse(fresh.stale)
        assertNotNull(fresh.change)
    }

    @Test
    fun vo2StatusIsTheLastIntegerChangeUpToTheDate() {
        val estimates = FitnessMath.vo2Estimates(
            listOf(
                run("2026-08-01", 40.6, 41.0),
                run("2026-09-01", 41.2, 41.0),
                run("2026-11-12", 41.6, 42.0),
                run("2026-11-26", 42.3, 42.0),
                run("2026-12-10", 43.1, 43.0),
            ),
        )
        val status = FitnessMath.vo2Status(estimates, today)!!
        assertEquals(LocalDate.parse("2026-11-26"), status.latest.date)
        assertEquals(Vo2Step(41, 42, LocalDate.parse("2026-11-12")), status.step)
        assertNull(status.unchangedSince)
        // Before the change: no change since the first estimate.
        val earlier = FitnessMath.vo2Status(estimates, LocalDate.parse("2026-10-01"))!!
        assertNull(earlier.step)
        assertEquals(LocalDate.parse("2026-08-01"), earlier.unchangedSince)
        assertNull(FitnessMath.vo2Status(estimates, LocalDate.parse("2026-07-31")))
    }

    @Test
    fun vo2StatusLooksOnly12MonthsBack() {
        val estimates = FitnessMath.vo2Estimates(
            listOf(
                run("2025-06-01", 41.0, 41.0),
                run("2025-11-01", 42.0, 42.0),
                run("2026-02-01", 42.2, 42.0),
                run("2026-11-26", 42.3, 42.0),
            ),
        )
        // The change on 1 Nov 2025 is more than 12 months before 3 Dec 2026.
        val status = FitnessMath.vo2Status(estimates, today)!!
        assertNull(status.step)
        assertEquals(LocalDate.parse("2026-02-01"), status.unchangedSince)
        // A latest estimate older than 12 months: only "No new estimate since", not its date twice.
        val old = FitnessMath.vo2Status(estimates, LocalDate.parse("2027-12-01"))!!
        assertNull(old.step)
        assertNull(old.unchangedSince)
        assertTrue(old.stale)
    }

    @Test
    fun vo2IsStaleAfterMoreThan60Days() {
        val estimates = FitnessMath.vo2Estimates(listOf(run("2026-10-04", 42.0, 42.0)))
        // 3 Dec is 60 days after 4 Oct, 4 Dec is 61.
        assertFalse(FitnessMath.vo2Status(estimates, today)!!.stale)
        assertTrue(FitnessMath.vo2Status(estimates, today.plusDays(1))!!.stale)
    }

    @Test
    fun cardHidesWhenBothTilesAreMissing() {
        assertNull(FitnessMath.card(emptyList(), null, today))
        assertNull(FitnessMath.card(emptyList(), FitnessAge(fitnessAge = 0.0), today))
        val card = FitnessMath.card(
            emptyList(),
            FitnessAge(fitnessAge = 34.5, chronologicalAge = 35, achievableFitnessAge = 30.957),
            today,
        )!!
        assertNull(card.vo2)
        assertEquals(FitnessAgeTile(age = 35, actualAge = 35, achievable = 31), card.fitnessAge)
    }

    @Test
    fun weeklySamplesAreTheEndDayThenSundaysNewestFirst() {
        val window = DateRange.lastDays(today, 30) // 4 Nov .. 3 Dec
        val dates = FitnessMath.weeklySampleDates(window)
        assertEquals(today, dates.first())
        assertTrue(dates.drop(1).all { it.dayOfWeek == DayOfWeek.SUNDAY })
        assertEquals(dates.sortedDescending(), dates)
        assertTrue(dates.all { it in window })
        assertEquals(LocalDate.parse("2026-11-29"), dates[1])
        assertEquals(LocalDate.parse("2026-11-08"), dates.last())
        // A window that ends on a Sunday does not sample that day twice.
        val sunday = FitnessMath.weeklySampleDates(
            DateRange.lastDays(LocalDate.parse("2026-11-29"), 14),
        )
        assertEquals(sunday.distinct(), sunday)
    }

    @Test
    fun fitnessAgeChangeComparesWithTheFirstSample() {
        val change = FitnessMath.fitnessAgeChange(
            mapOf(LocalDate.parse("2026-09-06") to 35.9, LocalDate.parse("2026-12-03") to 34.3),
        )!!
        assertEquals(-1.6, change.delta, 1e-6)
        assertEquals(Tone.Good, change.tone) // lower is better
        assertNull(FitnessMath.fitnessAgeChange(mapOf(today to 34.0)))
    }

    @Test
    fun factorsFollowGarminsPriorityAndNeverJudgeBodyComposition() {
        val json = requireNotNull(
            javaClass.classLoader?.getResource("fixtures/fitness_age_day.json"),
        ).readText()
        val age = requireNotNull(GarminJson.decodeGarmin(FitnessAge.serializer(), json))
        val factors = FitnessMath.factors(age, showWeight = true)
        assertEquals(
            listOf(
                FitnessAgeFactor.Kind.BodyFat,
                FitnessAgeFactor.Kind.VigorousMinutes,
                FitnessAgeFactor.Kind.VigorousDays,
                FitnessAgeFactor.Kind.RestingHr,
            ),
            factors.map { it.kind },
        )
        val bodyFat = factors.first()
        assertNull(bodyFat.target)
        assertEquals(LocalDate.parse("2031-03-11"), bodyFat.measuredOn)
        val minutes = factors[1]
        assertEquals(75.0, minutes.target!!, eps)
        assertEquals(5, minutes.weeks)
        // Unknown keys are skipped.
        val unknown =
            FitnessAge(components = mapOf("somethingNew" to FitnessAgeComponent(value = 1.0)))
        assertTrue(FitnessMath.factors(unknown, showWeight = true).isEmpty())
    }

    /** Regression (#303): body fat and BMI showed with "Show weight" off. */
    @Test
    fun factorsLeaveOutBodyFatAndBmiWhenWeightIsHidden() {
        fun component(value: Double, priority: Int) =
            FitnessAgeComponent(value = value, targetValue = value - 1, priority = priority)
        val age = FitnessAge(
            components = mapOf(
                "bodyFat" to component(28.5, priority = 1),
                "bmi" to component(24.1, priority = 2),
                "rhr" to component(59.0, priority = 3),
                "vigorousDaysAvg" to component(2.0, priority = 4),
            ),
        )
        assertEquals(
            listOf(FitnessAgeFactor.Kind.RestingHr, FitnessAgeFactor.Kind.VigorousDays),
            FitnessMath.factors(age, showWeight = false).map { it.kind },
        )
        assertEquals(4, FitnessMath.factors(age, showWeight = true).size)
        // Nothing else to show: the card hides.
        val bodyOnly = FitnessAge(components = mapOf("bmi" to component(24.1, priority = 1)))
        assertTrue(FitnessMath.factors(bodyOnly, showWeight = false).isEmpty())
    }

    @Test
    fun rangeSetsPerMetric() {
        assertEquals(
            listOf(DetailRange.D30, DetailRange.D90, DetailRange.Y1, DetailRange.All),
            DetailMetric.Vo2Max.ranges,
        )
        assertEquals(
            listOf(DetailRange.D7, DetailRange.D30, DetailRange.D90, DetailRange.Y1),
            DetailMetric.Steps.ranges,
        )
        assertEquals(DetailRange.D30, DetailMetric.FitnessAge.coerceRange(DetailRange.D7))
        assertEquals(DetailRange.Y1, DetailMetric.Steps.coerceRange(DetailRange.All))
        assertEquals(DetailRange.D90, DetailMetric.Vo2Max.coerceRange(DetailRange.D90))
        assertEquals(DetailRange.D90, DetailMetric.Vo2Max.defaultRange)
    }

    /**
     * The tile goes quiet after more than [FitnessMath.STALE_DAYS] days: exactly 60 days after the
     * estimate it keeps its change line, 61 days after it says "No new estimate since".
     */
    @Test
    fun theTileIsStaleFromDay61() {
        val estimates = FitnessMath.vo2Estimates(
            listOf(run("2026-06-01", 40.0), run("2026-09-20", 42.0)),
        )
        val sixty = FitnessMath.vo2Tile(estimates, LocalDate.parse("2026-11-19"))!!
        assertFalse(sixty.stale)
        assertNotNull(sixty.change)
        val sixtyOne = FitnessMath.vo2Tile(estimates, LocalDate.parse("2026-11-20"))!!
        assertTrue(sixtyOne.stale)
        assertNull(sixtyOne.change)
    }

    /**
     * Today shows the card every day: the latest estimate on or before the day, whatever its age,
     * with the day's fitness age (ux-fitness-metrics.md §2.1).
     */
    @Test
    fun theCardShowsTheLatestEstimateOnAnyDay() {
        val estimates = FitnessMath.vo2Estimates(listOf(run("2026-11-26", 42.3, 42.0)))
        val card = FitnessMath.card(estimates, FitnessAge(fitnessAge = 35.4), today)!!
        assertEquals(LocalDate.parse("2026-11-26"), card.vo2!!.estimate.date)
        assertEquals(35, card.fitnessAge!!.age)
        // A day before the estimate has none of it.
        assertNull(FitnessMath.card(estimates, null, LocalDate.parse("2026-11-25")))
    }

    /** A fitness age of an earlier day is dated on its tile; the day's own is not (#107). */
    @Test
    fun anEarlierFitnessAgeCarriesItsDay() {
        val age = FitnessAge(fitnessAge = 35.4)
        val earlier = today.minusDays(2)
        val dated = FitnessMath.card(emptyList(), age, today, ageDate = earlier)!!
        assertEquals(earlier, dated.fitnessAge!!.from)
        assertNull(FitnessMath.card(emptyList(), age, today)!!.fitnessAge!!.from)
    }
}
