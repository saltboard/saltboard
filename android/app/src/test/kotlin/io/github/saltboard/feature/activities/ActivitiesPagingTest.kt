// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activities

import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.activities.ActivityIndexStore
import io.github.saltboard.data.auth.SessionFence
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.ActivityType
import io.github.saltboard.data.repository.GarminLimits
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.testing.FakeClock
import io.github.saltboard.testing.FakeGarminRepository
import io.github.saltboard.testing.FakeOutings
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.time.LocalDate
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
import org.junit.Test

/**
 * Regression test of the Activities paging: pages of 20 by offset
 * until a short page, page boundaries without duplicates or gaps, the period's range sent to the
 * search, type filters that page on until a page of matches arrived (capped) and show each page's
 * matches while the later pages load, filter changes and
 * pull-to-refresh starting again at offset 0, and new activities merged at the top without
 * breaking the offsets of the next page.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ActivitiesPagingTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val today = LocalDate.parse("2026-12-05")
    private lateinit var dir: File
    private var now = 0L

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        dir = Files.createTempDirectory("saltboard-activities-paging").toFile()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        dir.deleteRecursively()
    }

    /** One list request as the ViewModel sent it. */
    private data class Request(val start: Int, val range: DateRange?, val refresh: Boolean)

    /**
     * The activity search over [all] (newest first), filtered by the requested range like Garmin
     * (unless [ignoresRange]). The local index's requests (pages of 100) fail, so the index stays
     * out of the way and every request comes from the list.
     */
    private class Search(val fake: FakeGarminRepository = FakeGarminRepository()) :
        GarminRepository by fake {
        var all: List<ActivityListItem> = emptyList()
        var ignoresRange = false
        var failNext: GarminException? = null

        /** Fails the request at this offset once. */
        var failAt: Pair<Int, GarminException>? = null

        /** While set, every request after the first page waits for it. */
        var laterPages: CompletableDeferred<Unit>? = null
        val requests = mutableListOf<Request>()

        override suspend fun activities(
            start: Int,
            limit: Int,
            range: DateRange?,
            activityType: String?,
            refresh: Boolean,
        ): List<ActivityListItem> {
            if (limit != GarminLimits.ACTIVITY_PAGE) {
                throw GarminException.Network(IOException("index not used here"))
            }
            requests += Request(start, range, refresh)
            failNext?.let {
                failNext = null
                throw it
            }
            if (start > 0) laterPages?.await()
            failAt?.takeIf { it.first == start }?.let {
                failAt = null
                throw it.second
            }
            val matching = all.filter { item ->
                ignoresRange || range == null || item.startLocalDateTime!!.toLocalDate() in range
            }
            return matching.drop(start).take(limit)
        }
    }

    private fun TestScope.viewModel(search: Search, filter: ActivityFilter = ActivityFilter()) =
        ActivitiesViewModel(
            search,
            ActivityIndexStore(search, File(dir, "index.json"), SessionFence(), dispatcher),
            FakeOutings(),
            initialFilter = filter,
            clock = FakeClock({ today }, { now }),
            compute = dispatcher,
        )

    private val ActivitiesViewModel.ids get() = state.value.items.map { it.activityId }

    @Test
    fun pagesOfTwentyByOffsetUntilAShortPage() = runTest(dispatcher) {
        val search = Search().apply { all = history(45) }
        val vm = viewModel(search)
        advanceUntilIdle()
        assertEquals((45L downTo 26L).toList(), vm.ids)
        assertFalse(vm.state.value.endReached)

        vm.loadMore()
        advanceUntilIdle()
        vm.loadMore()
        advanceUntilIdle()
        assertEquals((45L downTo 1L).toList(), vm.ids)
        assertTrue(vm.state.value.endReached)
        assertEquals(listOf(0, 20, 40), search.requests.map { it.start })

        vm.loadMore()
        advanceUntilIdle()
        assertEquals(3, search.requests.size)
    }

    @Test
    fun anExactMultipleOfThePageSizeEndsWithOneEmptyPage() = runTest(dispatcher) {
        val search = Search().apply { all = history(40) }
        val vm = viewModel(search)
        advanceUntilIdle()
        vm.loadMore()
        advanceUntilIdle()
        assertFalse(vm.state.value.endReached)
        vm.loadMore()
        advanceUntilIdle()
        assertTrue(vm.state.value.endReached)
        assertEquals((40L downTo 1L).toList(), vm.ids)
        assertEquals(listOf(0, 20, 40), search.requests.map { it.start })
    }

    @Test
    fun aPageThatShiftedOnTheServerAddsNoDuplicates() = runTest(dispatcher) {
        val search = Search().apply { all = history(30) }
        val vm = viewModel(search)
        advanceUntilIdle()
        // A new activity was uploaded: the second page now starts one row earlier.
        search.all = listOf(item(31, today, "running")) + search.all
        vm.loadMore()
        advanceUntilIdle()
        assertEquals((30L downTo 1L).toList(), vm.ids)
        assertTrue(vm.state.value.endReached)
    }

    @Test
    fun thePeriodGoesToTheSearchAndRowsOutsideItAreDropped() = runTest(dispatcher) {
        val november = DateRange(LocalDate.parse("2026-11-01"), LocalDate.parse("2026-11-30"))
        // Garmin filters by its own day boundaries: an activity next to the range can come back.
        val search = Search().apply {
            all = history(60)
            ignoresRange = true
        }
        val vm = viewModel(search, ActivityFilter(null, november))
        advanceUntilIdle()
        assertEquals(november, search.requests.single().range)
        // The first page held 5 to 1 December and 30 to 16 November: only November is shown.
        val days = vm.state.value.items.map { it.startLocalDateTime!!.toLocalDate() }
        assertEquals(15, days.size)
        assertTrue(days.all { it in november })
    }

    @Test
    fun aTypeFilterPagesOnUntilAPageOfMatchesArrived() = runTest(dispatcher) {
        // Every fifth activity is a wakesurf: four matches per page of 20.
        val search = Search().apply {
            all = history(100) { id -> if (id % 5 == 0L) "wakesurfing" else "walking" }
        }
        val vm = viewModel(search, ActivityFilter(types = setOf("wakesurfing")))
        advanceUntilIdle()
        assertEquals(listOf(0, 20, 40, 60, 80), search.requests.map { it.start })
        assertEquals(20, vm.state.value.items.size)
        assertTrue(vm.state.value.items.all { it.typeKey == "wakesurfing" })
        assertFalse(vm.state.value.endReached)

        vm.loadMore()
        advanceUntilIdle()
        assertEquals(100, search.requests.last().start)
        assertTrue(vm.state.value.endReached)
        assertEquals(20, vm.state.value.items.size)
    }

    @Test
    fun aTypeFilterWithoutMatchesStopsAfterTenPagesPerLoad() = runTest(dispatcher) {
        val search = Search().apply { all = history(500) { "walking" } }
        val vm = viewModel(search, ActivityFilter(types = setOf("wakesurfing")))
        advanceUntilIdle()
        val starts = search.requests.map { it.start }
        assertEquals("${vm.state.value}", (0 until 200 step 20).toList(), starts)
        assertTrue("${vm.state.value}", vm.state.value.items.isEmpty())
        assertFalse("${vm.state.value}", vm.state.value.endReached)

        vm.loadMore()
        advanceUntilIdle()
        val more = search.requests.map { it.start }
        assertEquals("${vm.state.value}", (0 until 400 step 20).toList(), more)
    }

    @Test
    fun rowsFromTheFirstPageAppearBeforeLaterPagesFinish() = runTest(dispatcher) {
        // Every fifth activity is a wakesurf: four matches per page of 20.
        val gate = CompletableDeferred<Unit>()
        val search = Search().apply {
            all = history(100) { id -> if (id % 5 == 0L) "wakesurfing" else "walking" }
            laterPages = gate
        }
        val vm = viewModel(search, ActivityFilter(types = setOf("wakesurfing")))
        advanceUntilIdle()
        // The second page is still on its way: the first page's matches show, the footer below.
        assertEquals(listOf(0, 20), search.requests.map { it.start })
        assertEquals(listOf(100L, 95L, 90L, 85L), vm.ids)
        assertFalse(vm.state.value.isLoading)
        assertTrue(vm.state.value.isLoadingMore)
        assertFalse(vm.state.value.endReached)

        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(listOf(0, 20, 40, 60, 80), search.requests.map { it.start })
        assertEquals((100L downTo 5L step 5).toList(), vm.ids)
        assertFalse(vm.state.value.isLoadingMore)
    }

    @Test
    fun aFirstPageWithoutMatchesKeepsTheSkeleton() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val search = Search().apply {
            all = history(100) { id -> if (id <= 70L && id % 5 == 0L) "wakesurfing" else "walking" }
            laterPages = gate
        }
        val vm = viewModel(search, ActivityFilter(types = setOf("wakesurfing")))
        advanceUntilIdle()
        // Never the "no matching activities" state while the load goes on.
        assertTrue(vm.state.value.items.isEmpty())
        assertTrue(vm.state.value.isLoading)
        assertFalse(vm.state.value.isLoadingMore)
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(14, vm.state.value.items.size)
        assertFalse(vm.state.value.isLoading)
    }

    @Test
    fun aNewFilterDuringAFilteredLoadCancelsItsLaterPages() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        val search = Search().apply {
            all = history(100) { id -> if (id % 5 == 0L) "wakesurfing" else "walking" }
            laterPages = gate
        }
        val vm = viewModel(search, ActivityFilter(types = setOf("wakesurfing")))
        advanceUntilIdle()
        assertEquals(4, vm.state.value.items.size)
        search.laterPages = null

        vm.clearTypes()
        advanceUntilIdle()
        gate.complete(Unit)
        advanceUntilIdle()
        // The old load's waiting second page never answers into the list; the new one starts at 0.
        assertEquals(listOf(0, 20, 0), search.requests.map { it.start })
        assertEquals((100L downTo 81L).toList(), vm.ids)
        assertFalse(vm.state.value.isLoadingMore)
    }

    @Test
    fun a429OnALaterPageKeepsTheShownRowsAndTheNextLoadContinuesAfterThem() = runTest(dispatcher) {
        val search = Search().apply {
            all = history(100) { id -> if (id % 5 == 0L) "wakesurfing" else "walking" }
            failAt = 40 to GarminException.RateLimited(600)
        }
        val vm = viewModel(search, ActivityFilter(types = setOf("wakesurfing")))
        advanceUntilIdle()
        assertEquals((100L downTo 65L step 5).toList(), vm.ids)
        assertTrue(vm.state.value.error is GarminException.RateLimited)
        assertFalse(vm.state.value.isLoadingMore)
        assertEquals(listOf(0, 20, 40), search.requests.map { it.start })

        // No page is fetched twice: the next load asks for the failed page again, then on.
        vm.loadMore()
        advanceUntilIdle()
        assertEquals(listOf(0, 20, 40, 40, 60, 80, 100), search.requests.map { it.start })
        assertEquals((100L downTo 5L step 5).toList(), vm.ids)
    }

    @Test
    fun aNewFilterStartsAgainAtOffsetZeroWithItsRange() = runTest(dispatcher) {
        val search = Search().apply { all = history(45) }
        val vm = viewModel(search)
        advanceUntilIdle()
        vm.loadMore()
        advanceUntilIdle()
        search.requests.clear()

        vm.setPeriod(ActivityPeriod.ThisWeek)
        advanceUntilIdle()
        val week = DateRange.isoWeek(today)
        assertEquals(listOf(Request(0, week, refresh = false)), search.requests)
        assertTrue(vm.state.value.items.all { it.startLocalDateTime!!.toLocalDate() in week })
        assertTrue(vm.state.value.endReached)
    }

    @Test
    fun pullToRefreshBypassesTheCacheForTheLaterPagesToo() = runTest(dispatcher) {
        val search = Search().apply { all = history(45) }
        val vm = viewModel(search)
        advanceUntilIdle()
        search.requests.clear()

        vm.refresh()
        advanceUntilIdle()
        vm.loadMore()
        advanceUntilIdle()
        assertEquals(
            listOf(Request(0, null, refresh = true), Request(20, null, refresh = true)),
            search.requests,
        )
        assertEquals((45L downTo 6L).toList(), vm.ids)
    }

    @Test
    fun newActivitiesAreMergedAtTheTopAndTheNextPageContinuesWithoutAGap() = runTest(dispatcher) {
        val search = Search().apply { all = history(45) }
        val vm = viewModel(search)
        advanceUntilIdle()
        vm.loadMore()
        advanceUntilIdle()
        assertEquals(40, vm.state.value.items.size)

        search.all = listOf(item(47, today, "running"), item(46, today, "running")) + search.all
        now = 6 * 60_000L
        vm.refreshIfStale()
        advanceUntilIdle()
        assertEquals(listOf(47L, 46L) + (45L downTo 6L).toList(), vm.ids)
        assertFalse(vm.state.value.revalidating)

        vm.loadMore()
        advanceUntilIdle()
        assertEquals(42, search.requests.last().start)
        assertEquals((47L downTo 1L).toList(), vm.ids)
        assertTrue(vm.state.value.endReached)
    }

    @Test
    fun aFailedNextPageKeepsTheRowsAndCanBeRetried() = runTest(dispatcher) {
        val search = Search().apply { all = history(45) }
        val vm = viewModel(search)
        advanceUntilIdle()
        search.failNext = GarminException.Network(IOException("offline"))
        vm.loadMore()
        advanceUntilIdle()
        assertEquals(20, vm.state.value.items.size)
        assertTrue(vm.state.value.error is GarminException.Network)
        assertFalse(vm.state.value.isLoadingMore)

        vm.loadMore()
        advanceUntilIdle()
        assertEquals(40, vm.state.value.items.size)
        assertEquals(listOf(0, 20, 20), search.requests.map { it.start })
    }

    @Test
    fun anAuthErrorOnTheNextPageShowsNoErrorBecauseTheSessionSignsOut() = runTest(dispatcher) {
        // The executor reports the lost login to SessionManager; the list shows no error card.
        val search = Search().apply { all = history(45) }
        val vm = ActivitiesViewModel(
            search,
            ActivityIndexStore(search, File(dir, "index.json"), SessionFence(), dispatcher),
            FakeOutings(),
            initialFilter = ActivityFilter(),
            clock = FakeClock({ today }, { now }),
            compute = dispatcher,
        )
        advanceUntilIdle()
        search.failNext = GarminException.Unauthorized()
        vm.loadMore()
        advanceUntilIdle()
        assertNull(vm.state.value.error)
    }

    private fun history(
        count: Int,
        type: (Long) -> String = {
            "running"
        },
    ): List<ActivityListItem> = (0 until count).map { i ->
        val id = (count - i).toLong()
        item(id, today.minusDays(i.toLong()), type(id))
    }

    private companion object {
        fun item(id: Long, day: LocalDate, type: String) = ActivityListItem(
            activityId = id,
            startTimeLocal = "$day 08:00:00",
            activityType = ActivityType(typeKey = type),
        )
    }
}
