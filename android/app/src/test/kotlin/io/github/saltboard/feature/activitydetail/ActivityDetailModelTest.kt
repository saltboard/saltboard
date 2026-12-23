// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.activitydetail

import io.github.saltboard.R
import io.github.saltboard.core.metric.PaceLength
import io.github.saltboard.core.ui.Format
import io.github.saltboard.data.fit.FitDevice
import io.github.saltboard.data.fit.GarminProductNames
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.ActivityRun
import io.github.saltboard.data.model.ActivityRuns
import io.github.saltboard.data.model.ActivitySummary
import io.github.saltboard.data.model.ActivityType
import java.time.LocalDate
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ActivityDetailModelTest {
    private lateinit var savedLocale: Locale

    @Before
    fun setUp() {
        savedLocale = Locale.getDefault()
        Locale.setDefault(Locale.US)
    }

    @After
    fun tearDown() = Locale.setDefault(savedLocale)

    @Test
    fun pacePerMetersFromMovingSpeed() {
        // Real open-water swim: averageMovingSpeed 0.4730815 m/s -> 211.4 s per 100 m.
        assertEquals(
            StatValue("3:31", "/100 m", per = PaceLength.Swim100m),
            ActivityFormat.pacePerLength(0.4730815201354541, PaceLength.Swim100m),
        )
        assertEquals(
            StatValue("1:40", "/100 m", per = PaceLength.Swim100m),
            ActivityFormat.pacePerLength(1.0, PaceLength.Swim100m),
        )
        // The rowing split: 4 m/s is 125 s per 500 m.
        assertEquals(
            StatValue("2:05", "/500 m", per = PaceLength.Rowing500m),
            ActivityFormat.pacePerLength(4.0, PaceLength.Rowing500m),
        )
        assertNull(ActivityFormat.pacePerLength(0.0, PaceLength.Swim100m))
        assertNull(ActivityFormat.pacePerLength(null, PaceLength.Rowing500m))
    }

    @Test
    fun paceNeverPrintsSixtySeconds() {
        assertEquals("1:00", ActivityFormat.minutesSeconds(59.6))
        assertEquals("1:02:05", ActivityFormat.minutesSeconds(3725.0))
        // 1000 / 1.7703940 m/s = 564.8 s -> 9:25 /km
        assertEquals(StatValue("9:25", "/km"), ActivityFormat.pace(1.7703940478941183))
    }

    @Test
    fun speedAndDistance() {
        assertEquals(StatValue("21.4", "km/h"), ActivityFormat.speed(5.956999778747559))
        assertEquals(StatValue("3.84", "km"), ActivityFormat.distance(3844.6))
        assertEquals(StatValue("746", "m"), ActivityFormat.distance(745.5))
        assertNull(ActivityFormat.distance(0.0))
    }

    @Test
    fun intensityMinutesCountVigorousTwice() {
        assertEquals(21 + 2 * 13, ActivityFormat.intensityMinutes(21, 13))
        assertNull(ActivityFormat.intensityMinutes(null, null))
    }

    private fun item(id: Long, type: String, start: String) = ActivityListItem(
        activityId = id,
        activityType = ActivityType(typeKey = type),
        startTimeLocal = start,
    )

    @Test
    fun sessionsThatDayCountOnlySameTypeAndDay() {
        val list = listOf(
            item(5, "wakesurfing", "2031-03-02 16:48:00"),
            item(4, "wakesurfing", "2031-03-02 16:27:09"),
            item(3, "indoor_cardio", "2031-03-02 19:05:00"),
            item(2, "wakesurfing", "2031-03-02 16:02:00"),
            item(1, "wakesurfing", "2031-03-01 16:02:00"),
        )
        val day = LocalDate.of(2031, 3, 2)
        assertEquals(SessionCount(index = 2, total = 3), sessionsOnDay(list, 4, "wakesurfing", day))
        assertEquals(SessionCount(index = 3, total = 3), sessionsOnDay(list, 5, "wakesurfing", day))
    }

    @Test
    fun sessionsThatDayIncludeCurrentWhenMissingFromList() {
        assertEquals(
            SessionCount(1, 1),
            sessionsOnDay(emptyList(), 9, "wakesurfing", LocalDate.of(2031, 3, 2)),
        )
    }

    @Test
    fun kindsByTypeKey() {
        assertEquals(DetailKind.Wakesurf, DetailKind.of("wakesurfing"))
        assertEquals(DetailKind.Wakesurf, DetailKind.of("wakeboarding_v2"))
        assertEquals(DetailKind.Swim, DetailKind.of("open_water_swimming"))
        assertEquals(DetailKind.Run, DetailKind.of("treadmill_running"))
        assertEquals(DetailKind.Walk, DetailKind.of("walking"))
        assertEquals(DetailKind.Cycling, DetailKind.of("cycling"))
        assertEquals(DetailKind.Generic, DetailKind.of("indoor_cardio"))
        // A rowing machine is indoor cardio: its wrist HR is not treated as in water (#170).
        assertEquals(DetailKind.Generic, DetailKind.of("indoor_rowing"))
        assertEquals(DetailKind.Generic, DetailKind.of("elliptical"))
        assertEquals(DetailKind.WaterSport, DetailKind.of("rowing"))
        assertTrue(DetailKind.Swim.isWater)
        assertFalse(DetailKind.Run.isWater)
    }

    @Test
    fun wakesurfStatsHideElevationAndDimHeartRate() {
        val summary = ActivitySummary(
            duration = 310.594, movingDuration = 227.0, distance = 745.5, maxSpeed = 5.957,
            averageMovingSpeed = 3.284, averageHR = 99.0, maxHR = 120.0, calories = 24.0, elevationGain = -500.0,
        )
        val stats = statsFor(DetailKind.Wakesurf, summary)
        val labels = stats.map { it.label }
        assertEquals(R.string.act_stat_session_time, labels.first())
        assertFalse(R.string.act_stat_elevation_gain in labels)
        assertFalse(R.string.act_stat_avg_pace in labels)
        assertTrue(stats.first { it.label == R.string.act_stat_avg_hr }.dimmed)
    }

    @Test
    fun missingValuesAreDropped() {
        val stats =
            statsFor(DetailKind.Generic, ActivitySummary(duration = 1334.859, averageHR = 154.0))
        assertEquals(
            listOf(R.string.act_stat_duration, R.string.act_stat_avg_hr),
            stats.map {
                it.label
            },
        )
    }

    @Test
    fun runsSectionMatchesGarminConnect() {
        val runs = ActivityRuns(
            runs = listOf(
                537.57 to 115.0,
                221.11 to 51.0,
                271.33 to 61.0,
                596.72 to 126.0,
                863.01 to 181.0,
            )
                .mapIndexed { i, (d, t) ->
                    ActivityRun(
                        number = i + 1,
                        distanceMeters = d,
                        timerSeconds = t,
                        maxSpeed = 6.0,
                        lats = listOf(-33.05),
                        lons = listOf(68.25),
                    )
                },
            splitType = 11,
            activeSeconds = 534.0,
            maxSpeed = 6.271,
        )
        val ui = requireNotNull(buildRunsUi(runs, sessionSeconds = 850.0))
        assertEquals(
            listOf(
                R.string.act_stat_total_runs to "5",
                R.string.act_stat_longest_run to "863",
                R.string.act_stat_max_speed to "22.6",
                R.string.act_stat_active_time to "8:54",
                R.string.act_stat_session_time to "14:10",
            ),
            ui.summary.map { it.label to it.value.number },
        )
        assertEquals(listOf(5), ui.rows.filter { it.isLongest }.map { it.number })
        assertEquals(listOf(5), ui.mapRuns.filter { it.highlight }.map { it.number })
        assertEquals("3:01", Format.clock(ui.rows.last().durationSeconds))
        assertNull(buildRunsUi(ActivityRuns(), 850.0))
    }

    @Test
    fun activeCaloriesAreTotalMinusBmrOrNull() {
        // Real run: calories 315, bmrCalories 58.
        assertEquals(257.0, ActivityFormat.activeCalories(315.0, 58.0)!!, 1e-9)
        assertNull(ActivityFormat.activeCalories(315.0, null))
        assertNull(ActivityFormat.activeCalories(null, 58.0))
        assertNull(ActivityFormat.activeCalories(315.0, 0.0))
        assertNull(ActivityFormat.activeCalories(10.0, 58.0)) // resting > total: invalid, not 0
        assertNull(ActivityFormat.activeCalories(58.0, 58.0)) // active would be 0
    }

    @Test
    fun caloriesBreakdownPartsAddUpToShownTotal() {
        val c = requireNotNull(CaloriesBreakdown.of(315.0, 58.0))
        assertEquals(CaloriesBreakdown(315, 257, 58), c)
        // Rounding: active = round(total) - round(resting), never round(total - resting).
        assertEquals(CaloriesBreakdown(523, 487, 36), CaloriesBreakdown.of(522.6, 35.6))
        val r = requireNotNull(CaloriesBreakdown.of(100.4, 20.4))
        assertEquals(r.total, r.active!! + r.resting!!)
        // Invalid split or missing BMR: total only.
        assertEquals(CaloriesBreakdown(24, null, null), CaloriesBreakdown.of(24.0, null))
        assertEquals(CaloriesBreakdown(10, null, null), CaloriesBreakdown.of(10.0, 58.0))
        assertNull(CaloriesBreakdown.of(0.0, 8.0))
    }

    @Test
    fun caloriesAreLastAndPlainTileOnlyWithoutSplit() {
        val activity = { bmr: Double? ->
            io.github.saltboard.data.model.Activity(
                activityTypeDTO = ActivityType(typeKey = "running"),
                summaryDTO = ActivitySummary(
                    distance = 3844.6,
                    duration = 2183.3,
                    calories = 315.0,
                    bmrCalories = bmr,
                ),
            )
        }
        val split = buildActivityDetailUi(activity(58.0), null, null)
        assertEquals(CaloriesBreakdown(315, 257, 58), split.calories)
        assertFalse(R.string.act_stat_calories in split.stats.map { it.label })

        val plain = buildActivityDetailUi(activity(null), null, null)
        assertNull(plain.calories)
        assertEquals(R.string.act_stat_calories, plain.stats.last().label)
        assertEquals("315", plain.stats.last().value.number)

        // No total: no calories at all.
        assertTrue(
            statsFor(DetailKind.Run, ActivitySummary(duration = 60.0)).none {
                it.label ==
                    R.string.act_stat_calories
            },
        )
    }

    @Test
    fun theSummaryTellsWhichDetailsPartsToHoldAPlaceFor() {
        val activity = { type: String, summary: ActivitySummary ->
            io.github.saltboard.data.model.Activity(
                activityTypeDTO = ActivityType(typeKey = type),
                summaryDTO = summary,
            )
        }
        val ride = buildActivityDetailUi(
            activity(
                "road_biking",
                ActivitySummary(
                    startLatitude = -33.05,
                    startLongitude = 68.25,
                    averageHR = 131.0,
                    averageSpeed = 7.5,
                ),
            ),
            null,
            null,
        )
        assertTrue(ride.expectsTrack)
        assertTrue(ride.expectsHeartRate)
        assertTrue(ride.expectsSpeed)
        assertFalse("no track before the details", ride.hasTrack)

        // A run has no speed chart; no start position and no heart rate promise nothing.
        val run = buildActivityDetailUi(
            activity("running", ActivitySummary(averageSpeed = 3.0, averageHR = 0.0)),
            null,
            null,
        )
        assertFalse(run.expectsTrack)
        assertFalse(run.expectsHeartRate)
        assertFalse(run.expectsSpeed)
    }

    @Test
    fun theMapHeaderHoldsItsPlaceOnlyWhenTheSummaryPromisesATrack() {
        val gps = buildActivityDetailUi(
            io.github.saltboard.data.model.Activity(
                activityTypeDTO = ActivityType(typeKey = "wakesurfing"),
                summaryDTO = ActivitySummary(startLatitude = -33.05, startLongitude = 68.25),
            ),
            null,
            null,
        )
        val pending = DetailsLayout.of(gps, pending = true, failed = false)
        assertTrue(pending.mapPending)
        assertFalse(pending.mapFailed)
        assertTrue(pending.hasHeader)
        val failed = DetailsLayout.of(gps, pending = false, failed = true)
        assertTrue(failed.mapFailed)
        assertTrue(failed.hasHeader)
        // Loaded without a track: no header.
        assertFalse(DetailsLayout.of(gps, pending = false, failed = false).hasHeader)

        val noGps = buildActivityDetailUi(
            io.github.saltboard.data.model.Activity(
                activityTypeDTO = ActivityType(typeKey = "wakesurfing"),
                summaryDTO = ActivitySummary(),
            ),
            null,
            null,
        )
        assertFalse(DetailsLayout.of(noGps, pending = true, failed = false).hasHeader)
    }

    @Test
    fun theMapHeaderHoldsItsPlaceWhileTheFitFileThatCanBringTheTrackLoads() {
        val gps = buildActivityDetailUi(
            io.github.saltboard.data.model.Activity(
                activityTypeDTO = ActivityType(typeKey = "running"),
                summaryDTO = ActivitySummary(startLatitude = -33.05, startLongitude = 68.25),
            ),
            null,
            null,
        )
        // The details are in without a track (Garmin's 404): the FIT file may still bring it.
        val waiting = DetailsLayout.of(gps, pending = false, failed = false, trackPending = true)
        assertTrue(waiting.mapPending)
        assertTrue(waiting.hasHeader)
        // A details failure shows its own failed map, not a placeholder.
        val failed = DetailsLayout.of(gps, pending = false, failed = true, trackPending = true)
        assertFalse(failed.mapPending)
        assertTrue(failed.mapFailed)
    }

    @Test
    fun theMapUsesTheFitTrackWhenTheDetailsHaveNone() {
        val activity = io.github.saltboard.data.model.Activity(
            activityTypeDTO = ActivityType(typeKey = "running"),
            summaryDTO = ActivitySummary(startLatitude = -33.05, startLongitude = 68.25),
        )
        val fit = ActivityRuns(
            trackLats = listOf(-33.05, -33.051, -33.052),
            trackLons = listOf(68.25, 68.251, 68.252),
        )
        val ui = buildActivityDetailUi(activity, null, null, fit)
        assertTrue(ui.hasTrack)
        assertEquals(listOf(-33.05, -33.051, -33.052), ui.track.map { it.lat })

        // The details' own polyline wins when it has one.
        val details = io.github.saltboard.data.model.ActivityDetails(
            geoPolylineDTO = io.github.saltboard.data.model.GeoPolyline(
                polyline = listOf(
                    io.github.saltboard.data.model.GeoPoint(1.0, 2.0),
                    io.github.saltboard.data.model.GeoPoint(1.1, 2.1),
                ),
            ),
        )
        assertEquals(
            listOf(1.0, 1.1),
            buildActivityDetailUi(activity, details, null, fit).track.map { it.lat },
        )
        // No track anywhere: no map.
        assertFalse(buildActivityDetailUi(activity, null, null, ActivityRuns()).hasTrack)
    }

    @Test
    fun chartPlaceholdersHaveTheRealCardsNoteLine() {
        val wakesurf = buildActivityDetailUi(
            io.github.saltboard.data.model.Activity(
                activityTypeDTO = ActivityType(typeKey = "wakesurfing"),
                summaryDTO = ActivitySummary(averageHR = 120.0, averageSpeed = 4.0),
            ),
            null,
            null,
        )
        val pending = DetailsLayout.of(wakesurf, pending = true, failed = false)
        val charts = pending.pendingCharts(
            wakesurf,
            heartRateCovered = false,
            speedCovered = false,
            runBands = false,
        )
        // Water-sport heart rate carries the caveat line; speed has none without runs.
        assertTrue(wakesurf.waterHrCaveat)
        assertEquals(ChartSlot(note = true), charts.heartRate)
        assertEquals(ChartSlot(note = false), charts.speed)

        val withRuns = pending.pendingCharts(
            wakesurf,
            heartRateCovered = false,
            speedCovered = false,
            runBands = true,
        )
        assertEquals("the runs legend line", ChartSlot(note = true), withRuns.speed)

        // Shown, replaced by a FIT chart, or the details are in: no placeholder.
        val none = pending.pendingCharts(
            wakesurf,
            heartRateCovered = true,
            speedCovered = true,
            runBands = false,
        )
        assertEquals(PendingCharts(null, null), none)
        val loaded = DetailsLayout.of(wakesurf, pending = false, failed = false).pendingCharts(
            wakesurf,
            heartRateCovered = false,
            speedCovered = false,
            runBands = false,
        )
        assertEquals(PendingCharts(null, null), loaded)
    }

    @Test
    fun theRealChartCardsHaveANoteLineInTheSameCases() {
        assertTrue(heartRateCardHasNote(waterHrCaveat = true, runBands = false))
        assertTrue(heartRateCardHasNote(waterHrCaveat = false, runBands = true))
        assertFalse(heartRateCardHasNote(waterHrCaveat = false, runBands = false))
        assertTrue(speedCardHasNote(runBands = true))
        assertFalse(speedCardHasNote(runBands = false))
    }

    @Test
    fun attributionFollowsTheDeviceMaker() {
        val activity = { maker: String? ->
            io.github.saltboard.data.model.Activity(
                activityTypeDTO = ActivityType(typeKey = "running"),
                summaryDTO = ActivitySummary(duration = 60.0),
                metadataDTO = maker?.let {
                    io.github.saltboard.data.model.ActivityMetadata(manufacturer = it)
                },
            )
        }
        assertFalse(buildActivityDetailUi(activity("GARMIN"), null, null).notFromGarminDevice)
        // Unknown maker: plain "Garmin", the brand guidelines' fallback.
        assertFalse(buildActivityDetailUi(activity(null), null, null).notFromGarminDevice)
        assertTrue(buildActivityDetailUi(activity("WAHOO_FITNESS"), null, null).notFromGarminDevice)
    }

    @Test
    fun deviceModelComesFromTheFitFile() {
        val activity = { maker: String? ->
            io.github.saltboard.data.model.Activity(
                activityTypeDTO = ActivityType(typeKey = "running"),
                summaryDTO = ActivitySummary(duration = 60.0),
                metadataDTO = maker?.let {
                    io.github.saltboard.data.model.ActivityMetadata(manufacturer = it)
                },
            )
        }
        // A made-up product table: the real one is generated at build time only in opted-in builds.
        val names = GarminProductNames { if (it == 4536) "fenix 8" else null }
        val ui = { maker: String, runs: ActivityRuns? ->
            buildActivityDetailUi(activity(maker), null, null, runs, productNames = names)
        }
        val fenix8 = ActivityRuns(device = FitDevice(manufacturer = 1, product = 4536))
        assertEquals("fenix 8", ui("GARMIN", fenix8).deviceModel)
        // No FIT file yet, or an unknown product: plain "Garmin".
        assertNull(ui("GARMIN", null).deviceModel)
        assertNull(ui("GARMIN", ActivityRuns(device = FitDevice(1, 65_000))).deviceModel)
        // A build without the FIT SDK product names: plain "Garmin" too.
        val noNames = GarminProductNames { null }
        assertNull(
            buildActivityDetailUi(
                activity("GARMIN"),
                null,
                null,
                fenix8,
                productNames = noNames,
            ).deviceModel,
        )
        // Another maker's data is never attributed to a Garmin model.
        assertNull(ui("WAHOO_FITNESS", fenix8).deviceModel)
    }
}
