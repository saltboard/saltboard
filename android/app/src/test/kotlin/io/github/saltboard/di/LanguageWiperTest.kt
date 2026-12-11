// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.di

import io.github.saltboard.data.auth.AccessToken
import io.github.saltboard.data.auth.LocalDataWiper
import io.github.saltboard.data.auth.SessionFence
import io.github.saltboard.data.auth.SessionManager
import io.github.saltboard.data.auth.TokenManager
import io.github.saltboard.testing.FakeAppLanguage
import io.github.saltboard.testing.InMemoryCredentialStore
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Sign-out sets the app language back to Automatic after the key is gone (ADR 0014, AGENTS.md). */
class LanguageWiperTest {
    @Test
    fun signOutResetsTheLanguageToAutomatic() = runTest {
        val language = FakeAppLanguage(chosen = "pl")
        val store = InMemoryCredentialStore()
        val reset = languageWiper(language)
        var keyAtReset: String? = "not reset"
        val session = SessionManager(
            store,
            TokenManager(store, { AccessToken("t", Long.MAX_VALUE) }),
            backgroundScope,
            SessionFence(),
            emptyList(),
            afterKeyRemoved = listOf(
                LocalDataWiper {
                    keyAtReset = store.apiKey()
                    reset.wipe()
                },
            ),
        )
        session.signOut()
        assertNull(language.choice())
        assertEquals(listOf<String?>(null), language.sets)
        // The key is gone first, so the recreated screen is Login, never Settings.
        assertNull(keyAtReset)
    }
}
