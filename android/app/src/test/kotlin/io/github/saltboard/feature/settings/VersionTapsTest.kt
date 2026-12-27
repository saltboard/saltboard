// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import io.github.saltboard.data.devlog.DeveloperOptions
import io.github.saltboard.data.devlog.NetworkLog
import io.github.saltboard.data.devlog.NetworkLogLevel
import io.github.saltboard.data.prefs.AppPreferences
import io.github.saltboard.testing.FakeClock
import io.github.saltboard.testing.FakeGarminRepository
import io.github.saltboard.testing.FakeLogClipboard
import io.github.saltboard.testing.MainDispatcherRule
import io.github.saltboard.testing.fakeSession
import io.github.saltboard.testing.finish
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * The unlock gesture of the developer options (#224): the 7th tap on the version turns them on,
 * the taps before it do nothing visible, and once on every tap says they are already on.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class VersionTapsTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule(UnconfinedTestDispatcher())

    @get:Rule
    val folder = TemporaryFolder()

    private val dir get() = folder.root
    private val storeScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val preferences = AppPreferences(
        PreferenceDataStoreFactory.create(scope = storeScope) { File(dir, "p.preferences_pb") },
    ) { "US" }
    private val log = NetworkLog(FakeClock(LocalDate.of(2026, 12, 18)))

    /** Reads the stored setting at once, so it is made only once [folder] is there. */
    private val options by lazy {
        DeveloperOptions(preferences, log, storeScope, FakeLogClipboard())
    }

    @After
    fun tearDown() {
        storeScope.cancel()
    }

    @Test
    fun theSeventhTapTurnsThemOn() {
        val taps = VersionTaps()
        repeat(VersionTaps.NEEDED - 1) { assertEquals(VersionTap.Counted, taps.tap(false)) }
        assertEquals(VersionTap.TurnedOn, taps.tap(false))
        assertEquals(VersionTap.AlreadyOn, taps.tap(true))
    }

    @Test
    fun settingsTurnsTheOptionsOnAtTheSeventhTap() {
        val repository = FakeGarminRepository()
        val viewModel = SettingsViewModel(
            preferences,
            fakeSession(repository, storeScope),
            repository,
            developerOptions = options,
        )
        try {
            repeat(6) { assertEquals(VersionTap.Counted, viewModel.tapVersion()) }
            assertFalse(runBlocking { preferences.developerOptions.first() })
            assertEquals(NetworkLogLevel.Off, log.level.value)

            assertEquals(VersionTap.TurnedOn, viewModel.tapVersion())
            runBlocking {
                withTimeout(5_000) { preferences.developerOptions.first { it } }
                withTimeout(5_000) { options.enabled.first { it } }
            }
            assertEquals(NetworkLogLevel.Basic, log.level.value)
            assertEquals(VersionTap.AlreadyOn, viewModel.tapVersion())
        } finally {
            runBlocking { viewModel.finish() }
        }
    }
}
