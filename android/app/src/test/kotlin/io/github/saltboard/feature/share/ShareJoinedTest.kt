// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import androidx.compose.ui.geometry.Offset
import io.github.saltboard.core.ui.map.spreadNumbers
import io.github.saltboard.core.ui.session.SessionMetric
import io.github.saltboard.core.ui.session.SessionMetricKind
import io.github.saltboard.core.ui.session.waveCount
import io.github.saltboard.core.units.LengthUnit
import io.github.saltboard.data.error.GarminException
import io.github.saltboard.data.model.Activity
import io.github.saltboard.data.model.ActivityDetails
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.ActivityMetadata
import io.github.saltboard.data.model.ActivityRun
import io.github.saltboard.data.model.ActivityRuns
import io.github.saltboard.data.model.ActivitySummary
import io.github.saltboard.data.model.ActivityType
import io.github.saltboard.data.model.FitDevice
import io.github.saltboard.data.model.FitFileResult
import io.github.saltboard.data.model.GeoPoint
import io.github.saltboard.data.model.GeoPolyline
import io.github.saltboard.data.repository.JoinedSession
import io.github.saltboard.data.repository.Part
import io.github.saltboard.data.repository.PartState
import io.github.saltboard.data.repository.SessionLoad
import io.github.saltboard.data.repository.isComplete
import io.github.saltboard.testing.LocaleRule
import java.io.IOException
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The content of one image for joined sessions (docs/ux-activity-extras.md 3.5). Made-up data. */
class ShareJoinedTest {
    @get:Rule
    val locales = LocaleRule(Locale.US)

    private fun activity(
        start: String,
        type: String = "wakesurfing",
        name: String? = "Lagoon Bay Wakesurf",
        maker: String = "GARMIN",
    ) = Activity(
        activityName = name,
        locationName = "Lagoon Bay",
        activityTypeDTO = ActivityType(typeKey = type),
        summaryDTO = ActivitySummary(
            startTimeLocal = "2031-03-05 $start:00",
            startTimeGMT = "2031-03-05 $start:00",
            duration = 2_400.0,
            elapsedDuration = 2_700.0,
            distance = 6_000.0,
            averageSpeed = 2.5,
            maxSpeed = 9.0,
            waterEstimated = 500.0,
        ),
        metadataDTO = ActivityMetadata(manufacturer = maker),
    )

    private fun waves(count: Int, active: Double, longest: Double, speed: Double) = ActivityRuns(
        runs = List(count) {
            ActivityRun(
                it + 1,
                distanceMeters = longest - it,
                lats = listOf(-31.0),
                lons = listOf(62.0),
            )
        },
        activeSeconds = active,
        maxSpeed = speed,
        device = FitDevice(1, 4536),
    )

    private fun track(vararg points: LatLon) = ActivityDetails(
        geoPolylineDTO = GeoPolyline(
            polyline = points.map { (lat, lon) -> GeoPoint(lat = lat, lon = lon) },
        ),
    )

    private val first = SessionLoad.Ready(
        activity("08:00"),
        track(-31.00 to 62.00, -31.01 to 62.00),
        waves(9, 1_325.0, 410.0, 5.0),
    )
    private val second = SessionLoad.Ready(
        activity("09:06"),
        track(-31.02 to 62.00, -31.03 to 62.00),
        waves(8, 1_212.0, 380.0, 6.2),
    )

    private fun content(vararg loads: SessionLoad) = joinedShareContent(loads.map(::JoinedSession))

    private fun ShareContent.number(kind: SessionMetricKind) =
        (listOfNotNull(hero) + metrics).first { it.kind == kind }.number

    @Test
    fun theTotalsLeadAndThePartsAddUpToThem() {
        val c = content(first, second)
        assertEquals(SessionMetric(SessionMetricKind.Waves, "17", count = 17), c.hero)
        assertEquals("42:17", c.number(SessionMetricKind.RidingTime))
        assertEquals("410", c.number(SessionMetricKind.LongestWave))
        assertEquals("22.3", c.number(SessionMetricKind.MaxSpeed))
        assertEquals(
            listOf(listOf("9", "22:05"), listOf("8", "20:12")),
            c.parts.map { part -> part.metrics.map { it.number } },
        )
        // 45 min from 08:00, then 21 min until 09:06.
        assertEquals(listOf(1_260.0, null), c.parts.map { it.breakSeconds })
        assertEquals(listOf(2_700.0, 2_700.0), c.parts.map { it.seconds })
    }

