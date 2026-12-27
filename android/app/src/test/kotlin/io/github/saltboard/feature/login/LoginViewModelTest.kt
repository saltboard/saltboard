// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.login

import io.github.saltboard.core.units.ClockFormat
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.auth.AccessToken
import io.github.saltboard.data.auth.CredentialStore
import io.github.saltboard.data.auth.SessionFence
import io.github.saltboard.data.auth.SessionManager
import io.github.saltboard.data.auth.TokenExchanger
import io.github.saltboard.data.auth.TokenManager
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.testing.MainDispatcherRule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** Sign-in and the clipboard: the pasted key is cleared only after a successful sign-in. */
@OptIn(ExperimentalCoroutinesApi::class)
class LoginViewModelTest {
    private class FakeStore : CredentialStore {
        var key: String? = null
        override val hasApiKey: Flow<Boolean> = MutableStateFlow(false)
        override suspend fun apiKey() = key
        override suspend fun saveApiKey(key: String) {
            this.key = key
        }
        override suspend fun token(): AccessToken? = null
        override suspend fun saveToken(token: AccessToken) = Unit
        override suspend fun clearToken() = Unit
        override suspend fun clear() {
            key = null
        }
    }

    private class FakeClipboard(var text: String?) : KeyClipboard {
        val cleared = mutableListOf<String>()
        override fun readText() = text?.trim()?.takeIf { it.isNotEmpty() }
        override fun clearIfHolds(key: String): Boolean {
            if (!clipHoldsKey(text, key)) return false
            cleared += key
            text = null
            return true
        }
    }

    private val dispatcher = UnconfinedTestDispatcher()

    @get:Rule
    val mainDispatcher = MainDispatcherRule(dispatcher)

    private fun viewModel(
        clipboard: KeyClipboard,
        saveUnitSystem: suspend (UnitSystem) -> Unit = {},
        saveClockFormat: suspend (ClockFormat) -> Unit = {},
        exchanger: TokenExchanger,
    ): LoginViewModel {
        val store = FakeStore()
        val session = SessionManager(
            store,
            TokenManager(store, exchanger),
            CoroutineScope(dispatcher),
            SessionFence(),
            emptyList(),
        )
        return LoginViewModel(session, clipboard, saveUnitSystem, saveClockFormat)
    }

    @Test
    fun successfulSignInClearsThePastedKey() {
        val clipboard = FakeClipboard(" key-123 ")
        val vm = viewModel(clipboard) { AccessToken("t", Long.MAX_VALUE) }
        vm.pasteFromClipboard()
        assertEquals("key-123", vm.state.value.key)
        vm.signIn()
        val state = vm.state.value
        assertTrue(state.signedIn)
        assertTrue(state.clipboardCleared)
        assertEquals("", state.key)
        assertEquals(listOf("key-123"), clipboard.cleared)
        assertNull(clipboard.text)
    }

    @Test
    fun clipboardWithOtherTextIsLeftAlone() {
        val clipboard = FakeClipboard("shopping list")
        val vm = viewModel(clipboard) { AccessToken("t", Long.MAX_VALUE) }
        vm.onKeyChange("typed-key")
        vm.signIn()
        assertTrue(vm.state.value.signedIn)
        assertFalse(vm.state.value.clipboardCleared)
        assertEquals("shopping list", clipboard.text)
    }

    @Test
    fun rejectedKeyKeepsTheClipboard() {
        val clipboard = FakeClipboard("bad-key")
        val vm = viewModel(clipboard) { throw GarminException.InvalidApiKey(401) }
        vm.pasteFromClipboard()
        vm.signIn()
        assertEquals(LoginError.Rejected, vm.state.value.error)
        assertFalse(vm.state.value.signedIn)
        assertTrue(clipboard.cleared.isEmpty())
    }

    @Test
    fun stateNeverPrintsTheKey() {
        val printed = LoginUiState(key = "secret-key").toString()
        assertFalse(printed.contains("secret-key"))
        assertTrue(printed.contains("<redacted>"))
    }

    @Test
    fun clipMatchesOnlyTheSameNonEmptyKey() {
        assertTrue(clipHoldsKey("  abc\n", "abc"))
        assertFalse(clipHoldsKey("abcd", "abc"))
        assertFalse(clipHoldsKey(null, "abc"))
        assertFalse(clipHoldsKey("  ", " "))
    }

    @Test
    fun unitsAndTimeFormatAreStoredWhenTapped() {
        val units = mutableListOf<UnitSystem>()
        val formats = mutableListOf<ClockFormat>()
        val vm = viewModel(
            FakeClipboard(null),
            saveUnitSystem = { units += it },
            saveClockFormat = { formats += it },
        ) { AccessToken("t", Long.MAX_VALUE) }
        vm.setUnitSystem(UnitSystem.Imperial)
        vm.setClockFormat(ClockFormat.TwentyFourHour)
        assertEquals(listOf(UnitSystem.Imperial), units)
        assertEquals(listOf(ClockFormat.TwentyFourHour), formats)
    }
}
