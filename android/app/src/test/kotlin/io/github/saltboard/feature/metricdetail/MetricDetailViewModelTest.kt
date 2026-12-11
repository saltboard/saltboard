// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.metric.Vo2Sport
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.time.SnapshotWindow
import io.github.saltboard.data.json.GarminJson
import io.github.saltboard.data.model.BodyBatteryDay
import io.github.saltboard.data.model.DailySleep
import io.github.saltboard.data.model.DailySummary
import io.github.saltboard.data.model.DailySummaryV2
import io.github.saltboard.data.model.FitnessAge
import io.github.saltboard.data.model.HeartRateDay
import io.github.saltboard.data.model.HrvBaseline
import io.github.saltboard.data.model.HrvDay
import io.github.saltboard.data.model.HrvSummary
import io.github.saltboard.data.model.MaxMetDay
import io.github.saltboard.data.model.WeightEntry
import io.github.saltboard.data.network.GarminException
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.SnapshotRepository
import io.github.saltboard.feature.snapshot.SnapshotAggregation
import io.github.saltboard.feature.snapshot.WeighIn
import io.github.saltboard.testing.FakeGarminRepository
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.DeserializationStrategy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The metric detail screen's data: the Day chart of each metric from Garmin's intraday answers
 * (local hours, dropped gaps, events in the device zone), the history mappings, the fitness-age
 * samples (a 429 stops the fill, Retry fetches only what is missing), date navigation limits and
 * errors (a failed Day chart keeps the history, an auth error signs out), and a pull that keeps
 * the Day card on screen. Synthetic data only.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MetricDetailViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val today = LocalDate.parse("2026-12-05")

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    /** Answers the Day calls with the models set here; history is empty unless told to fail. */
    private class Repo(val fake: FakeGarminRepository = FakeGarminRepository()) :
        GarminRepository by fake {
        var heartRateDay: HeartRateDay? = null
        var hrvDay: HrvDay? = null
        var bodyBatteryDay: BodyBatteryDay? = null
        var summary: DailySummary? = null
        var night: DailySleep? = null
        var dayError: GarminException? = null
        var historyError: GarminException? = null
        var dayCalls = 0
        val historyCalls = mutableListOf<DateRange>()
        val fitnessAgeCalls = mutableListOf<LocalDate>()

        /** The fitness-age call with this 1-based number fails with a 429. */
        var rateLimitedCall: Int? = null

        /** Weigh-in search blocks wait for this gate (the Weight hero's backwards search). */
        var blockGate: CompletableDeferred<Unit>? = null

        /** Thrown by a search block that is not cached (a failed request; cached ones answer). */
        var blockError: GarminException? = null

        /** Search blocks asked for, cached or not. */
        val blockCalls = mutableListOf<DateRange>()

        override suspend fun weighInBlock(block: DateRange, refresh: Boolean): List<WeightEntry> {
            blockCalls += block
            blockGate?.await()
            if ("weight/$block" !in fake.cached) blockError?.let { throw it }
            return fake.weighInBlock(block, refresh)
        }

        /** Day calls wait for this gate (a Day request in flight). */
        var dayGate: CompletableDeferred<Unit>? = null

        private suspend fun <T> day(value: T): T {
            dayCalls++
            dayGate?.await()
            dayError?.let { throw it }
            return value
        }

        override suspend fun heartRate(date: LocalDate, refresh: Boolean) = day(heartRateDay)

        override suspend fun hrv(date: LocalDate, refresh: Boolean) = day(hrvDay)

        override suspend fun bodyBattery(range: DateRange, refresh: Boolean) =
            day(listOfNotNull(bodyBatteryDay))

        override suspend fun dailySummary(date: LocalDate, refresh: Boolean) = day(summary)

        override suspend fun sleep(date: LocalDate, refresh: Boolean) = day(night)

        override suspend fun dailySummaries(
            range: DateRange,
            refresh: Boolean,
        ): List<DailySummaryV2> {
            historyCalls += range
            historyError?.let { throw it }
            return listOf(
                decode(DailySummaryV2.serializer(), """{"calendarDate":"${range.endInclusive}"}"""),
            )
        }

        override suspend fun fitnessAge(date: LocalDate, refresh: Boolean): FitnessAge? {
            fitnessAgeCalls += date
            if (fitnessAgeCalls.size == rateLimitedCall) throw GarminException.RateLimited(30)
            return FitnessAge(
                fitnessAge = 40.0 - fitnessAgeCalls.size / 10.0,
                chronologicalAge = 45,
            )
        }
    }

    /** Every state from now on. */
    private fun TestScope.record(vm: MetricDetailViewModel): List<MetricDetailUiState> {
        val states = mutableListOf<MetricDetailUiState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.toList(states) }
        return states
    }

    private fun TestScope.viewModel(
        metric: DetailMetric,
        repo: Repo,
        date: LocalDate = today,
        range: DetailRange = DetailRange.D30,
        zone: ZoneId = ZoneOffset.UTC,
    ) = MetricDetailViewModel(
        metric,
        date,
        range,
        repo,
        clock = { today },
        zone = zone,
    )

    // ------------------------------------------------------------------ Day charts

    @Test
    fun heartRateIsDrawnInLocalHoursWithoutGapsOrOtherDays() = runTest(dispatcher) {
        val repo = Repo()
        val noon = ms("2026-12-05T12:00:00Z")
        val night = ms("2026-12-05T00:30:00Z")
        val gap = ms("2026-12-05T06:00:00Z")
        val off = ms("2026-12-05T07:00:00Z")
        val dayBefore = ms("2026-12-04T23:00:00Z")
        repo.heartRateDay = decode(
            HeartRateDay.serializer(),
            """{"heartRateValueDescriptors":[{"index":0,"key":"timestamp"},
                {"index":1,"key":"heartrate"}],
                "heartRateValues":[[$noon,80],[$night,60],[$gap,null],[$off,0],[$dayBefore,55]]}""",
        )
        val vm = viewModel(DetailMetric.HeartRate, repo)
        advanceUntilIdle()
        val chart = vm.state.value.dayChart as DayChart.Line
        assertEquals(listOf(0.5, 12.0), chart.hours)
        assertEquals(listOf(60.0, 80.0), chart.values)
        assertTrue(chart.areaFill)
        assertFalse(vm.state.value.dayLoading)
    }

    @Test
    fun aSingleHeartRateSampleIsNoChart() = runTest(dispatcher) {
        val repo = Repo()
        repo.heartRateDay = decode(
            HeartRateDay.serializer(),
            """{"heartRateValues":[[${ms("2026-12-05T08:00:00Z")},70]]}""",
        )
        val vm = viewModel(DetailMetric.HeartRate, repo)
        advanceUntilIdle()
        assertNull(vm.state.value.dayChart)
        assertFalse(vm.state.value.dayLoading)
    }

    @Test
    fun overnightHrvStartsBeforeMidnight() = runTest(dispatcher) {
        val repo = Repo()
        repo.hrvDay = decode(
            HrvDay.serializer(),
            """{"hrvReadings":[{"hrvValue":48,"readingTimeLocal":"2026-12-05T02:00:00.0"},
                {"hrvValue":0,"readingTimeLocal":"2026-12-05T03:00:00.0"},
                {"hrvValue":41,"readingTimeLocal":"2026-12-04T23:30:00.0"}]}""",
        )
        val vm = viewModel(DetailMetric.Hrv, repo)
        advanceUntilIdle()
        val chart = vm.state.value.dayChart as DayChart.Line
        assertEquals(listOf(-0.5, 2.0), chart.hours)
        assertEquals(listOf(41.0, 48.0), chart.values)
        assertFalse(chart.fullDay)
    }

    @Test
    fun bodyBatteryEventsAreShownInTheDeviceZone() = runTest(dispatcher) {
        val repo = Repo()
        val morning = ms("2026-12-05T02:00:00Z")
        val evening = ms("2026-12-04T22:00:00Z")
        repo.bodyBatteryDay = decode(
            BodyBatteryDay.serializer(),
            """{"date":"$today",
                "bodyBatteryValueDescriptorDTOList":[
                  {"bodyBatteryValueDescriptorIndex":0,
                   "bodyBatteryValueDescriptorKey":"timestamp"},
                  {"bodyBatteryValueDescriptorIndex":1,
                   "bodyBatteryValueDescriptorKey":"bodyBatteryLevel"}],
                "bodyBatteryValuesArray":[[$morning,72],[$evening,30]],
                "bodyBatteryActivityEvent":[
                  {"eventType":"SLEEP","eventStartTimeGmt":"2026-12-04T19:30:00.0",
                   "bodyBatteryImpact":42},
                  {"eventType":"UNKNOWN","eventStartTimeGmt":"2026-12-05T05:00:00.0"}]}""",
        )
        val vm = viewModel(DetailMetric.BodyBattery, repo, zone = ZoneId.of("Asia/Dubai"))
        advanceUntilIdle()
        val chart = vm.state.value.dayChart as DayChart.Line
        // Midnight in Dubai is 20:00 UTC the day before.
        assertEquals(listOf(2.0, 6.0), chart.hours)
        assertEquals(listOf(30.0, 72.0), chart.values)
        assertTrue(chart.stepped)
        assertEquals(listOf(DayEvent("SLEEP", LocalTime.of(23, 30), 42)), chart.events)
    }

    @Test
    fun stressIsTheSplitOfTheDay() = runTest(dispatcher) {
        val repo = Repo()
        repo.summary = DailySummary(
            restStressPercentage = 50.0,
            lowStressPercentage = 30.0,
            mediumStressPercentage = 15.0,
            highStressPercentage = null,
        )
        val vm = viewModel(DetailMetric.Stress, repo)
        advanceUntilIdle()
        assertEquals(DayChart.StressSplit(50.0, 30.0, 15.0, 0.0), vm.state.value.dayChart)

        repo.summary = DailySummary(restStressPercentage = 0.0)
        vm.previousDay()
        advanceUntilIdle()
        assertNull(vm.state.value.dayChart)
    }

    @Test
    fun sleepShowsStagesBedtimeWakeAndNeed() = runTest(dispatcher) {
        val repo = Repo()
        repo.night = decode(
            DailySleep.serializer(),
            """{"calendarDate":"$today","sleepTimeSeconds":27000,"deepSleepSeconds":5400,
                "lightSleepSeconds":14400,"remSleepSeconds":7200,"awakeSleepSeconds":900,
                "sleepStartTimestampLocal":${ms("2026-12-04T23:15:00Z")},
                "sleepEndTimestampLocal":${ms("2026-12-05T07:05:00Z")},
                "sleepNeed":{"actual":480}}""",
        )
        val vm = viewModel(DetailMetric.Sleep, repo, zone = ZoneId.of("Asia/Dubai"))
        advanceUntilIdle()
        val chart = vm.state.value.dayChart as DayChart.SleepNight
        assertEquals(
            listOf(5400, 14400, 7200, 900),
            listOf(chart.deep, chart.light, chart.rem, chart.awake),
        )
        // The "Local" timestamps are wall-clock times already: no zone shift.
        assertEquals(LocalTime.of(23, 15), chart.bedtime)
        assertEquals(LocalTime.of(7, 5), chart.wake)
        assertEquals(480, chart.needMinutes)
    }

    @Test
    fun sleepCoachShowsTonightFromTheSameResponse() = runTest(dispatcher) {
        val repo = Repo()
        repo.night = decode(
            DailySleep.serializer(),
            """{"calendarDate":"$today","sleepTimeSeconds":27000,
                "sleepNeed":{"actual":430,"baseline":450},
                "nextSleepNeed":{"actual":465,"baseline":450,"recommendedBedtimeStartMins":-20,
                "recommendedBedtimeEndMins":0}}""",
        )
        val vm = viewModel(DetailMetric.Sleep, repo)
        advanceUntilIdle()
        val coach = requireNotNull(vm.state.value.sleepCoach)
        assertEquals(io.github.saltboard.core.metric.CoachNight.Tonight, coach.night)
        assertEquals(465, coach.needMinutes)
        assertEquals(15, coach.deltaMinutes)
        assertEquals(LocalTime.of(23, 40), coach.bedtime?.start)
        assertEquals(1, repo.dayCalls)
    }

    @Test
    fun sleepCoachWithoutANightHasNoDayChart() = runTest(dispatcher) {
        val repo = Repo()
        // Garmin sends tonight's need before the watch has synced the night.
        repo.night = decode(
            DailySleep.serializer(),
            """{"calendarDate":"$today","nextSleepNeed":{"actual":440}}""",
        )
        val vm = viewModel(DetailMetric.Sleep, repo)
        advanceUntilIdle()
        assertNull(vm.state.value.dayChart)
        assertEquals(440, vm.state.value.sleepCoach?.needMinutes)
        assertFalse(vm.state.value.dayLoading)
    }

    @Test
    fun aPastDayShowsTheCoachOfItsOwnNight() = runTest(dispatcher) {
        val repo = Repo()
        repo.night = decode(
            DailySleep.serializer(),
            """{"calendarDate":"2026-12-01","sleepTimeSeconds":27000,
                "sleepNeed":{"actual":430},"nextSleepNeed":{"actual":480}}""",
        )
        val vm = viewModel(DetailMetric.Sleep, repo, date = LocalDate.parse("2026-12-01"))
        advanceUntilIdle()
        val coach = requireNotNull(vm.state.value.sleepCoach)
        assertEquals(io.github.saltboard.core.metric.CoachNight.ShownDay, coach.night)
        assertEquals(430, coach.needMinutes)
    }

    @Test
    fun aMetricWithoutADayChartAsksNoDayData() = runTest(dispatcher) {
        val repo = Repo()
        val vm = viewModel(DetailMetric.Steps, repo)
        advanceUntilIdle()
        assertNull(vm.state.value.dayChart)
        assertFalse(vm.state.value.dayLoading)
        assertEquals(0, repo.dayCalls)
        assertFalse(vm.state.value.historyLoading)
    }

    @Test
    fun aFailedDayChartKeepsTheHistory() = runTest(dispatcher) {
        val repo = Repo()
        repo.dayError = GarminException.Network(IOException("offline"))
        val vm = viewModel(DetailMetric.HeartRate, repo)
        advanceUntilIdle()
        assertNull(vm.state.value.dayChart)
        assertFalse(vm.state.value.dayLoading)
        assertNull(vm.state.value.error)
        assertTrue(vm.state.value.history.primary.isEmpty())
        assertFalse(vm.state.value.historyLoading)
    }

    @Test
    fun aPullKeepsTheDayCardUntilTheNewOneArrives() = runTest(dispatcher) {
        val repo = Repo()
        repo.summary = DailySummary(restStressPercentage = 50.0, lowStressPercentage = 50.0)
        val vm = viewModel(DetailMetric.Stress, repo)
        advanceUntilIdle()
        val shown = vm.state.value.dayChart
        assertEquals(DayChart.StressSplit(50.0, 50.0, 0.0, 0.0), shown)
        val states = record(vm)

        repo.dayGate = CompletableDeferred()
        repo.summary = DailySummary(restStressPercentage = 40.0, lowStressPercentage = 60.0)
        vm.refresh()
        advanceUntilIdle()
        // The Day request is in flight: the shown card stays, no skeleton.
        assertEquals(shown, vm.state.value.dayChart)
        assertFalse(vm.state.value.dayLoading)

        repo.dayGate!!.complete(Unit)
        advanceUntilIdle()
        assertEquals(DayChart.StressSplit(40.0, 60.0, 0.0, 0.0), vm.state.value.dayChart)
        assertTrue("never cleared during the pull", states.none { it.dayChart == null })
        assertTrue("never a skeleton during the pull", states.none { it.dayLoading })
        assertEquals("one Day request per load", 2, repo.dayCalls)
    }

    @Test
    fun aFailedPullKeepsTheDayCard() = runTest(dispatcher) {
        val repo = Repo()
        repo.summary = DailySummary(restStressPercentage = 50.0, lowStressPercentage = 50.0)
        val vm = viewModel(DetailMetric.Stress, repo)
        advanceUntilIdle()
        val shown = vm.state.value.dayChart
        val states = record(vm)

        val offline = GarminException.Network(IOException("offline"))
        repo.dayError = offline
        vm.refresh()
        advanceUntilIdle()
        assertEquals(shown, vm.state.value.dayChart)
        assertTrue(states.none { it.dayChart == null || it.dayLoading })
        assertEquals("the pull reports it", offline, vm.state.value.dayError)

        // The next pull clears the report and, when it succeeds, shows nothing.
        repo.dayError = null
        vm.refresh()
        advanceUntilIdle()
        assertNull(vm.state.value.dayError)
    }

    @Test
    fun aFailedQuietDayRefreshReportsNothing() = runTest(dispatcher) {
        val repo = Repo()
        repo.summary = DailySummary(restStressPercentage = 50.0, lowStressPercentage = 50.0)
        val vm = viewModel(DetailMetric.Stress, repo)
        advanceUntilIdle()
        repo.fake.stale = true
        repo.dayError = GarminException.Network(IOException("offline"))
        vm.refreshIfStale()
        advanceUntilIdle()
        assertNull(vm.state.value.dayError)
        assertEquals(DayChart.StressSplit(50.0, 50.0, 0.0, 0.0), vm.state.value.dayChart)
    }

    @Test
    fun aPullWithoutADayCardShowsItsSkeleton() = runTest(dispatcher) {
        val repo = Repo()
        repo.dayError = GarminException.Network(IOException("offline"))
        val vm = viewModel(DetailMetric.Stress, repo)
        advanceUntilIdle()
        assertNull(vm.state.value.dayChart)

        repo.dayError = null
        repo.dayGate = CompletableDeferred()
        repo.summary = DailySummary(restStressPercentage = 50.0, lowStressPercentage = 50.0)
        vm.refresh()
        advanceUntilIdle()
        assertTrue(vm.state.value.dayLoading)
        repo.dayGate!!.complete(Unit)
        advanceUntilIdle()
        assertFalse(vm.state.value.dayLoading)
        assertEquals(DayChart.StressSplit(50.0, 50.0, 0.0, 0.0), vm.state.value.dayChart)
    }

    // ------------------------------------------------------------------ history and errors

    @Test
    fun failedHistoryChunksAreCountedAndRetryFetchesOnlyThem() = runTest(dispatcher) {
        val repo = Repo()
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
        val repo = Repo()
        repo.historyError = GarminException.Unauthorized()
        val vm = MetricDetailViewModel(DetailMetric.Steps, today, DetailRange.D30, repo, clock = {
            today
        })
        advanceUntilIdle()
        assertNull(vm.state.value.error)
        assertEquals(0, vm.state.value.failedChunks)
    }

    @Test
    fun aShorterRangeReusesTheLoadedChunks() = runTest(dispatcher) {
        val repo = Repo()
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
        val repo = Repo()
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
        val repo = Repo()
        val vm = viewModel(DetailMetric.Vo2Max, repo, range = DetailRange.D7)
        advanceUntilIdle()
        // VO2max has no 7-day range: it opens on 30 days and refuses 7D.
        assertEquals(DetailRange.D30, vm.state.value.range)
        vm.setRange(DetailRange.D7)
        assertEquals(DetailRange.D30, vm.state.value.range)
        vm.setVo2Sport(Vo2Sport.Cycling)
        assertEquals(Vo2Sport.Cycling, vm.state.value.vo2Sport)
    }

    // ------------------------------------------------------------------ fitness age

    @Test
    fun fitnessAgeIsSampledWeeklyNewestFirst() = runTest(dispatcher) {
        val repo = Repo()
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
        val repo = Repo()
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
        val data = MetricDetailViewModel.fromHrv(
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
        val data = MetricDetailViewModel.fromSleep(nights)
        val day = LocalDate.parse("2026-12-01")
        assertEquals(mapOf(day to 7.5), data.primary)
        assertEquals(mapOf(day to 82.0), data.secondary)
        assertEquals(mapOf(day to "GOOD"), data.labels)
        assertEquals(mapOf(day to 8.0), data.goal)
    }

    @Test
    fun weightHeroUsesTheWeighInBeforeTheLoadedDaysLikeTheSnapshot() = runTest(dispatcher) {
        // Regression (#46): weigh-ins only before the loaded chunks left the hero empty, while
        // Garmin's previousDateWeight names the latest one.
        val repo = Repo()
        val march = WeightEntry(
            calendarDate = "2026-03-03",
            date = ms("2026-03-03T07:00:00Z"),
            weight = 81_400.0,
            bodyFat = 24.0,
        )
        repo.fake.weightPrevious = march

        suspend fun snapshotLatest() = SnapshotAggregation.weight(
            SnapshotWindow.MONTHS,
            SnapshotRepository(repo.fake) { today }.weight(SnapshotWindow.MONTHS),
            today,
        ).latest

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
        assertEquals(snapshotLatest(), WeighIn(hero.date, hero.weight))

        // A weigh-in inside the loaded days wins over the one before them, on both screens.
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
        assertEquals(snapshotLatest(), WeighIn(fresh.date, fresh.weight))
    }

    @Test
    fun weightHeroSearchesBackLikeTheSnapshotWhenTheChunksHaveNone() = runTest(dispatcher) {
        // Garmin's previousDateWeight reaches only ~31 days back: an older latest weigh-in comes
        // from the backwards search (WeighInSearch), which the Snapshot card runs too.
        val repo = Repo()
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
        val snapshot = SnapshotAggregation.weight(
            SnapshotWindow.MONTHS,
            SnapshotRepository(repo.fake) { today }.weight(SnapshotWindow.MONTHS),
            today,
        )
        assertEquals(snapshot.latest, WeighIn(hero.date, hero.weight))
    }

    @Test
    fun theWeighInSearchNeverHoldsUpTheWeightHistory() = runTest(dispatcher) {
        val repo = Repo()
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

    /** The Weight hero's line for the state as the screen draws it. */
    private fun MetricDetailUiState.weightLine(): WeightHeroLine = MetricDetailMath.weightHeroLine(
        MetricDetailMath.heroWeighIn(weighIns, date),
        weighInSearch,
        historyLoading,
        isToday,
    )

    private val oldWeighIn = WeightEntry(
        calendarDate = "2024-05-01",
        date = ms("2024-05-01T07:00:00Z"),
        weight = 82_000.0,
    )

    @Test
    fun weightHeroFindsAnOldWeighInAlsoFromTheCacheWhenGarminFails() = runTest(dispatcher) {
        val repo = Repo()
        repo.fake.weights = listOf(oldWeighIn)
        val first = viewModel(DetailMetric.Weight, repo)
        advanceUntilIdle()
        assertEquals(WeightHeroLine.WeighIn, first.state.value.weightLine())
        assertEquals(WeighInSearchState.Idle, first.state.value.weighInSearch)

        // Garmin fails now, but the search's blocks are cached: the hero still shows the weigh-in.
        repo.blockError = GarminException.Network(IOException("offline"))
        val again = viewModel(DetailMetric.Weight, repo)
        advanceUntilIdle()
        val hero = MetricDetailMath.heroWeighIn(again.state.value.weighIns, today)!!
        assertEquals(LocalDate.parse("2024-05-01"), hero.date)
        assertEquals(WeighInSearchState.Idle, again.state.value.weighInSearch)
    }

    @Test
    fun weightHeroSaysNoWeighInsOnlyWhenTheSearchAnsweredNone() = runTest(dispatcher) {
        val repo = Repo()
        val vm = viewModel(DetailMetric.Weight, repo)
        advanceUntilIdle()
        assertEquals(WeighInSearchState.None, vm.state.value.weighInSearch)
        assertEquals(WeightHeroLine.None, vm.state.value.weightLine())

        // From the cache too: the blocks answered empty before, Garmin fails now.
        repo.blockError = GarminException.Network(IOException("offline"))
        val cached = viewModel(DetailMetric.Weight, repo)
        advanceUntilIdle()
        assertEquals(WeightHeroLine.None, cached.state.value.weightLine())

        // On a past day "the last 5 years" would not count from that day: the usual gap.
        val past = viewModel(DetailMetric.Weight, Repo(), date = today.minusDays(40))
        advanceUntilIdle()
        assertEquals(WeighInSearchState.None, past.state.value.weighInSearch)
        assertEquals(WeightHeroLine.Gap, past.state.value.weightLine())
    }

    @Test
    fun weightHeroFailsWithoutACacheAndRetryRunsOnlyTheSearch() = runTest(dispatcher) {
        val repo = Repo()
        repo.fake.weights = listOf(oldWeighIn)
        repo.blockError = GarminException.RateLimited(30)
        val vm = viewModel(DetailMetric.Weight, repo)
        advanceUntilIdle()
        // A failure is never "No weigh-ins": the account may have them.
        assertEquals(WeighInSearchState.Failed, vm.state.value.weighInSearch)
        assertEquals(WeightHeroLine.Failed, vm.state.value.weightLine())
        // A 429 stops the search at its first block.
        assertEquals(1, repo.blockCalls.size)

        repo.blockError = null
        val before = repo.fake.network.size
        vm.retryWeighInSearch()
        advanceUntilIdle()
        assertEquals(WeightHeroLine.WeighIn, vm.state.value.weightLine())
        val hero = MetricDetailMath.heroWeighIn(vm.state.value.weighIns, today)!!
        assertEquals(LocalDate.parse("2024-05-01"), hero.date)
        // Only the search's blocks went out again, never the history chunks.
        val retried = repo.fake.network.drop(before)
        assertTrue(retried.isNotEmpty())
        assertEquals(repo.blockCalls.drop(1).map { "weight/$it" }, retried)
        assertFalse(vm.state.value.historyLoading)
    }

    @Test
    fun weightHeroKeepsAPlaceholderWhileTheSearchRuns() = runTest(dispatcher) {
        val repo = Repo()
        repo.fake.weights = listOf(oldWeighIn)
        repo.blockGate = CompletableDeferred()
        val vm = viewModel(DetailMetric.Weight, repo)
        advanceUntilIdle()
        assertEquals(WeighInSearchState.Searching, vm.state.value.weighInSearch)
        assertEquals(WeightHeroLine.Loading, vm.state.value.weightLine())
        repo.blockGate!!.complete(Unit)
        advanceUntilIdle()
        assertEquals(WeightHeroLine.WeighIn, vm.state.value.weightLine())
    }

    @Test
    fun weightHistoryKeepsTheLastWeighInOfEachLocalDay() {
        val data = MetricDetailViewModel.fromWeighIns(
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
        val data = MetricDetailViewModel.fromMaxMet(days)
        val day = LocalDate.parse("2026-12-01")
        assertEquals(mapOf(day to 52.4), data.primary)
        assertEquals(mapOf(day to 48.6), data.secondary)
        assertEquals(mapOf(day to 52.0), data.display)
        assertEquals(mapOf(day to "RUNNING"), data.labels)
    }

    private companion object {
        fun ms(instant: String): Long = Instant.parse(instant).toEpochMilli()

        fun <T> decode(deserializer: DeserializationStrategy<T>, json: String): T =
            GarminJson.decodeFromString(deserializer, json)
    }
}
