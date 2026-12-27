// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.error

import io.github.saltboard.data.network.SafeLoggingInterceptor
import kotlinx.serialization.SerializationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Exception messages carry only redacted paths, never a cause's message. */
class SafePathTest {
    @Test
    fun cacheKeysLoseDatesAndIds() {
        assertEquals("sleep/{date}", SafePath.redact("sleep/2026-12-01"))
        assertEquals("steps/{date}/{date}", SafePath.redact("steps/2026-11-04/2026-12-01"))
        assertEquals("activity/{id}/details", SafePath.redact("activity/21234567890/details"))
        assertEquals("day/{date}/{id}", SafePath.redact("day/2026-12-01/2"))
        assertEquals("profile/settings", SafePath.redact("profile/settings"))
        assertEquals("token", SafePath.redact("token"))
    }

    @Test
    fun queriesHostsAndKeyLikeSegmentsAreDropped() {
        assertEquals(
            "/wellness/daily?{query}",
            SafePath.redact("/wellness/daily?calendarDate=2026-12-01&token=abc"),
        )
        assertEquals(
            "/activity-service/activity/{id}?{query}",
            SafePath.redact("https://$HOST/activity-service/activity/42?a=1"),
        )
        assertEquals("/x/{redacted}", SafePath.redact("/x/AbCdEf0123456789xyzQWERTY"))
        assertEquals("/x/{redacted}", SafePath.redact("/x/eyJhbGciOiJIUzI1NiJ9.e30.sig0123456789"))
        assertEquals("day_{date}", SafePath.redact("day_2026-12-01"))
    }

    @Test
    fun exceptionMessagesCarryOnlyTemplates() {
        val errors = listOf(
            GarminException.NotFound("activity/21234567890/file"),
            GarminException.Http(500, "sleep/2026-12-01?key=$SECRET"),
            GarminException.Parse("hrv/2026-12-01", SerializationException("found '$HEALTH_JSON'")),
        )
        errors.forEach { error ->
            listOf(error.message.orEmpty(), error.toString()).forEach { text ->
                listOf("21234567890", "2026-12-01", SECRET, HEALTH_JSON).forEach { value ->
                    assertFalse("$text leaks $value", text.contains(value))
                }
            }
        }
        assertEquals("Not found: activity/{id}/file", errors[0].message)
        assertEquals("HTTP 500 for sleep/{date}?{query}", errors[1].message)
        assertEquals("sleep/{date}?{query}", (errors[1] as GarminException.Http).path)
    }

    @Test
    fun parseKeepsTheCauseObjectButNotItsMessage() {
        val cause = SerializationException("Expected a number but found '$HEALTH_JSON'")
        val error = GarminException.Parse("activity/7/details", cause)
        assertSame(cause, error.cause)
        assertEquals("activity/{id}/details", error.path)
        assertTrue(error.message.orEmpty().contains("SerializationException"))
        assertFalse(error.message.orEmpty().contains(HEALTH_JSON))
    }

    @Test
    fun loggingUsesTheSameRedaction() {
        assertEquals(
            SafePath.redact("/hrv-service/hrv/2026-12-01"),
            SafeLoggingInterceptor.redactPath("/hrv-service/hrv/2026-12-01"),
        )
    }

    private companion object {
        const val SECRET = "AbCdEf0123456789xyzQWERTY"
        const val HOST = "personal.connectapi.garmin.com"
        const val HEALTH_JSON = "{\"restingHeartRate\":48}"
    }
}
