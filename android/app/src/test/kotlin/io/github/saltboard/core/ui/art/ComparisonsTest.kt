// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.art

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Rounding rules of the playful comparisons (docs/ux-activity-extras.md 1.3). */
class ComparisonsTest {
    private fun palms(m: Double?) = Comparison.of(m, ComparisonUnit.Palm)

    @Test
    fun belowHalfAUnitThereIsNoComparison() {
        assertNull(palms(12.0)) // under 12.5 m: no palm
        assertNull(palms(null))
        assertEquals("½", palms(12.5)!!.numberText)
    }

    @Test
    fun quartersBelowTwoUnits() {
        assertEquals(5, palms(30.0)!!.quarters) // 1.2 -> 1¼
        assertEquals("1¼", palms(30.0)!!.numberText)
        assertEquals("¾", palms(19.0)!!.numberText) // 0.76
        assertEquals("1½", palms(38.0)!!.numberText) // 1.52
        assertTrue(palms(25.0)!!.isOne)
    }

    @Test
    fun halvesFromTwoToTen() {
        assertEquals("3½", palms(82.0)!!.numberText) // 3.28 -> 3½ (halves from 2 up)
        assertEquals("2", palms(53.0)!!.numberText) // 2.12 -> 2
        assertEquals("6", palms(152.5)!!.numberText) // 6.1 -> 6
    }

    @Test
    fun wholeNumbersAboveTen() {
        assertEquals("13", palms(320.0)!!.numberText) // 12.8 palms
        assertEquals("24", Comparison.of(1200.0, ComparisonUnit.PoolLength)!!.numberText)
    }

    /** The whole part in the locale's digits; the fraction character stays (#159). */
    @Test
    fun numberTextUsesTheLocaleDigits() {
        val saved = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("ar-EG"))
            assertEquals("\u0661\u00BC", palms(30.0)!!.numberText) // 1¼
            val lengths = Comparison.of(1200.0, ComparisonUnit.PoolLength)!!
            assertEquals("\u0662\u0664", lengths.numberText) // 24
            assertEquals("½", palms(12.5)!!.numberText)
        } finally {
            Locale.setDefault(saved)
        }
    }

    @Test
    fun noCoconutUnit() {
        // Sweat loss has no coconut conversion; the coconut is only its icon.
        assertEquals(listOf("Palm", "PoolLength"), ComparisonUnit.entries.map { it.name })
    }
}
