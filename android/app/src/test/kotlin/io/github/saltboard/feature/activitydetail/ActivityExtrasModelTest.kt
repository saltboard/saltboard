// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import io.github.saltboard.R
import io.github.saltboard.core.ui.art.ComparisonUnit
import io.github.saltboard.data.model.Activity
import io.github.saltboard.data.model.ActivityLap
import io.github.saltboard.data.model.ActivityRun
import io.github.saltboard.data.model.ActivityRuns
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

/** Sweat loss, comparisons on stat tiles and lap scopes in the detail model (docs/ux-activity-extras.md). */
class ActivityExtrasModelTest {
    private lateinit var savedLocale: Locale

    @Before
    fun setUp() {
        savedLocale = Locale.getDefault()
        Locale.setDefault(Locale.US)
    }

    @After
    fun tearDown() = Locale.setDefault(savedLocale)

    private fun activity(type: String, summary: ActivitySummary) =
        Activity(activityTypeDTO = ActivityType(typeKey = type), summaryDTO = summary)

    private val laps = (1..3).map { n ->
        ActivityLap(
            number = n,
            startEpochSeconds = 1_000L * n,
            endEpochSeconds = 1_000L * n + 300,
            distanceMeters = 1000.0,
            timerSeconds = 300.0 - n,
            avgHr = 140 + n,
            calories = 60,
            lats = listOf(1.0, 1.1),
            lons = listOf(2.0, 2.1),
        )
    } + ActivityLap(number = 4, distanceMeters = 200.0, timerSeconds = 70.0)

    @Test
    fun sweatLossIsHiddenWhenMissingOrZero() {
        assertNull(
            buildActivityDetailUi(
                activity("running", ActivitySummary(waterEstimated = 0.0)),
                null,
                null,
            ).sweatMl,
        )
        val ui =
            buildActivityDetailUi(
                activity("running", ActivitySummary(waterEstimated = 1085.0)),
                null,
                null,
            )
        assertEquals(1085.0, ui.sweatMl!!, 0.0)
        // A small value is still shown as is (no coconut conversion).
        assertEquals(
            49.0,
            buildActivityDetailUi(
                activity("wakesurfing", ActivitySummary(waterEstimated = 49.0)),
                null,
                null,
            ).sweatMl!!,
            0.0,
        )
    }

    @Test
    fun palmsOnElevationOfLandSportsOnly() {
        val run = statsFor(DetailKind.Run, ActivitySummary(elevationGain = 38.0))
        assertEquals(
            ComparisonUnit.Palm,
            run.first {
                it.label == R.string.act_stat_elevation_gain
            }.comparison?.unit,
        )
        assertNull(
            statsFor(DetailKind.Run, ActivitySummary(elevationGain = 12.0)).first().comparison,
        )
        val openWater =
            statsFor(DetailKind.Swim, ActivitySummary(distance = 1200.0), openWater = true)
        assertEquals("24", openWater.first().comparison?.numberText)
        assertNull(statsFor(DetailKind.Swim, ActivitySummary(distance = 1200.0)).first().comparison)
    }

    @Test
    fun lapsBecomeTheScopeWhenThereAreNoRuns() {
        val ui =
            buildActivityDetailUi(
                activity("running", ActivitySummary(distance = 3200.0)),
                null,
                null,
                ActivityRuns(laps = laps),
            )
        val set = ui.scopeSet!!
        assertEquals(ScopeNoun.Lap, set.noun)
        assertEquals(WholeNoun.Run, set.whole)
        assertEquals(listOf(1, 2, 3, 4), set.entries.map { it.number })
        assertEquals(3, set.entries.single { it.isLongest }.number) // 297 s for 1 km
        assertTrue(set.entries[0].hasGps)
        val stats = set.scope(1)!!.stats
        assertEquals(R.string.act_stat_distance, stats.first().label)
        assertEquals("60", stats.first { it.label == R.string.act_stat_lap_calories }.value.number)
        assertEquals(4, ui.laps!!.mapRuns.size)
    }

    @Test
    fun runsWinOverLaps() {
        val fit =
            ActivityRuns(
                runs = listOf(
                    ActivityRun(1, distanceMeters = 100.0),
                    ActivityRun(2, distanceMeters = 200.0),
                ),
                laps = laps,
            )
        val ui = buildActivityDetailUi(activity("wakesurfing", ActivitySummary()), null, null, fit)
        assertEquals(ScopeNoun.Wave, ui.scopeSet!!.noun)
        assertEquals(WholeNoun.Session, ui.scopeSet!!.whole)
        assertNull(ui.laps)
    }

    @Test
    fun unreliableElevationIsDimmedWithoutPalms() {
        // A flat 6 km walk where Garmin reports a 1,862 m gain and a minimum elevation of -500 m.
        val summary =
            ActivitySummary(distance = 6164.0, elevationGain = 1862.0, minElevation = -500.0)
        val ui = buildActivityDetailUi(activity("walking", summary), null, null)
        val gain = ui.stats.first { it.label == R.string.act_stat_elevation_gain }
        assertTrue(gain.dimmed)
        assertNull(gain.comparison)
        assertTrue(ui.elevationUnreliable)

        // The FIT check alone (impossible jumps) is enough.
        val plausible = ActivitySummary(distance = 6164.0, elevationGain = 38.0, minElevation = 3.0)
        val fromFit = buildActivityDetailUi(
            activity("walking", plausible),
            null,
            null,
            ActivityRuns(altitudeUnreliable = true),
        )
        assertTrue(fromFit.elevationUnreliable)

        val fine = buildActivityDetailUi(activity("walking", plausible), null, null)
        assertFalse(fine.elevationUnreliable)
        val fineGain = fine.stats.first { it.label == R.string.act_stat_elevation_gain }
        assertFalse(fineGain.dimmed)
        assertEquals(ComparisonUnit.Palm, fineGain.comparison?.unit)

        // Water sports report -500 m as "no data" and show no elevation tile: no note either.
        val swim = ActivitySummary(distance = 1000.0, minElevation = -500.0)
        val swimUi = buildActivityDetailUi(activity("lap_swimming", swim), null, null)
        assertFalse(swimUi.elevationUnreliable)
    }

    @Test
    fun noGpsNoteAndMapLabelUseTheScopeNoun() {
        assertEquals(R.string.act_wave_no_gps, ScopeNoun.Wave.noGps)
        assertEquals(R.string.act_lap_no_gps, ScopeNoun.Lap.noGps)
        assertEquals(R.string.act_split_no_gps, ScopeNoun.Split.noGps)
        assertEquals(R.string.act_interval_no_gps, ScopeNoun.Interval.noGps)
        assertEquals(R.string.act_map_of_lap, ScopeNoun.Lap.mapOf)
    }
}
