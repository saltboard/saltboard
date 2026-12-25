// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.di

import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** "Clear saved data" on the app's own stores, as [AppContainer] puts them on the disk. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class ClearSavedDataTest {
    /** Garmin sends its answers again; nobody can send the person's own joins. */
    @Test
    fun theJoinedSessionsStay() = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        val container = AppContainer(app)
        container.outings.edit { it.join(listOf(11, 12)) }
        val saved = File(app.filesDir, "garmin-cache/activity-index.json")
        saved.parentFile?.mkdirs()
        saved.writeText("{}")

        container.repository.clearCache()

        assertFalse("the saved data is still there", saved.exists())
        assertEquals(listOf(11L, 12L), container.outings.outings.first().partsOf(11))
    }
}
