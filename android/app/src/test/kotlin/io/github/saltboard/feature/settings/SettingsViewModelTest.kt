// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.settings

import android.graphics.Bitmap
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import io.github.saltboard.core.units.ClockFormat
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.model.ColorStyle
import io.github.saltboard.data.prefs.AppPreferences
import io.github.saltboard.data.repository.ProfilePicture
import io.github.saltboard.testing.FakeGarminRepository
import io.github.saltboard.testing.MainDispatcherRule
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
import kotlinx.coroutines.flow.MutableStateFlow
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
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Settings: one state combines every setting, each switch writes its preference; Clear cache and
 * Sign out act at once.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()

    @get:Rule
    val mainDispatcher = MainDispatcherRule(dispatcher)

    @get:Rule
    val folder = TemporaryFolder()

    private val dir get() = folder.root
    private val storeScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val preferences = AppPreferences(
        PreferenceDataStoreFactory.create(scope = storeScope) {
            File(dir, "saltboard_prefs.preferences_pb")
        },
    ) { "US" }

    private val created = mutableListOf<SettingsViewModel>()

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
        storeScope.cancel()
    }

    @Test
    fun switchesStartAtTheirDefaultsAndAreSaved() = test {
        val repo = FakeGarminRepository()
        val vm = SettingsViewModel(preferences, fakeSession(repo, backgroundScope), repo).also {
            created +=
                it
        }

        // The phone's region decides the units until the user picks.
        val defaults = SettingsUiState(unitSystem = UnitSystem.Imperial)
        assertEquals(defaults, vm.state.value)
        assertEquals(defaults, vm.state.first { it == defaults })

        vm.setColorStyle(ColorStyle.Vivid)
        vm.setUseDynamicColor(false)
        vm.setUseTranslucentBars(true)
        vm.setUseSmoothCorners(false)
        vm.setSurfArt(false)
        vm.setSurfMode(true)
        vm.setShowWeight(false)
        vm.setUnitSystem(UnitSystem.Metric)
        vm.setClockFormat(ClockFormat.TwentyFourHour)

        val saved = SettingsUiState(
            colorStyle = ColorStyle.Vivid,
            useDynamicColor = false,
            useTranslucentBars = true,
            useSmoothCorners = false,
            surfMode = true,
            showWeight = false,
            unitSystem = UnitSystem.Metric,
            clockFormat = ClockFormat.TwentyFourHour,
        )
        assertEquals(saved, vm.state.first { it == saved })
        assertEquals(ColorStyle.Vivid, preferences.colorStyle.first())
        assertFalse(preferences.useDynamicColor.first())
        assertTrue(preferences.useTranslucentBars.first())
        assertFalse(preferences.useSmoothCorners.first())
        assertFalse(preferences.surfArt.first())
        assertEquals(ClockFormat.TwentyFourHour, preferences.clockFormat.first())
    }

    /** The switch and "Clear saved data" go through [ProfilePicture], which owns the files. */
    @Test
    fun thePictureFollowsTheSwitchAndGoesWithTheSavedData() = test {
        val repo = FakeGarminRepository()
        val done = mutableListOf<String>()
        val picture = object : ProfilePicture {
            override val picture = MutableStateFlow<Bitmap?>(null)

            override suspend fun setShown(shown: Boolean) {
                done += "shown=$shown"
                preferences.setShowProfilePicture(shown)
            }

            override suspend fun clear() {
                done += "cleared, ${repo.cached.size} saved"
            }
        }
        repo.cached += "activities"
        val session = fakeSession(repo, backgroundScope)
        val vm = SettingsViewModel(preferences, session, repo, profilePicture = picture)
            .also { created += it }
        assertFalse(vm.state.value.showProfilePicture)

        vm.setShowProfilePicture(true)
        vm.state.first { it.showProfilePicture }
        val cleared = CompletableDeferred<Unit>()
        vm.clearCache { cleared.complete(Unit) }
        cleared.await()
        vm.setShowProfilePicture(false)
        vm.state.first { !it.showProfilePicture }

        assertEquals(listOf("shown=true", "cleared, 0 saved", "shown=false"), done)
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
