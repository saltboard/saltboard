// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.prefs

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import io.github.saltboard.data.auth.SessionFence
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * How far back VO2max was read survives a restart, only grows, and is forgotten on sign-out, with
 * no write from the ended session afterwards.
 */
class StoredVo2HistoryDepthTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val dir get() = folder.root
    private val scopes = mutableListOf<CoroutineScope>()
    private val fence = SessionFence()
    private val day = LocalDate.parse("2022-11-09")

    /** A fresh store on the same file, as after an app restart. */
    private fun open(): StoredVo2HistoryDepth {
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob()).also { scopes += it }
        val store = PreferenceDataStoreFactory.create(scope = scope) {
            File(dir, "saltboard_prefs.preferences_pb")
        }
        return StoredVo2HistoryDepth(AppPreferences(store) { "PL" }, fence)
    }

    @After
    fun tearDown() {
        scopes.forEach { it.cancel() }
    }

    @Test
    fun itIsRememberedAndOnlyGoesBack() = runBlocking {
        val first = open()
        assertNull(first.oldestRead())
        first.remember(day, first.session())
        first.remember(day.plusDays(28), first.session())
        scopes.forEach { it.coroutineContext[Job]!!.cancelAndJoin() }
        assertEquals(day, open().oldestRead())
    }

    @Test
    fun signOutForgetsItAndDropsALateWrite() = runBlocking {
        val depth = open()
        val session = depth.session()
        depth.remember(day, session)
        fence.end { depth.wipe() }
        assertNull(depth.oldestRead())
        // A read that started before the sign-out ends after it.
        depth.remember(day.minusDays(28), session)
        assertNull(depth.oldestRead())
        depth.remember(day, depth.session())
        assertEquals(day, depth.oldestRead())
    }
}
