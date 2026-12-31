// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.testing

import io.github.saltboard.data.auth.AccessToken
import io.github.saltboard.data.auth.CredentialStore
import io.github.saltboard.data.auth.LocalDataWiper
import io.github.saltboard.data.auth.SessionFence
import io.github.saltboard.data.auth.SessionManager
import io.github.saltboard.data.auth.TokenManager
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.reset.AppReset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow

/** A [CredentialStore] in memory (fake key, no token), signed in unless [signedIn] is false. */
class InMemoryCredentialStore(signedIn: Boolean = true) : CredentialStore {
    private var key: String? = if (signedIn) "key" else null
    override val hasApiKey = MutableStateFlow(signedIn)

    override suspend fun apiKey() = key

    override suspend fun saveApiKey(key: String) {
        this.key = key
        hasApiKey.value = true
    }

    override suspend fun token(): AccessToken? = null

    override suspend fun saveToken(token: AccessToken) = Unit

    override suspend fun clearToken() = Unit

    override suspend fun clear() {
        key = null
        hasApiKey.value = false
    }
}

/** A [TokenManager] whose exchange always gives a token that never expires. */
fun fakeTokens(): TokenManager =
    TokenManager(InMemoryCredentialStore(), { AccessToken("t", Long.MAX_VALUE) })

/** A signed-in [SessionManager] for ViewModel tests; sign-out clears [repository]'s cache. */
fun fakeSession(repository: GarminRepository, scope: CoroutineScope): SessionManager =
    SessionManager(
        InMemoryCredentialStore(),
        fakeTokens(),
        scope,
        SessionFence(),
        listOf(LocalDataWiper { repository.clearCache() }),
    )

/**
 * An [AppReset] for ViewModel tests; "Clear saved data" clears [repository]'s cache, then [also].
 */
fun fakeReset(
    repository: GarminRepository,
    scope: CoroutineScope,
    vararg also: LocalDataWiper,
): AppReset = AppReset(
    scope,
    SessionFence(),
    savedData = listOf(LocalDataWiper { repository.clearCache() }, *also),
)