    /** A run has distance and time per part, and its joined image the summed distance. */
    @Test
    fun aRunAddsUpDistanceAndTime() {
        val runs = listOf("08:00", "09:06").map {
            SessionLoad.Ready(activity(it, type = "running"), null, null)
        }
        val c = content(*runs.toTypedArray())
        assertEquals(SessionMetric(SessionMetricKind.Distance, "12.00", "km"), c.hero)
        assertEquals("1:20:00", c.number(SessionMetricKind.Duration))
        assertEquals(listOf("6.00", "40:00"), c.parts.first().metrics.map { it.number })
        assertFalse(c.hasTrack)
    }

    /** A swim follows its pool; pools in different units add up in meters. */
    @Test
    fun poolsInYardsAddUpInYardsAndMixedPoolsInMeters() {
        fun swim(start: String, pool: LengthUnit): SessionLoad {
            val swim = activity(start, type = "lap_swimming")
            return SessionLoad.Ready(
                swim.copy(summaryDTO = swim.summaryDTO?.copy(distance = 1_371.6)),
                null,
                ActivityRuns(poolUnit = pool),
            )
        }
        val yards = content(swim("08:00", LengthUnit.Yards), swim("09:06", LengthUnit.Yards))
        assertEquals(SessionMetric(SessionMetricKind.Distance, "3,000", "yd"), yards.hero)
        val mixed = content(swim("08:00", LengthUnit.Yards), swim("09:06", LengthUnit.Meters))
        assertEquals(SessionMetric(SessionMetricKind.Distance, "2,743", "m"), mixed.hero)
        assertEquals(listOf("yd", "m"), mixed.parts.map { it.metrics.first().unit })
    }

    /** A part without GPS keeps its place, so the other tracks keep their numbers and colors. */
    @Test
    fun aPartWithoutGpsHasAnEmptyTrack() {
        val c = content(first.copy(details = null), second)
        assertEquals(listOf(0, 2), c.tracks.map { it.size })
        assertTrue(c.hasTrack)
        assertEquals("17", c.hero?.number)
    }

    @Test
    fun tracksStayApartAndRunStartsAreLeftOut() {
        val c = content(first, second)
        assertEquals(
            listOf(
                listOf(-31.00 to 62.00, -31.01 to 62.00),
                listOf(-31.02 to 62.00, -31.03 to 62.00),
            ),
            c.tracks,
        )
        assertTrue(c.runStarts.isEmpty())
        assertNull("a single activity's line", c.sweatMl)
        // Trimmed one by one: the break's two ends move as much as the outing's.
        val trimmed = c.tracks.map { trimTrack(it) }
        trimmed.zip(c.tracks).forEach { (short, whole) ->
            assertEquals(TRIM_METERS, haversineMeters(whole.first(), short.first()), 1.0)
            assertEquals(TRIM_METERS, haversineMeters(whole.last(), short.last()), 1.0)
        }
    }

    @Test
    fun aNamePlaceOrMakerIsOnlySaidWhenItHoldsForEveryPart() {
        val c = content(first, second)
        assertEquals("Lagoon Bay Wakesurf", c.name)
        assertEquals("Lagoon Bay", c.place)
        assertFalse(c.notFromGarmin)
        val other = second.copy(
            activity = activity("09:06", name = "Evening", maker = "WAHOO"),
        )
        val mixed = content(first, other)
        assertNull(mixed.name)
        assertTrue(mixed.notFromGarmin)
        // Not known yet for a part that is still loading.
        assertNull(content(first, SessionLoad.Loading).name)
    }

    @Test
    fun aPartThatIsNotThereLeavesNoTotal() {
        val listed = ActivityListItem(
            activityId = 2,
            startTimeGMT = "2031-03-05 09:06:00",
            elapsedDuration = 1_350.0,
        )
        val noFile = second.copy(fit = null, complete = false)
        listOf(
            JoinedSession(SessionLoad.Loading, listed) to PartState.Loading,
            JoinedSession(SessionLoad.Missing(), listed) to PartState.Missing,
            JoinedSession(noFile) to PartState.Missing,
        ).forEach { (session, state) ->
            val c = joinedShareContent(listOf(JoinedSession(first), session))
            assertEquals(listOf(PartState.Ready, state), c.parts.map { it.state })
            val numbers = (listOfNotNull(c.hero) + c.metrics).map { it.number }
            assertEquals(setOf("–"), numbers.toSet())
            assertEquals(listOf("9", "22:05"), c.parts[0].metrics.map { it.number })
            assertTrue(c.parts[1].metrics.isEmpty())
        }
    }

