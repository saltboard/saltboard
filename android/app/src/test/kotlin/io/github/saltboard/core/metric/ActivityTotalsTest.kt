// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.metric

import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.ActivityType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Summary totals above activity lists (docs/ux-activity-summaries.md section 3). */
class ActivityTotalsTest {
    private val run = SummaryActivity("running", 1800.0, 5000.0, 300.0)
    private val walk = SummaryActivity("walking", 2400.0, 3000.0, 150.0)
    private val surf = SummaryActivity("wakesurfing", 600.0, 1200.0, 40.0)
    private val swim = SummaryActivity("open_water_swimming", 1200.0, 800.0, 200.0)
    private val strength = SummaryActivity("strength_training", 900.0, 400.0, 90.0)

    @Test
    fun mixedSetSumsEveryPartAndTheWaterShare() {
        val totals = ActivityTotals.of(listOf(run, walk, surf, swim, strength))
        assertEquals(5, totals.count)
        // Time and water time equal the sums of the rows.
        assertEquals(1800.0 + 2400 + 600 + 1200 + 900, totals.durationS, 0.0)
        assertEquals(600.0 + 1200, totals.waterS, 0.0)
        assertFalse(totals.allInWater)
        // Distance leaves out the wakesurf (noise behind a boat) and strength (indoor).
        assertEquals(5000.0 + 3000 + 800, totals.distanceM!!, 0.0)
        assertEquals(300.0 + 150 + 40 + 200 + 90, totals.activeKcal!!, 0.0)
        assertEquals(
            listOf(
                SummaryPart.Count(5),
                SummaryPart.Distance(8800.0),
                SummaryPart.Time(6900.0),
                SummaryPart.WaterTime(1800.0, share = true),
                SummaryPart.ActiveKcal(780.0),
            ),
            totals.parts(withCount = true),
        )
    }

    @Test
    fun surfOnlySetShowsTimeInTheWaterOnly() {
        val sessions = List(3) { surf }
        val totals = ActivityTotals.of(sessions)
        assertTrue(totals.allInWater)
        assertNull(totals.distanceM)
        // No separate total: it would repeat the water time.
        assertEquals(
            listOf(SummaryPart.WaterTime(1800.0), SummaryPart.ActiveKcal(120.0)),
            totals.parts(withCount = false),
        )
    }

    @Test
    fun dryOnlySetHasNoWaterPart() {
        val parts = ActivityTotals.of(listOf(run)).parts(withCount = true)
        assertEquals(
            listOf(
                SummaryPart.Count(1),
                SummaryPart.Distance(5000.0),
                SummaryPart.Time(1800.0),
                SummaryPart.ActiveKcal(300.0),
            ),
            parts,
        )
    }

    @Test
    fun missingValuesAreLeftOutNotZero() {
        val bare = SummaryActivity("indoor_cardio")
        val totals = ActivityTotals.of(listOf(bare, bare.copy(durationS = -1.0, activeKcal = 0.0)))
        assertEquals(0.0, totals.durationS, 0.0)
        assertNull(totals.distanceM)
        assertNull(totals.activeKcal)
        assertEquals(listOf(SummaryPart.Count(2)), totals.parts(withCount = true))
        assertTrue(totals.parts(withCount = false).isEmpty())
        // Active kcal of the activities that have it; the others do not count as 0.
        val partial = ActivityTotals.of(listOf(run, run.copy(activeKcal = null)))
        assertEquals(300.0, partial.activeKcal!!, 0.0)
    }

    @Test
    fun emptySetHasNoParts() {
        val totals = ActivityTotals.of(emptyList())
        assertEquals(0, totals.count)
        assertFalse(totals.allInWater)
        assertTrue(totals.parts(withCount = true).isEmpty())
    }

    @Test
    fun distanceAndWaterRulesByType() {
        assertTrue(ActivityTotals.countsDistance("running"))
        assertTrue(ActivityTotals.countsDistance("lap_swimming"))
        assertTrue(ActivityTotals.countsDistance("kayaking"))
        assertTrue(ActivityTotals.countsDistance("other"))
        assertFalse(ActivityTotals.countsDistance("wakesurfing"))
        assertFalse(ActivityTotals.countsDistance("surfing"))
        assertFalse(ActivityTotals.countsDistance("wakeboarding"))
        assertFalse(ActivityTotals.countsDistance("strength_training"))
        assertTrue(ActivityTotals.isInWater("lap_swimming"))
        assertTrue(ActivityTotals.isInWater("stand_up_paddleboarding"))
        assertTrue(ActivityTotals.isInWater("wakesurfing"))
        assertFalse(ActivityTotals.isInWater("running"))
    }

    @Test
    fun searchRowUsesTotalMinusRestingCalories() {
        val item = ActivityListItem(
            activityId = 1,
            activityType = ActivityType(typeKey = "running"),
            duration = 2183.3,
            distance = 3844.6,
            calories = 315.0,
            bmrCalories = 58.0,
        )
        assertEquals(
            SummaryActivity("running", 2183.3, 3844.6, 257.0),
            item.toSummaryActivity(),
        )
        // Resting part missing: no active value (ux-activity-extras.md §6), not the total.
        assertNull(item.copy(bmrCalories = null).toSummaryActivity().activeKcal)
    }
}
