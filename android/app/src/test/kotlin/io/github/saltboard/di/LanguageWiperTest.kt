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

    /** The message of a reset waits only for texts that are about to change. */
    @Test
    fun aResetNamesTheLanguageThatGoes() {
        fun reset(chosen: String?, vararg phone: String): String? {
            val language = FakeAppLanguage(phone.toList(), chosen)
            return resetLanguage(language).also { assertNull(language.choice()) }
        }
        assertEquals("pl", reset("pl", "en-US"))
        assertEquals("zh-Hant", reset("zh-Hant", "zh-CN"))
        assertNull("the same language", reset("pl", "da-DK", "pl-PL"))
        assertNull("no longer shipped: the phone's language shows", reset("fi", "pl-PL"))
        assertNull("nothing chosen", reset(null, "pl-PL"))
    }
}
