// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import io.github.saltboard.core.ui.art.SceneBox
import io.github.saltboard.core.ui.art.SkyCloud
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Attribution pill and pinned preview rules of the Share screen (docs/ux-activity-extras.md 3). */
class ShareLayoutTest {
    @Test
    fun pillIconCornerIsAsFarFromTheRoundEndAsFromTheTop() {
        val pad = pillIconStartPadding()
        assertEquals(34f, pad, 0f)
        // The pill's round end: a circle of radius R around (R, R); the icon's top-start corner
        // arc is centred at (pad + corner, vertical + corner).
        val r = PILL_VERTICAL_PX + PILL_ICON_PX / 2f
        val cx = pad + PILL_ICON_CORNER_PX
        val cy = PILL_VERTICAL_PX + PILL_ICON_CORNER_PX
        val gap = r - hypot((r - cx).toDouble(), (r - cy).toDouble()) - PILL_ICON_CORNER_PX
        assertEquals(PILL_VERTICAL_PX.toDouble(), gap, 0.01)
        // A plain 18 px start padding would leave the corner cramped.
        val oldGap = r - hypot((r - 38f).toDouble(), (r - cy).toDouble()) - PILL_ICON_CORNER_PX
        assertTrue(oldGap < PILL_VERTICAL_PX - 4)
    }

    @Test
    fun garminAttributionStaysWithoutTheBrand() {
        val withModel = ShareSource.of(notFromGarmin = false, deviceModel = "fenix 8 Solar")
        assertEquals(ShareSource.GarminDevice("fenix 8 Solar"), withModel)
        assertEquals(ShareSource.Garmin, ShareSource.of(false, null))
        assertEquals(ShareSource.Garmin, ShareSource.of(false, " "))
        assertEquals(ShareSource.GarminConnect, ShareSource.of(true, "Forerunner"))
        val off = ShareAttribution(showBrand = false, source = withModel)
        assertFalse(off.showBrand)
        // The device model is part of the required line whenever it is known.
        assertEquals(ShareSource.GarminDevice("fenix 8 Solar"), off.source)
    }

    @Test
    fun previewIsLargeAtRestAndPinnedAtLessThanHalf() {
        val phone = sharePreviewHeights(viewportDp = 680f)
        assertEquals(SHARE_PREVIEW_MAX_DP, phone.expanded, 0f)
        assertEquals(680f * 0.42f, phone.collapsed, 0.01f)
        assertTrue(phone.collapsed <= 680f / 2f)
        // Landscape: a short viewport pins a smaller preview, never below the minimum.
        val landscape = sharePreviewHeights(viewportDp = 300f)
        assertEquals(SHARE_PREVIEW_MIN_DP, landscape.collapsed, 0f)
        assertTrue(landscape.expanded >= landscape.collapsed)
        assertTrue(landscape.expanded < phone.expanded)
        // Large font leaves the options more room.
        val big = sharePreviewHeights(viewportDp = 680f, fontScale = 2f)
        assertTrue(big.collapsed < phone.collapsed)
        assertTrue(big.expanded < phone.expanded)
    }

    @Test
    fun theCloudsOutsideASceneStandInFreeSky() {
        // Above the map of a story, which begins at y 310; a post has no sky there.
        val band = SceneBox(0f, 110f, 1080f, 280f)
        val above = shareSkyClouds(ShareFormat.Story, mapShown = true).map { it.box }
        assertEquals(2, above.size)
        assertTrue("$above", above.all(band::holds) && !above[0].overlaps(above[1]))
        assertTrue(above.none { it.centerX in 440f..640f })
        assertEquals(emptyList<SkyCloud>(), shareSkyClouds(ShareFormat.Post, mapShown = true))
        ShareFormat.entries.forEach { format ->
            // Beside the sun of the generic backdrop and its light, right of the middle.
            val horizon = shareHorizon(format, mapShown = false) * format.heightPx
            val y = horizon - minOf(horizon / 2, 0.3f * 1080)
            val sun = SceneBox(0.72f * 1080, y, 0.72f * 1080, y).grown(0.117f * 1080)
            val clouds = shareSkyClouds(format, mapShown = false).map { it.box }
            val sky = SceneBox(28f, 28f, 1052f, horizon - 100f)
            assertTrue("$format $clouds", clouds.size >= 2 && clouds.all(sky::holds))
            assertTrue("$format $clouds and $sun", clouds.none(sun::overlaps))
        }
    }

    @Test
    fun theSessionsLinesLeaveTheOptionsRoom() {
        assertTrue(shareSessionsAbovePreview(viewportDp = 620f))
        assertTrue(shareSessionsAbovePreview(viewportDp = 620f, fontScale = 1.3f))
        // Landscape, and a large font on a small phone.
        assertFalse(shareSessionsAbovePreview(viewportDp = 220f))
        assertFalse(shareSessionsAbovePreview(viewportDp = 620f, fontScale = 2f))
    }

    @Test
    fun scrollingCollapsesThenPinsAndPullingDownExpands() {
        val h = sharePreviewHeights(viewportDp = 680f)
        var c = 0f
        c = h.collapseBy(c, -50f)
        assertEquals(50f, c, 0f)
        assertEquals(h.expanded - 50f, h.at(c), 0f)
        c = h.collapseBy(c, -10_000f)
        assertEquals(h.range, c, 0f)
        assertEquals(h.collapsed, h.at(c), 0f)
        c = h.collapseBy(c, 10_000f)
        assertEquals(0f, c, 0f)
        assertEquals(h.expanded, h.at(-5f), 0f)
    }
}
