// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import io.github.saltboard.R
import io.github.saltboard.core.metric.BodyBatteryLevel
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.metric.Vo2Blocks
import io.github.saltboard.core.metric.Vo2Sport
import io.github.saltboard.core.stats.Direction
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.FitnessAge
import io.github.saltboard.data.model.WeightEntry
import java.io.IOException
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the head of a metric's page shows, as rules ([DayHero], [FitnessHeroModel]). */
class HeroRulesTest {
    private val today = LocalDate.parse("2026-12-05")
    private val yesterday = today.minusDays(1)
    private val refused = GarminException.Http(500, "/x")

    private fun usual(value: Double) = (1L..28L).associate { today.minusDays(it) to value }

    private fun state(
        metric: DetailMetric,
        values: Map<LocalDate, Double> = emptyMap(),
        date: LocalDate = today,
    ) = MetricDetailUiState(
        metric = metric,
        date = date,
        today = today,
        range = DetailRange.D30,
        history = HistoryData(primary = values),
        historyLoading = false,
    )

    private fun MetricDetailUiState.hero() = dayHero(UnitSystem.Metric)

    @Test
    fun aCounterIsZeroOnlyOnceEveryDayWasRead() {
        val steps = state(DetailMetric.Steps)
        assertEquals(0.0, steps.hero().value)
        assertNull(steps.hero().gap)
        for (unknown in listOf(
            steps.copy(historyLoading = true),
            steps.copy(failedChunks = 1),
            steps.copy(error = refused),
        )) {
            assertNull(unknown.hero().value)
        }
    }

    @Test
    fun theReasonOfADayWithoutAValue() {
        val stress = state(DetailMetric.Stress)
        assertNull(stress.copy(historyLoading = true).hero().gap)
        assertEquals(HeroGap.NotSyncedYet, stress.hero().gap)
        assertEquals(HeroGap.NoReadingDay, stress.copy(date = yesterday).hero().gap)
        val failed = stress.copy(failedChunks = 1, error = refused)
        assertEquals(HeroGap.NotLoaded, failed.hero().gap)
        val offline = failed.copy(error = GarminException.Network(IOException()))
        assertEquals(HeroGap.Offline, offline.hero().gap)
        // A value that is there is shown, whatever else failed.
        val partly = state(DetailMetric.Stress, mapOf(today to 30.0)).copy(failedChunks = 1)
        assertEquals(30.0, partly.hero().value)
        assertNull(partly.hero().gap)
    }

    @Test
    fun theReasonOfAWeightWithoutAWeighIn() {
        fun hero(search: WeighInSearchState, date: LocalDate = today) =
            state(DetailMetric.Weight, date = date).copy(weighInSearch = search).hero()
        val searching = hero(WeighInSearchState.Searching)
        assertNull(searching.value)
        assertNull(searching.gap)
        assertEquals(HeroGap.NoWeighIns, hero(WeighInSearchState.None).gap)
        assertEquals(HeroGap.NoReadingDay, hero(WeighInSearchState.None, yesterday).gap)
        // The search's own failure, on any day and also without a connection.
        assertEquals(HeroGap.WeighInsNotLoaded, hero(WeighInSearchState.Failed).gap)
        assertEquals(HeroGap.WeighInsNotLoaded, hero(WeighInSearchState.Failed, yesterday).gap)
    }

    @Test
    fun aWeightIsTheLatestWeighInInTheShownUnit() {
        val weight = state(DetailMetric.Weight, date = today).copy(
            weighIns = listOf(WeightEntry(calendarDate = "2026-12-03", weight = 80_000.0)),
        )
        assertEquals(80.0, weight.hero().value!!, 1e-9)
        assertEquals(LocalDate.parse("2026-12-03"), weight.hero().weighIn?.date)
        val pounds = weight.dayHero(UnitSystem.Imperial)
        assertEquals(176.37, pounds.value!!, 0.01)
    }

