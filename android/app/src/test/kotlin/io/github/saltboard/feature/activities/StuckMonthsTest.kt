// SPDX-FileCopyrightText: 2027 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activities

import androidx.compose.ui.unit.Density
import io.github.saltboard.core.ui.translucent.StuckZone
import org.junit.Assert.assertEquals
import org.junit.Test

/** Which months belong to the top bar, and how far it reaches ([stuckMonths]). */
class StuckMonthsTest {
    private val density = Density(2f)

    private fun months(top: ListTop, vararg headers: HeaderPlace) =
        stuckMonths(headers.toList(), top, above = 100, density)

    private fun StuckMonths.lifted() = listOf("a", "b", "c").filter(::isLifted)

    @Test
    fun aMonthThatScrollsWithTheListIsNotOnTheBar() {
        val under =
            months(ListTop(0, 30), HeaderPlace(1, "a", 10, 60), HeaderPlace(5, "b", 400, 80))
        assertEquals(StuckZone(height = 160), under.zone)
        assertEquals(emptyList<String>(), under.lifted())
        // At the top, not a pixel further.
        assertEquals(under, months(ListTop(1, 0), HeaderPlace(1, "a", 0, 60)))
    }

    /** 8 dp are 16 px. */
    @Test
    fun theFirstMonthMakesTheBarGrow() {
        for ((past, progress) in listOf(4 to 0.25f, 12 to 0.75f, 16 to 1f, 50 to 1f)) {
            val first = months(ListTop(1, past), HeaderPlace(1, "a", 0, 60))
            assertEquals(StuckZone(160, progress), first.zone)
            assertEquals(listOf("a"), first.lifted())
        }
        assertEquals(1f, months(ListTop(3, 0), HeaderPlace(1, "a", 0, 60)).zone.progress)
    }

    @Test
    fun theNextMonthPushesTheShownOneOut() {
        val before = months(ListTop(4, 0), HeaderPlace(1, "a", 0, 60), HeaderPlace(5, "b", 60, 80))
        assertEquals(StuckZone(160, 1f), before.zone)
        assertEquals(listOf("a"), before.lifted())

        val half = months(ListTop(4, 9), HeaderPlace(1, "a", -30, 60), HeaderPlace(5, "b", 30, 80))
        assertEquals(StuckZone(height = 170, progress = 1f, push = 30), half.zone)
        assertEquals(listOf("a", "b"), half.lifted())
        assertEquals(listOf(30, 0), listOf("a", "b").map(half::pushedOut))
    }

    /** It is there already, so nothing grows again. */
    @Test
    fun aLaterMonthTakesOverAtOnce() {
        val later = months(ListTop(5, 0), HeaderPlace(5, "b", 0, 80), HeaderPlace(9, "c", 700, 60))
        assertEquals(StuckZone(180, 1f), later.zone)
        assertEquals(listOf("b"), later.lifted())
    }

    @Test
    fun aListWithoutAMonthLeavesTheBarAlone() =
        assertEquals(StuckMonths(StuckZone(height = 100)), months(ListTop(0, 0)))
}
