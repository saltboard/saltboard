// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import io.github.saltboard.core.ui.session.SessionMetric
import io.github.saltboard.core.ui.session.SessionMetricKind
import io.github.saltboard.core.units.LengthUnit
import io.github.saltboard.core.units.UnitSystem
import io.github.saltboard.data.fit.FitDevice
import io.github.saltboard.data.fit.GarminProductNames
import io.github.saltboard.data.model.Activity
import io.github.saltboard.data.model.ActivityLap
import io.github.saltboard.data.model.ActivityMetadata
import io.github.saltboard.data.model.ActivityRun
import io.github.saltboard.data.model.ActivityRuns
import io.github.saltboard.data.model.ActivitySummary
import io.github.saltboard.data.model.ActivityType
import io.github.saltboard.data.model.SwimLength
import java.time.LocalDate
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Hero and secondary metrics per sport and the attribution of the share image (docs/ux-activity-extras.md 3.2). */
class ShareContentTest {
    private lateinit var savedLocale: Locale

    @Before
    fun setUp() {
        savedLocale = Locale.getDefault()
        Locale.setDefault(Locale.US)
    }

    @After
    fun tearDown() = Locale.setDefault(savedLocale)

    private fun activity(type: String, summary: ActivitySummary, maker: String? = "GARMIN") =
        Activity(
            activityName = "Morning run",
            activityTypeDTO = ActivityType(typeKey = type),
            summaryDTO = summary,
            metadataDTO = ActivityMetadata(manufacturer = maker),
        )

    private val run = ActivitySummary(
        startTimeLocal = "2031-03-05 06:41:00",
        distance = 7320.0,
        duration = 3712.0,
        averageMovingSpeed = 1000.0 / 481.0,
        averageHR = 148.0,
        maxHR = 169.0,
        elevationGain = 41.0,
        waterEstimated = 940.0,
    )

    @Test
    fun runShowsDistanceThenTimePaceAndHeartRate() {
        // A made-up product table: the real one is generated at build time only in opted-in builds.
        val names = GarminProductNames { if (it == 4536) "fenix 8" else null }
        val c =
            buildShareContent(
                activity("running", run),
                null,
                ActivityRuns(device = FitDevice(1, 4536)),
                productNames = names,
            )
        assertEquals(SessionMetric(SessionMetricKind.Distance, "7.32", "km"), c.hero)
        assertEquals(
            listOf(SessionMetricKind.Duration, SessionMetricKind.AvgPace, SessionMetricKind.AvgHr),
            c.metrics.take(3).map {
                it.kind
            },
        )
        assertEquals("1:01:52", c.metrics[0].number)
        assertEquals("8:01", c.metrics[1].number)
        assertEquals(LocalDate.of(2031, 3, 5), c.date)
        assertEquals("fenix 8", c.deviceModel)
        assertEquals(940.0, c.sweatMl!!, 0.0)
    }

    @Test
    fun hikeSwapsHeartRateForElevation() {
        val c = buildShareContent(activity("hiking", run), null, null)
        assertEquals(SessionMetricKind.ElevGain, c.metrics[2].kind)
    }

    @Test
    fun unreliableElevationIsNotShared() {
        val c = buildShareContent(activity("hiking", run.copy(minElevation = -500.0)), null, null)
        assertTrue(c.metrics.none { it.kind == SessionMetricKind.ElevGain })
    }

    @Test
    fun wakesurfLeadsWithWaves() {
        val fit = ActivityRuns(
            runs = listOf(
                ActivityRun(1, distanceMeters = 412.0),
                ActivityRun(2, distanceMeters = 300.0),
            ),
            maxSpeed = 5.95,
            activeSeconds = 842.0,
        )
        val c =
            buildShareContent(
                activity("wakesurfing", ActivitySummary(duration = 3000.0)),
                null,
                fit,
            )
        assertEquals(SessionMetric(SessionMetricKind.Waves, "2", count = 2), c.hero)
        assertEquals(
            listOf(
                SessionMetricKind.LongestWave,
                SessionMetricKind.MaxSpeed,
                SessionMetricKind.RidingTime,
            ),
            c.metrics.take(3).map {
                it.kind
            },
        )
        assertEquals("21.4", c.metrics[1].number)
        assertEquals("14:02", c.metrics[2].number)
    }

