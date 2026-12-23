// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import io.github.saltboard.core.ui.art.SportMotif
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The per-sport backdrop of the share image (docs/ux-activity-extras.md 3.2). */
class ShareSceneTest {
    @Test
    fun eachSportGetsItsOwnScene() {
        val expected = mapOf(
            "wakesurfing" to SportMotif.Wakesurf,
            "wakeboarding_v2" to SportMotif.Wakeboard,
            "kiteboarding_v2" to SportMotif.Kitesurf,
            "windsurfing_v2" to SportMotif.Windsurf,
            "stand_up_paddleboarding_v2" to SportMotif.Sup,
            "surfing_v2" to SportMotif.Surf,
            "running" to SportMotif.Run,
            "trail_running" to SportMotif.Trail,
            "hiking" to SportMotif.Hike,
            "walking" to SportMotif.Walk,
            "lap_swimming" to SportMotif.PoolSwim,
            "open_water_swimming" to SportMotif.OpenWater,
            "road_biking" to SportMotif.Bike,
            "strength_training" to SportMotif.Strength,
            "indoor_cardio" to SportMotif.Cardio,
        )
        expected.forEach { (typeKey, motif) ->
            assertEquals(typeKey, motif, shareScene(typeKey, surfArt = true))
        }
        // Not everything looks the same.
        assertEquals(expected.size, expected.values.toSet().size)
    }

    @Test
    fun surfArtOffOrUnknownSportKeepsTheGenericBackdrop() {
        assertNull(shareScene("wakesurfing", surfArt = false))
        assertNull(shareScene("multi_sport", surfArt = true))
        assertNull(shareScene("resort_skiing", surfArt = false))
        assertNull(shareScene(null, surfArt = true))
    }

    @Test
    fun sceneIsTintedPerStyle() {
        val sunset = ShareSceneTint(dark = false, wash = null)
        val night = ShareSceneTint(dark = true, wash = null)
        assertEquals(sunset, shareSceneTint(ShareStyle.Sunset, darkTheme = false))
        assertEquals(night, shareSceneTint(ShareStyle.Night, darkTheme = false))
        val lagoon = shareSceneTint(ShareStyle.Lagoon, darkTheme = true)
        assertFalse(lagoon.dark)
        assertEquals(LAGOON_SCENE_WASH, lagoon.wash)
        // Match theme follows the phone: Sunset in light, Night in dark.
        assertEquals(sunset, shareSceneTint(ShareStyle.MatchTheme, darkTheme = false))
        assertEquals(night, shareSceneTint(ShareStyle.MatchTheme, darkTheme = true))
    }

    @Test
    fun mapAndRouteKeepTheTopOfTheImage() {
        ShareFormat.entries.forEach { format ->
            val story = format == ShareFormat.Story
            val mapTop = format.safeTopPx + if (story) 40 else 48
            val mapBottom = mapTop + if (story) 500 else 520
            val band = shareSceneBand(format, mapShown = true)
            assertTrue("$format ${band.top}", band.top >= mapBottom)
            assertEquals(format.heightPx.toFloat(), band.bottom, 0f)
        }
    }

    @Test
    fun withoutAMapTheSceneFillsTheEmptySlot() {
        ShareFormat.entries.forEach { format ->
            val story = format == ShareFormat.Story
            val slotTop = format.safeTopPx + if (story) 40 else 48
            val panelTop = slotTop + (if (story) 420 else 400) + (if (story) 30 else 26)
            val band = shareSceneBand(format, mapShown = false)
            // The scene is whole (never cut at the top) and its sea reaches behind the panel.
            assertTrue("$format ${band.top}", band.top >= 0f && band.top < slotTop)
            assertTrue(band.bottom >= panelTop + SHARE_SCENE_UNDER_PANEL_PX)
            assertTrue(band.bottom < panelTop + 200)
            // The whole scene at the chosen zoom: 216 units tall for 420 units across 1080 px.
            assertEquals(216f * 1080f / SHARE_SCENE_VISIBLE_UNITS, band.bottom - band.top, 0.01f)
        }
    }

    @Test
    fun mapCountsOnlyWhenOneIsDrawn() {
        assertTrue(shareMapShown(ShareMapMode.Map, hasMapImage = true, hasRoute = false))
        assertTrue(shareMapShown(ShareMapMode.Map, hasMapImage = false, hasRoute = true))
        assertTrue(shareMapShown(ShareMapMode.RouteOnly, hasMapImage = false, hasRoute = true))
        assertFalse(shareMapShown(ShareMapMode.RouteOnly, hasMapImage = false, hasRoute = false))
        assertFalse(shareMapShown(ShareMapMode.None, hasMapImage = true, hasRoute = true))
    }
}
