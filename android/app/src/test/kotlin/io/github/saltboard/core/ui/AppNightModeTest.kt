// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import android.app.UiModeManager
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import io.github.saltboard.data.model.AppTheme
import io.github.saltboard.data.prefs.AppPreferences
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * "Theme" on its way to the system (ADR 0025): the three modes, the stored value passed on at the
 * start, after a change and after a reset, and one place that does it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31, 35], application = android.app.Application::class)
class AppNightModeTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    @After
    fun tearDown() = scope.cancel()

    @Test
    fun everyThemeHasItsMode() {
        val app = RuntimeEnvironment.getApplication()
        val system = shadowOf(app.getSystemService(UiModeManager::class.java))
        val modes = listOf(AppTheme.Dark, AppTheme.Light, AppTheme.System).map {
            PlatformAppNightMode(app).set(it)
            system.applicationNightMode
        }
        val expected = listOf(
            UiModeManager.MODE_NIGHT_YES,
            UiModeManager.MODE_NIGHT_NO,
            UiModeManager.MODE_NIGHT_AUTO,
        )
        assertEquals(expected, modes)
    }

    @Test
    fun theStoredThemeIsPassedOnAtTheStartAndAfterEveryChange() = runBlocking {
        val store = PreferenceDataStoreFactory.create(scope = scope) {
            File(folder.root, "theme.preferences_pb")
        }
        val preferences = AppPreferences(store) { "US" }
        preferences.setTheme(AppTheme.Dark)
        val passed = Channel<AppTheme>(Channel.UNLIMITED)
        suspend fun next() = withTimeout(WAIT_MILLIS) { passed.receive() }
        scope.launch { AppNightMode { passed.trySend(it) }.follow(preferences.theme) }
        assertEquals("at the start", AppTheme.Dark, next())

        // Another setting writes the same store: nothing to pass on.
        preferences.setSurfMode(true)
        preferences.setTheme(AppTheme.Light)
        assertEquals("after a change", AppTheme.Light, next())

        preferences.reset()
        assertEquals("after a reset", AppTheme.System, next())
        assertNull("once each", withTimeoutOrNull(QUIET_MILLIS) { passed.receive() })
    }

    /** A second caller could hand the system something else than what is stored. */
    @Test
    fun onePlacePassesTheThemeToTheSystem() {
        val callers = mapOf(
            "setApplicationNightMode(" to setOf("core/ui/AppNightMode.kt"),
            "PlatformAppNightMode(" to setOf("SaltboardApplication.kt", "core/ui/AppNightMode.kt"),
        )
        for ((call, files) in callers) {
            val found = MAIN.walkTopDown()
                .filter { it.extension == "kt" && call in it.readText() }
                .map { it.relativeTo(MAIN).invariantSeparatorsPath }
                .toSet()
            assertEquals(call, files, found)
        }
    }

    private companion object {
        const val WAIT_MILLIS = 20_000L
        const val QUIET_MILLIS = 200L

        val MAIN = File("src/main/kotlin/io/github/saltboard")
    }
}
