// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import io.github.saltboard.core.ui.art.SportMotif
import io.github.saltboard.core.ui.art.sportSubject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The sport scene's subject group in the share image: the data panel never covers a sail, and
 * the boat is centred with the rider. Rows of the panel and the pill are the
 * ones the real ShareCard renders ([ShareSceneBoundsRenderTest] checks the subjects against the
 * card itself), checked over a range around them.
 */
class ShareSceneCompositionTest {
    /** Column top, map height, column spacing, pill height (px) per format: ShareCard's layout. */
    private data class Column(val top: Float, val map: Float, val slot: Float, val gap: Float)

    private val story = Column(top = 310f, map = 500f, slot = 420f, gap = 30f)
    private val post = Column(top = 48f, map = 520f, slot = 400f, gap = 26f)
    private val pillHeight = 108f

    /** Measured panel heights: 484 (story), 448 (post); checked from a short to a tall panel. */
    private fun panelHeights(format: ShareFormat) =
        if (format == ShareFormat.Story) listOf(440f, 484f, 510f) else listOf(400f, 448f, 470f)

    private fun column(format: ShareFormat) = if (format == ShareFormat.Story) story else post

    private fun free(format: ShareFormat, map: Boolean, panel: Float): ShareFreeBand {
        val c = column(format)
        val panelTop = c.top + (if (map) c.map else c.slot) + c.gap
        val pillBottom = panelTop + panel + c.gap + pillHeight
        return shareFreeBand(format, map, panelTop, pillBottom)
    }

    @Test
    fun theFreeBandMatchesTheMeasuredLayout() {
        // The card draws: story map 840 / 1462, story no map 760, post map 594 / 1176, post no map 474.
        assertEquals(ShareFreeBand(1462f, 1760f), free(ShareFormat.Story, true, 484f))
        assertEquals(ShareFreeBand(270f, 760f), free(ShareFormat.Story, false, 484f))
        assertEquals(ShareFreeBand(1176f, 1350f), free(ShareFormat.Post, true, 448f))
        assertEquals(ShareFreeBand(0f, 474f), free(ShareFormat.Post, false, 448f))
    }

    @Test
    fun everySubjectIsWholeAndClearOfThePanelAndPill() {
        SportMotif.entries.forEach { motif ->
            val subject = sportSubject(motif)
            ShareFormat.entries.forEach { format ->
                listOf(true, false).forEach { map ->
                    panelHeights(format).forEach { panel ->
                        val band = free(format, map, panel)
                        val place = shareScenePlacement(format, map, subject, band)
                        val (l, t, r, b) = place.subjectRect(subject, format.widthPx)
                        val what = "$motif $format map=$map panel=$panel: $l,$t..$r,$b in " +
                            "${band.top}..${band.bottom} at ${place.scale}"
                        assertTrue(what, place.scale >= SHARE_SCENE_MIN_SCALE)
                        assertTrue(what, t >= band.top + SHARE_SUBJECT_MARGIN_PX - 0.5f)
                        assertTrue(what, b <= band.bottom - SHARE_SUBJECT_MARGIN_PX + 0.5f)
                        assertTrue(what, l >= SHARE_SUBJECT_SIDE_MARGIN_PX - 0.5f)
                        assertTrue(what, r <= format.widthPx - SHARE_SUBJECT_SIDE_MARGIN_PX + 0.5f)
                        // The group (boat, rope and rider; kite and rider; sail and sailor) is
                        // centred across the image, within 8 %.
                        val centre = (l + r) / 2f
                        assertEquals(what, format.widthPx / 2f, centre, format.widthPx * 0.08f)
                    }
                }
            }
        }
    }

    @Test
    fun wakesurfKeepsItsReferenceScale() {
        // The reference composition (rider's head about at sun height): the wakesurf
        // group fits every band at the default scale, so it is only moved, never shrunk.
        val subject = sportSubject(SportMotif.Wakesurf)
        ShareFormat.entries.forEach { format ->
            listOf(true, false).forEach { map ->
                val base = shareSceneBand(format, map)
                val place = shareScenePlacement(format, map, subject, free(format, map, 448f))
                val height = place.bottom - place.top
                assertEquals("$format map=$map", base.bottom - base.top, height, 0.01f)
            }
        }
    }

    @Test
    fun withoutAMeasuredBandTheDefaultBandIsUsedCentredOnTheGroup() {
        val subject = sportSubject(SportMotif.Windsurf)
        val place = shareScenePlacement(ShareFormat.Post, true, subject, null)
        val base = shareSceneBand(ShareFormat.Post, true)
        assertEquals(base.top, place.top, 0f)
        assertEquals(subject.centerX, place.centerX, 0f)
    }

    @Test
    fun everySceneSportHasARenderedPreview() {
        val withScene = SportMotif.entries.toSet()
        assertEquals(withScene, PREVIEW_MOTIFS.filterNotNull().toSet())
    }
}
