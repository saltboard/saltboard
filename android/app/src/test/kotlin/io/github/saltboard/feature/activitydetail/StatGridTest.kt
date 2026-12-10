// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import io.github.saltboard.R
import io.github.saltboard.core.ui.vibe.Comparison
import io.github.saltboard.core.ui.vibe.ComparisonUnit
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.model.Activity
import io.github.saltboard.data.model.ActivitySummary
import io.github.saltboard.data.model.ActivityType
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The stats grid: sweat loss is a tile in the grid, rows fill in order,
 * and extras (comparisons, "Garmin estimate") live in the tile's info sheet, never in the tile.
 */
class StatGridTest {
    private lateinit var savedLocale: Locale

    @Before
    fun setUp() {
        savedLocale = Locale.getDefault()
        Locale.setDefault(Locale.US)
    }

    @After
    fun tearDown() = Locale.setDefault(savedLocale)

    private fun item(label: Int) = StatItem(label, StatValue("1"))

    private fun walk(summary: ActivitySummary) = buildActivityDetailUi(
        Activity(activityTypeDTO = ActivityType(typeKey = "walking"), summaryDTO = summary),
        null,
        null,
    )

    @Test
    fun rowsFillInOrderAndTheLastOneMayBeShort() {
        val stats = listOf(
            R.string.act_stat_distance,
            R.string.act_stat_duration,
            R.string.act_stat_avg_pace,
            R.string.act_stat_avg_hr,
            R.string.act_stat_steps,
        ).map { item(it) }
        val rows = statRows(stats, 3)
        assertEquals(listOf(3, 2), rows.map { it.size })
        assertEquals(stats, rows.flatten())
        assertEquals(listOf(2, 2, 1), statRows(stats, 2).map { it.size })
        assertEquals(5, statRows(stats, 0).size) // never zero columns
    }

    @Test
    fun sweatLossFollowsIntensity() {
        val stats = listOf(
            R.string.act_stat_distance,
            R.string.act_stat_intensity_minutes,
            R.string.act_stat_steps,
        ).map { item(it) }
        val withSweat = withSweatLossTile(stats, 988.0, UnitSystem.Metric)
        assertEquals(
            listOf(
                R.string.act_stat_distance,
                R.string.act_stat_intensity_minutes,
                R.string.act_sweat_loss,
                R.string.act_stat_steps,
            ),
            withSweat.map { it.label },
        )
        val sweat = withSweat[2]
        assertEquals(StatValue("988", "ml"), sweat.value)
        assertEquals(StatInfo.SweatLoss, sweat.info)
    }

    @Test
    fun sweatLossGoesLastWithoutIntensityAndNeverWhenMissing() {
        val stats = listOf(item(R.string.act_stat_distance))
        assertEquals(
            R.string.act_sweat_loss,
            withSweatLossTile(stats, 49.0, UnitSystem.Metric).last().label,
        )
        assertEquals(stats, withSweatLossTile(stats, null, UnitSystem.Metric))
        assertEquals(stats, withSweatLossTile(stats, 0.0, UnitSystem.Metric))
        assertEquals(
            "fl oz",
            withSweatLossTile(stats, 988.0, UnitSystem.Imperial).last().value.unit,
        )
    }

    @Test
    fun theWalkStatsCardHasTheSweatTile() {
        val ui = walk(
            ActivitySummary(
                distance = 3000.0,
                duration = 1800.0,
                moderateIntensityMinutes = 20,
                waterEstimated = 988.0,
            ),
        )
        val labels = ui.stats.map { it.label }
        assertTrue(R.string.act_sweat_loss in labels)
        assertEquals(
            labels.indexOf(R.string.act_stat_intensity_minutes) + 1,
            labels.indexOf(R.string.act_sweat_loss),
        )
        assertFalse(
            R.string.act_sweat_loss in
                walk(ActivitySummary(distance = 3000.0)).stats.map { it.label },
        )
    }

    @Test
    fun extrasOpenTheInfoSheetInsteadOfGrowingTheTile() {
        val palms = StatItem(
            R.string.act_stat_elevation_gain,
            StatValue("38", "m"),
            comparison = Comparison.of(38.0, ComparisonUnit.Palm),
        )
        // The comparison belongs to Surf art and is only reachable through the sheet.
        assertTrue(palms.hasInfoSheet(surfArt = true))
        assertFalse(palms.hasInfoSheet(surfArt = false))
        val sweat = withSweatLossTile(emptyList(), 988.0, UnitSystem.Metric).single()
        assertTrue(sweat.hasInfoSheet(surfArt = false))
        assertNull(sweat.comparison)
        assertFalse(item(R.string.act_stat_distance).hasInfoSheet(surfArt = true))
    }

    @Test
    fun anInfoMarkAlwaysMeansATappableTile() {
        // Regression: the HR tiles of a water sport show an ⓘ, so they must be tappable.
        val ui = buildActivityDetailUi(
            Activity(
                activityTypeDTO = ActivityType(typeKey = "wakesurfing"),
                summaryDTO = ActivitySummary(duration = 1800.0, averageHR = 120.0, maxHR = 160.0),
            ),
            null,
            null,
        )
        val hr = ui.stats.filter {
            it.label == R.string.act_stat_avg_hr || it.label == R.string.act_stat_max_hr
        }
        assertEquals(2, hr.size)
        hr.forEach {
            assertEquals(StatInfo.WaterHeartRate, it.info)
            assertTrue(it.hasInfoSheet(surfArt = false))
        }
        val elevation =
            StatItem(R.string.act_stat_elevation_gain, StatValue("12", "m"), dimmed = true)
        assertEquals(StatInfo.UnreliableElevation, elevation.info)
        assertTrue(elevation.hasInfoSheet(surfArt = false))
        // A land run's HR has nothing to explain: no ⓘ, not tappable.
        val runHr = StatItem(R.string.act_stat_avg_hr, StatValue("150", "bpm"))
        assertNull(runHr.info)
        assertFalse(runHr.hasInfoSheet(surfArt = true))
    }

    @Test
    fun everyInfoKindHasSheetText() {
        StatInfo.entries.forEach { assertTrue("$it has no text", infoTexts(it).isNotEmpty()) }
        assertEquals(
            listOf(
                R.string.act_water_hr_note,
                R.string.act_water_hr_sheet,
                R.string.act_hr_avg_max_sheet,
            ),
            infoTexts(StatInfo.WaterHeartRate),
        )
        assertTrue(infoTexts(null).isEmpty())
    }
}
