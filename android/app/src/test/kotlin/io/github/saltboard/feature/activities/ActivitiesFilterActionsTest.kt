// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activities

import io.github.saltboard.core.metric.ActivityGroup
import io.github.saltboard.core.time.DateRange
import io.github.saltboard.data.activities.ActivityIndexStore
import io.github.saltboard.data.auth.SessionFence
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.ActivityType
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.testing.FakeClock
import io.github.saltboard.testing.FakeGarminRepository
import io.github.saltboard.testing.FakeOutings
import io.github.saltboard.testing.MainDispatcherRule
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.time.LocalDate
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
import org.junit.rules.TemporaryFolder

/**
 * The Activities filter actions (docs/product.md, docs/ux-period-navigation.md §6): chips toggle
 * groups and types, the period sheet sets a range, Clear resets; the choice is remembered for the
 * next visit. A failing list
 * shows its error.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ActivitiesFilterActionsTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @get:Rule
    val mainDispatcher = MainDispatcherRule(dispatcher)

    @get:Rule
    val folder = TemporaryFolder()

    private val today = LocalDate.parse("2026-12-05")
    private val dir get() = folder.root
    private lateinit var savedMemory: ActivityFilter

    @Before
    fun setUp() {
        savedMemory = ActivityFilterMemory.last
        ActivityFilterMemory.last = ActivityFilter()
    }

    @After
    fun tearDown() {
        ActivityFilterMemory.last = savedMemory
    }

    /** Lists a run and a ride; [failure] makes every list call fail. */
    private class TwoSports(val fake: FakeGarminRepository = FakeGarminRepository()) :
        GarminRepository by fake {
        var failure: Exception? = null

        override suspend fun activities(
            start: Int,
            limit: Int,
            range: DateRange?,
            activityType: String?,
            refresh: Boolean,
        ): List<ActivityListItem> {
            failure?.let { throw it }
            if (start > 0) return emptyList()
            return listOf(
                ActivityListItem(
                    activityId = 2,
                    activityType = ActivityType(typeKey = "road_biking"),
                    startTimeLocal = "2026-12-04 08:00:00",
                ),
                ActivityListItem(
                    activityId = 1,
                    activityType = ActivityType(typeKey = "running"),
                    startTimeLocal = "2026-12-03 07:00:00",
                ),
            )
        }
    }

    /** Filters handed to the store for the next launch, in order. */
    private val stored = mutableListOf<ActivityFilter>()

    private fun TestScope.viewModel(
        repo: GarminRepository,
        initialFilter: ActivityFilter? = null,
    ) = ActivitiesViewModel(
        repo,
        ActivityIndexStore(repo, File(dir, "index.json"), SessionFence(), dispatcher),
        FakeOutings(),
        initialFilter = initialFilter,
        storeFilter = { stored += it },
        clock = FakeClock({ today }, { 0L }),
        compute = dispatcher,
    )

    @Test
    fun chipsChangeAndRememberTheFilter() = runTest(dispatcher) {
        val vm = viewModel(TwoSports())
        advanceUntilIdle()

        vm.toggleGroup(ActivityGroup.Run)
        advanceUntilIdle()
        assertEquals(setOf(ActivityGroup.Run), vm.state.value.filter.groups)
        assertEquals(setOf(ActivityGroup.Run), ActivityFilterMemory.last.groups)

        vm.toggleType("running")
        advanceUntilIdle()
        assertEquals(setOf("running"), vm.state.value.filter.types)

        vm.clearTypes()
        advanceUntilIdle()
        assertTrue(vm.state.value.filter.groups.isEmpty())
        assertTrue(vm.state.value.filter.types.isEmpty())

        vm.setPeriod(ActivityPeriod.ThisMonth)
        advanceUntilIdle()
        assertEquals(ActivityPeriod.ThisMonth, vm.state.value.filter.period)

        vm.toggleGroup(ActivityGroup.Bike)
        vm.clearAll()
        advanceUntilIdle()
        assertEquals(ActivityFilter(), vm.state.value.filter)
        assertNull(ActivityFilterMemory.last.period)
    }

    /** A chip shows its sport alone; the shown one, or "All", brings every sport back. */
    @Test
    fun aSportsChipShowsItAloneAndTheShownOneEverySport() = runTest(dispatcher) {
        val vm = viewModel(TwoSports())
        advanceUntilIdle()
        vm.setPeriod(ActivityPeriod.ThisMonth)
        vm.toggleGroup(ActivityGroup.Run)
        vm.toggleType("hiking")

        vm.showSport(ActivityGroup.Bike)
        val filter = vm.state.value.filter
        assertEquals(setOf(ActivityGroup.Bike), filter.groups)
        assertTrue(filter.types.isEmpty())
        assertEquals(ActivityPeriod.ThisMonth, filter.period)

        vm.showSport(ActivityGroup.Bike)
        assertFalse(vm.state.value.filter.hasTypes)
        vm.showSport(ActivityGroup.Run)
        vm.showSport(null)
        assertEquals(ActivityFilter(period = ActivityPeriod.ThisMonth), vm.state.value.filter)
    }

    @Test
    fun theTabStoresEachFilterChangeForTheNextLaunch() = runTest(dispatcher) {
        val vm = viewModel(TwoSports())
        advanceUntilIdle()

        vm.toggleGroup(ActivityGroup.Run)
        vm.setPeriod(ActivityPeriod.Year(2025))
        advanceUntilIdle()

        assertEquals(2, stored.size)
        assertEquals(ActivityPeriod.Year(2025), stored.last().period)
        // The store keeps only the relative part (ActivityFilterPersistence).
        val encoded = ActivityFilterPersistence.encode(stored.last())
        assertNull(ActivityFilterPersistence.decode(encoded).period)
    }

    @Test
    fun aListPushedFromWeekOrMonthStoresNothing() = runTest(dispatcher) {
        val vm = viewModel(TwoSports(), initialFilter = ActivityFilter(ActivityGroup.Run, null))
        advanceUntilIdle()

        vm.toggleGroup(ActivityGroup.Bike)
        advanceUntilIdle()

        assertTrue(stored.isEmpty())
        assertEquals(ActivityFilter(), ActivityFilterMemory.last)
    }

    @Test
    fun aFailingListShowsItsError() = runTest(dispatcher) {
        val repo = TwoSports().apply { failure = GarminException.Network(IOException("offline")) }
        val vm = viewModel(repo)
        advanceUntilIdle()
        assertTrue(vm.state.value.error is GarminException.Network)
        assertTrue(vm.state.value.items.isEmpty())

        // A non-Garmin failure is reported as unexpected.
        repo.failure = IllegalStateException("synthetic")
        vm.refresh()
        advanceUntilIdle()
        assertTrue(vm.state.value.error is GarminException.Unexpected)
    }
}
