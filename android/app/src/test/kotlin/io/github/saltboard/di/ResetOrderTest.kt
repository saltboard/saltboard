// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.di

import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.update.UpdateCheckMode
import io.github.saltboard.qa.QaClock
import io.github.saltboard.qa.QaContainer
import io.github.saltboard.testing.FakeGarminRepository
import java.io.IOException
import java.util.Locale
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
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
 * The order of the app's own list for "Reset to defaults": what loads or records something is off
 * before the data goes, so a reset that is cut short leaves the private defaults.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class ResetOrderTest {
    @get:Rule
    val folder = TemporaryFolder()

    /** What is on when the saved data goes; the step then fails. */
    private var onAtTheData: List<Boolean>? = null

    private inner class FailingRepository(
        private val on: suspend () -> List<Boolean>,
        real: GarminRepository = FakeGarminRepository(),
    ) : GarminRepository by real {
        override suspend fun clearCache() {
            onAtTheData = on()
            throw IOException("synthetic")
        }
    }

    @Test
    fun thePrivateDefaultsComeFirst() = runBlocking {
        lateinit var container: QaContainer
        suspend fun on() = listOf(
            container.preferences.showProfilePicture.first(),
            container.updates.mode.first() != UpdateCheckMode.Off,
            container.preferences.developerOptions.first(),
        )
        container = QaContainer(
            RuntimeEnvironment.getApplication(),
            FailingRepository(::on),
            Locale.US,
            signedIn = true,
            dir = folder.root,
            clock = QaClock.Test,
        )
        container.profilePicture.setShown(true)
        container.updates.setMode(UpdateCheckMode.Stable)
        container.developerOptions.setEnabled(true)
        container.preferences.setSurfMode(true)
        withTimeout(WAIT_MILLIS) { container.updates.mode.first { it == UpdateCheckMode.Stable } }
        assertEquals(listOf(true, true, true), on())

        container.reset.resetToDefaults()
        val outcome = withTimeout(WAIT_MILLIS) { container.reset.outcome.first { it != null } }

        assertEquals(listOf(false, false, false), onAtTheData)
        assertFalse("done", checkNotNull(outcome).complete)
        assertFalse("the steps after it still run", container.preferences.surfMode.first())
        assertTrue("signed in", container.credentials.hasApiKey.first())
    }

    private companion object {
        const val WAIT_MILLIS = 20_000L
    }
}
