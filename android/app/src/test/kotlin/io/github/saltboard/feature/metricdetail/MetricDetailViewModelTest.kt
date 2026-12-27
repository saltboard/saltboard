// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.metric.NightMinutes
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.BodyBatteryDay
import io.github.saltboard.data.model.DailySleep
import io.github.saltboard.data.model.DailySummary
import io.github.saltboard.data.model.HeartRateDay
import io.github.saltboard.data.model.HrvDay
import io.github.saltboard.testing.FakeClock
import io.github.saltboard.testing.MainDispatcherRule
import java.io.IOException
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
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/**
 * The metric detail screen's Day card: the Day chart of each metric from Garmin's intraday answers
 * (local hours, dropped gaps, events in the device zone), the Sleep coach, a failed Day chart that
 * keeps the history, and a pull that keeps the Day card on screen. The history is in
 * [MetricDetailHistoryTest]. Synthetic data only.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MetricDetailViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @get:Rule
    val mainDispatcher = MainDispatcherRule(dispatcher)

    private val today = LocalDate.parse("2026-12-05")

    /** Every state from now on. */
    private fun TestScope.record(vm: MetricDetailViewModel): List<MetricDetailUiState> {
        val states = mutableListOf<MetricDetailUiState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.toList(states) }
        return states
    }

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

    // ------------------------------------------------------------------ Day charts

    @Test
    fun heartRateIsDrawnInLocalHoursWithoutGapsOrOtherDays() = runTest(dispatcher) {
        val repo = MetricDetailFakeRepo()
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
        val repo = MetricDetailFakeRepo()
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
        val repo = MetricDetailFakeRepo()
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
        val repo = MetricDetailFakeRepo()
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
        val repo = MetricDetailFakeRepo()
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
        val repo = MetricDetailFakeRepo()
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
            NightMinutes(450, deep = 90, light = 240, rem = 120, awake = 15),
            chart.minutes,
        )
        // The "Local" timestamps are wall-clock times already: no zone shift.
        assertEquals(LocalTime.of(23, 15), chart.bedtime)
        assertEquals(LocalTime.of(7, 5), chart.wake)
        assertEquals(480, chart.needMinutes)
    }

    @Test
    fun sleepCoachShowsTonightFromTheSameResponse() = runTest(dispatcher) {
        val repo = MetricDetailFakeRepo()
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
        val repo = MetricDetailFakeRepo()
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
        val repo = MetricDetailFakeRepo()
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
        val repo = MetricDetailFakeRepo()
        val vm = viewModel(DetailMetric.Steps, repo)
        advanceUntilIdle()
        assertNull(vm.state.value.dayChart)
        assertFalse(vm.state.value.dayLoading)
        assertEquals(0, repo.dayCalls)
        assertFalse(vm.state.value.historyLoading)
    }

    @Test
    fun aFailedDayChartKeepsTheHistory() = runTest(dispatcher) {
        val repo = MetricDetailFakeRepo()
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
        val repo = MetricDetailFakeRepo()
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
        val repo = MetricDetailFakeRepo()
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
        val repo = MetricDetailFakeRepo()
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
        val repo = MetricDetailFakeRepo()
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
}
