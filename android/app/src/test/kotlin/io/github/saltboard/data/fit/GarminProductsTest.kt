// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.data.fit

import io.github.saltboard.data.model.FitDevice
import io.github.saltboard.data.model.GarminProductNames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Naming rules and the generated-table format. All fixtures are synthetic: made-up ids and code
 * names shaped like the FIT SDK's `GarminProduct` constants, never the SDK's own table.
 */
class GarminProductsTest {
    private fun name(code: String) = GarminProductNaming.displayName(code)

    @Test
    fun namesBrandsAndNumbers() {
        assertEquals("fenix 8 Solar", name("FENIX8_SOLAR"))
        assertEquals("Forerunner 965", name("FR965"))
        assertEquals("Forerunner 945 LTE", name("FR945_LTE"))
        assertEquals("Forerunner 310XT", name("FR310XT"))
        assertEquals("Edge Explore 2", name("EDGE_EXPLORE2"))
        assertEquals("Instinct 3 AMOLED", name("INSTINCT3_AMOLED_45MM"))
        assertEquals("MARQ", name("MARQ"))
    }

    @Test
    fun dropsRegionsCaseSizesAndRevisions() {
        assertEquals("fenix 8 Solar", name("FENIX8_SOLAR_LARGE"))
        assertEquals("Edge 500", name("EDGE500_JAPAN"))
        assertEquals("Venu Sq Music", name("VENUSQ_MUSIC_V2"))
        assertEquals("vivoactive 4", name("VIVO_ACTIVE4_OLED_ASIA"))
        // Regional edition letters of the first number only.
        assertEquals("Forerunner 235", name("FR235L_ASIA"))
        assertEquals("Forerunner 310XT 4T", name("FR310XT_4T"))
    }

    @Test
    fun spellsMusicAndJoinedLetters() {
        assertEquals("Forerunner 245 Music", name("FR245M"))
        assertEquals("vivoactive 3 Music", name("VIVOACTIVE3M_W"))
        assertEquals("Venu Sq 2 Music", name("VENUSQ2MUSIC"))
        assertEquals("fenix 5X", name("FENIX5X"))
        assertEquals("Approach S70", name("APPROACH_S70"))
        assertEquals("D2 Mach 1", name("D2_MACH1"))
    }

    @Test
    fun exactBrandsIgnoreTheRest() {
        assertEquals("epix (Gen 2)", name("EPIX_GEN2_APAC"))
        assertEquals("epix Pro (Gen 2)", name("EPIX_GEN2_PRO_47"))
        assertEquals("epix", name("EPIX"))
    }

    @Test
    fun unknownBrandsSensorsAndModelYearsHaveNoName() {
        assertNull(name("HRM_PRO"))
        assertNull(name("EDGE_REMOTE"))
        assertNull(name("OREGON7XX"))
        assertNull(name("FR70_2026"))
        assertNull(name(""))
        assertNull(name("   "))
    }

    @Test
    fun parsesTheGeneratedTable() {
        val table = """
            |1=HRM_PRO
            |90001=FENIX8_SOLAR_LARGE
            |90002=FR965
            |
            |not a line
            |abc=FR965
            |90002=FR245M
            |90003=
        """.trimMargin()
        assertEquals(
            mapOf(90001 to "fenix 8 Solar", 90002 to "Forerunner 965"),
            GarminProductTable.parse(table),
        )
        assertTrue(GarminProductTable.parse("").isEmpty())
    }

    @Test
    fun modelNameUsesTheGivenTable() {
        val names = GarminProductNames(GarminProductTable.parse("90001=FENIX8_SOLAR")::get)
        assertEquals("fenix 8 Solar", FitDevice(1, 90001).modelName(names))
        // dynastream (15) uses garmin_product ids; Wahoo (32) does not.
        assertEquals("fenix 8 Solar", FitDevice(15, 90001).modelName(names))
        assertNull(FitDevice(32, 90001).modelName(names))
        assertNull(FitDevice(1, 90002).modelName(names))
    }

    /**
     * Flag on (`-PfitProductNames=true`, a maintainer's local build that is never shared): the
     * build-time table names products. Flag off (the default, every released build): no table, no
     * names, so every attribution is plain "Garmin".
     */
    @Test
    fun buildFlagDecidesWhetherNamesShip() {
        if (GarminProducts.included) {
            val named = GarminProductTable.parse(GarminProductCodes.TABLE)
            assertTrue("too few named products: ${named.size}", named.size > 100)
            assertTrue(named.keys.any { GarminProducts.name(it) != null })
        } else {
            assertEquals("", GarminProductCodes.TABLE)
            assertFalse((0..70_000).any { GarminProducts.name(it) != null })
        }
    }
}
