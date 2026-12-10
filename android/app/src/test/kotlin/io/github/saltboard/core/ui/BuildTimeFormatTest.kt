// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/** Settings → About: the UTC build time shown in the phone's time zone ([Format.buildTime]). */
class BuildTimeFormatTest {
    private lateinit var saved: Locale

    @Before
    fun setUp() {
        saved = Locale.getDefault()
        Locale.setDefault(Locale.UK)
    }

    @After
    fun tearDown() {
        Locale.setDefault(saved)
    }

    @Test
    fun utcBuildTimeIsShownInThePhonesZoneWithItsCity() {
        val builtAt = Instant.parse("2026-12-04T05:12:00Z")
        assertEquals(
            "4 Dec 2026, 09:12 (Dubai)",
            Format.buildTime(builtAt, ZoneId.of("Asia/Dubai")),
        )
        assertEquals(
            "4 Dec 2026, 06:12 (Warsaw)",
            Format.buildTime(builtAt, ZoneId.of("Europe/Warsaw")),
        )
    }

    @Test
    fun buildTimeCanFallOnAnotherDayInThePhonesZone() {
        val builtAt = Instant.parse("2026-12-04T23:30:00Z")
        assertEquals(
            "5 Dec 2026, 03:30 (Dubai)",
            Format.buildTime(builtAt, ZoneId.of("Asia/Dubai")),
        )
    }

    @Test
    fun cityOfRegionZones() {
        assertEquals("Dubai", Format.zoneCity(ZoneId.of("Asia/Dubai")))
        assertEquals("Buenos Aires", Format.zoneCity(ZoneId.of("America/Argentina/Buenos_Aires")))
    }

    @Test
    fun zonesWithoutACityUseTheirShortName() {
        assertEquals("UTC", Format.zoneCity(ZoneId.of("UTC")))
        assertEquals("+04:00", Format.zoneCity(ZoneOffset.ofHours(4)))
        assertEquals("GMT+04:00", Format.zoneCity(ZoneId.of("Etc/GMT-4")))
    }
}
