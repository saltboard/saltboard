// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.activities

import io.github.saltboard.data.auth.AccountNumber
import io.github.saltboard.data.auth.SessionFence
import io.github.saltboard.data.model.Outings
import io.github.saltboard.data.model.OutingsNotice
import io.github.saltboard.data.repository.KeyChangeEffect
import io.github.saltboard.testing.FakeAccountCodes
import io.github.saltboard.testing.FakeClock
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Joined sessions after a change of the key: what sets them aside, brings them back or deletes. */
@OptIn(ExperimentalCoroutinesApi::class)
class OutingSetAsideTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val file by lazy { File(folder.root, "outings.json") }
    private val fence = SessionFence()
    private val codes = FakeAccountCodes()
    private var now = START

    private fun TestScope.store(target: File = file) = OutingStore(
        target,
        fence,
        codes,
        FakeClock(millisAt = { now }),
        StandardTestDispatcher(testScheduler),
    )

    private suspend fun OutingStore.now() = outings.first()

    private suspend fun OutingStore.list(account: AccountNumber) = accountReport()(account)

    /** A store whose joined sessions of [OWN] are set aside. */
    private suspend fun TestScope.setAside(): OutingStore = store().apply {
        edit { it.join(listOf(11, 12)).keepApart(listOf(13, 14)) }
        list(OWN)
        setAside()
    }

    private fun assertNothingLeft() {
        assertEquals(emptyList<String>(), folder.root.list().orEmpty().toList())
        assertFalse("the key of the codes", codes.hasKey())
    }

    @Test
    fun aListOfTheSameAccountBringsThemBack() = runTest {
        val store = setAside()
        store.setNotice(null)
        assertEquals("no screen has them", Outings(), store.now())
        assertTrue(store.isSetAside.first())

        store.list(OWN)
        assertEquals(JOINS, store.now())
        assertFalse(store.isSetAside.first())
        assertEquals("after a restart", JOINS, store().now())
    }

    @Test
    fun aListOfAnotherAccountDeletesThem() = runTest {
        val store = setAside()
        store.list(OTHER)
        assertEquals(Outings(), store.now())
        assertFalse(store.isSetAside.first())
        assertNothingLeft()
    }

    @Test
    fun withoutAnAccountTheyAreDeleted() = runTest {
        val store = store()
        store.edit { it.join(listOf(11, 12)) }
        store.setNotice(OutingsNotice.NotStored)
        store.setAside()
        assertNull(store.notice.value)
        assertNothingLeft()
    }

    @Test
    fun aKeyLostAgainKeepsTheFirstDate() = runTest {
        setAside()
        val before = file.readText()
        now += TimeUnit.DAYS.toMillis(20)
        // Joined before any list has named the account: nobody can tell later whose these are.
        store().edit { it.join(listOf(21, 22)) }
        store().setAside()
        assertEquals(before, file.readText())

        now += TimeUnit.DAYS.toMillis(10)
        store().removeOver()
        assertNothingLeft()
    }

    @Test
    fun theyWaitThirtyDaysAndNoLonger() = runTest {
        val store = setAside()
        now = START + LIMIT - 1
        store.removeOver()
        assertTrue(store.isSetAside.first())

        now = START + LIMIT
        assertFalse("Login says nothing of them", store().isSetAside.first())
        store.list(OWN)
        assertEquals("too late", Outings(), store.now())
        assertNothingLeft()
    }

    @Test
    fun aClockThatIsSetBackDoesNotKeepThemForYears() = runTest {
        setAside()
        now = START - DAY
        store().removeOver()
        assertTrue("a small correction", store().isSetAside.first())
        now = START - DAY - 1
        store().removeOver()
        assertNothingLeft()
    }

    /** The choice made last wins where the two say different things about an activity. */
    @Test
    fun sessionsJoinedMeanwhileAreMerged() = runTest {
        setAside()
        val store = store()
        store.edit { it.join(listOf(13, 14)).join(listOf(21, 22)) }
        store.list(OWN)
        assertEquals(
            setOf(listOf(11L, 12L), listOf(13L, 14L), listOf(21L, 22L)),
            store.now().joined.toSet(),
        )
        assertEquals(emptyList<List<Long>>(), store.now().apart)
        assertFalse(store.isSetAside.first())
    }

    @Test
    fun sessionsJoinedMeanwhileStayWhenTheOthersBelongToSomebodyElse() = runTest {
        setAside()
        val store = store()
        store.edit { it.join(listOf(21, 22)) }
        store.list(OTHER)
        assertEquals(Outings().join(listOf(21, 22)), store.now())
        assertEquals("only these", store.now(), store().now())
    }

    /** A new secret would make the code of another account of the same number. */
    @Test
    fun withoutTheKeyOfTheCodesNobodyIsRecognised() = runTest {
        val store = setAside()
        val before = file.readText()
        codes.failing = true
        store.list(OWN)
        codes.failing = false
        codes.lose()
        store.list(OWN)
        assertEquals(before, file.readText())
        assertFalse("none is made", codes.hasKey())
        now += LIMIT
        store.removeOver()
        assertNothingLeft()
    }

    /** In use they are of the account that is signed in, whatever the phone has lost. */
    @Test
    fun joinedSessionsInUseGetANewCodeWhenTheKeyIsLost() = runTest {
        store().apply {
            edit { it.join(listOf(11, 12)) }
            list(OWN)
        }
        codes.lose()
        val store = store()
        store.list(OWN)
        store.setAside()
        store.list(OWN)
        assertEquals(Outings().join(listOf(11, 12)), store.now())
    }

    @Test
    fun aLostKeyMeansThatTheAccountIsNotKnown() = runTest {
        val store = store()
        store.edit { it.join(listOf(11, 12)) }
        store.list(OWN)
        codes.lose()
        store.setAside()
        assertNothingLeft()
    }

    @Test
    fun removingThemAndLoggingOutLeaveNothing() = runTest {
        setAside().removeSetAside()
        assertNothingLeft()
        setAside().wipe()
        assertNothingLeft()
    }

    /** The code exists only while there are joined sessions. */
    @Test
    fun theCodeGoesWithTheLastJoinedSession() = runTest {
        val store = store()
        store.list(OWN)
        assertNothingLeft()
        store.edit { it.join(listOf(11, 12)) }
        store.list(OWN)
        assertTrue(codes.hasKey())
        store.edit { Outings() }
        assertNothingLeft()
    }

    @Test
    fun whatCannotBeSetAsideIsDeleted() = runTest {
        val store = store()
        store.edit { it.join(listOf(11, 12)) }
        store.list(OWN)
        // In the way of the file that replaces the old one.
        File(folder.root, "outings.json.tmp").mkdir()
        store.setAside()
        assertNothingLeft()
    }

    @Test
    fun aFileThatCannotBeDeletedIsEmptied() = runTest {
        val stubborn = object : File(folder.root, "outings.json") {
            override fun delete(): Boolean = false
        }
        val store = store(stubborn)
        store.edit { it.join(listOf(11, 12)) }
        store.wipe()
        assertEquals(0, file.length())
        assertEquals(Outings(), store.now())
    }

    /** Today's version reads and writes the same file, so a change of the version loses nothing. */
    @Test
    fun theFileHoldsOnlyIdsTheCodeAndTheDate() = runTest {
        file.writeText("""{"version":1,"joined":[[11,12]],"apart":[[13,14]]}""")
        val store = store()
        assertEquals(JOINS, store.now())
        store.list(OWN)
        val code = codes.of(OWN, create = false)
        val groups = """"joined":[[11,12]],"apart":[[13,14]]"""
        assertEquals("""{"version":1,$groups,"account":"$code"}""", file.readText())
        store.setAside()
        assertEquals(
            """{"version":1,"joined":[],"apart":[],""" +
                """"aside":{"account":"$code","since":$START,$groups}}""",
            file.readText(),
        )
    }

    /** What the question of "Replace key" says is what [OutingStore.setAside] then does. */
    @Test
    fun theEffectOfAKeyChangeIsKnownBeforeIt() = runTest {
        val store = store()
        suspend fun effect() = store.onKeyChange.first()
        assertEquals(KeyChangeEffect.NoneJoined, effect())
        store.edit { it.join(listOf(11, 12)) }
        assertEquals("no list has named the account", KeyChangeEffect.Deleted, effect())
        store.list(OWN)
        assertEquals(KeyChangeEffect.Wait, effect())
        codes.lose()
        assertEquals("the code says nothing now", KeyChangeEffect.Deleted, effect())
        store.list(OWN)
        assertEquals("a new code", KeyChangeEffect.Wait, effect())

        store.setAside()
        assertEquals("those that wait go on waiting", KeyChangeEffect.Wait, effect())
        store.edit { it.join(listOf(21, 22)) }
        assertEquals("these have no account", KeyChangeEffect.Deleted, effect())
    }

    @Test
    fun aDamagedFileIsNothing() = runTest {
        setAside()
        val whole = file.readText()
        listOf("", whole.dropLast(3), whole.replace("\"since\":$START,", "")).forEach {
            file.writeText(it)
            assertFalse(it, store().isSetAside.first())
            store().list(OWN)
            assertEquals(it, Outings(), store().now())
            store().setAside()
            assertFalse(it, file.exists())
        }
    }

    @Test
    fun noTextTellsTheAccount() = runTest {
        setAside()
        val code = checkNotNull(codes.of(OWN, create = false))
        val aside = SetAside(code, START, listOf(listOf(11, 12)))
        val texts = listOf(
            OWN.toString(),
            aside.toString(),
            OutingFile(JOINS, code, aside).toString(),
            store().apply { list(OWN) }.now().toString(),
        )
        texts.forEach {
            assertFalse(it, code in it)
            assertFalse(it, OWN.value.toString() in it)
        }
        assertFalse("the number in the file", OWN.value.toString() in file.readText())
    }

    private companion object {
        /** Synthetic account numbers, unlike any activity id or time here. */
        val OWN = AccountNumber(777)
        val OTHER = AccountNumber(888)
        val JOINS = Outings().join(listOf(11, 12)).keepApart(listOf(13, 14))
        val DAY = TimeUnit.DAYS.toMillis(1)
        val LIMIT = TimeUnit.DAYS.toMillis(30)
        const val START = 1_600_000_000_000L
    }
}
