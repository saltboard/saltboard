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
    fun currentDataAndFinalDataHaveNoAge() {
        assertNull(label(null, "2026-12-03T14:05:00"))
        assertNull(label("2026-12-03T14:05:00", "2026-12-03T14:05:59"))
        // Up to and with 30 minutes.
        assertNull(label("2026-12-03T14:05:00", "2026-12-03T14:35:00"))
        // A clock that went backwards.
        assertNull(label("2026-12-03T14:10:00", "2026-12-03T14:05:00"))
    }

    @Test
    fun olderDataNamesItsMoment() {
        assertEquals(
            FreshnessLabel.Old(LocalDateTime.parse("2026-12-03T14:05:00"), sameDay = true),
            label("2026-12-03T14:05:00", "2026-12-03T14:35:01"),
        )
        // Just past midnight, too: the time alone would read as today's.
        assertEquals(
            FreshnessLabel.Old(LocalDateTime.parse("2026-12-02T23:20:00"), sameDay = false),
            label("2026-12-02T23:20:00", "2026-12-03T00:10:00"),
        )
    }

    @Test
    fun offlineIsSaidWhateverTheAge() {
        assertEquals(
            FreshnessLabel.Offline(LocalDateTime.parse("2026-12-03T14:05:00"), sameDay = true),
            label("2026-12-03T14:05:00", "2026-12-03T14:06:00", offline = true),
        )
        assertEquals(
            FreshnessLabel.Offline(LocalDateTime.parse("2026-12-02T14:05:00"), sameDay = false),
            label("2026-12-02T14:05:00", "2026-12-03T08:00:00", offline = true),
        )
        // A past day is final: offline, without a time that would say nothing.
        assertEquals(
            FreshnessLabel.Offline(null, sameDay = false),
            label(null, "2026-12-03T08:00:00", offline = true),
        )
    }
}
