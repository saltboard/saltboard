// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui

import io.github.saltboard.core.ui.session.activityMetrics
import io.github.saltboard.core.units.LengthUnit
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.model.Activity
import io.github.saltboard.data.model.ActivityRuns
import io.github.saltboard.data.model.ActivitySummary
import io.github.saltboard.data.model.ActivityType
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/** How far a swim was, the same way everywhere (docs/ux-units.md 1). */
class SwimDistanceTest {
    private lateinit var savedLocale: Locale

    @Before
    fun setUp() {
        savedLocale = Locale.getDefault()
        Locale.setDefault(Locale.US)
    }

    @After
    fun tearDown() = Locale.setDefault(savedLocale)

    private fun row(type: String, meters: Double, units: UnitSystem) =
        Bidi.strip(checkNotNull(rowDistance(type, meters, units)).text)

    @Test
    fun openWaterFollowsThePerson() {
        assertEquals("1,500 m", row(OPEN_WATER, 1_500.0, UnitSystem.Metric))
        assertEquals("3,800 m", row(OPEN_WATER, 3_800.0, UnitSystem.Metric))
        assertEquals("1,640 yd", row(OPEN_WATER, 1_500.0, UnitSystem.Imperial))
        assertEquals("55 yd", row(OPEN_WATER, 50.0, UnitSystem.Imperial))
    }

    /** From exactly one mile on: 1,760 yd are a mile, one yard less is not. */
    @Test
    fun aLongSwimIsInMiles() {
        assertEquals("1,759 yd", row(OPEN_WATER, 1_759 * 0.9144, UnitSystem.Imperial))
        assertEquals("1.0 mi", row(OPEN_WATER, 1_609.344, UnitSystem.Imperial))
        assertEquals("1.2 mi", row(OPEN_WATER, 1_931.2, UnitSystem.Imperial))
    }

    /** The list does not know the pool's unit; a yard pool never turns into miles. */
    @Test
    fun aPoolKeepsItsUnit() {
        UnitSystem.entries.forEach {
            assertEquals("1,500 m", row(POOL, 1_500.0, it))
            assertEquals(LengthUnit.Meters, ActivityRuns.swimUnit(POOL, null, it))
            val yards = ActivityRuns(poolUnit = LengthUnit.Yards)
            assertEquals(LengthUnit.Yards, ActivityRuns.swimUnit(POOL, yards, it))
        }
        val long = swimDistance(1_828.8, LengthUnit.Yards, openWater = false, digits = 1)
        assertEquals("2,000 yd", Bidi.strip(long.text))
    }

    /** The row, the detail and the share image name the same distance, the last two more exactly. */
    @Test
    fun theShareImageAndTheDetailAgreeWithTheRow() {
        val swim = Activity(
            activityTypeDTO = ActivityType(typeKey = OPEN_WATER),
            summaryDTO = ActivitySummary(distance = 1_850.0, averageMovingSpeed = 0.8),
        )
        val (metric, imperial) = UnitSystem.entries.map { activityMetrics(swim, null, it) }
        assertEquals("1,850 m", metric.hero?.run { "$number $unit" })
        assertEquals("1.15 mi", imperial.hero?.run { "$number $unit" })
        assertEquals("1.1 mi", row(OPEN_WATER, 1_850.0, UnitSystem.Imperial))
        assertEquals("/100 yd", imperial.others.first { it.kind.name == "Pace100" }.unit)
    }

    private companion object {
        const val OPEN_WATER = "open_water_swimming"
        const val POOL = "lap_swimming"
    }
}