    @Test
    fun poolSwimShowsIntervals() {
        val lengths = List(4) { SwimLength(it + 1, timerSeconds = 28.0, strokes = 10) }
        val laps =
            List(6) {
                ActivityLap(it + 1, distanceMeters = 100.0, timerSeconds = 112.0, lengths = lengths)
            } +
                ActivityLap(7, distanceMeters = 0.0, timerSeconds = 30.0)
        val c =
            buildShareContent(
                activity(
                    "lap_swimming",
                    ActivitySummary(
                        distance = 1200.0,
                        duration = 1900.0,
                        averageMovingSpeed = 0.89,
                    ),
                ),
                null,
                ActivityRuns(laps = laps),
            )
        assertEquals(SessionMetric(SessionMetricKind.Distance, "1,200", "m"), c.hero)
        assertEquals(SessionMetric(SessionMetricKind.Intervals, "6 × 100", "m", 6), c.metrics[2])
        assertEquals("1:52", c.metrics[1].number) // 100 / 0.89 m/s
    }

    /** A yard pool in both unit systems: distance, converted pace and intervals in yards. */
    @Test
    fun yardPoolSwimIsInYards() {
        val lengths = List(4) { SwimLength(it + 1, timerSeconds = 25.0, strokes = 10) }
        val laps = List(3) {
            ActivityLap(it + 1, distanceMeters = 91.44, timerSeconds = 100.0, lengths = lengths)
        }
        val summary =
            ActivitySummary(distance = 274.32, duration = 360.0, averageMovingSpeed = 0.9144)
        UnitSystem.entries.forEach { units ->
            val c = buildShareContent(
                activity("lap_swimming", summary),
                null,
                ActivityRuns(laps = laps, poolUnit = LengthUnit.Yards),
                units,
            )
            assertEquals(SessionMetric(SessionMetricKind.Distance, "300", "yd"), c.hero)
            assertEquals(SessionMetric(SessionMetricKind.Pace100, "1:40", "/100 yd"), c.metrics[1])
            assertEquals(
                SessionMetric(SessionMetricKind.Intervals, "3 × 100", "yd", 3),
                c.metrics[2],
            )
        }
    }

    @Test
    fun strengthLeadsWithDuration() {
        val c =
            buildShareContent(
                activity(
                    "strength_training",
                    ActivitySummary(duration = 2700.0, calories = 310.0, averageHR = 110.0),
                ),
                null,
                null,
            )
        assertEquals(SessionMetricKind.Duration, c.hero?.kind)
        assertEquals(SessionMetricKind.Calories, c.metrics.first().kind)
    }

    @Test
    fun otherMakersAreAttributedToGarminConnect() {
        val names = GarminProductNames { "fenix 8" }
        val c =
            buildShareContent(
                activity("running", run, maker = "WAHOO"),
                null,
                ActivityRuns(device = FitDevice(1, 4536)),
                productNames = names,
            )
        assertEquals(true, c.notFromGarmin)
        assertNull(c.deviceModel)
    }

    @Test
    fun imperialImageUsesMilesAndFeetButSwimsStayInMeters() {
        val c = buildShareContent(activity("hiking", run), null, null, UnitSystem.Imperial)
        assertEquals(SessionMetric(SessionMetricKind.Distance, "4.55", "mi"), c.hero)
        // 481 s per km = 774 s per mile; 41 m = 134.5 ft.
        assertEquals(SessionMetric(SessionMetricKind.AvgPace, "12:54", "/mi"), c.metrics[1])
        assertEquals(SessionMetric(SessionMetricKind.ElevGain, "135", "ft"), c.metrics[2])
        assertEquals(UnitSystem.Imperial, c.units)
        val swim = buildShareContent(
            activity("lap_swimming", ActivitySummary(distance = 1200.0, duration = 1500.0)),
            null,
            null,
            UnitSystem.Imperial,
        )
        assertEquals(SessionMetric(SessionMetricKind.Distance, "1,200", "m"), swim.hero)
    }
}
