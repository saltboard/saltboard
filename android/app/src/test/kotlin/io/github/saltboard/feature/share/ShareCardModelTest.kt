// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import io.github.saltboard.core.metric.SessionSport
import io.github.saltboard.core.ui.art.SceneLight
import io.github.saltboard.core.ui.art.ScenePlace
import io.github.saltboard.core.ui.art.SceneSetting
import io.github.saltboard.core.ui.art.SportMotif
import io.github.saltboard.core.ui.session.SessionMetric
import io.github.saltboard.core.ui.session.SessionMetricKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the choices of the Share screen make of an activity ([shareCardModel], [shownTracks]). */
class ShareCardModelTest {
    /** About 2.2 km straight north from a made-up place, a point every 111 m. */
    private val track = (0..20).map { 10.0 + it * 0.001 to 20.0 }

    private val content = ShareContent(
        name = "Evening with friends",
        typeKey = "running",
        sport = SessionSport.of("running"),
        date = null,
        place = "Lagoon Bay",
        hero = null,
        metrics = SessionMetricKind.entries.take(5).map { SessionMetric(it, it.name, "") },
        tracks = listOf(track),
        runStarts = listOf(track.first(), track[10], track.last()),
        deviceModel = null,
        notFromGarmin = false,
        sweatMl = null,
        sceneSetting = SceneSetting.Countryside,
        timeOfDay = SceneLight.HighSun,
    )

    private fun card(
        state: ShareUiState = ShareUiState(),
        dark: Boolean = false,
        surfArt: Boolean = true,
        place: ScenePlace? = null,
    ) = shareCardModel(
        content,
        state,
        shownTracks(content, state.options.hideEnds),
        dark,
        surfArt,
        place,
    )

    @Test
    fun theDefaultsGiveAwayNeitherTheEndsNorNameNorPlace() {
        val card = card()
        val route = card.tracks.routes.single()
        assertEquals(TRIM_METERS, haversineMeters(track.first(), route.first()), 1.0)
        assertEquals(TRIM_METERS, haversineMeters(track.last(), route.last()), 1.0)
        assertEquals("the marker in the middle", listOf(1), card.tracks.runMarkers)
        assertFalse(card.showName)
        assertFalse(card.showPlace)
    }

    @Test
    fun withoutHidingTheTracksAreWhole() {
        val shown = shownTracks(content, hideEnds = false)
        assertEquals(content.tracks, shown.routes)
        assertEquals(listOf(0, 1, 2), shown.runMarkers)
    }

    @Test
    fun everyJoinedSessionIsCutAtItsOwnEnds() {
        val joined = content.copy(tracks = listOf(track, emptyList(), track.reversed()))
        val (first, second, third) = shownTracks(joined, hideEnds = true).routes
        assertEquals(TRIM_METERS, haversineMeters(track.last(), first.last()), 1.0)
        assertTrue("a part without GPS keeps its place", second.isEmpty())
        assertEquals(TRIM_METERS, haversineMeters(track.last(), third.first()), 1.0)
    }

    @Test
    fun theMetricsStandInTheChosenOrder() {
        val card = card(ShareUiState(metricOrder = listOf(3, 1, 7)))
        assertEquals("no slot for one that is not there", listOf(3, 1), card.positions())
    }

    private fun ShareCardModel.positions() = secondary.map { content.metrics.indexOf(it) }

    @Test
    fun theStyleDecidesTheLight() {
        fun light(style: ShareStyle, dark: Boolean) =
            card(ShareUiState(options = ShareOptions(style = style)), dark).palette.light
        assertEquals(SceneLight.HighSun, light(ShareStyle.TimeOfDay, dark = true))
        assertEquals(SceneLight.Moon, light(ShareStyle.MatchTheme, dark = true))
        assertEquals(SceneLight.LowSun, light(ShareStyle.MatchTheme, dark = false))
    }

    @Test
    fun aChosenPlaceGoesBeforeSurfMode() {
        val surf = ShareUiState(surfMode = true)
        assertEquals(SceneSetting.Countryside, card().sceneSetting)
        assertEquals(SceneSetting.Tropical, card(surf).sceneSetting)
        assertEquals(SceneSetting.City, card(surf, place = ScenePlace.City).sceneSetting)
        assertEquals(SportMotif.fromTypeKey("running"), card().scene)
        val plain = card(surfArt = false)
        assertNull(plain.scene)
        assertFalse(plain.showSweat)
    }

    @Test
    fun aMapThatFailedLeavesTheRouteAlone() {
        val failed = ShareMap(failed = true)
        assertEquals(ShareMapMode.RouteOnly, card().withMap(failed).mapMode)
        assertEquals("still loading", ShareMapMode.Map, card().withMap(ShareMap()).mapMode)
        val none = ShareUiState(options = ShareOptions(mapMode = ShareMapMode.None))
        assertEquals(ShareMapMode.None, card(none).withMap(failed).mapMode)
        assertTrue(card().withMap(failed).mapShown)
        assertFalse(card(none).mapShown)
    }
}
