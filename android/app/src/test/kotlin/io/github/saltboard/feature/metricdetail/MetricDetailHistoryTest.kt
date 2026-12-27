// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.DailySleep
import io.github.saltboard.data.model.FitnessAge
import io.github.saltboard.data.model.HrvBaseline
import io.github.saltboard.data.model.HrvSummary
import io.github.saltboard.data.model.MaxMetDay
import io.github.saltboard.data.model.WeightEntry
import io.github.saltboard.testing.FakeClock
import io.github.saltboard.testing.MainDispatcherRule
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * The metric detail screen's history: failed chunks and Retry (an auth error signs out), reused
 * chunks, date navigation limits, the fitness-age samples (a 429 stops the fill, Retry fetches only
 * what is missing) and the history mappings of each metric, the Weight hero's search included. The
 * Day card is in [MetricDetailViewModelTest]. Synthetic data only.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MetricDetailHistoryTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @get:Rule
    val mainDispatcher = MainDispatcherRule(dispatcher)

    private val today = LocalDate.parse("2026-12-05")

    private fun TestScope.viewModel(
        metric: DetailMetric,
        repo: MetricDetailFakeRepo,
        date: LocalDate = today,
        range: DetailRange = DetailRange.D30,
        zone: ZoneId = ZoneOffset.UTC,
    ) = MetricDetailViewModel(
        metric,
        date,
        range,
        repo,
        clock = FakeClock({ today }, zoneAt = { zone }),
    )

    // ------------------------------------------------------------------ history and errors

    @Test
    fun failedHistoryChunksAreCountedAndRetryFetchesOnlyThem() = runTest(dispatcher) {
        val repo = MetricDetailFakeRepo()
        repo.historyError = GarminException.Network(IOException("offline"))
        val vm = viewModel(DetailMetric.Steps, repo, range = DetailRange.Y1)
        advanceUntilIdle()
        val chunks = repo.historyCalls.size
        assertTrue(chunks > 1)
        assertEquals(chunks, vm.state.value.failedChunks)
        assertTrue(vm.state.value.error is GarminException.Network)

        repo.historyError = null
        vm.retry()
        advanceUntilIdle()
        assertEquals(2 * chunks, repo.historyCalls.size)
        assertEquals(0, vm.state.value.failedChunks)
        assertNull(vm.state.value.error)

        vm.retry()
        advanceUntilIdle()
        assertEquals(2 * chunks, repo.historyCalls.size)
    }

    @Test
    fun anAuthErrorInTheHistoryShowsNoErrorBecauseTheSessionSignsOut() = runTest(dispatcher) {
        // The executor reports the lost login to SessionManager; the screen stops loading quietly.
        val repo = MetricDetailFakeRepo()
        repo.historyError = GarminException.Unauthorized()
        val vm = MetricDetailViewModel(
            DetailMetric.Steps,
            today,
            DetailRange.D30,
            repo,
            clock = FakeClock({ today }),
        )
        advanceUntilIdle()
        assertNull(vm.state.value.error)
        assertEquals(0, vm.state.value.failedChunks)
    }

    /** The days a month is compared with hold up only their own line, never the chart (#350). */
    @Test
    fun theComparedDaysComeAfterTheChartAndFailQuietly() = runTest(dispatcher) {
        val repo = MetricDetailFakeRepo()
        repo.historyStart = MetricDetailMath.fetchWindow(today, DetailRange.D30).start
        val vm = viewModel(DetailMetric.Steps, repo)
        advanceUntilIdle()
        val chart = vm.state.value
        assertFalse(chart.historyLoading)
        assertEquals(0, chart.failedChunks)
        assertNull(chart.error)
        assertFalse(MetricDetailMath.isComparedRead(chart))
        val calls = repo.historyCalls.toList()
        assertEquals("newest first", calls.sortedByDescending { it.start }, calls)

        repo.historyStart = null
        vm.retry()
        advanceUntilIdle()
        assertTrue(MetricDetailMath.isComparedRead(vm.state.value))
        // Only what was missing is asked for again.
        assertEquals(calls.last(), repo.historyCalls.drop(calls.size).first())
        assertTrue(calls.dropLast(1).none { it in repo.historyCalls.drop(calls.size) })
    }

    @Test
    fun aShorterRangeReusesTheLoadedChunks() = runTest(dispatcher) {
        val repo = MetricDetailFakeRepo()
        val vm = viewModel(DetailMetric.Steps, repo, range = DetailRange.D90)
        advanceUntilIdle()
        val calls = repo.historyCalls.size
        vm.setRange(DetailRange.D7)
        advanceUntilIdle()
        assertEquals(DetailRange.D7, vm.state.value.range)
        assertEquals(calls, repo.historyCalls.size)
        assertFalse(vm.state.value.historyLoading)
    }

    // ------------------------------------------------------------------ navigation

    @Test
    fun datesStayWithinTheLastThreeYearsAndToday() = runTest(dispatcher) {
        val repo = MetricDetailFakeRepo()
        val vm = viewModel(DetailMetric.Steps, repo, date = today.plusDays(3))
        advanceUntilIdle()
        assertEquals(today, vm.state.value.date)
        assertTrue(vm.state.value.isToday)

        vm.nextDay()
        assertEquals(today, vm.state.value.date)
        vm.previousDay()
        assertEquals(today.minusDays(1), vm.state.value.date)
        vm.showDate(today.minusYears(10))
        assertEquals(today.minusYears(3), vm.state.value.date)
        assertFalse(vm.state.value.canGoBack)
        vm.goToToday()
        advanceUntilIdle()
        assertEquals(today, vm.state.value.date)
    }

    @Test
    fun aRangeTheMetricDoesNotOfferIsIgnored() = runTest(dispatcher) {
        val repo = MetricDetailFakeRepo()
        val vm = viewModel(DetailMetric.Vo2Max, repo, range = DetailRange.D7)
        advanceUntilIdle()
        // VO2max has no 7-day range: it opens on 30 days and refuses 7D.
        assertEquals(DetailRange.D30, vm.state.value.range)
        vm.setRange(DetailRange.D7)
        assertEquals(DetailRange.D30, vm.state.value.range)
    }

    // ------------------------------------------------------------------ fitness age

    @Test
    fun fitnessAgeIsSampledWeeklyNewestFirst() = runTest(dispatcher) {
        val repo = MetricDetailFakeRepo()
        val vm = viewModel(DetailMetric.FitnessAge, repo, range = DetailRange.D30)
        advanceUntilIdle()
        // Today (a Saturday), then every Sunday before it within the 30 days.
        assertEquals(
            listOf("2026-12-05", "2026-11-29", "2026-11-22", "2026-11-15", "2026-11-08"),
            repo.fitnessAgeCalls.map { it.toString() },
        )
        assertEquals(5, vm.state.value.history.primary.size)
        assertEquals(5, vm.state.value.fitnessAges.size)
        assertFalse(vm.state.value.historyLoading)
        assertNull(vm.state.value.dayChart)
    }

    @Test
    fun aRateLimitStopsTheFitnessAgeFillAndRetryFetchesOnlyTheRest() = runTest(dispatcher) {
        val repo = MetricDetailFakeRepo()
        repo.rateLimitedCall = 3
        val vm = viewModel(DetailMetric.FitnessAge, repo, range = DetailRange.D30)
        advanceUntilIdle()
        assertEquals(3, repo.fitnessAgeCalls.size)
        assertEquals(2, vm.state.value.history.primary.size)
        assertEquals(3, vm.state.value.failedChunks)
        assertTrue(vm.state.value.error is GarminException.RateLimited)

        vm.retry()
        advanceUntilIdle()
        assertEquals(
            listOf("2026-11-22", "2026-11-15", "2026-11-08"),
            repo.fitnessAgeCalls.drop(3).map { it.toString() },
        )
        assertEquals(5, vm.state.value.history.primary.size)
        assertEquals(0, vm.state.value.failedChunks)
        assertNull(vm.state.value.error)
    }

    // ------------------------------------------------------------------ history mappings

    @Test
    fun hrvHistoryKeepsGarminsBandAndStatus() {
        val data = HistoryMappers.fromHrv(
            listOf(
                HrvSummary(
                    calendarDate = "2026-12-01",
                    lastNightAvg = 45,
                    weeklyAvg = 50,
                    status = "BALANCED",
                    baseline = decode(
                        HrvBaseline.serializer(),
                        """{"balancedLow":40,"balancedUpper":60}""",
                    ),
                ),
                HrvSummary(calendarDate = "2026-12-02", lastNightAvg = 0, status = "NONE"),
                HrvSummary(calendarDate = null, lastNightAvg = 50),
            ),
        )
        val day = LocalDate.parse("2026-12-01")
        assertEquals(mapOf(day to 45.0), data.primary)
        assertEquals(mapOf(day to 50.0), data.secondary)
        assertEquals(mapOf(day to "BALANCED"), data.labels)
        assertEquals(mapOf(day to 40.0), data.bandLow)
        assertEquals(mapOf(day to 60.0), data.bandHigh)
    }

    @Test
    fun sleepHistoryIsHoursWithScoreQualifierAndNeed() {
        val nights = listOf(
            """{"calendarDate":"2026-12-01","sleepTimeSeconds":27000,"sleepNeed":{"actual":480},
                "sleepScores":{"overall":{"value":82,"qualifierKey":"GOOD"}}}""",
            """{"calendarDate":"2026-12-02","sleepTimeSeconds":0}""",
        ).map { decode(DailySleep.serializer(), it) }
        val data = HistoryMappers.fromSleep(nights)
        val day = LocalDate.parse("2026-12-01")
        assertEquals(mapOf(day to 7.5), data.primary)
        assertEquals(mapOf(day to 82.0), data.secondary)
        assertEquals(mapOf(day to "GOOD"), data.labels)
        assertEquals(mapOf(day to 8.0), data.goal)
    }

    @Test
    fun weightHeroUsesTheWeighInBeforeTheLoadedDays() = runTest(dispatcher) {
        // Regression (#46): weigh-ins only before the loaded chunks left the hero empty, while
        // Garmin's previousDateWeight names the latest one.
        val repo = MetricDetailFakeRepo()
        val march = WeightEntry(
            calendarDate = "2026-03-03",
            date = ms("2026-03-03T07:00:00Z"),
            weight = 81_400.0,
            bodyFat = 24.0,
        )
        repo.fake.weightPrevious = march
        val vm = viewModel(DetailMetric.Weight, repo)
        advanceUntilIdle()
        val state = vm.state.value
        // Never plotted: it lies before the range.
        assertTrue(state.history.primary.isEmpty())
        val hero = MetricDetailMath.heroWeighIn(state.weighIns, state.date)!!
        assertEquals(LocalDate.parse("2026-03-03"), hero.date)
        assertEquals(81.4, hero.weight, 1e-9)
        assertEquals(24.0, hero.bodyFatPercent!!, 1e-9)
        assertTrue(hero.outOfDate)

        // A weigh-in inside the loaded days wins over the one before them.
        repo.fake.weights = listOf(
            WeightEntry(
                calendarDate = "2026-11-20",
                date = ms("2026-11-20T07:00:00Z"),
                weight = 80_200.0,
            ),
        )
        repo.fake.cached.clear()
        vm.refresh()
        advanceUntilIdle()
        val fresh = MetricDetailMath.heroWeighIn(vm.state.value.weighIns, today)!!
        assertEquals(LocalDate.parse("2026-11-20"), fresh.date)
        assertFalse(fresh.outOfDate)
    }

    @Test
    fun weightHeroSearchesBackWhenTheChunksHaveNone() = runTest(dispatcher) {
        // Garmin's previousDateWeight reaches only ~31 days back: an older latest weigh-in comes
        // from the backwards search (WeighInSearch).
        val repo = MetricDetailFakeRepo()
        repo.fake.weights = listOf(
            WeightEntry(
                calendarDate = "2024-05-01",
                date = ms("2024-05-01T07:00:00Z"),
                weight = 82_000.0,
            ),
        )
        val vm = viewModel(DetailMetric.Weight, repo)
        advanceUntilIdle()
        val hero = MetricDetailMath.heroWeighIn(vm.state.value.weighIns, today)!!
        assertEquals(LocalDate.parse("2024-05-01"), hero.date)
        assertTrue(hero.outOfDate)
        assertTrue(vm.state.value.history.primary.isEmpty())
    }

    @Test
    fun theWeighInSearchNeverHoldsUpTheWeightHistory() = runTest(dispatcher) {
        val repo = MetricDetailFakeRepo()
        repo.fake.weights = listOf(
            WeightEntry(
                calendarDate = "2024-05-01",
                date = ms("2024-05-01T07:00:00Z"),
                weight = 82_000.0,
            ),
        )
        repo.blockGate = CompletableDeferred()
        val vm = viewModel(DetailMetric.Weight, repo)
        advanceUntilIdle()
        // The chart, its empty state and the refresh indicator are done; only the hero waits.
        assertFalse(vm.state.value.historyLoading)
        assertNull(MetricDetailMath.heroWeighIn(vm.state.value.weighIns, today))
        repo.blockGate!!.complete(Unit)
        advanceUntilIdle()
        val hero = MetricDetailMath.heroWeighIn(vm.state.value.weighIns, today)!!
        assertEquals(LocalDate.parse("2024-05-01"), hero.date)
    }

    @Test
    fun weightHistoryKeepsTheLastWeighInOfEachLocalDay() {
        val data = HistoryMappers.fromWeighIns(
            listOf(
                WeightEntry(
                    calendarDate = "2026-12-01",
                    date = ms("2026-12-01T21:00:00Z"),
                    weight = 80_400.0,
                ),
                WeightEntry(
                    calendarDate = "2026-12-01",
                    date = ms("2026-12-01T07:00:00Z"),
                    weight = 80_000.0,
                ),
                // No calendar date: `date` is the local wall-clock time, read as UTC.
                WeightEntry(
                    date = ms("2026-12-02T23:30:00Z"),
                    timestampGMT = ms("2026-12-02T19:30:00Z"),
                    weight = 79_900.0,
                ),
                WeightEntry(calendarDate = "2026-12-03", weight = 0.0),
            ),
        )
        assertEquals(
            mapOf(LocalDate.parse("2026-12-01") to 80.4, LocalDate.parse("2026-12-02") to 79.9),
            data.primary,
        )
    }

    @Test
    fun vo2maxHistoryHasBothSportsAndGarminsRoundedValue() {
        val days = listOf(
            decode(
                MaxMetDay.serializer(),
                """{"generic":{"calendarDate":"2026-12-01","sport":"RUNNING",
                    "vo2MaxPreciseValue":52.4,"vo2MaxValue":52.0},
                    "cycling":{"calendarDate":"2026-12-01","vo2MaxPreciseValue":48.6}}""",
            ),
        )
        val data = HistoryMappers.fromMaxMet(days)
        val day = LocalDate.parse("2026-12-01")
        assertEquals(mapOf(day to 52.4), data.primary)
        assertEquals(mapOf(day to 48.6), data.secondary)
        assertEquals(mapOf(day to 52.0), data.display)
        assertEquals(mapOf(day to "RUNNING"), data.labels)
    }
}