    @Test
    fun garminsWordComesBeforeTheUsual() {
        val nights = usual(6.0) + (today to 7.5)
        val sleep = state(DetailMetric.Sleep, nights)
        val compared = sleep.hero().usual as Usual.Known
        assertEquals(Direction.Up, compared.change.direction)
        assertEquals(6.0, compared.mean, 1e-9)
        val named = sleep.copy(history = sleep.history.copy(labels = mapOf(today to "good"))).hero()
        assertEquals(R.string.metric_sleep_good, named.qualifier)
        assertNull(named.usual)
    }

    @Test
    fun aWordWithoutItsValueIsNotSaid() {
        for ((metric, label) in listOf(DetailMetric.Hrv to "LOW", DetailMetric.Sleep to "GOOD")) {
            val named = state(metric).let {
                it.copy(history = it.history.copy(labels = mapOf(today to label)))
            }
            assertNull("$metric", named.hero().qualifier)
            assertEquals(HeroGap.NotSyncedYet, named.hero().gap)
            val loading = named.copy(historyLoading = true).hero()
            assertNull("$metric", loading.qualifier)
            assertNull(loading.gap)
        }
    }

    @Test
    fun theWordsOfGarmin() {
        fun hrv(label: String?, value: Double? = 60.0) =
            qualifierRes(DetailMetric.Hrv, label, value)
        assertEquals(R.string.hrv_balanced, hrv("BALANCED"))
        assertEquals(R.string.hrv_unbalanced, hrv("UNBALANCED"))
        assertEquals(R.string.hrv_poor, hrv("POOR"))
        assertEquals(R.string.hrv_building, hrv("NONE"))
        assertEquals(R.string.hrv_building, hrv(null))
        assertNull(hrv(null, value = null))
        assertNull(hrv("BALANCED", value = null))
        assertNull(qualifierRes(DetailMetric.Sleep, "NONE", 7.0))
        fun stress(value: Double?) = qualifierRes(DetailMetric.Stress, null, value)
        assertEquals(R.string.trends_stress_rest, stress(25.0))
        assertEquals(R.string.trends_stress_low, stress(50.0))
        assertEquals(R.string.trends_stress_medium, stress(75.0))
        assertEquals(R.string.trends_stress_high, stress(75.5))
        assertNull(stress(null))
        assertNull(qualifierRes(DetailMetric.HeartRate, "LOW", 50.0))
    }

    @Test
    fun aUsualIsLearnedOnlyWhereThePageComparesWithIt() {
        val day = mapOf(today to 50.0)
        assertEquals(Usual.Learning, state(DetailMetric.HeartRate, day).usual(50.0))
        assertEquals(Usual.Learning, state(DetailMetric.Steps, day).usual(50.0))
        for (metric in listOf(DetailMetric.Hrv, DetailMetric.Sleep, DetailMetric.Weight)) {
            assertNull("$metric", state(metric, day).usual(50.0))
        }
    }

    @Test
    fun theBodyBatteryComparesOnlyADayThatIsOver() {
        val battery = state(DetailMetric.BodyBattery, usual(80.0) + (today to 90.0))
            .copy(batteryNow = BatteryNow(today, BodyBatteryLevel(55, null), 90, 30))
        assertNull(battery.batteryUsual(battery.batteryHero()))
        val past = battery.copy(date = yesterday)
        assertEquals(Usual.Known::class, past.batteryUsual(past.batteryHero())!!::class)
    }

    @Test
    fun theReasonOfAMissingFitnessEstimate() {
        val vo2 = state(DetailMetric.Vo2Max)
        assertNull(vo2.fitnessHero())
        assertEquals(FitnessGap.None, vo2.fitnessGap)
        assertEquals(FitnessGap.Loading, vo2.copy(historyLoading = true).fitnessGap)
        val failed = vo2.copy(failedChunks = 1, error = refused)
        assertEquals(FitnessGap.NotLoaded, failed.fitnessGap)
        val offline = failed.copy(error = GarminException.Network(IOException()))
        assertEquals(FitnessGap.Offline, offline.fitnessGap)
        assertEquals(FitnessGap.Loading, offline.copy(historyLoading = true).fitnessGap)
    }

