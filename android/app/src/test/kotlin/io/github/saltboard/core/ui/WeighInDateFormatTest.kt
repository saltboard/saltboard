// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import java.time.LocalDate
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** [Format.weighInDate]: the Snapshot card's and the Weight detail's weigh-in day. */
class WeighInDateFormatTest {
    private val today = LocalDate.parse("2026-12-06")

    @Test
    fun theYearOnlyWhenNotThisYear() {
        val locale = Locale.UK
        val january = LocalDate.parse("2026-01-14")
        assertEquals(
            Format.date(january, DateSkeleton.DAY_MONTH, locale),
            Format.weighInDate(january, today, locale),
        )
        assertFalse("2026" in Format.weighInDate(january, today, locale))
        val march = LocalDate.parse("2025-03-03")
        val lastYear = Format.weighInDate(march, today, locale)
        assertEquals(Format.date(march, DateSkeleton.DAY_MONTH_YEAR, locale), lastYear)
        assertTrue(lastYear, "2025" in lastYear)
    }

    @Test
    fun oneIsolatedRunInRightToLeftText() {
        val march = LocalDate.parse("2025-03-03")
        val arabic = Format.weighInDate(march, today, Locale.forLanguageTag("ar"))
        assertEquals(Bidi.FSI, arabic.first())
        assertEquals(Bidi.PDI, arabic.last())
        // Left-to-right languages get no invisible characters.
        val english = Format.weighInDate(march, today, Locale.UK)
        assertEquals(english, Bidi.strip(english))
    }
}
