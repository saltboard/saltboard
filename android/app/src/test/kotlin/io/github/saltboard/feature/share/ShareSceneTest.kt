// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import io.github.saltboard.core.ui.art.SceneLight
import io.github.saltboard.core.ui.art.SportMotif
import io.github.saltboard.core.ui.session.SessionMetricKind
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
            "indoor_rowing" to SportMotif.Rowing,
        )
        expected.forEach { (typeKey, motif) ->
            assertEquals(typeKey, motif, shareScene(typeKey, surfArt = true))
        }
        // Not everything looks the same.
        assertEquals(expected.size, expected.values.toSet().size)
    }

    @Test
    fun theRidingTimeOfAPreviewFitsItsWaves() {
        fun seconds(clock: String) =
            clock.split(':').fold(0) { sum, part -> sum * 60 + part.toInt() }
        val riders = PreviewSport.entries.filter { it.hero.kind == SessionMetricKind.Waves }
        assertEquals(listOf(PreviewSport.Wakesurf, PreviewSport.Surf), riders)
        riders.forEach { sport ->
            fun time(kind: SessionMetricKind) =
                seconds(sport.metrics.first { it.kind == kind }.number)
            val longest = time(SessionMetricKind.LongestWave)
            val waves = sport.hero.count
            val riding = time(SessionMetricKind.RidingTime)
            assertTrue("$sport: $riding s on $waves waves", riding in longest until waves * longest)
        }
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
        val sunset = ShareSceneTint(SceneLight.Sun, wash = null)
        val night = ShareSceneTint(SceneLight.Moon, wash = null)
        assertEquals(sunset, shareSceneTint(ShareStyle.Sunset, darkTheme = false))
        assertEquals(night, shareSceneTint(ShareStyle.Night, darkTheme = false))
        val lagoon = shareSceneTint(ShareStyle.Lagoon, darkTheme = true)
        assertEquals(SceneLight.Sun, lagoon.light)
        assertEquals(LAGOON_SCENE_WASH, lagoon.wash)
        // Match theme follows the phone: Sunset in light, Night in dark.
        assertEquals(sunset, shareSceneTint(ShareStyle.MatchTheme, darkTheme = false))
        assertEquals(night, shareSceneTint(ShareStyle.MatchTheme, darkTheme = true))
    }

    @Test
    fun theSunOfTheGenericBackdropIsWholeBesideThePanel() {
        // It stands on the horizon with a radius of 11 % of the width (ShareBackdrop).
        ShareFormat.entries.forEach { format ->
            val story = format == ShareFormat.Story
            val gap = if (story) 30 else 26
            val radius = 0.11f * format.widthPx
            val panelTop =
                format.safeTopPx + (if (story) 40 else 48) + shareSlotHeight(format) + gap
            val above = shareHorizon(format, mapShown = false) * format.heightPx
            assertTrue("$format $above", above <= panelTop && above - radius >= 0f)
            // With a map the pill ends at the bottom margin at the latest, and the panel above it.
            val lowestPanel = format.heightPx - format.safeBottomPx -
                shareBottomMargin(format, mapShown = true) - PILL_HEIGHT - gap
            val under = shareHorizon(format, mapShown = true) * format.heightPx
            assertTrue("$format $under", under - radius >= lowestPanel)
            assertTrue("$format $under", under <= format.heightPx)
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

    private companion object {
        const val PILL_HEIGHT = 108
    }
}
