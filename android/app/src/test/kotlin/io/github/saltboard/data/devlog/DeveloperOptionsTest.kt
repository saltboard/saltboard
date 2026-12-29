// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.devlog

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import io.github.saltboard.data.auth.SessionFence
import io.github.saltboard.data.auth.SessionManager
import io.github.saltboard.data.devlog.NetworkLogEntry.Body
import io.github.saltboard.data.devlog.NetworkLogEntry.Kind
import io.github.saltboard.data.prefs.AppPreferences
import io.github.saltboard.testing.FakeClock
import io.github.saltboard.testing.FakeLogClipboard
import io.github.saltboard.testing.InMemoryCredentialStore
import io.github.saltboard.testing.fakeTokens
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * The developer options (#224): off by default, on and off through the stored setting, the
 * extended level only while on and never stored, and sign-out empties the log and ends the
 * extended level.
 */
class DeveloperOptionsTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val dir get() = folder.root
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val preferences = AppPreferences(
        PreferenceDataStoreFactory.create(scope = scope) { File(dir, "prefs.preferences_pb") },
    ) { "US" }
    private val log = NetworkLog(FakeClock(LocalDate.of(2026, 12, 18)))

    @After
    fun tearDown() {
        scope.cancel()
    }

    private val clipboard = FakeLogClipboard()

    private fun options() = DeveloperOptions(preferences, log, scope, clipboard)

    private fun awaitLevel(level: NetworkLogLevel) = runBlocking {
        withTimeout(5_000) { log.level.first { it == level } }
    }

    private fun extendedEntry() = NetworkLogEntry(
        level = NetworkLogLevel.Extended,
        kind = Kind.Request,
        method = "GET",
        target = "/hrv-service/hrv/2026-12-01",
        status = 200,
        body = Body.Text("{\"lastNightAvg\":48}", truncated = false),
    )

    @Test
    fun offByDefault() = runBlocking {
        val options = options()
        options.start()
        assertFalse(preferences.developerOptions.first())
        assertEquals(NetworkLogLevel.Off, log.level.value)
        options.setExtended(true)
        assertEquals("extended needs the options on", NetworkLogLevel.Off, log.level.value)
    }

    @Test
    fun aStoredChoiceStartsTheLogAtTheBasicLevel() {
        runBlocking { preferences.setDeveloperOptions(true) }
        options().start()
        awaitLevel(NetworkLogLevel.Basic)
    }

    @Test
    fun turningOnAndOff() = runBlocking {
        val options = options()
        options.setEnabled(true)
        assertTrue(preferences.developerOptions.first())
        awaitLevel(NetworkLogLevel.Basic)
        options.setExtended(true)
        assertEquals(NetworkLogLevel.Extended, log.level.value)
        log.add(extendedEntry())
        assertEquals(1, log.entries.value.size)

        options.setEnabled(false)
        assertFalse(preferences.developerOptions.first())
        awaitLevel(NetworkLogLevel.Off)
        assertTrue(log.entries.value.isEmpty())
    }

    @Test
    fun turningOffStopsTheLogAtOnceAndOutlivesACancelledCaller() = runBlocking {
        val options = options()
        options.setEnabled(true)
        options.setExtended(true)
        log.add(extendedEntry())

        // Developer options closes as it turns them off, which cancels the screen's scope.
        val caller = launch(start = CoroutineStart.UNDISPATCHED) { options.setEnabled(false) }
        caller.cancel()

        assertEquals(NetworkLogLevel.Off, log.level.value)
        assertTrue(log.entries.value.isEmpty())
        withTimeout(5_000) { preferences.developerOptions.first { !it } }
        assertFalse(preferences.developerOptions.first())
    }

    /** "Reset to defaults": an extended log and its copy hold health data. */
    @Test
    fun aResetTurnsThemOffAndLeavesNoLogOrCopy() = runBlocking {
        val options = options()
        options.setEnabled(true)
        options.setExtended(true)
        log.add(extendedEntry())
        options.copy(log.entries.value)
        assertEquals(1, clipboard.copies.size)
        assertEquals(0, clipboard.clears)

        options.reset()

        assertEquals(NetworkLogLevel.Off, log.level.value)
        assertTrue(log.entries.value.isEmpty())
        assertEquals("the own copy", 1, clipboard.clears)
        assertFalse(preferences.developerOptions.first())
    }

    @Test
    fun signOutEmptiesTheLogAndEndsTheExtendedLevel() = runBlocking {
        val options = options()
        options.setEnabled(true)
        options.setExtended(true)
        log.add(extendedEntry())
        val session = SessionManager(
            InMemoryCredentialStore(),
            fakeTokens(),
            scope,
            SessionFence(),
            listOf(options),
        )

        session.signOut()

        assertTrue(log.entries.value.isEmpty())
        assertEquals(NetworkLogLevel.Basic, log.level.value)
        assertEquals("sign-out clears a copied log", 1, clipboard.clears)
    }

    @Test
    fun theCopiedLogIsMaskedAndClearedWithTheExtendedEntries() = runBlocking {
        val options = options()
        options.setEnabled(true)
        options.setExtended(false)
        assertEquals("leaving basic for basic clears nothing", 0, clipboard.clears)
        options.setExtended(true)
        log.add(extendedEntry().copy(target = "/x?token=synthetic-token-0123456789"))
        options.copy(log.entries.value)
        val copied = clipboard.copies.single()
        assertTrue(copied, copied.contains("/x?token=***"))
        assertFalse(copied, copied.contains("synthetic-token-0123456789"))

        options.setExtended(false)
        assertEquals("leaving extended clears the copy", 1, clipboard.clears)
        options.setEnabled(false)
        assertEquals("turning the options off clears the copy", 2, clipboard.clears)
    }
}
