// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.auth

import io.github.saltboard.data.cache.Freshness
import io.github.saltboard.data.cache.MemoryResponseCache
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.network.GarminApiExecutor
import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

/**
 * Sign-out runs every local data wiper (each one, even when another fails) and then removes the key. Auth
 * failures reported by the data layer sign out once (deduplicated) and tell
 * Login why (architecture.md, "Auth and session").
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SessionManagerTest {
    private class FakeStore(val log: MutableList<String>) : CredentialStore {
        var key: String? = "key"
        private val present = MutableStateFlow(true)
        override val hasApiKey: Flow<Boolean> = present
        override suspend fun apiKey() = key
        override suspend fun saveApiKey(key: String) {
            this.key = key
            present.value = true
        }
        override suspend fun token(): AccessToken? = null
        override suspend fun saveToken(token: AccessToken) = Unit
        override suspend fun clearToken() = Unit
        override suspend fun clear() {
            log += "key"
            key = null
            present.value = false
        }
    }

    private fun wiper(log: MutableList<String>, name: String, fail: Boolean = false) =
        LocalDataWiper {
            log += name
            if (fail) throw IllegalStateException(name)
        }

    private fun TestScope.newSession(
        log: MutableList<String>,
        store: FakeStore = FakeStore(log),
        wipers: List<LocalDataWiper> = listOf(wiper(log, "cache"), wiper(log, "files")),
        fence: SessionFence = SessionFence(),
    ) = SessionManager(
        store,
        TokenManager(store, { AccessToken("t", Long.MAX_VALUE) }),
        backgroundScope,
        fence,
        wipers,
    )

    @Test
    fun signOutWipesEverythingInOrder() = runTest {
        val log = mutableListOf<String>()
        val store = FakeStore(log)
        newSession(log, store).signOut()
        assertEquals(listOf("cache", "files", "key"), log)
        assertNull(store.key)
    }

    @Test
    fun everyWiperRunsWhenOneFailsAndTheKeyIsStillRemoved() = runTest {
        val log = mutableListOf<String>()
        val store = FakeStore(log)
        val wipers = listOf(
            wiper(log, "cache", fail = true),
            wiper(log, "index"),
            wiper(log, "fit", fail = true),
            wiper(log, "files"),
        )
        newSession(log, store, wipers).signOut()
        assertEquals(listOf("cache", "index", "fit", "files", "key"), log)
        assertNull(store.key)
    }

    @Test
    fun signOutEndsTheSessionSoEarlierWritesAreDropped() = runTest {
        val log = mutableListOf<String>()
        val fence = SessionFence()
        val started = fence.generation()
        newSession(log, fence = fence).signOut()
        assertFalse(fence.write(started) { log += "late write" })
        assertEquals(listOf("cache", "files", "key"), log)
    }

    @Test
    fun anAuthFailureSignsOutAndTellsLoginWhy() = runTest {
        val log = mutableListOf<String>()
        val session = newSession(log)
        settle()
        assertEquals(AuthState.SignedIn, session.authState.value)
        assertNull(session.signOutReason.value)

        session.reportAuthFailure(GarminException.InvalidApiKey(401))
        session.awaitAuthSignOut()
        settle()

        assertEquals(listOf("cache", "files", "key"), log)
        assertEquals(SignOutReason.KeyRejected, session.signOutReason.value)
        assertEquals(AuthState.SignedOut, session.authState.value)
    }

    @Test
    fun parallelAuthFailuresSignOutOnce() = runTest {
        val log = mutableListOf<String>()
        val session = newSession(log)
        session.reportAuthFailure(GarminException.Unauthorized())
        session.reportAuthFailure(GarminException.Unauthorized())
        session.reportAuthFailure(GarminException.InvalidApiKey(403))
        session.awaitAuthSignOut()
        settle()
        assertEquals(listOf("cache", "files", "key"), log)
    }

    @Test
    fun aLateFailureAfterTheSignOutWipesNothingMore() = runTest {
        val log = mutableListOf<String>()
        val session = newSession(log)
        session.reportAuthFailure(GarminException.Unauthorized())
        session.awaitAuthSignOut()
        // A request still running during the sign-out finds no key.
        session.reportAuthFailure(GarminException.NoApiKey())
        session.awaitAuthSignOut()
        settle()
        assertEquals(listOf("cache", "files", "key"), log)
    }

    @Test
    fun aFailureAfterAUserSignOutDoesNotClaimARejectedKey() = runTest {
        val log = mutableListOf<String>()
        val session = newSession(log)
        session.signOut()
        session.reportAuthFailure(GarminException.NoApiKey())
        session.awaitAuthSignOut()
        settle()
        assertEquals(listOf("cache", "files", "key"), log)
        assertNull(session.signOutReason.value)
    }

    @Test
    fun errorsThatKeepTheLoginAreIgnored() = runTest {
        val log = mutableListOf<String>()
        val session = newSession(log)
        session.reportAuthFailure(GarminException.Http(403, "summary"))
        session.reportAuthFailure(GarminException.RateLimited(60))
        session.reportAuthFailure(GarminException.Network(IOException("offline")))
        session.awaitAuthSignOut()
        settle()
        assertTrue(log.isEmpty())
        assertNull(session.signOutReason.value)
        assertEquals(AuthState.SignedIn, session.authState.value)
    }

    @Test
    fun signingInAgainClearsTheReasonAndArmsTheNextSignOut() = runTest {
        val log = mutableListOf<String>()
        val session = newSession(log)
        session.reportAuthFailure(GarminException.Unauthorized())
        session.awaitAuthSignOut()

        session.signIn("new-key")
        settle()
        assertNull(session.signOutReason.value)
        assertEquals(AuthState.SignedIn, session.authState.value)

        session.reportAuthFailure(GarminException.Unauthorized())
        session.awaitAuthSignOut()
        settle()
        assertEquals(listOf("cache", "files", "key", "cache", "files", "key"), log)
        assertEquals(SignOutReason.KeyRejected, session.signOutReason.value)
    }

    /** The executor and the session together: two parallel 401s after the re-exchange. */
    @Test
    fun parallel401sFromTheExecutorSignOutOnce() = runTest {
        val log = mutableListOf<String>()
        val store = FakeStore(log)
        val session = newSession(log, store)
        val executor = GarminApiExecutor(
            TokenManager(store, { AccessToken("t", Long.MAX_VALUE) }),
            MemoryResponseCache(),
            SessionFence(),
            io = StandardTestDispatcher(testScheduler),
            onAuthFailure = session::reportAuthFailure,
        )
        val errors = listOf("a", "b").map { key ->
            async {
                runCatching {
                    executor.getRaw(key, Freshness.MaxAge(60_000L), refresh = true) {
                        Response.error<ResponseBody>(401, "".toResponseBody())
                    }
                }.exceptionOrNull()
            }
        }.awaitAll()
        session.awaitAuthSignOut()
        settle()

        assertTrue(errors.all { it is GarminException && it.requiresLogin })
        assertEquals(listOf("cache", "files", "key"), log)
        assertEquals(SignOutReason.KeyRejected, session.signOutReason.value)
    }
}

/**
 * Runs everything that is due, including the work the code under test started in `backgroundScope`
 * (`advanceUntilIdle` alone leaves background tasks waiting).
 */
@OptIn(ExperimentalCoroutinesApi::class)
private fun TestScope.settle() {
    advanceUntilIdle()
    runCurrent()
}
