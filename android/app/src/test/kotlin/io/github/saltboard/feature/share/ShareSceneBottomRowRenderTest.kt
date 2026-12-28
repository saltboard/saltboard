// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import android.graphics.Bitmap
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
import io.github.saltboard.core.ui.art.SceneLight
import io.github.saltboard.core.ui.art.SceneSetting
import io.github.saltboard.core.ui.art.SportMotif
import io.github.saltboard.core.ui.art.sceneSettings
import io.github.saltboard.core.ui.art.sportCore
import io.github.saltboard.core.ui.art.sportSceneParts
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
 * below the scene (#266). Renders the real [ShareCard] for every motif × scene setting × sun /
 * moon × Story / Post × with / without a map and checks that the image's last pixel row is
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
        val light: SceneLight,
        val format: ShareFormat,
        val map: Boolean,
    ) {
        override fun toString() = "${sport.key} $setting $light $format map=$map"
    }

    @Test
    fun theSceneRunsIntoItsLastRowInOneColourInEveryScene() {
        val sports = PreviewSport.entries.distinctBy { SportMotif.fromTypeKey(it.typeKey) }
        val cases = sports.flatMap { sport ->
            sceneSettings(checkNotNull(SportMotif.fromTypeKey(sport.typeKey))).flatMap { setting ->
                SceneLight.entries.flatMap { light ->
                    ShareFormat.entries.flatMap { format ->
                        listOf(true, false).map { map -> Case(sport, setting, light, format, map) }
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
            // SportArtBackdrop stretches the scene's last row while the scene ends above the
            // image's height. Under a map the figure stands low, and a scene may run past the
            // image's bottom: it shows no last row, so the rule does not apply there. An image
            // without a map never crops the scene, so skipping one of them fails.
            val covers = compose.measuredCovers(TAG)
            val bottom = sceneBottom(case, covers)
            val cropped = bottom > case.format.heightPx + CROP_MARGIN_PX
            if (cropped && !case.map) {
                return@mapNotNull "$case: scene bottom $bottom is past the image's bottom"
            }
            val image = compose.onNodeWithTag(TAG).captureToImage().asAndroidBitmap()
            try {
                unevenCover(image, covers)?.let { return@mapNotNull "$case: $it" }
                if (cropped) return@mapNotNull null
                stretched++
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

    /**
     * Behind the panel lies one plain colour: a column of it left of the text, which would show a
     * foam line, a wave or a peak of the scene under the text (#412).
     */
    private fun unevenCover(image: Bitmap, covers: ShareCovers): String? {
        val x = covers.panel.left.toInt() + PANEL_PADDING_PX / 2
        val from = covers.panel.top.toInt() + PANEL_CORNER_PX
        val colors = (from until covers.panel.bottom.toInt() - PANEL_CORNER_PX)
            .map { image.getPixel(x, it) }
        val line = colors.indexOfFirst { channelDistance(it, colors.first()) > TOLERANCE }
        return "another colour at y ${from + line} of the panel".takeIf { line >= 0 }
    }

    /** The bottom (px) of the scene in the rendered image, as [ShareCard] places it. */
    private fun sceneBottom(case: Case, covers: ShareCovers): Float {
        val motif = checkNotNull(SportMotif.fromTypeKey(case.sport.typeKey))
        val parts = sportSceneParts(motif, case.setting, case.light)
        val core = sportCore(motif, case.setting)
        return shareScenePlacement(case.format, case.map, core, parts, covers).bottom
    }

    /** The preview model of [case] with its scene setting under its light. */
    private fun model(case: Case): ShareCardModel {
        val base = previewModel(
            PreviewCase(
                case.sport,
                case.format,
                if (case.map) ShareMapMode.Map else ShareMapMode.None,
                ShareStyle.Sunset,
            ),
        )
        return ShareCardModel(
            content = base.content,
            format = base.format,
            palette = SharePalette.of(case.light),
            mapMode = base.mapMode,
            routes = base.routes,
            runMarkers = base.runMarkers,
            mapImage = base.mapImage,
            showPlace = base.showPlace,
            secondary = base.secondary,
            showSweat = base.showSweat,
            scene = base.scene,
            sceneSetting = case.setting,
        )
    }

    private fun channelDistance(a: Int, b: Int): Int = listOf(0, 8, 16, 24).maxOf { shift ->
        abs(((a ushr shift) and 0xFF) - ((b ushr shift) and 0xFF))
    }

    private companion object {
        const val TAG = "share-card"
        const val TOLERANCE = 2

        /** The panel's side padding, free of text, and the height its rounded corners take at most. */
        const val PANEL_PADDING_PX = 54
        const val PANEL_CORNER_PX = 90

        /** Columns beside the panel and the pill; negative ones count from the right edge. */
        val SIDE_COLUMNS_PX = listOf(2, 20, -20, -2)

        /** Rounding slack (px) for a scene that ends exactly at the image's bottom. */
        const val CROP_MARGIN_PX = 0.5f
    }
}
