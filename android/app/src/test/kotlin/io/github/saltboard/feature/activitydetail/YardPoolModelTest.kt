// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import io.github.saltboard.R
import io.github.saltboard.core.metric.PaceLength
import io.github.saltboard.core.units.LengthUnit
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.fit.FitRuns
import io.github.saltboard.data.model.Activity
import io.github.saltboard.data.model.ActivityRuns
import io.github.saltboard.data.model.ActivitySummary
import io.github.saltboard.data.model.ActivityType
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The unit of a swim in the activity detail (docs/ux-units.md 1): the pool's own, from the FIT
 * file, in both unit systems; meters when it is not known. Uses the synthetic FIT files of
 * fixtures/fit/make_synthetic_fit.py.
 */
class YardPoolModelTest {
    private lateinit var savedLocale: Locale

    @Before
    fun setUp() {
        savedLocale = Locale.getDefault()
        Locale.setDefault(Locale.US)
    }

    @After
    fun tearDown() = Locale.setDefault(savedLocale)

    private fun fit(name: String): ActivityRuns {
        val file = requireNotNull(javaClass.classLoader?.getResource("fixtures/$name"))
        return FitRuns.fromFit(
            requireNotNull(FitRuns.fitBytes(file.readBytes().inputStream())),
        )
    }

    private val yardPool = fit("fit_pool_yards_synthetic.zip")

    /** 300 yd at 1:40 per 100 yd. */
    private val summary = ActivitySummary(
        distance = 274.32,
        duration = 360.0,
        averageMovingSpeed = 0.9144,
        averageStrokeDistance = 1.8288,
    )

    private fun detail(
        runs: ActivityRuns?,
        units: UnitSystem = UnitSystem.Metric,
        type: String = "lap_swimming",
    ) = buildActivityDetailUi(
        Activity(activityTypeDTO = ActivityType(typeKey = type), summaryDTO = summary),
        details = null,
        sessions = null,
        runs = runs,
        units = units,
    )

    private fun ActivityDetailUi.value(label: Int) = stats.single { it.label == label }.value

    private fun assertInMeters(
        ui: ActivityDetailUi,
        distanceLabel: Int = R.string.act_stat_distance,
    ) {
        assertEquals(StatValue("274", "m"), ui.value(distanceLabel))
        assertEquals(
            StatValue("1:49", "/100 m", PaceLength.Swim100m),
            ui.value(R.string.act_stat_avg_pace),
        )
        assertEquals(StatValue("1.83", "m"), ui.value(R.string.act_stat_stroke_distance))
    }

    @Test
    fun theStatsOfAYardPoolAreInYardsInBothUnitSystems() {
        UnitSystem.entries.forEach { units ->
            val ui = detail(yardPool, units)
            assertEquals(StatValue("300", "yd"), ui.value(R.string.act_stat_distance))
            assertEquals(
                StatValue("1:40", "/100 yd", PaceLength.Swim100yd),
                ui.value(R.string.act_stat_avg_pace),
            )
            assertEquals(StatValue("2.00", "yd"), ui.value(R.string.act_stat_stroke_distance))
        }
    }

    @Test
    fun aMeterPoolStaysInMetersInBothUnitSystems() = UnitSystem.entries.forEach { units ->
        assertInMeters(detail(fit("fit_pool_synthetic.zip"), units))
    }

    /** A pool of 22.86 m without a recorded unit is not taken for 25 yd. */
    @Test
    fun aPoolWithoutAUnitIsInMeters() {
        val unknown = yardPool.copy(poolUnit = null)
        assertInMeters(detail(unknown))
        assertEquals(LapAxis.PacePer100m, buildLapsModel("lap_swimming", unknown)!!.axis)
    }

    /** The watch's own setting may sit in an open-water file: there is no pool to follow. */
    @Test
    fun openWaterFollowsThePersonAndNotTheFile() {
        assertInMeters(
            detail(yardPool, type = "open_water_swimming"),
            R.string.act_stat_distance_approx,
        )
        assertEquals(LapAxis.PacePer100m, buildLapsModel("open_water_swimming", yardPool)!!.axis)

        val meters = fit("fit_pool_synthetic.zip")
        val miles = detail(meters, UnitSystem.Imperial, "open_water_swimming")
        assertEquals(StatValue("300", "yd"), miles.value(R.string.act_stat_distance_approx))
        assertEquals(
            StatValue("1:40", "/100 yd", PaceLength.Swim100yd),
            miles.value(R.string.act_stat_avg_pace),
        )
        assertEquals("300", miles.metrics.hero?.number)
        assertEquals(
            LapAxis.PacePer100yd,
            buildLapsModel("open_water_swimming", meters, UnitSystem.Imperial)!!.axis,
        )
    }

    /** GPS drifts in open water; a pool's distance is counted in lengths. */
    @Test
    fun onlyAnOpenWaterDistanceIsApproximate() {
        assertTrue(detail(runs = null, type = "open_water_swimming").distanceApprox)
        assertFalse(detail(runs = null).distanceApprox)
        assertFalse(detail(yardPool).distanceApprox)
    }

    /**
     * Before the FIT file is loaded, and when there is none, the swim is in meters; the file then
     * changes the values in place: the same tiles in the same order, so nothing jumps.
     */
    @Test
    fun beforeTheFitFileTheSameTilesAreInMeters() {
        val before = detail(runs = null)
        assertInMeters(before)
        assertEquals(before.stats.map { it.label }, detail(yardPool).stats.map { it.label })
    }

    @Test
    fun theIntervalsOfAYardPoolAreInYardsInBothUnitSystems() = UnitSystem.entries.forEach { units ->
        val model = buildLapsModel("lap_swimming", yardPool, units)!!
        assertEquals(LapAxis.PacePer100yd, model.axis)
        assertEquals("25 yd", model.distanceText(model.poolLengthMeters!!))
        assertEquals("100 yd", model.distanceText(model.repeatMeters!!))
        // 300 yd in 296 s: 98.67 s per 100 yd; interval 1 took 100 s.
        assertEquals(98.67, model.averageValue!!, 0.01)
        assertEquals(1.33, model.segments[0].vsAverage!!, 0.01)
        assertEquals(2.0, lapChart(model)!!.span, 1e-9)

        val stats = lapStats(model.segments[0], model, water = true)
        val distance = StatItem(
            R.string.act_stat_distance,
            ActivityFormat.length(91.44, LengthUnit.Yards)!!,
        )
        assertEquals(distance, stats[0])
        val pace = stats.single { it.label == R.string.act_stat_avg_pace }
        assertEquals(StatValue("1:40", "/100 yd", PaceLength.Swim100yd), pace.value)
    }
}
