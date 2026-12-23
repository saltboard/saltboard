// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import io.github.saltboard.core.ui.art.SceneSetting
import io.github.saltboard.core.ui.art.SportMotif
import io.github.saltboard.core.ui.art.sportSubject
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The share image stretches the scene's last row down to its bottom edge (SportArtBackdrop), so a
 * shape that touches that row without spanning the whole width becomes a column with a corner
 * below the scene (#266). Renders the real [ShareCard] for every motif × scene setting × light /
 * dark paints × Story / Post × with / without a map and checks that the image's last pixel row is
 * one colour (±2 per channel) wherever the image stretches the row. The generator checks the
 * same rule on the scene data (design/sport-art/art.py `check_bottom_row`).
 *
 * From the join of the scene and the stretched row down, the side columns are one colour too: no
 * hairline under the scene (#271).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    qualifiers = "w1080dp-h1920dp-mdpi",
    application = android.app.Application::class,
)
class ShareSceneBottomRowRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private data class Case(
        val sport: PreviewSport,
        val setting: SceneSetting,
        val dark: Boolean,
        val format: ShareFormat,
        val map: Boolean,
    ) {
        override fun toString() = "${sport.key} $setting dark=$dark $format map=$map"
    }

    @Test
    fun theSceneRunsIntoItsLastRowInOneColourInEveryScene() {
        val sports = PreviewSport.entries.distinctBy { SportMotif.fromTypeKey(it.typeKey) }
        val cases = sports.flatMap { sport ->
            SceneSetting.entries.flatMap { setting ->
                listOf(false, true).flatMap { dark ->
                    ShareFormat.entries.flatMap { format ->
                        listOf(true, false).map { map -> Case(sport, setting, dark, format, map) }
                    }
                }
            }
        }
        var model by mutableStateOf(model(cases.first()))
        compose.setContent { ShareCard(model, Modifier.testTag(TAG)) }
        var stretched = 0
        val failures = cases.mapNotNull { case ->
            compose.runOnIdle { model = model(case) }
            compose.waitForIdle()
            // SportArtBackdrop stretches the scene's last row while the band ends above the
            // image's height; a band that ends exactly there (the map's default band) shows that
            // row as the image's last one, so both are checked. Only a band that runs past the
            // bottom (a tall subject shrunk into the post's band under the map) crops the scene
            // and shows no last row: the rule does not apply there. A story and an image without
            // a map never crop the scene, so skipping one of them fails.
            val bottom = sceneBottom(case)
            if (bottom > case.format.heightPx + CROP_MARGIN_PX) {
                if (case.format == ShareFormat.Story || !case.map) {
                    return@mapNotNull "$case: scene bottom $bottom is past the image's bottom"
                }
                return@mapNotNull null
            }
            stretched++
            val image = compose.onNodeWithTag(TAG).captureToImage().asAndroidBitmap()
            try {
                val row = IntArray(image.width)
                image.getPixels(row, 0, image.width, 0, image.height - 1, image.width, 1)
                val spread = row.maxOf { channelDistance(it, row[0]) }
                if (spread > TOLERANCE) return@mapNotNull "$case: last row differs by $spread"
                val join = (bottom.toInt() - 1).coerceAtMost(image.height - 1)
                val line = (join until image.height).firstOrNull { y ->
                    SIDE_COLUMNS_PX.any { x ->
                        val side = if (x < 0) image.width + x else x
                        channelDistance(image.getPixel(side, y), row[side]) > TOLERANCE
                    }
                }
                line?.let { "$case: a line at y $it under the scene, which ends at $bottom" }
            } finally {
                // 8 MB outside the Java heap each: hundreds of them would fill the CI runner's
                // memory before the garbage collector sees a reason to free them.
                image.recycle()
            }
        }
        assertTrue(failures.joinToString("\n"), failures.isEmpty())
        // A backstop: every case but the cropped posts with a map is checked.
        val checked = "only $stretched of ${cases.size} cases stretch the row"
        assertTrue(checked, stretched >= cases.size / 2)
    }

    /** The bottom (px) of the scene's band in the rendered image, as [ShareCard] places it. */
    private fun sceneBottom(case: Case): Float {
        val card = compose.onNodeWithTag(TAG).fetchSemanticsNode().boundsInRoot
        val panel = compose.onNodeWithTag(SHARE_PANEL_TAG).fetchSemanticsNode().boundsInRoot
        val pill = compose.onNodeWithTag(SHARE_PILL_TAG).fetchSemanticsNode().boundsInRoot
        val band = shareFreeBand(
            case.format,
            case.map,
            panel.top - card.top,
            pill.bottom - card.top,
        )
        val subject = sportSubject(checkNotNull(SportMotif.fromTypeKey(case.sport.typeKey)))
        return shareScenePlacement(case.format, case.map, subject, band).bottom
    }

    /** The preview model of [case] with its scene setting and light or dark paints. */
    private fun model(case: Case): ShareCardModel {
        val base = previewModel(
            SharePreviewRenderTest.PreviewCase(
                case.sport,
                case.format,
                if (case.map) ShareMapMode.Map else ShareMapMode.None,
                ShareStyle.Sunset,
            ),
        )
        return ShareCardModel(
            content = base.content,
            format = base.format,
            palette = base.palette,
            mapMode = base.mapMode,
            routes = base.routes,
            runMarkers = base.runMarkers,
            mapImage = base.mapImage,
            showPlace = base.showPlace,
            secondary = base.secondary,
            showSweat = base.showSweat,
            scene = base.scene,
            sceneTint = ShareSceneTint(dark = case.dark, wash = null),
            sceneSetting = case.setting,
        )
    }

    private fun channelDistance(a: Int, b: Int): Int = listOf(0, 8, 16, 24).maxOf { shift ->
        abs(((a ushr shift) and 0xFF) - ((b ushr shift) and 0xFF))
    }

    private companion object {
        const val TAG = "share-card"
        const val TOLERANCE = 2

        /** Columns beside the panel and the pill; negative ones count from the right edge. */
        val SIDE_COLUMNS_PX = listOf(2, 20, -20, -2)

        /** Rounding slack (px) for a band that ends exactly at the image's bottom. */
        const val CROP_MARGIN_PX = 0.5f
    }
}