    /** A session in the boat only counts as a part with no waves. */
    @Test
    fun aPartWithoutWavesSaysSo() {
        val none = second.copy(fit = ActivityRuns())
        val c = content(first, none)
        assertEquals("9", c.hero?.number)
        assertEquals("18.0", c.number(SessionMetricKind.MaxSpeed))
        assertEquals(listOf(waveCount(0)), c.parts[1].metrics)
    }

    @Test
    fun onlyWhatAFailedRequestCanStillBringIsMissing() {
        val failed = Part.Failed(GarminException.Network(IOException("offline")))
        val gone = Part.Failed(GarminException.NotFound("activity/7/file"))
        val noDetails = Part.Loaded<ActivityDetails?>(null)
        val wakesurf = first.activity
        assertFalse(isComplete(wakesurf, noDetails, failed))
        assertTrue(isComplete(wakesurf, noDetails, gone))
        assertTrue(isComplete(wakesurf, noDetails, Part.Loaded(FitFileResult.NoFile)))
        // A run lacks the file only for its track, and only when it has GPS.
        val indoor = activity("08:00", type = "running")
        assertTrue(isComplete(indoor, noDetails, failed))
        val gps = indoor.copy(summaryDTO = indoor.summaryDTO?.copy(startLatitude = -31.0))
        assertFalse(isComplete(gps, noDetails, failed))
        assertTrue(isComplete(gps, Part.Loaded(first.details), failed))
        assertFalse(isComplete(gps, failed, gone))
    }

    @Test
    fun theStripIsTrueToScaleWithinItsLimits() {
        fun part(seconds: Double?, pause: Double? = null) =
            SharePart(PartState.Ready, seconds = seconds, breakSeconds = pause)
        assertEquals(
            listOf(1f, 0.5f, 0.75f),
            shareStrip(listOf(part(2_000.0, 1_000.0), part(1_500.0))),
        )
        // A minute-long part stays visible, a break of hours stays short.
        assertEquals(
            listOf(1f, 1f, 0.2f),
            shareStrip(listOf(part(3_000.0, 20_000.0), part(60.0))),
        )
        // Unknown or overlapping times: equal parts, the shortest break.
        assertEquals(listOf(1f, 0.12f, 1f), shareStrip(listOf(part(null), part(null))))
        assertEquals(listOf(1f, 0.12f, 1f), shareStrip(listOf(part(900.0, -5.0), part(900.0))))
    }

    @Test
    fun numbersAtTheSameSpotMoveAside() {
        val spot = Offset(100f, 50f)
        val placed = spreadNumbers(listOf(spot, spot, Offset(300f, 50f)), 900f, step = 52f)
        assertEquals(spot, placed[0])
        assertEquals(Offset(152f, 50f), placed[1])
        assertEquals(Offset(300f, 50f), placed[2])
        // At the edge of the map there is room only on the other side.
        val edge = Offset(880f, 50f)
        val atEdge = spreadNumbers(listOf(edge, edge), 900f, step = 52f)
        assertTrue(atEdge[1].x < edge.x)
        assertTrue((atEdge[0] - atEdge[1]).getDistance() >= 52f)
    }

    @Test
    fun theSceneGivesWayBeforeTheMapAndTheMapBeforeTheAttribution() {
        fun map(room: Int, parts: Int = 3) =
            shareTopHeight(ShareFormat.Post, mapShown = true, parts = parts, room = room)
        assertEquals(310, map(room = 700))
        assertEquals(290, map(room = 560))
        assertEquals(280, map(room = 461))
        assertEquals(179, map(room = 227, parts = 9))
        assertEquals(0, map(room = 20, parts = 40))
        // Without a map the empty slot gives way, and the pill stays above the bottom margin.
        val slot = shareTopHeight(ShareFormat.Post, mapShown = false, parts = 3, room = 500)
        assertEquals(500 - 48, slot)
    }

    @Test
    fun theMapGivesUpTheHeightOfTheParts() {
        assertEquals(440, shareMapHeight(ShareFormat.Story))
        assertEquals(400, shareMapHeight(ShareFormat.Post))
        ShareFormat.entries.forEach { format ->
            val heights = listOf(0, 2, 5, 9).map { shareMapHeight(format, it) }
            assertEquals("$format", heights.sortedDescending(), heights)
            assertEquals(shareMapHeight(format, 2), shareMapHeight(format, 4))
            assertTrue(shareMapHeight(format, 40) > 0)
        }
    }
}