    /** Garmin's whole number and not the rounded precise one, of the sport the page shows. */
    @Test
    fun theVo2MaxIsTheNumberOfTheWatch() {
        val vo2 = state(DetailMetric.Vo2Max).copy(
            history = HistoryData(
                primary = mapOf(yesterday to 42.6),
                display = mapOf(yesterday to 42.0),
                secondary = mapOf(yesterday to 45.1),
                secondaryDisplay = mapOf(yesterday to 45.0),
            ),
        )
        val running = vo2.fitnessHero() as Vo2Hero
        assertEquals(42, running.status.latest.rounded)
        assertFalse(running.status.stale)
        val cycling = vo2.copy(vo2Choice = Vo2Sport.Cycling).fitnessHero() as Vo2Hero
        assertEquals(45, cycling.status.latest.rounded)
        assertNull(vo2.copy(date = yesterday.minusDays(1)).fitnessHero())
    }

    @Test
    fun theChangesOfTheVo2MaxWaitForTheirDays() {
        val estimates = (0L..23L).associate { today.minusDays(it * 7) to 42.0 - it * 0.1 }
        val unread = state(DetailMetric.Vo2Max, estimates)
        val hero = unread.fitnessHero() as Vo2Hero
        assertNull(hero.recent)
        assertTrue(hero.showsLastChange)
        val read = unread.copy(readBlocks = blocksFrom(Vo2Blocks.usualStart(today)))
        assertEquals(Direction.Up, (read.fitnessHero() as Vo2Hero).recent?.change?.direction)
        // An old estimate says nothing about the last 90 days.
        val old = read.copy(
            history = HistoryData(estimates.filterKeys { it.isBefore(today.minusDays(60)) }),
        ).fitnessHero() as Vo2Hero
        assertTrue(old.status.stale)
        assertNull(old.recent)
    }

    @Test
    fun allYearsNameTheirChangeInsteadOfTheLastStep() {
        val years = (0L..35L).map { LocalDate.parse("2024-01-10").plusMonths(it) }
            .filterNot { it.isAfter(today) }
            .associateWith { 40.0 + 1.5 * (it.year - 2024) }
        val month = state(DetailMetric.Vo2Max, years)
            .copy(readBlocks = blocksFrom(Vo2Blocks.usualStart(today)))
        assertNull((month.fitnessHero() as Vo2Hero).years)
        val all = month.copy(range = DetailRange.All).fitnessHero() as Vo2Hero
        assertEquals(2024 to 2026, all.years!!.let { it.first.year to it.last.year })
        assertFalse(all.showsLastChange)
        // Without a change the last step is all there is to say.
        val unread = month.copy(range = DetailRange.All, readBlocks = emptySet())
        assertTrue((unread.fitnessHero() as Vo2Hero).showsLastChange)
    }

    @Test
    fun theFitnessAgeComesWithTheAgesOfItsSample() {
        val sample = today.minusDays(7)
        val age = state(
            DetailMetric.FitnessAge,
            mapOf(sample to 33.5, today.minusDays(28) to 35.1),
        ).copy(
            fitnessAges = mapOf(
                sample to FitnessAge(chronologicalAge = 40, achievableFitnessAge = 31.5),
                today.minusDays(28) to FitnessAge(chronologicalAge = 39),
            ),
        )
        val hero = age.fitnessHero() as AgeHero
        assertEquals(33.5, hero.age, 0.0)
        assertEquals(Direction.Down, hero.change?.direction)
        assertEquals(GarminAges(40, 31.5), hero.ages)
        val before = age.copy(date = sample.minusDays(1)).fitnessHero() as AgeHero
        assertEquals(GarminAges(39, null), before.ages)
        // One sample in the range has nothing to be compared with.
        assertNull(before.change)
    }

    @Test
    fun anAgeOfZeroIsNone() {
        assertEquals(GarminAges(null, null), GarminAges.of(null))
        val zero = FitnessAge(chronologicalAge = 0, achievableFitnessAge = 0.0)
        assertEquals(GarminAges(null, null), GarminAges.of(zero))
    }

    private fun blocksFrom(day: LocalDate): Set<LocalDate> =
        MetricDetailMath.chunks(DateRange(day, today), 28, today).map { it.start }.toSet()
}
