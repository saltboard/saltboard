// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.di

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import io.github.saltboard.core.ui.map.MapEngine
import io.github.saltboard.data.prefs.AppPreferences
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * "Clear saved data" with the app's own list and files, as [AppContainer] puts them on the disk.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class ClearSavedDataTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    /** The app opens its settings file once per process, so this test has one of its own. */
    private inner class TestContainer : AppContainer(RuntimeEnvironment.getApplication()) {
        override val mapEngine: MapEngine get() = MapEngine.StandIn
        override val preferences = AppPreferences(
            PreferenceDataStoreFactory.create(scope = scope) {
                File(folder.root, "settings.preferences_pb")
            },
        ) { "PL" }
    }

    @After
    fun tearDown() = runBlocking { scope.coroutineContext.job.cancelAndJoin() }

    /** Garmin sends its answers again; nobody can send the person's own joins and choices. */
    @Test
    fun onlyWhatGarminSendsAgainGoes() = runBlocking {
        val container = TestContainer()
        container.outings.edit { it.join(listOf(11, 12)) }
        container.preferences.setShowProfilePicture(true)
        container.preferences.setSurfMode(true)
        // The store reads its folder once at its start.
        container.profilePicture.clear()
        val files = RuntimeEnvironment.getApplication().filesDir
        val saved = listOf(
            "garmin-cache/activity-index.json",
            "garmin-cache/fit-runs/11.json",
            "profile-picture/picture.png",
            "profile-picture/record.json",
        ).map { File(files, it) }
        saved.forEach {
            it.parentFile?.mkdirs()
            it.writeText("{}")
        }

        assertTrue(container.reset.clearSavedData())

        saved.forEach { assertFalse("${it.name} is still there", it.exists()) }
        assertEquals(listOf(11L, 12L), container.outings.outings.first().partsOf(11))
        assertTrue(container.preferences.showProfilePicture.first())
        assertTrue(container.preferences.surfMode.first())
    }
}
