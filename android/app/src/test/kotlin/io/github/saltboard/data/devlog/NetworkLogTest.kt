// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.devlog

import io.github.saltboard.data.devlog.NetworkLogEntry.Body
import io.github.saltboard.data.devlog.NetworkLogEntry.Kind
import io.github.saltboard.testing.FakeClock
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The network log (#224): a bounded ring buffer in memory, newest first, that records nothing
 * while off, empties when turned off or when the extended level ends, drops entries of requests
 * that outlived a clear, and masks the secrets of every entry and of the copied text.
 */
class NetworkLogTest {
    private var now = 1_000L
    private val clock = FakeClock({ LocalDate.of(2026, 12, 18) }, { now }, { ZoneOffset.UTC })
    private val log = NetworkLog(clock, secrets = { listOf(SECRET) }, capacity = 3)

    private fun request(level: NetworkLogLevel, path: String = "/x", body: Body = Body.None) =
        NetworkLogEntry(
            level = level,
            kind = Kind.Request,
            method = "GET",
            target = path,
            status = 200,
            durationMillis = 5,
            body = body,
        )

    @Test
    fun offKeepsNothing() {
        log.add(request(NetworkLogLevel.Basic))
        log.event(Kind.CacheFresh, "sleep/2026-12-01")
        assertTrue(log.entries.value.isEmpty())
    }

    @Test
    fun newestFirstAndBounded() {
        log.setLevel(NetworkLogLevel.Basic)
        for (i in 1..5) {
            now = i * 1_000L
            log.add(request(NetworkLogLevel.Basic, "/$i"))
        }
        assertEquals(listOf("/5", "/4", "/3"), log.entries.value.map { it.target })
        assertEquals(listOf(5L, 4L, 3L), log.entries.value.map { it.id })
        assertEquals(5_000L, log.entries.value.first().atMillis)
        assertEquals("/4", log.entry(4)?.target)
        assertNull(log.entry(1))
    }

    @Test
    fun turningOffOrLeavingExtendedEmptiesTheLog() {
        log.setLevel(NetworkLogLevel.Basic)
        log.add(request(NetworkLogLevel.Basic))
        log.setLevel(NetworkLogLevel.Extended)
        assertEquals("turning extended on keeps the basic entries", 1, log.entries.value.size)
        log.add(request(NetworkLogLevel.Extended, body = Body.Text("{\"hr\":61}", false)))
        log.setLevel(NetworkLogLevel.Basic)
        assertTrue("health values must not outlive the extended level", log.entries.value.isEmpty())
        log.add(request(NetworkLogLevel.Basic))
        log.setLevel(NetworkLogLevel.Off)
        assertTrue(log.entries.value.isEmpty())
    }

    @Test
    fun anEntryOfAnotherLevelIsDropped() {
        log.setLevel(NetworkLogLevel.Basic)
        log.add(request(NetworkLogLevel.Extended, body = Body.Text("{\"hr\":61}", false)))
        assertTrue(log.entries.value.isEmpty())
    }

    @Test
    fun aRequestThatOutlivesAClearAddsNothing() {
        log.setLevel(NetworkLogLevel.Basic)
        val started = log.generation()
        log.clear()
        log.add(request(NetworkLogLevel.Basic), started)
        assertTrue(log.entries.value.isEmpty())
        log.add(request(NetworkLogLevel.Basic), log.generation())
        assertEquals(1, log.entries.value.size)
    }

    @Test
    fun eventsAreRedactedAtTheBasicLevelOnly() {
        log.setLevel(NetworkLogLevel.Basic)
        log.event(Kind.CacheFresh, "activity-details/123456")
        assertEquals("activity-details/{id}", log.entries.value.single().target)
        log.setLevel(NetworkLogLevel.Extended)
        log.event(Kind.LoadFailed, "sleep/2026-12-01", "Http 500")
        val entry = log.entries.value.first()
        assertEquals("sleep/2026-12-01", entry.target)
        assertEquals("Http 500", entry.detail)
        assertEquals(NetworkLogEntry.Outcome.Error, entry.outcome)
    }

    @Test
    fun everyEntryAndTheCopiedTextAreMasked() {
        log.setLevel(NetworkLogLevel.Extended)
        log.add(
            request(
                NetworkLogLevel.Extended,
                "/x?a=$SECRET",
                Body.Text("""{"echo":"$SECRET","token":"t-0123456789"}""", false),
            ),
        )
        val entry = log.entries.value.single()
        val text = log.copyText(log.entries.value)
        for (s in listOf(entry.target, (entry.body as Body.Text).value, text)) {
            assertFalse(s, s.contains(SECRET))
            assertFalse(s, s.contains("t-0123456789"))
        }
        val line = "1970-01-01T00:00:01Z GET /x?a=*** -> 200 (5 ms) [extended]"
        assertTrue(text, text.startsWith(line))
        assertTrue(text, text.contains("\n  body:\n  {\"echo\":\"***\",\"token\":\"***\"}"))
    }

    @Test
    fun theLogHoldsNoFileOrContext() {
        // Memory only: nothing in the log could reach a disk, a preference or an Android context.
        val types = NetworkLog::class.java.declaredFields.map { it.type.name }
        val forbidden = listOf("java.io.File", "android.content.Context", "androidx.datastore")
        assertTrue(types.toString(), types.none { type -> forbidden.any { type.startsWith(it) } })
    }

    private companion object {
        const val SECRET = "synthetic-secret-0123456789"
    }
}
