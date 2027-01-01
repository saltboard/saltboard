// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.auth

import io.github.saltboard.data.activities.OutingStore
import io.github.saltboard.data.cache.DiskResponseCache
import io.github.saltboard.data.cache.MemoryResponseCache
import io.github.saltboard.data.cache.TwoLevelResponseCache
import io.github.saltboard.data.devlog.NetworkLog
import io.github.saltboard.data.devlog.NetworkLogLevel
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.Outings
import io.github.saltboard.data.repository.AccountReport
import io.github.saltboard.data.repository.GarminRepository
import io.github.saltboard.data.repository.KeyChangeEffect
import io.github.saltboard.data.repository.rereadSavedActivities
import io.github.saltboard.testing.FakeAccountCodes
import io.github.saltboard.testing.FakeClock
import io.github.saltboard.testing.InMemoryCredentialStore
import io.github.saltboard.testing.answer
import io.github.saltboard.testing.garminRepository
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * A change of the key with the real session, store, repository and two-level cache: the joined
 * sessions come back to their account only, and nothing of the old session reaches the new one.
 */
class KeyChangeTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private val fence = SessionFence()
    private val codes = FakeAccountCodes()

    /** Moves on with every look at it, so that a refresh never takes the answer before it. */
    private val ticks = AtomicLong()
    private val clock = FakeClock(millisAt = ticks::incrementAndGet)
    private val credentials = InMemoryCredentialStore()
    private val file by lazy { File(folder.root, "outings.json") }
    private val cache by lazy {
        TwoLevelResponseCache(
            MemoryResponseCache(),
            DiskResponseCache(File(folder.root, "cache")),
            fence,
        )
    }
    private val log = NetworkLog(clock)
    private val requests = AtomicInteger()

    /** Whose lists Garmin sends, as `ownerId` by row. */
    @Volatile
    private var owners: List<Int?> = listOf(OWN)

    /** What a request waits for before it is answered. */
    @Volatile
    private var held: CompletableDeferred<Unit>? = null

    /** What the first wiper of a sign-out waits for. */
    @Volatile
    private var wiping: CompletableDeferred<Unit>? = null

    private val wipingBegan = CompletableDeferred<Unit>()

    private val store: OutingStore by lazy { newStore() }

    private fun newStore() = OutingStore(
        file,
        fence,
        codes,
        clock,
        reread = { enough -> repository.rereadSavedActivities(clock.today(), enough) },
    )

    private val repository: GarminRepository by lazy { newRepository { store.accountReport() } }

    private fun newRepository(reports: () -> AccountReport) = garminRepository(
        clock,
        cache,
        fence = fence,
        accountReports = reports,
        log = log,
    ) { request ->
        requests.incrementAndGet()
        val rows = owners.mapIndexed { i, owner -> """{"activityId":${i + 1},"ownerId":$owner}""" }
        held?.let { runBlocking { it.await() } }
        request.answer(200, rows.toString().toResponseBody())
    }

    private val session by lazy {
        SessionManager(
            credentials,
            TokenManager(credentials, { AccessToken("synthetic", Long.MAX_VALUE) }),
            scope,
            fence,
            wipers = listOf(
                LocalDataWiper {
                    wipingBegan.complete(Unit)
                    wiping?.await()
                    cache.clear()
                },
            ),
            ownWork = store,
        )
    }

    @After
    fun stop() = scope.cancel()

    /** A lock that waits for itself would hang, so every test has an end. */
    private fun test(block: suspend CoroutineScope.() -> Unit) =
        runBlocking { withTimeout(WAIT_MILLIS, block) }

    private suspend fun list() = repository.activities(0, 20, refresh = true)

    private suspend fun joins() = store.outings.first()

    private suspend fun waits() = store.isSetAside.first()

    private suspend fun join() = store.edit { JOINS }

    @Test
    fun theSameAccountHasThemBeforeItsListIsReturned() = test {
        join()
        list()
        session.signOut(SessionEnd.KeyChange)
        assertNull(credentials.apiKey())
        assertEquals(Outings(), joins())
        assertTrue(waits())

        session.signIn(KEY)
        assertEquals("not before the account is known", Outings(), joins())
        list()
        assertEquals(JOINS, joins())
    }

    @Test
    fun aRejectedKeySetsThemAsideToo() = test {
        join()
        list()
        session.reportAuthFailure(GarminException.Unauthorized(), fence.session())
        session.awaitAuthSignOut()
        assertEquals(SignOutReason.KeyRejected, session.signOutReason.value)
        assertTrue(waits())
    }

    @Test
    fun anotherAccountNeverHasThem() = test {
        join()
        list()
        session.signOut(SessionEnd.KeyChange)
        session.signIn(KEY)
        owners = listOf(OTHER)
        list()
        assertEquals(Outings(), joins())
        assertFalse(file.exists())
    }

    @Test
    fun aListWithoutOneOwnerDecidesNothing() = test {
        join()
        list()
        session.signOut(SessionEnd.KeyChange)
        session.signIn(KEY)
        listOf(listOf(OWN, OTHER), listOf(OWN, null), listOf(null), listOf(0), emptyList())
            .forEach {
                owners = it
                val sent = requests.get()
                list()
                assertEquals("asked", sent + 1, requests.get())
                assertTrue("$it", waits())
                assertEquals("$it", Outings(), joins())
            }
    }

    /** An installation from before the code was stored. */
    @Test
    fun theAccountIsLearnedFromSavedListsWithoutARequest() = test {
        list()
        file.writeText("""{"version":1,"joined":[[11,12]],"apart":[]}""")
        val before = requests.get()
        assertEquals("before the question", KeyChangeEffect.Wait, store.onKeyChange.first())
        session.signOut(SessionEnd.KeyChange)
        assertEquals(before, requests.get())
        assertTrue(waits())
        session.signIn(KEY)
        list()
        assertEquals(JOINS, joins())
    }

    @Test
    fun withoutASavedListTheyGo() = test {
        join()
        assertEquals(KeyChangeEffect.Deleted, store.onKeyChange.first())
        session.signOut(SessionEnd.KeyChange)
        assertEquals(0, requests.get())
        assertFalse(file.exists())
    }

    /** The answer was asked for with the old key and comes after the next person signed in. */
    @Test
    fun aLateListOfTheOldAccountIsNotBelieved() = test {
        join()
        list()
        val sent = requests.get()
        val answer = CompletableDeferred<Unit>()
        held = answer
        val late = async(Dispatchers.IO) { list() }
        while (requests.get() == sent) delay(POLL_MILLIS)
        session.signOut(SessionEnd.KeyChange)
        session.signIn(KEY)
        answer.complete(Unit)
        late.await()
        assertEquals(Outings(), joins())
        assertTrue(waits())
    }

    @Test
    fun logOutAfterAnAutomaticSignOutHasBegunLeavesNothing() = test {
        join()
        list()
        val first = CompletableDeferred<Unit>()
        wiping = first
        session.reportAuthFailure(GarminException.Unauthorized(), fence.session())
        wipingBegan.await()
        val logOut = launch(start = CoroutineStart.UNDISPATCHED) { session.signOut() }
        first.complete(Unit)
        session.awaitAuthSignOut()
        logOut.join()
        assertFalse(file.exists())
        assertFalse(codes.hasKey())
    }

    @Test
    fun aLateRejectionOfTheOldKeyDoesNotEndTheNewSession() = test {
        join()
        list()
        val old = fence.session()
        session.signOut(SessionEnd.KeyChange)
        session.signIn(KEY)
        list()
        session.reportAuthFailure(GarminException.Unauthorized(), old)
        session.awaitAuthSignOut()
        assertEquals(KEY, credentials.apiKey())
        assertNull(session.signOutReason.value)
        assertEquals(JOINS, joins())
    }

    /** A request found no key, and the person has signed in since. */
    @Test
    fun aMissingKeyIsNoReasonOnceThereIsOne() = test {
        session.signOut()
        val between = fence.session()
        session.signIn(KEY)
        session.reportAuthFailure(GarminException.NoApiKey(), between)
        session.awaitAuthSignOut()
        assertEquals(KEY, credentials.apiKey())
    }

    /** The process ends after the joins were set aside and before the key was removed. */
    @Test
    fun aSignOutThatWasCutShortLosesNothing() = test {
        join()
        list()
        store.setAside()
        val restarted = newStore()
        assertEquals(Outings(), restarted.outings.first())
        assertEquals("still signed in", "key", credentials.apiKey())
        newRepository { restarted.accountReport() }.activities(0, 20)
        assertEquals(JOINS, restarted.outings.first())
    }

    @Test
    fun aStoreThatFailsDoesNotFailTheList() = test {
        val failing = newRepository { { throw IOException("synthetic") } }
        assertEquals(1, failing.activities(0, 20).size)
    }

    @Test
    fun theLogNamesNoAccount() = test {
        log.setLevel(NetworkLogLevel.Basic)
        join()
        list()
        session.signOut(SessionEnd.KeyChange)
        session.signIn(KEY)
        list()
        val code = checkNotNull(codes.of(AccountNumber(OWN.toLong()), create = false))
        val entries = log.entries.value
        assertTrue("something is logged", entries.isNotEmpty())
        entries.map { it.toString() }.forEach {
            assertFalse(it, code in it)
            assertFalse(it, "$OWN" in it)
        }
    }

    private companion object {
        /** Synthetic account numbers. */
        const val OWN = 777777
        const val OTHER = 888888
        const val KEY = "synthetic-personal-api-key-0003"
        const val WAIT_MILLIS = 20_000L
        const val POLL_MILLIS = 5L
        val JOINS = Outings().join(listOf(11, 12))
    }
}
