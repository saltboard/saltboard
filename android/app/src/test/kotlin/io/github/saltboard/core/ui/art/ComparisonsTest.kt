// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.art

import io.github.saltboard.core.ui.Bidi
import io.github.saltboard.core.units.MeasureUnit
import io.github.saltboard.core.units.UnitSystem
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Rounding rules of the playful comparisons (docs/ux-activity-extras.md 1.3). */
class ComparisonsTest {
    private val m get() = MeasureUnit.Meter.symbol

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

    /** The "For scale" size of a palm follows the unit system, like the elevation gain (#59). */
    @Test
    fun palmSizeFollowsTheUnitSystem() {
        assertEquals("25 $m", ComparisonUnit.Palm.size(UnitSystem.Metric).text)
        val ft = MeasureUnit.Foot.symbol
        assertEquals("82 $ft", ComparisonUnit.Palm.size(UnitSystem.Imperial).text)
    }

    /** A pool length is always in meters, like the swim distance it compares (#59). */
    @Test
    fun poolLengthIsAlwaysInMeters() {
        assertEquals("50 $m", ComparisonUnit.PoolLength.size(UnitSystem.Metric).text)
        assertEquals("50 $m", ComparisonUnit.PoolLength.size(UnitSystem.Imperial).text)
    }

    /** The size is in the locale's digits, one bidi isolate in Arabic (#59, ux-i18n.md 3.4). */
    @Test
    fun sizeUsesTheLocaleDigits() {
        val saved = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("ar-EG"))
            val palm = ComparisonUnit.Palm.size(UnitSystem.Imperial)
            assertEquals("\u0668\u0662", palm.number) // 82
            assertEquals(MeasureUnit.Foot, palm.unit)
            val pool = ComparisonUnit.PoolLength.size(UnitSystem.Metric)
            assertEquals("\u0665\u0660", pool.number) // 50
            assertEquals("${Bidi.FSI}\u0665\u0660 $m${Bidi.PDI}", pool.text)
        } finally {
            Locale.setDefault(saved)
        }
    }
}
