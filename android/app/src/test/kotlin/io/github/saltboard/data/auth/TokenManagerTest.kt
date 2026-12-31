// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.auth

import io.github.saltboard.data.error.GarminException
import io.github.saltboard.testing.FakeClock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Where [TokenManager] takes a token from, when it exchanges the key again, sign-in and sign-out.
 */
class TokenManagerTest {
    private var now = 1_000_000_000L
    private var exchanges = 0
    private var exchangeError: GarminException? = null
    private val exchanger = TokenExchanger { key ->
        exchangeError?.let { throw it }
        exchanges++
        AccessToken("fresh-$exchanges-for-$key", now + DAY)
    }

    private class FakeStore : CredentialStore {
        var key: String? = "key"
        var stored: AccessToken? = null
        override val hasApiKey: Flow<Boolean> = MutableStateFlow(true)
        override suspend fun apiKey() = key
        override suspend fun saveApiKey(key: String) {
            this.key = key
        }
        override suspend fun token() = stored
        override suspend fun saveToken(token: AccessToken) {
            stored = token
        }
        override suspend fun clearToken() {
            stored = null
        }
        override suspend fun clear() {
            key = null
            stored = null
        }
    }

    @Test
    fun parallel401sCauseOneExchange() = runBlocking {
        var exchanges = 0
        val exchanger = object : TokenExchanger {
            override suspend fun exchange(apiKey: String): AccessToken {
                exchanges++
                return AccessToken("t$exchanges", Long.MAX_VALUE)
            }
        }
        val manager = TokenManager(FakeStore(), exchanger, clock = FakeClock(millisAt = { 0L }))
        val stale = manager.validToken()
        assertEquals(1, exchanges)
        // Three calls failed with the same (stale) token: only the first invalidation drops it.
        manager.invalidate(stale)
        val fresh = manager.validToken()
        manager.invalidate(stale)
        manager.invalidate(stale)
        assertEquals(fresh, manager.validToken())
        assertEquals(2, exchanges)
    }

    @Test
    fun aValidStoredTokenIsUsedWithoutAnExchange() = runBlocking {
        val store = FakeStore().apply { stored = AccessToken("stored", now + DAY) }
        val manager = TokenManager(store, exchanger, clock = FakeClock(millisAt = { now }))
        assertNull(manager.currentToken())
        assertEquals("stored", manager.validToken())
        assertEquals("stored", manager.currentToken())
        assertEquals(0, exchanges)
    }

    @Test
    fun aTokenAboutToExpireIsExchangedAndStored() = runBlocking {
        // Four minutes left: under the five-minute margin.
        val store = FakeStore().apply { stored = AccessToken("old", now + 4 * MINUTE) }
        val manager = TokenManager(store, exchanger, clock = FakeClock(millisAt = { now }))
        assertEquals("fresh-1-for-key", manager.validToken())
        assertEquals("fresh-1-for-key", store.stored?.value)
        assertEquals("fresh-1-for-key", manager.validToken())
        assertEquals(1, exchanges)
    }

    @Test
    fun aTokenInMemoryExpiresWithTheClock() = runBlocking {
        val manager = TokenManager(FakeStore(), exchanger, clock = FakeClock(millisAt = { now }))
        manager.validToken()
        now += DAY
        assertNull(manager.currentToken())
        assertEquals("fresh-2-for-key", manager.validToken())
    }

    @Test
    fun withoutAKeyThereIsNoToken() = runBlocking {
        val store = FakeStore().apply { key = null }
        val manager = TokenManager(store, exchanger, clock = FakeClock(millisAt = { now }))
        try {
            manager.validToken()
            fail("Expected NoApiKey")
        } catch (e: GarminException.NoApiKey) {
            assertTrue(e.requiresLogin)
        }
        assertEquals(0, exchanges)
    }

    @Test
    fun invalidateWithoutATokenDropsWhateverIsHeld() = runBlocking {
        val store = FakeStore()
        val manager = TokenManager(store, exchanger, clock = FakeClock(millisAt = { now }))
        manager.validToken()
        manager.invalidate()
        assertNull(manager.currentToken())
        assertNull(store.stored)
        assertEquals("fresh-2-for-key", manager.validToken())
    }

    @Test
    fun signInStoresTheTrimmedKeyAndItsToken() = runBlocking {
        val store = FakeStore().apply { key = null }
        val manager = TokenManager(store, exchanger, clock = FakeClock(millisAt = { now }))
        manager.signIn("  new-key \n")
        assertEquals("new-key", store.key)
        assertEquals("fresh-1-for-new-key", store.stored?.value)
        assertEquals("fresh-1-for-new-key", manager.currentToken())
    }

    @Test
    fun aRejectedSignInStoresNothing() = runBlocking {
        val store = FakeStore().apply { key = null }
        val manager = TokenManager(store, exchanger, clock = FakeClock(millisAt = { now }))
        exchangeError = GarminException.InvalidApiKey(401)
        try {
            manager.signIn("wrong-key")
            fail("Expected InvalidApiKey")
        } catch (e: GarminException.InvalidApiKey) {
            assertEquals(401, e.code)
        }
        assertNull(store.key)
        assertNull(store.stored)
        assertNull(manager.currentToken())
    }

    @Test
    fun signOutWipesKeyAndToken() = runBlocking {
        val store = FakeStore()
        val manager = TokenManager(store, exchanger, clock = FakeClock(millisAt = { now }))
        manager.validToken()
        manager.signOut()
        assertNull(manager.currentToken())
        assertNull(store.key)
        assertNull(store.stored)
    }

    private companion object {
        const val MINUTE = 60_000L
        const val DAY = 24 * 60 * MINUTE
    }
}
