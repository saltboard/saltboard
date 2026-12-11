// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.di

import io.github.saltboard.data.auth.SessionFence
import io.github.saltboard.data.auth.SessionManager
import io.github.saltboard.testing.FakeAppLanguage
import io.github.saltboard.testing.InMemoryCredentialStore
import io.github.saltboard.testing.fakeTokens
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Sign-out sets the app language back to Automatic (ADR 0014, AGENTS.md). */
class LanguageWiperTest {
    @Test
    fun signOutResetsTheLanguageToAutomatic() = runTest {
        val language = FakeAppLanguage(chosen = "pl")
        val session = SessionManager(
            InMemoryCredentialStore(),
            fakeTokens(),
            backgroundScope,
            SessionFence(),
            listOf(languageWiper(language)),
        )
        session.signOut()
        assertNull(language.choice())
        assertEquals(listOf<String?>(null), language.sets)
    }
}
