// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.reset

import io.github.saltboard.data.auth.LocalDataWiper
import io.github.saltboard.data.auth.SessionFence
import io.github.saltboard.data.cache.MemoryResponseCache
import io.github.saltboard.testing.FakeClock
import io.github.saltboard.testing.answer
import io.github.saltboard.testing.garminRepository
import java.io.IOException
import java.time.LocalDate
import java.util.concurrent.CountDownLatch
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * "Reset to defaults" and "Clear saved data": the order of the steps, what a failing one means, a
 * repeat, and that no answer asked for before brings the old data back.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AppResetTest {
    private val log = mutableListOf<String>()
    private val broken = mutableSetOf<String>()

    private fun step(name: String) = LocalDataWiper {
        if (name in broken) throw IOException(name)
        log += name
    }

    private fun CoroutineScope.reset(
        fence: SessionFence = SessionFence(),
        vararg steps: LocalDataWiper = arrayOf(step("picture"), step("data"), step("settings")),
    ) = AppReset(this, fence, listOf(step("data")), steps.toList()) {
        if ("language" in broken) error("language")
        log += "language"
        "pl"
    }

    @Test
    fun theLanguageComesLast() = runTest {
        val reset = reset()
        assertNull(reset.outcome.value)
        reset.resetToDefaults()
        advanceUntilIdle()
        assertEquals(listOf("picture", "data", "settings", "language"), log)
        val done = ResetOutcome(complete = true, leavingLanguage = "pl", number = 1)
        assertEquals(done, reset.outcome.value)
        reset.applied()
        val applied = checkNotNull(reset.outcome.value)
        assertTrue(applied.applied)
        reset.messageShown(applied)
        assertNull(reset.outcome.value)
        reset.applied()
        assertNull("nothing to apply", reset.outcome.value)
    }

    /** Whichever step fails: the others still run, nothing says "done", and a repeat finishes. */
    @Test
    fun aFailingStepIsNotDoneAndCanBeRepeated() = runTest {
        val all = listOf("picture", "data", "settings", "language")
        all.forEach { failing ->
            log.clear()
            broken += failing
            val reset = reset()
            reset.resetToDefaults()
            advanceUntilIdle()
            assertEquals(failing, false, reset.outcome.value?.complete)
            assertEquals(all - failing, log)

            log.clear()
            broken.clear()
            reset.resetToDefaults()
            advanceUntilIdle()
            assertEquals(failing, true, reset.outcome.value?.complete)
            assertEquals(all, log)
        }
    }

    /**
     * The message of the first try ends when the second one does, and must not take its outcome.
     */
    @Test
    fun theEndOfAnOlderMessageLeavesTheNewOutcome() = runTest {
        val reset = reset()
        broken += "data"
        reset.resetToDefaults()
        advanceUntilIdle()
        val first = checkNotNull(reset.outcome.value)
        reset.resetToDefaults()
        advanceUntilIdle()
        reset.messageShown(first)
        val second = checkNotNull(reset.outcome.value)
        assertEquals("both failed", first.complete, second.complete)
        reset.messageShown(second)
        assertNull(reset.outcome.value)
    }

    @Test
    fun clearingSavedDataTakesOnlyItsOwnSteps() = runTest {
        val reset = reset()
        assertTrue(reset.clearSavedData())
        assertEquals(listOf("data"), log)
        assertNull("no message of a reset", reset.outcome.value)
        broken += "data"
        assertFalse(reset.clearSavedData())
    }

    /** The map tiles can take seconds: new answers are stored meanwhile, and "done" waits. */
    @Test
    fun aSlowStepOutsideTheFenceHoldsUpNoWrite() = runTest {
        val fence = SessionFence()
        val tiles = CompletableDeferred<Unit>()
        val slow = LocalDataWiper {
            tiles.await()
            log += "tiles"
        }
        val steps = listOf(step("data"))
        val reset = AppReset(this, fence, steps, steps, listOf(slow)) {
            log += "language"
            null
        }
        reset.resetToDefaults()
        val clearing = async { reset.clearSavedData() }
        runCurrent()
        assertTrue(fence.write(fence.generation()) { log += "new answer" })
        assertNull("not done yet", reset.outcome.value)
        assertFalse(clearing.isCompleted)

        tiles.complete(Unit)
        advanceUntilIdle()
        assertEquals(true, reset.outcome.value?.complete)
        assertTrue(clearing.await())
        assertEquals(listOf("data", "data", "new answer"), log.take(3))
        assertEquals("the language comes after the tiles", 1, log.count { it == "language" })
        assertTrue(log.indexOf("language") > log.indexOf("tiles"))
    }

    @Test
    fun tilesThatStayMeanNotDone() = runTest {
        val steps = listOf(step("data"))
        broken += "tiles"
        val reset = AppReset(this, SessionFence(), steps, steps, listOf(step("tiles")))
        reset.resetToDefaults()
        advanceUntilIdle()
        assertEquals(false, reset.outcome.value?.complete)
        assertFalse(reset.clearSavedData())
    }

    /** Settings and Today can both be on screen: the first that asks shows it, the other never. */
    @Test
    fun oneScreenShowsTheMessage() = runTest {
        val reset = reset()
        reset.resetToDefaults()
        advanceUntilIdle()
        val shown = checkNotNull(reset.outcome.value)
        assertTrue(reset.mayShow(shown, ResetMessagePlace.Today))
        assertFalse(reset.mayShow(shown, ResetMessagePlace.Settings))
        assertTrue("after a rotation", reset.mayShow(shown, ResetMessagePlace.Today))
        reset.messageShown(shown)
        assertFalse(reset.mayShow(shown, ResetMessagePlace.Today))
    }

    @Test
    fun oneResetRunsAtATime() = runTest {
        val mayFinish = CompletableDeferred<Unit>()
        val slow = LocalDataWiper {
            log += "slow"
            mayFinish.await()
        }
        val reset = reset(SessionFence(), slow)
        reset.resetToDefaults()
        runCurrent()
        reset.resetToDefaults()
        mayFinish.complete(Unit)
        advanceUntilIdle()
        assertEquals(listOf("slow", "language"), log)
    }

    /** An answer that Garmin sends after the reset, to a request from before it, is not stored. */
    @Test
    fun anAnswerFromBeforeTheResetIsNotStored() = runBlocking {
        assertNothingComesBack { reset ->
            reset.resetToDefaults()
            assertEquals(true, reset.outcome.first { it != null }?.complete)
        }
    }

    @Test
    fun anAnswerFromBeforeClearingIsNotStored() = runBlocking {
        assertNothingComesBack { reset -> assertTrue(reset.clearSavedData()) }
    }

    private suspend fun CoroutineScope.assertNothingComesBack(clear: suspend (AppReset) -> Unit) {
        val fence = SessionFence()
        val cache = MemoryResponseCache()
        val asked = CountDownLatch(1)
        val mayAnswer = CountDownLatch(1)
        val day = LocalDate.of(2026, 12, 1)
        val repository = garminRepository(FakeClock(day), cache, fence = fence) { request ->
            asked.countDown()
            mayAnswer.await()
            request.answer(200, """{"calendarDate":"$day"}""".toResponseBody())
        }
        cache.put("saved before", "{}", 0)
        val loading = async(Dispatchers.IO) { repository.dailySummary(day) }
        asked.await()
        val clearing = listOf(LocalDataWiper { repository.clearCache() })
        clear(AppReset(CoroutineScope(Dispatchers.Default), fence, clearing, clearing))
        mayAnswer.countDown()
        loading.await()
        assertEquals("saved after it was cleared", 0L, cache.sizeChars)

        repository.dailySummary(day)
        assertTrue("a new answer is saved", cache.sizeChars > 0)
    }
}
