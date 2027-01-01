// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.settings

import android.graphics.Bitmap
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import io.github.saltboard.core.units.ClockFormat
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.auth.LocalDataWiper
import io.github.saltboard.data.model.AppTheme
import io.github.saltboard.data.model.ColorStyle
import io.github.saltboard.data.prefs.AppPreferences
import io.github.saltboard.data.repository.ProfilePicture
import io.github.saltboard.testing.FakeGarminRepository
import io.github.saltboard.testing.MainDispatcherRule
import io.github.saltboard.testing.fakeReset
import io.github.saltboard.testing.fakeSession
import io.github.saltboard.testing.finish
import java.io.File
import java.io.IOException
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
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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

    /**
     * Runs [body], then ends every ViewModel it made (their DataStore work runs on real threads).
     */
    private fun test(body: suspend TestScope.() -> Unit) = runTest(dispatcher) {
        try {
            body()
        } finally {
            created.forEach { it.finish() }
            created.clear()
        }
    }

    private fun TestScope.settings(
        repo: FakeGarminRepository,
        picture: ProfilePicture? = null,
    ): SettingsViewModel {
        val reset = fakeReset(repo, backgroundScope, LocalDataWiper { picture?.clear() })
        val session = fakeSession(repo, backgroundScope)
        return SettingsViewModel(preferences, session, reset, profilePicture = picture)
            .also { created += it }
    }

    @After
    fun tearDown() {
        storeScope.cancel()
    }

    @Test
    fun switchesStartAtTheirDefaultsAndAreSaved() = test {
        val repo = FakeGarminRepository()
        val vm = settings(repo)

        // The phone's region decides the units until the user picks.
        val defaults = SettingsUiState(unitSystem = UnitSystem.Imperial)
        assertEquals(defaults, vm.state.value)
        assertEquals(defaults, vm.state.first { it == defaults })

        vm.setTheme(AppTheme.Dark)
        vm.setColorStyle(ColorStyle.Vivid)
        vm.setUseDynamicColor(false)
        vm.setUseTranslucentBars(false)
        vm.setUseSmoothCorners(false)
        vm.setSurfArt(false)
        vm.setSurfMode(true)
        vm.setShowWeight(false)
        vm.setUnitSystem(UnitSystem.Metric)
        vm.setClockFormat(ClockFormat.TwentyFourHour)

        val saved = SettingsUiState(
            theme = AppTheme.Dark,
            colorStyle = ColorStyle.Vivid,
            useDynamicColor = false,
            useTranslucentBars = false,
            useSmoothCorners = false,
            surfMode = true,
            showWeight = false,
            unitSystem = UnitSystem.Metric,
            clockFormat = ClockFormat.TwentyFourHour,
        )
        assertEquals(saved, vm.state.first { it == saved })
        assertEquals(AppTheme.Dark, preferences.theme.first())
        assertEquals(ColorStyle.Vivid, preferences.colorStyle.first())
        assertFalse(preferences.useDynamicColor.first())
        assertFalse(preferences.useTranslucentBars.first())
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
        val vm = settings(repo, picture)
        assertFalse(vm.state.value.showProfilePicture)

        vm.setShowProfilePicture(true)
        vm.state.first { it.showProfilePicture }
        val cleared = CompletableDeferred<Boolean>()
        vm.clearCache { cleared.complete(it) }
        assertTrue(cleared.await())
        vm.setShowProfilePicture(false)
        vm.state.first { !it.showProfilePicture }

        assertEquals(listOf("shown=true", "cleared, 0 saved", "shown=false"), done)
    }

    @Test
    fun clearCacheEmptiesTheCacheThenConfirms() = test {
        val repo = FakeGarminRepository()
        repo.cached += "summary/2026-12-01"
        val vm = settings(repo)
        val done = CompletableDeferred<Boolean>()

        vm.clearCache { done.complete(it) }
        assertTrue(done.await())

        assertTrue(repo.cached.isEmpty())
    }

    /** What could not be cleared is not called cleared. */
    @Test
    fun aFailedClearIsReported() = test {
        val picture = object : ProfilePicture {
            override val picture = MutableStateFlow<Bitmap?>(null)

            override suspend fun setShown(shown: Boolean) = Unit

            override suspend fun clear() = throw IOException("disk")
        }
        val done = CompletableDeferred<Boolean>()

        settings(FakeGarminRepository(), picture).clearCache { done.complete(it) }

        assertFalse(done.await())
    }

    @Test
    fun signOutWipesTheCache() = test {
        val repo = FakeGarminRepository()
        repo.cached += "activity/1"
        val vm = settings(repo)

        vm.signOut()
        advanceUntilIdle()

        assertTrue(repo.cached.isEmpty())
    }
}
