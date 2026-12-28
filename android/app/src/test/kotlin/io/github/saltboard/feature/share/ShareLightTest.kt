// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import io.github.saltboard.core.ui.art.SceneLight
import io.github.saltboard.data.model.Activity
import io.github.saltboard.data.model.ActivityDetails
import io.github.saltboard.data.model.ActivityListItem
import io.github.saltboard.data.model.ActivitySummary
import io.github.saltboard.data.model.ActivityType
import io.github.saltboard.data.model.GeoPoint
import io.github.saltboard.data.model.GeoPolyline
import io.github.saltboard.data.repository.JoinedSession
import io.github.saltboard.data.repository.SessionLoad
import org.junit.Assert.assertEquals
import org.junit.Test

/** The light of the style "Time of day" for one activity and for joined ones. Made-up data. */
class ShareLightTest {
    /** A run that starts at [utc] near 25 N 55 E, where the local clock is four hours ahead. */
    private fun summary(utc: String?, local: String?, hours: Double, place: Boolean = true) =
        ActivitySummary(
            startTimeGMT = utc?.let { "2031-12-10 $it:00" },
            startTimeLocal = local?.let { "2031-12-10 $it:00" },
            duration = hours * 3_600,
            elapsedDuration = hours * 3_600,
            startLatitude = 25.0.takeIf { place },
            startLongitude = 55.0.takeIf { place },
        )

    private fun activity(summary: ActivitySummary?) = Activity(
        activityTypeDTO = ActivityType(typeKey = "running"),
        summaryDTO = summary,
    )

    private fun light(summary: ActivitySummary?, details: ActivityDetails? = null) =
        buildShareContent(activity(summary), details, null).timeOfDay

    @Test
    fun theSunInTheMiddleOfTheActivityDecides() {
        assertEquals(SceneLight.HighSun, light(summary("08:00", "12:00", hours = 1.0)))
        assertEquals(SceneLight.Moon, light(summary("18:00", "22:00", hours = 1.0)))
        // It starts by day, and is half over while the sun sets.
        assertEquals(SceneLight.LowSun, light(summary("12:00", "16:00", hours = 3.5)))
        // It starts in the dark and ends by day.
        assertEquals(SceneLight.LowSun, light(summary("01:00", "05:00", hours = 4.0)))
    }

    @Test
    fun thePlaceMayComeFromTheTrack() {
        val track = ActivityDetails(
            geoPolylineDTO = GeoPolyline(
                polyline = listOf(
                    GeoPoint(lat = 25.0, lon = 55.0),
                    GeoPoint(lat = 25.1, lon = 55.0),
                ),
            ),
        )
        // The clock says evening, the sun over the track says noon.
        val odd = summary("08:00", "21:00", hours = 1.0, place = false)
        assertEquals(SceneLight.Moon, light(odd))
        assertEquals(SceneLight.HighSun, light(odd, track))
        // A start at 0,0 is no place and does not hide the track.
        val nowhere = odd.copy(startLatitude = 0.0, startLongitude = 0.0)
        assertEquals(SceneLight.Moon, light(nowhere))
        assertEquals(SceneLight.HighSun, light(nowhere, track))
    }

    @Test
    fun withoutAPlaceTheClockDecidesAndWithoutATimeItIsASunset() {
        assertEquals(SceneLight.HighSun, light(summary(null, "09:00", 1.0, place = false)))
        assertEquals(SceneLight.LowSun, light(summary(null, "15:30", 1.5, place = false)))
        assertEquals(SceneLight.Moon, light(summary(null, "23:30", 1.0, place = false)))
        assertEquals(SceneLight.HighSun, light(summary(null, "09:00", 1.0)))
        assertEquals(SceneLight.LowSun, light(summary(null, null, 1.0)))
        assertEquals(SceneLight.LowSun, light(null))
    }

    private fun ready(summary: ActivitySummary) = SessionLoad.Ready(activity(summary), null, null)

    @Test
    fun joinedSessionsHaveTheLightInTheMiddleOfAllOfThem() {
        val noon = summary("08:00", "12:00", hours = 1.0)
        val evening = summary("16:00", "20:00", hours = 1.0)
        // From 12:00 to 21:00: the middle is 16:30, when the sun is still up.
        val outing = listOf(ready(noon), ready(evening)).map(::JoinedSession)
        assertEquals(SceneLight.HighSun, joinedShareContent(outing).timeOfDay)
        val late = listOf(ready(evening), ready(summary("18:00", "22:00", 1.0)))
        assertEquals(SceneLight.Moon, joinedShareContent(late.map(::JoinedSession)).timeOfDay)
    }

    @Test
    fun theFirstSessionWithAPlaceSaysWhereTheOutingWas() {
        // The clocks say night, the sun over the place of the second session says noon.
        val nowhere = summary("08:00", "22:00", hours = 1.0)
            .copy(startLatitude = 0.0, startLongitude = 0.0)
        val there = summary("09:00", "23:00", hours = 0.5)
        val outing = listOf(ready(nowhere), ready(there)).map(::JoinedSession)
        assertEquals(SceneLight.HighSun, joinedShareContent(outing).timeOfDay)
    }

    @Test
    fun aPartThatIsStillLoadingCountsWithTheTimeOfTheList() {
        val noon = JoinedSession(ready(summary("08:00", "12:00", hours = 1.0)))
        val listed = ActivityListItem(
            activityId = 2L,
            startTimeGMT = "2031-12-10 18:00:00",
            startTimeLocal = "2031-12-10 22:00:00",
            elapsedDuration = 3_600.0,
        )
        // From 12:00 to 23:00: the middle is 17:30, at sunset.
        val outing = listOf(noon, JoinedSession(SessionLoad.Loading, listed))
        assertEquals(SceneLight.LowSun, joinedShareContent(outing).timeOfDay)
    }
}
