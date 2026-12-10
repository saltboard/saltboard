// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import java.time.LocalDateTime
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FreshnessLabelTest {
    private val zone = ZoneOffset.UTC
    private fun at(text: String) = LocalDateTime.parse(text).toInstant(zone).toEpochMilli()
    private fun label(updated: String?, now: String, offline: Boolean = false) =
        FreshnessLabel.of(updated?.let(::at), at(now), offline, zone)

    @Test
    fun nothingWithoutLiveData() {
        assertNull(label(null, "2026-12-03T14:05:00"))
        assertNull(label(null, "2026-12-03T14:05:00", offline = true))
    }

    @Test
    fun relativeAge() {
        assertEquals(FreshnessLabel.JustNow, label("2026-12-03T14:05:00", "2026-12-03T14:05:59"))
        assertEquals(
            FreshnessLabel.MinutesAgo(3),
            label("2026-12-03T14:05:00", "2026-12-03T14:08:10"),
        )
        assertEquals(
            FreshnessLabel.HoursAgo(2),
            label("2026-12-03T12:00:00", "2026-12-03T14:30:00"),
        )
        assertEquals(FreshnessLabel.DaysAgo(1), label("2026-12-02T12:00:00", "2026-12-03T14:30:00"))
        // A clock that went backwards is "just now", never negative.
        assertEquals(FreshnessLabel.JustNow, label("2026-12-03T14:10:00", "2026-12-03T14:05:00"))
    }

    @Test
    fun offlineShowsTheTime() {
        assertEquals(
            FreshnessLabel.Offline(LocalDateTime.parse("2026-12-03T14:05:00"), sameDay = true),
            label("2026-12-03T14:05:00", "2026-12-03T18:00:00", offline = true),
        )
        assertEquals(
            FreshnessLabel.Offline(LocalDateTime.parse("2026-12-02T14:05:00"), sameDay = false),
            label("2026-12-02T14:05:00", "2026-12-03T08:00:00", offline = true),
        )
    }
}
