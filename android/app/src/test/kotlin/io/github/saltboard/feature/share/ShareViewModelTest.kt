// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import androidx.lifecycle.viewModelScope
import io.github.saltboard.core.metric.SessionSport
import io.github.saltboard.data.auth.SessionFence
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.json.GarminJson
import io.github.saltboard.data.json.decodeGarmin
import io.github.saltboard.data.model.Activity
import io.github.saltboard.data.model.ActivityDetails
import io.github.saltboard.data.model.ActivitySummary
import io.github.saltboard.data.model.ActivityType
import io.github.saltboard.data.prefs.DataStoreShareOptionsStore
import io.github.saltboard.data.prefs.ShareOptionsStore
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.testing.FakeActivityExtras
import io.github.saltboard.testing.FakeGarminRepository
import io.github.saltboard.testing.FakeOutings
import io.github.saltboard.testing.FakeShareExporter
import io.github.saltboard.testing.TestContext
import io.github.saltboard.testing.finish
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The Share screen's ViewModel (docs/ux-activity-extras.md 3): loads the activity from the caches,
 * hides the map choice without GPS, remembers the options per sport and swaps secondary metrics.
 * Synthetic fixtures only.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ShareViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun fixture(name: String): String =
        requireNotNull(javaClass.classLoader?.getResource("fixtures/$name")) {
            "missing $name"
        }.readText()

    private val wakesurf: Activity by lazy {
        GarminJson.decodeGarmin(
            Activity.serializer(),
            fixture("activity_summary_wakesurfing.json"),
        )!!
    }

    private val track: ActivityDetails by lazy {
        GarminJson.decodeGarmin(
            ActivityDetails.serializer(),
            fixture("activity_details_wakesurfing.json"),
        )!!
    }

    /** A run with many metrics, so there is something to swap in. */
    private val run = Activity(
        activityId = 11L,
        activityName = "Morning run",
        activityTypeDTO = ActivityType(typeKey = "running"),
        summaryDTO = ActivitySummary(
            startTimeLocal = "2031-03-05 06:41:00",
            distance = 7320.0,
            duration = 3712.0,
            averageMovingSpeed = 1000.0 / 481.0,
            averageHR = 148.0,
            maxHR = 169.0,
            elevationGain = 41.0,
            calories = 574.0,
            averageRunCadence = 171.0,
        ),
    )

    /** Answers the activity and its details from memory, or throws [error]. */
    private class ShareRepository(
        var activity: Activity?,
        var details: ActivityDetails?,
        val fake: FakeGarminRepository = FakeGarminRepository(),
    ) : GarminRepository by fake {
        var error: GarminException? = null

        override suspend fun activity(id: Long, refresh: Boolean): Activity? {
            error?.let { throw it }
            return activity
        }

        override suspend fun activityDetails(id: Long, refresh: Boolean): ActivityDetails? = details
    }

    private val store = DataStoreShareOptionsStore(TestContext.shared, SessionFence())

    private val created = mutableListOf<ShareViewModel>()

    /** Runs [body], then ends every ViewModel it made (their DataStore work runs on real threads). */
    private fun test(body: suspend TestScope.() -> Unit) = runTest(dispatcher) {
        try {
            body()
        } finally {
            created.forEach { it.finish() }
            created.clear()
        }
    }

    private fun TestScope.viewModel(repo: ShareRepository) = ShareViewModel(
        activityId = 7L,
        repository = repo,
        runsStore = FakeActivityExtras(),
        optionsStore = store,
        exporter = FakeShareExporter(),
        outings = FakeOutings(),
    ).also { created += it }

    private suspend fun ShareViewModel.loaded(): ShareUiState =
        state.first { it.content != null || it.failed }

    @Test
    fun activityWithGpsOffersTheMap() = test {
        val vm = viewModel(ShareRepository(wakesurf, track))
        val s = vm.loaded()
        val content = s.content!!
        assertTrue(content.hasTrack)
        assertEquals(SessionSport.WaterSport, content.sport)
        assertEquals(ShareMapMode.Map, s.options.mapMode)
        assertFalse(s.failed)
    }

    /** "Surf mode" and "Show Saltboard" are app settings: read into the state, stored on a tap. */
    @Test
    fun surfModeAndBrandFollowTheSettingsAndAreStored() = test {
        val surfMode = MutableStateFlow(false)
        val showBrand = MutableStateFlow(true)
        val vm = ShareViewModel(
            activityId = 7L,
            repository = ShareRepository(wakesurf, track),
            runsStore = FakeActivityExtras(),
            optionsStore = store,
            exporter = FakeShareExporter(),
            outings = FakeOutings(),
            surfMode = surfMode,
            saveSurfMode = { surfMode.value = it },
            showBrand = showBrand,
            saveShowBrand = { showBrand.value = it },
        ).also { created += it }
        assertFalse(vm.loaded().surfMode)
        assertTrue(vm.state.value.showBrand)

        vm.setSurfMode(true)
        vm.setShowBrand(false)
        advanceUntilIdle()
        assertTrue(surfMode.value)
        assertFalse(showBrand.value)
        assertTrue(vm.state.value.surfMode)
        assertFalse(vm.state.value.showBrand)
    }

    @Test
    fun withoutGpsThereIsNoMapToChoose() = test {
        val vm = viewModel(ShareRepository(wakesurf.copy(activityId = 8L), null))
        val s = vm.loaded()
        assertFalse(s.content!!.hasTrack)
        assertEquals(ShareMapMode.None, s.options.mapMode)
    }

    @Test
    fun missingActivityFails() = test {
        val vm = viewModel(ShareRepository(null, null))
        val s = vm.loaded()
        assertTrue(s.failed)
        assertNull(s.content)
        // Nothing to remember without a sport.
        vm.update { it.copy(style = ShareStyle.Lagoon) }
        assertEquals(ShareStyle.Sunset, vm.state.value.options.style)
    }

    @Test
    fun aRejectedKeyShowsNoErrorBecauseTheSessionSignsOut() = test {
        // The executor reports the lost login to SessionManager; the screen only stays quiet.
        val repo = ShareRepository(wakesurf, track).apply {
            error =
                GarminException.InvalidApiKey(401)
        }
        val vm = ShareViewModel(
            activityId = 7L,
            repository = repo,
            runsStore = FakeActivityExtras(),
            optionsStore = store,
            exporter = FakeShareExporter(),
            outings = FakeOutings(),
        ).also { created += it }
        advanceUntilIdle()
        assertNull(vm.state.value.content)
        assertFalse(vm.state.value.failed)
    }

    /** Holds every load until it is cancelled, and records the cancellation. */
    private class HeldOptionsStore : ShareOptionsStore {
        val loading = CompletableDeferred<Unit>()
        var loadCancelled = false

        override suspend fun load(sport: String): String? {
            loading.complete(Unit)
            try {
                awaitCancellation()
            } finally {
                loadCancelled = true
            }
        }

        override suspend fun save(sport: String, encoded: String) = Unit

        override suspend fun wipe() = Unit
    }

    @Test
    fun closingTheScreenDuringTheOptionsLoadCancelsTheJob() = test {
        val options = HeldOptionsStore()
        val repo = ShareRepository(wakesurf, track)
        val vm = ShareViewModel(
            activityId = 7L,
            repository = repo,
            runsStore = FakeActivityExtras(),
            optionsStore = options,
            exporter = FakeShareExporter(),
            outings = FakeOutings(),
        ).also { created += it }
        advanceUntilIdle()
        assertTrue(options.loading.isCompleted)
        // The load, and the job that follows the joined sessions.
        val jobs = vm.viewModelScope.coroutineContext.job.children.toList()
        assertTrue(jobs.isNotEmpty() && jobs.all { it.isActive })

        vm.finish()

        assertTrue(jobs.all { it.isCancelled })
        assertTrue(options.loadCancelled)
        // The cancelled load stops: it does not carry on as if the options were merely missing.
        assertNull(vm.state.value.content)
        assertFalse(vm.state.value.failed)
    }

    @Test
    fun optionsAreRememberedPerSport() = test {
        val repo = ShareRepository(run, null)
        val first = viewModel(repo)
        first.loaded()
        first.update { it.copy(format = ShareFormat.Post, style = ShareStyle.Night) }
        assertEquals(ShareFormat.Post, first.state.value.options.format)
        // The save runs on the store's own thread: wait until it is on disk.
        while (store.load(SessionSport.Run.name) == null) Thread.sleep(10)

        val second = viewModel(repo).loaded()
        assertEquals(ShareFormat.Post, second.options.format)
        assertEquals(ShareStyle.Night, second.options.style)
        // No GPS on this run: the remembered map mode is overridden.
        assertEquals(ShareMapMode.None, second.options.mapMode)
    }

    @Test
    fun swappingAMetricPicksOneThatIsNotShown() = test {
        val vm = viewModel(ShareRepository(run.copy(activityId = 12L), null))
        val available = vm.loaded().content!!.metrics.size
        assertTrue("a run has more than three metrics", available > 3)

        vm.swapMetric(0)
        val order = vm.state.value.metricOrder
        assertNotEquals(0, order[0])
        assertEquals(order.size, order.toSet().size)
        assertEquals(listOf(1, 2), order.drop(1))

        // Cycling through every metric never shows one twice.
        repeat(available) {
            vm.swapMetric(1)
            val o = vm.state.value.metricOrder
            assertEquals(o.size, o.toSet().size)
        }
        // A slot that does not exist changes nothing.
        val before = vm.state.value.metricOrder
        vm.swapMetric(5)
        assertEquals(before, vm.state.value.metricOrder)
    }

    @Test
    fun fewMetricsCannotBeSwapped() = test {
        val short = Activity(
            activityId = 13L,
            activityTypeDTO = ActivityType(typeKey = "strength_training"),
            summaryDTO = ActivitySummary(duration = 1800.0),
        )
        val vm = viewModel(ShareRepository(short, null))
        val content = vm.loaded().content!!
        assertTrue(content.metrics.size <= 3)
        vm.swapMetric(0)
        assertEquals(listOf(0, 1, 2), vm.state.value.metricOrder)
    }
}
