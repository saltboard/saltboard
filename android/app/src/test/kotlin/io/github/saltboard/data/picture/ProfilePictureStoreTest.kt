// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.picture

import android.graphics.Bitmap
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import io.github.saltboard.data.auth.SessionFence
import io.github.saltboard.data.auth.SessionManager
import io.github.saltboard.data.prefs.AppPreferences
import io.github.saltboard.qa.SyntheticPicture
import io.github.saltboard.testing.FakeClock
import io.github.saltboard.testing.InMemoryCredentialStore
import io.github.saltboard.testing.fakeTokens
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Collections
import java.util.concurrent.CountDownLatch
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * [ProfilePictureStore]: when the picture is asked for, what is kept, and that nothing is left after
 * the switch, "Clear saved data" and sign-out, also while a load is running.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = android.app.Application::class)
class ProfilePictureStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val root get() = folder.root
    private val dir get() = File(root, "profile-picture")
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val preferences = AppPreferences(
        PreferenceDataStoreFactory.create(scope = scope) { File(root, "p.preferences_pb") },
    ) { "PL" }
    private val fence = SessionFence()

    private var now = Instant.parse("2026-12-05T10:00:00Z").toEpochMilli()

    /** The addresses asked for, in order. */
    private val asked: MutableList<String> = Collections.synchronizedList(mutableListOf())

    /** What the server answers; a test may let it wait. */
    private var answer: suspend () -> PictureAnswer = { PictureAnswer.File(PNG) }

    private val stores = mutableListOf<Pair<ProfilePictureStore, Job>>()

    /** The store as the app has it after a start; the one before it has ended. */
    private fun start(reread: suspend () -> Unit = {}): ProfilePictureStore {
        stores.lastOrNull()?.let { (_, job) -> runBlocking { job.cancelAndJoin() } }
        val job = SupervisorJob(scope.coroutineContext.job)
        val source = PictureSource { address ->
            asked += address.url.encodedPath
            answer()
        }
        val clock = FakeClock({ LocalDate.parse("2026-12-05") }, { now }, { ZoneOffset.UTC })
        val appScope = CoroutineScope(Dispatchers.IO + job)
        return ProfilePictureStore(
            preferences,
            source,
            dir,
            fence,
            appScope,
            Dispatchers.IO,
            clock,
            reread,
        ).also { stores += it to job }
    }

    private fun startOn(): ProfilePictureStore = start().also { runBlocking { it.setShown(true) } }

    @After
    fun tearDown() {
        runBlocking { scope.coroutineContext.job.cancelAndJoin() }
    }

    /** What an activity list fetched [ago] says; waits until all it leads to is done. */
    private fun ProfilePictureStore.tell(path: String?, ago: Duration = Duration.ZERO) {
        offer(own(path), now - ago.toMillis(), fence.generation())
        idle()
    }

    private fun own(path: String?) =
        OwnPicture(path?.let { PictureAddress.parse("https://pictures.example$it") })

    private fun idle() = runBlocking {
        val job = stores.last().second
        // A job can start another one.
        while (true) job.children.firstOrNull()?.join() ?: break
    }

    private val files: List<String>
        get() = dir.walkTopDown().filter { it.isFile }.map { it.name }.sorted().toList()

    private fun later(duration: Duration) {
        now += duration.toMillis()
    }

    // ---------------------------------------------------------------- off and on

    @Test
    fun offIsTheDefaultAndMeansNoRequestAndNoFile() {
        val store = start()
        store.tell("/a.png")
        assertFalse(runBlocking { preferences.showProfilePicture.first() })
        assertEquals(emptyList<String>(), asked)
        assertEquals(emptyList<String>(), files)
        assertNull(store.picture.value)
    }

    @Test
    fun onItIsLoadedOnceAndShownAgainAfterAStart() {
        val store = startOn()
        assertEquals("turning it on alone asks for nothing", emptyList<String>(), asked)
        repeat(3) { store.tell("/a.png") }
        assertSynthetic(store.picture.value)
        assertEquals(listOf("picture.png", "record.json"), files)
        later(Duration.ofDays(400))
        val next = start()
        idle()
        assertSynthetic(next.picture.value)
        next.tell("/a.png")
        assertEquals(listOf("/a.png"), asked)
    }

    @Test
    fun turningItOnReadsTheSavedListsAgain() {
        lateinit var store: ProfilePictureStore
        store = start(reread = { store.offer(own("/a.png"), now, fence.generation()) })
        runBlocking { store.setShown(true) }
        idle()
        assertSynthetic(store.picture.value)
        runBlocking { store.setShown(false) }
        idle()
        assertEquals(listOf("/a.png"), asked)
    }

    @Test
    fun theAddressIsNotKept() {
        startOn().tell("/a.png")
        dir.walkTopDown().filter { it.isFile }.forEach { file ->
            val text = file.readBytes().toString(Charsets.ISO_8859_1)
            assertFalse(file.name, "pictures.example" in text || "a.png" in text)
        }
    }

    /** What a file holds besides the picture (a place, a name) does not stay on the phone. */
    @Test
    fun whatIsKeptIsAPictureOfTheAppsOwn() {
        answer = { PictureAnswer.File(PNG + "hidden words".toByteArray()) }
        startOn().tell("/a.png")
        val kept = File(dir, "picture.png").readBytes().toString(Charsets.ISO_8859_1)
        assertFalse("hidden words" in kept)
    }

    // ---------------------------------------------------------------- no picture, another picture

    @Test
    fun anAccountWithoutAPictureIsNormal() {
        val store = startOn()
        repeat(3) { store.tell(null) }
        assertNull(store.picture.value)
        assertEquals(emptyList<String>(), asked)
        assertEquals(listOf("record.json"), files)
        // A picture chosen later comes with the next list.
        store.tell("/a.png")
        assertSynthetic(store.picture.value)
    }

    @Test
    fun aRemovedPictureIsDeleted() {
        val store = startOn()
        store.tell("/a.png")
        store.tell(null)
        assertNull(store.picture.value)
        assertEquals(listOf("record.json"), files)
    }

    @Test
    fun aChangedAddressIsLoadedAndAnOlderListChangesNothing() {
        val store = startOn()
        store.tell("/a.png")
        later(Duration.ofDays(1))
        store.tell("/b.png")
        assertEquals(listOf("/a.png", "/b.png"), asked)
        later(Duration.ofDays(1))
        // Saved lists of settled days stay for good and still name the first picture, or none.
        store.tell("/a.png", ago = Duration.ofDays(2))
        store.tell(null, ago = Duration.ofDays(2))
        assertEquals(listOf("/a.png", "/b.png"), asked)
        assertSynthetic(store.picture.value)
    }

    // ---------------------------------------------------------------- failures

    @Test
    fun offlineTheGlyphStaysAndItIsTriedAgainAfterAnHour() {
        answer = { PictureAnswer.Unreachable }
        startOn().tell("/a.png")
        assertNull(start().also { it.tell("/a.png") }.picture.value)
        later(Duration.ofMinutes(59))
        stores.last().first.tell("/a.png")
        assertEquals("not at every start", 1, asked.size)
        later(Duration.ofMinutes(1))
        answer = { PictureAnswer.File(PNG) }
        stores.last().first.tell("/a.png")
        assertEquals(2, asked.size)
        assertSynthetic(stores.last().first.picture.value)
    }

    @Test
    fun aRefusedAddressIsAskedForAgainAfterAWeek() {
        val notAPicture = PictureAnswer.File("<html>".toByteArray())
        listOf(PictureAnswer.Refused, notAPicture).forEachIndexed { index, no ->
            answer = { no }
            asked.clear()
            val store = startOn()
            store.tell("/$index.png")
            later(Duration.ofDays(6))
            store.tell("/$index.png")
            assertNull(store.picture.value)
            assertEquals(1, asked.size)
            later(Duration.ofDays(1))
            store.tell("/$index.png")
            assertEquals(2, asked.size)
            later(Duration.ofHours(1))
            // Another address has its own chance.
            store.tell("/other$index.png")
            assertEquals(3, asked.size)
            later(Duration.ofHours(1))
        }
    }

    @Test
    fun theKeptPictureStaysWhenTheNewOneFails() {
        val store = startOn()
        store.tell("/a.png")
        listOf(PictureAnswer.Refused, PictureAnswer.Unreachable).forEach { failure ->
            later(Duration.ofDays(8))
            answer = { failure }
            store.tell("/b.png")
            assertSynthetic(store.picture.value)
        }
        assertSynthetic(start().also { idle() }.picture.value)
    }

    @Test
    fun aClockSetBackHoldsNothingUp() {
        answer = { PictureAnswer.Unreachable }
        val store = startOn()
        store.tell("/a.png")
        later(Duration.ofDays(-300))
        store.tell("/a.png")
        assertEquals(2, asked.size)
    }

    @Test
    fun damagedFilesAreNoPictureAndNoCrash() {
        startOn().tell("/a.png")
        listOf("picture.png", "record.json").forEach { File(dir, it).writeText("damaged") }
        val store = start()
        idle()
        assertNull(store.picture.value)
        store.tell("/a.png")
        assertSynthetic(store.picture.value)
    }

    // ---------------------------------------------------------------- deleting

    @Test
    fun theSwitchDeletesIt() = deletes({ it.setShown(false) }, isOn = false)

    @Test
    fun clearSavedDataDeletesItAndKeepsTheSetting() = deletes({ it.clear() }, isOn = true)

    @Test
    fun signOutDeletesItAndTurnsTheSettingOff() = deletes(::signOut, isOn = false)

    private suspend fun signOut(store: ProfilePictureStore) =
        SessionManager(InMemoryCredentialStore(), fakeTokens(), scope, fence, listOf(store))
            .signOut()

    /** [delete] leaves nothing: of a kept picture, and of one whose load is running. */
    private fun deletes(delete: suspend (ProfilePictureStore) -> Unit, isOn: Boolean) {
        val store = startOn()
        store.tell("/a.png")
        assertSynthetic(store.picture.value)
        runBlocking { delete(store) }
        assertGone(store, isOn)

        runBlocking { store.setShown(true) }
        val called = CompletableDeferred<Unit>()
        val respond = CompletableDeferred<Unit>()
        var ended = false
        answer = {
            called.complete(Unit)
            try {
                respond.await()
            } finally {
                ended = true
            }
            PictureAnswer.File(PNG)
        }
        store.offer(own("/late.png"), now, fence.generation())
        runBlocking {
            called.await()
            delete(store)
        }
        respond.complete(Unit)
        idle()
        assertTrue("the request goes on", ended)
        assertGone(store, isOn)
        assertNull(start().also { idle() }.picture.value)
    }

    /** The answer is there and only waits to be written when the picture is deleted. */
    @Test
    fun anAnswerThatIgnoresTheCancellationIsNotWritten() {
        val store = startOn()
        val called = CompletableDeferred<Unit>()
        val respond = CountDownLatch(1)
        answer = {
            called.complete(Unit)
            respond.await()
            PictureAnswer.File(PNG)
        }
        store.offer(own("/late.png"), now, fence.generation())
        runBlocking {
            called.await()
            store.setShown(false)
        }
        respond.countDown()
        idle()
        assertGone(store, isOn = false)
    }

    /** A load that was held up (the phone slept, its clock was set) while the next one starts. */
    @Test
    fun theSwitchEndsEveryLoadNotOnlyTheLast() {
        val store = startOn()
        val called = Channel<CountDownLatch>(Channel.UNLIMITED)
        answer = {
            val respond = CountDownLatch(1)
            called.send(respond)
            respond.await()
            PictureAnswer.File(PNG)
        }
        store.offer(own("/a.png"), now, fence.generation())
        val first = runBlocking { called.receive() }
        later(Duration.ofHours(2))
        store.offer(own("/b.png"), now, fence.generation())
        val second = runBlocking { called.receive() }
        runBlocking { store.setShown(false) }
        first.countDown()
        second.countDown()
        idle()
        assertGone(store, isOn = false)
    }

    /** The person removes the picture in Garmin Connect while the app is still loading it. */
    @Test
    fun aPictureRemovedWhileItLoadsDoesNotAppear() {
        val store = startOn()
        val called = CompletableDeferred<Unit>()
        val respond = CountDownLatch(1)
        answer = {
            called.complete(Unit)
            respond.await()
            PictureAnswer.File(PNG)
        }
        store.offer(own("/a.png"), now, fence.generation())
        runBlocking { called.await() }
        store.offer(own(null), now + 1, fence.generation())
        // Takes the same lock, so the list has had its turn.
        runBlocking { store.setShown(true) }
        respond.countDown()
        idle()
        assertNull(store.picture.value)
        assertEquals(listOf("record.json"), files)
    }

    /** A list that was asked for with the key of an account that has signed out since. */
    @Test
    fun aListOfTheAccountBeforeSaysNothing() {
        val store = startOn()
        val before = fence.generation()
        runBlocking {
            signOut(store)
            store.setShown(true)
        }
        store.offer(own("/before.png"), now, before)
        idle()
        assertEquals(emptyList<String>(), asked)
        assertEquals(emptyList<String>(), files)
    }

    /** Without room for the note that it was asked, every start would ask again. */
    @Test
    fun whereNothingCanBeSavedNothingIsAskedFor() {
        val store = startOn()
        idle()
        dir.deleteRecursively()
        dir.writeText("no folder")
        store.tell("/a.png")
        assertEquals(emptyList<String>(), asked)
        assertNull(store.picture.value)
    }

    @Test
    fun whatAnUnfinishedDeletionLeftGoesAtTheNextStart() {
        startOn().tell("/a.png")
        runBlocking { preferences.setShowProfilePicture(false) }
        val store = start()
        idle()
        assertGone(store, isOn = false)
    }

    private fun assertGone(store: ProfilePictureStore, isOn: Boolean) {
        assertNull(store.picture.value)
        assertEquals(emptyList<String>(), files)
        assertEquals(isOn, runBlocking { preferences.showProfilePicture.first() })
    }

    private fun assertSynthetic(picture: Bitmap?) {
        assertNotNull(picture)
        assertEquals(SyntheticPicture.FIRST, picture?.getPixel(10, 10))
    }

    private companion object {
        val PNG: ByteArray by lazy {
            ByteArrayOutputStream().also {
                SyntheticPicture.bitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
            }.toByteArray()
        }
    }
}
