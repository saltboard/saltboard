// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.prefs.AppPreferences
import io.github.saltboard.testing.FakeGarminRepository
import io.github.saltboard.testing.fakeSession
import io.github.saltboard.testing.finish
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Settings: every switch reads and writes the preferences; Clear cache and Sign out act at once. */
@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val dir: File = Files.createTempDirectory("saltboard-settings").toFile()
    private val storeScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val preferences = AppPreferences(
        PreferenceDataStoreFactory.create(scope = storeScope) {
            File(dir, "saltboard_prefs.preferences_pb")
        },
    ) { "US" }

    private val created = mutableListOf<SettingsViewModel>()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    /** Runs [body], then ends every ViewModel it made (their DataStore work runs on real threads). */
    private fun test(body: suspend TestScope.() -> Unit) = runTest(dispatcher) {
        try {
            body()
        } finally {
            created.forEach { it.finish() }
            created.clear()
        }
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        storeScope.cancel()
        dir.deleteRecursively()
    }

    @Test
    fun switchesStartAtTheirDefaultsAndAreSaved() = test {
        val repo = FakeGarminRepository()
        val vm = SettingsViewModel(preferences, fakeSession(repo, backgroundScope), repo).also {
            created +=
                it
        }

        assertTrue(vm.useDynamicColor.first())
        assertTrue(vm.useTranslucentBars.first())
        assertTrue(vm.useSmoothCorners.first())
        assertTrue(vm.surfArt.first())
        assertFalse(vm.surfMode.first())
        // The phone's region decides the units until the user picks.
        assertEquals(UnitSystem.Imperial, vm.unitSystem.first())

        vm.setUseDynamicColor(false)
        vm.setUseTranslucentBars(false)
        vm.setUseSmoothCorners(false)
        vm.setSurfArt(false)
        vm.setSurfMode(true)
        vm.setUnitSystem(UnitSystem.Metric)

        assertFalse(vm.useDynamicColor.first { !it })
        assertFalse(vm.useTranslucentBars.first { !it })
        assertFalse(vm.useSmoothCorners.first { !it })
        assertFalse(vm.surfArt.first { !it })
        assertTrue(vm.surfMode.first { it })
        assertEquals(UnitSystem.Metric, vm.unitSystem.first { it == UnitSystem.Metric })
        assertFalse(preferences.useDynamicColor.first())
        assertFalse(preferences.useTranslucentBars.first())
        assertFalse(preferences.useSmoothCorners.first())
    }

    @Test
    fun clearCacheEmptiesTheCacheThenConfirms() = test {
        val repo = FakeGarminRepository()
        repo.cached += "summary/2026-12-01"
        val vm = SettingsViewModel(preferences, fakeSession(repo, backgroundScope), repo).also {
            created +=
                it
        }
        val done = CompletableDeferred<Unit>()

        vm.clearCache { done.complete(Unit) }
        done.await()

        assertTrue(repo.cached.isEmpty())
    }

    @Test
    fun signOutWipesTheCache() = test {
        val repo = FakeGarminRepository()
        repo.cached += "activity/1"
        val session = fakeSession(repo, backgroundScope)
        val vm = SettingsViewModel(preferences, session, repo).also { created += it }

        vm.signOut()
        advanceUntilIdle()

        assertTrue(repo.cached.isEmpty())
    }
}
