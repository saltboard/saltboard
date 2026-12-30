// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.metricdetail

import io.github.saltboard.core.metric.CompositionMetric
import io.github.saltboard.core.metric.DetailMetric
import io.github.saltboard.core.metric.DetailRange
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.WeightEntry
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.request.CacheOnlyRequest
import io.github.saltboard.data.request.QuietRequest
import io.github.saltboard.testing.FakeClock
import io.github.saltboard.testing.FakeGarminRepository
import io.github.saltboard.testing.MainDispatcherRule
import io.github.saltboard.testing.answer
import io.github.saltboard.testing.garminRepository
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Collections
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * The days just before a history block that Weight's average line counts (docs/ux-metric-detail.md
 * "Weight"): which are read, with how many requests, and that the line alone uses them. On [today]
 * the range 30D starts on the first day of a block. Synthetic data only.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class WeightAverageDaysTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @get:Rule
    val mainDispatcher = MainDispatcherRule(dispatcher)

    private val today = LocalDate.parse("2027-01-16")
    private val block = LocalDate.parse("2026-12-18")
    private val clock =
        FakeClock({ today }, { Instant.parse("2027-01-16T14:00:00Z").toEpochMilli() })

    /** The request of the block, cut at today, and the one of the 13 days before it. */
    private val blockKey = "weight/$block..$today"
    private val beforeKey = "weight/2026-12-05..2026-12-17"

    /** Counts what the average line asks Garmin for, answered or not. */
    private class Repo(val fake: FakeGarminRepository = FakeGarminRepository()) :
        GarminRepository by fake {
        val asked = mutableListOf<DateRange>()

        /** For each of [asked], whether it was a quiet read. */
        val quiet = mutableListOf<Boolean>()

        override suspend fun weighIns(range: DateRange, refresh: Boolean): List<WeightEntry> {
            if (currentCoroutineContext()[CacheOnlyRequest] == null) {
                asked += range
                quiet += currentCoroutineContext()[QuietRequest] != null
            }
            return fake.weighIns(range, refresh)
        }
    }

    private fun weighIn(day: LocalDate, kg: Double) = WeightEntry(
        calendarDate = "$day",
        date = day.atTime(7, 0).toInstant(ZoneOffset.UTC).toEpochMilli(),
        weight = kg * 1000,
        bodyFat = 25.0,
    )

    /** 83 kg on the four days before the block, 80 kg on its first four days. */
    private fun repo() = Repo().apply {
        fake.weights = (1L..4L).map { weighIn(block.minusDays(it), 83.0) } +
            (0L..3L).map { weighIn(block.plusDays(it), 80.0) }
    }

    private fun viewModel(repo: GarminRepository, range: DetailRange = DetailRange.D30) =
        MetricDetailViewModel(DetailMetric.Weight, today, range, repo, clock = clock)

    private fun MetricDetailUiState.shown() = weightHistory(CompositionMetric.Weight)

    private fun MetricDetailUiState.averages() =
        shown().line.flatten().associate { it.date to it.value }

    @Test
    fun aRangeOnTheFirstDayOfABlockAveragesTheReadingsBeforeIt() = runTest(dispatcher) {
        val repo = repo()
        val state = viewModel(repo).run {
            advanceUntilIdle()
            state.value
        }
        assertEquals(listOf(blockKey, beforeKey), repo.fake.network)
        assertEquals(listOf(true), repo.quiet)
        assertEquals((4 * 83.0 + 80.0) / 5, state.averages().getValue(block), 1e-9)
        assertEquals(4, state.averages().size)
        assertTrue(state.isAverageRead())
        // Everything else stays on the range.
        assertEquals((0L..3L).map { block.plusDays(it) }, state.shown().values.keys.toList())
        assertEquals(RangeStats(80.0, 80.0, 80.0), state.shown().stats)
        assertTrue(state.history.primary.keys.none { it.isBefore(block) })
        assertTrue(state.weighIns.none { it.localDate!!.isBefore(block) })
        assertEquals(setOf(block), state.readBlocks)
        // Body fat has the same days, and pounds are converted before the block too.
        val fat = state.weightHistory(CompositionMetric.BodyFat)
        assertEquals(block, fat.line.flatten().first().date)
        val pounds = state.inUnits(UnitSystem.Imperial).averages().getValue(block)
        val factor = DetailMetric.Weight.displayFactor(UnitSystem.Imperial)
        assertEquals(state.averages().getValue(block) * factor, pounds, 1e-9)
    }

    @Test
    fun onlyTheMissingDaysAreRead() = runTest(dispatcher) {
        // The first weigh-in on the sixth day: its average starts eight days before the block.
        val later = Repo().apply {
            fake.weights = listOf(5L, 20L).map { weighIn(block.plusDays(it), 80.0) }
        }
        viewModel(later)
        advanceUntilIdle()
        assertEquals(listOf(DateRange(block.minusDays(8), block.minusDays(1))), later.asked)
        // From the 14th day on every average lies in the block; fewer than two weigh-ins are no
        // line, whatever lies before them, so that is known at once.
        for (days in listOf(listOf(13L, 14L), listOf(0L), emptyList())) {
            val none = Repo().apply {
                fake.weights = days.map { weighIn(block.plusDays(it), 80.0) }
            }
            val vm = viewModel(none)
            advanceUntilIdle()
            assertEquals(emptyList<DateRange>(), none.asked)
            assertTrue(vm.state.value.isAverageRead())
        }
    }

    @Test
    fun rangesThatReadTheBlockBeforeAskForNothingMore() = runTest(dispatcher) {
        for (range in listOf(DetailRange.D7, DetailRange.D90, DetailRange.Y1)) {
            val repo = repo().apply { fake.weights += weighIn(today, 80.0) }
            viewModel(repo, range)
            advanceUntilIdle()
            assertEquals("$range", emptyList<DateRange>(), repo.asked)
        }
    }

    @Test
    fun aFailureLeavesTheLineWithoutAMessageOrARetry() = runTest(dispatcher) {
        val failures =
            listOf(GarminException.RateLimited(30), GarminException.Network(IOException("offline")))
        for (failure in failures) {
            val repo = repo()
            repo.fake.errors[beforeKey] = failure
            val vm = viewModel(repo)
            advanceUntilIdle()
            val state = vm.state.value
            assertEquals("one try", 1, repo.asked.size)
            // The averages of the range's own readings, from the third on.
            assertEquals(
                mapOf(block.plusDays(2) to 80.0, block.plusDays(3) to 80.0),
                state.averages(),
            )
            assertEquals(0, state.failedChunks)
            assertNull(state.error)
            assertNull(state.refreshError)
            assertFalse(state.historyLoading)
            assertTrue(MetricDetailMath.isRangeRead(state))
            // Nobody knows whether the weigh-ins give a line, so no text says that they do not.
            assertFalse(state.isAverageRead())

            // The next load tries once more.
            repo.fake.errors.clear()
            vm.refresh()
            advanceUntilIdle()
            assertEquals(2, repo.asked.size)
            assertTrue(vm.state.value.isAverageRead())
            // Settled days: a later pull does not read them again.
            vm.refresh()
            advanceUntilIdle()
            assertEquals(2, repo.asked.size)
        }
    }

    @Test
    fun theCardDoesNotWaitForTheDays() = runTest(dispatcher) {
        val repo = repo()
        val gate = CompletableDeferred<Unit>()
        repo.fake.held[beforeKey] = gate
        val vm = viewModel(repo)
        advanceUntilIdle()
        assertFalse(vm.state.value.historyLoading)
        assertFalse(vm.state.value.revalidating)
        assertEquals(4, vm.state.value.shown().values.size)
        assertEquals(2, vm.state.value.averages().size)
        assertFalse(vm.state.value.isAverageRead())
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(4, vm.state.value.averages().size)
    }

    @Test
    fun cachedDaysAreDrawnWithTheBlockAndNotAskedForAgain() = runTest(dispatcher) {
        val repo = repo()
        viewModel(repo)
        advanceUntilIdle()
        val requests = repo.fake.network.toList()
        val gate = CompletableDeferred<Unit>()
        repo.fake.held[blockKey] = gate
        val vm = viewModel(repo)
        val states = mutableListOf<MetricDetailUiState>()
        backgroundScope.launch(dispatcher) { vm.state.toList(states) }
        gate.complete(Unit)
        advanceUntilIdle()
        val drawn = states.filter { it.shown().values.isNotEmpty() }
        assertTrue(drawn.isNotEmpty())
        // The line never moves.
        assertEquals(1, drawn.map { it.averages() }.distinct().size)
        assertEquals(4, drawn.first().averages().size)
        assertEquals(requests, repo.fake.network)
    }

    @Test
    fun theDaysNeverPassForTheWholeBlock() = runTest(dispatcher) {
        val repo = repo().apply { fake.weights += weighIn(block.minusDays(40), 84.0) }
        val vm = viewModel(repo)
        advanceUntilIdle()
        val before = vm.state.value.averages()
        vm.setRange(DetailRange.D90)
        advanceUntilIdle()
        assertEquals("weight/2025-12-18..2026-12-17", repo.fake.network.last())
        assertEquals(9, vm.state.value.shown().values.size)
        assertNull(vm.state.value.daysBeforeBlocks())
        vm.setRange(DetailRange.D30)
        advanceUntilIdle()
        assertEquals(before, vm.state.value.averages())
        assertEquals(1, repo.asked.size)
    }

    @Test
    fun aSwipeToALaterDayReadsNothingMore() = runTest(dispatcher) {
        val tomorrow = today.plusDays(1)
        val repo = repo()
        val vm = MetricDetailViewModel(
            DetailMetric.Weight,
            today,
            DetailRange.D30,
            repo,
            clock = FakeClock({ tomorrow }),
        )
        advanceUntilIdle()
        assertEquals(1, repo.asked.size)
        vm.showDate(tomorrow)
        assertTrue(vm.state.value.isAverageRead())
        advanceUntilIdle()
        assertEquals(1, repo.asked.size)
        // The day before needs the block before itself.
        vm.showDate(today.minusDays(1))
        advanceUntilIdle()
        assertEquals(1, repo.asked.size)
        assertEquals(2, vm.state.value.readBlocks.size)
    }

    @Test
    fun noOtherMetricReadsThem() = runTest(dispatcher) {
        for (metric in DetailMetric.entries - DetailMetric.Weight) {
            val repo = repo()
            val vm = MetricDetailViewModel(metric, today, DetailRange.D30, repo, clock = clock)
            advanceUntilIdle()
            assertEquals("$metric", emptyList<DateRange>(), repo.asked)
            val values = HistoryData(mapOf(block to 1.0, block.plusDays(1) to 1.0))
            assertNull(vm.state.value.copy(history = values).daysBeforeBlocks())
        }
    }

    /**
     * Over the real repository, whose requests are aligned buckets of 28 days: wherever in the
     * first 13 days of the block the range starts, at most one more, and none of them again when
     * the block before is read.
     */
    @Test
    fun theDaysCostAtMostOneRequest() = runBlocking {
        val extra = (0L..12L).map { offset ->
            val paths = Collections.synchronizedList(mutableListOf<String>())
            val repository = garminRepository(clock) { request ->
                paths += request.url.encodedPath
                request.answer(200, """{"dailyWeightSummaries":[]}""".toResponseBody())
            }
            repository.weightHistory(DateRange(block, today))
            val chart = paths.size
            val from = block.plusDays(offset).minusDays(13)
            val days = DateRange(from, block.minusDays(1))
            repository.quietly { repository.averageDays(days) }
            val requests = paths.size - chart
            repository.weightHistory(DateRange(block.minusDays(365), block.minusDays(1)))
            assertEquals("no request twice", paths.distinct(), paths.toList())
            requests
        }
        assertEquals(1, extra.max())
        // The day before the block shares its bucket with the block's first day.
        assertEquals(0, extra.last())
    }
}
