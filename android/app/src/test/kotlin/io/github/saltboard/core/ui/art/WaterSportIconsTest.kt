// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.art

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/** Water-sport type icons (design.md 10.2): each board and towed water sport has its own. */
class WaterSportIconsTest {
    /** Rowing, kayaking and sailing keep the icon of their type (`activityTypeIcon`). */
    private val boats = setOf(SportMotif.Scull, SportMotif.Kayak, SportMotif.Sailing)

    @Test
    fun everyBoardOrTowedWaterSportHasItsOwnIcon() {
        val water = SportMotif.entries.filter { it.isWater } - boats
        water.forEach { assertNotNull("$it has no type icon", it.typeIcon()) }
        assertEquals(water.size, water.map { it.typeIcon() }.toSet().size)
        assertSame(WaterSportIcons.Wakesurf, SportMotif.Wakesurf.typeIcon())
    }

    @Test
    fun otherSportsKeepTheirGroupIcon() {
        (SportMotif.entries.filterNot { it.isWater } + boats).forEach {
            assertNull("$it", it.typeIcon())
        }
    }

    @Test
    fun iconsAreOn24dpGrid() {
        val icon = WaterSportIcons.Kitesurf
        assertEquals(24f, icon.viewportWidth)
        assertEquals(24f, icon.viewportHeight)
    }
}
