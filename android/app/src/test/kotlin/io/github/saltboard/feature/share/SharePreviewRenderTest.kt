// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import io.github.saltboard.core.ui.art.SceneSetting
import io.github.saltboard.core.ui.art.SportMotif
import java.io.File
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders the real share image ([ShareCard], the composable the app captures into the PNG) for
 * every sport with a scene × Story / Post × with / without a map, Sunset style, plus one Night
 * row, with synthetic but realistic data (docs/ux-activity-extras.md 3.6). Run on request only
 * (`gradle :app:testDebugUnitTest --tests '*SharePreviewRenderTest*' -PsharePreviews`, the
 * "Share previews" workflow); the PNGs land in `app/build/share-previews/` and
 * `design/share-previews/make_sheets.py` turns them into contact sheets. Also logs the measured
 * panel and pill rows, which the composition tests use (ShareSceneCompositionTest).
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    qualifiers = "w1080dp-h1920dp-mdpi",
    application = android.app.Application::class,
)
class SharePreviewRenderTest(private val case: PreviewCase) {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    /** One image: [sport] in [format] and [style], with the map card, the route alone or neither. */
    data class PreviewCase(
        val sport: PreviewSport,
        val format: ShareFormat,
        val mapMode: ShareMapMode,
        val style: ShareStyle,
        /** Surf mode on: the tropical scene (the snow sports' twist) whatever the auto setting. */
        val surfMode: Boolean = false,
        /** The phone's dark mode, which "Match theme" follows. */
        val darkTheme: Boolean = false,
        /** Where the activity was; null is the setting without a position (the sport's own). */
        val scene: SceneSetting? = null,
        /** "Surf art": the sport's scene; the generic backdrop without it. */
        val surfArt: Boolean = true,
        /** "Show Saltboard". */
        val showBrand: Boolean = true,
        val deviceModel: String? = "fenix 8",
        /** Joined sessions on the image; 1 is a single activity. */
        val parts: Int = 1,
        /** "Show activity name". */
        val showName: Boolean = false,
    ) {
        val fileName: String
            get() = "%s-%s-%s-%s.png".format(
                if (surfMode) "surfmode" else style.name.lowercase(),
                format.name.lowercase(),
                when (mapMode) {
                    ShareMapMode.Map -> "map"
                    ShareMapMode.RouteOnly -> "route"
                    ShareMapMode.None -> "nomap"
                },
                sport.key,
            )

        override fun toString(): String = fileName
    }

    @Test
    fun render() {
        val out = System.getProperty("sharePreviews.out")
        assumeTrue("run with -PsharePreviews", out != null)
        val model = previewModel(case)
        compose.setContent { ShareCard(model, Modifier.testTag(TAG)) }
        compose.waitForIdle()
        val image = compose.onNodeWithTag(TAG).captureToImage().asAndroidBitmap()
        val dir = File(out!!).apply { mkdirs() }
        File(dir, case.fileName).outputStream().use {
            image.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        // The measured rows of the panel and the pill (px), for the composition thresholds.
        val card = compose.onNodeWithTag(TAG).fetchSemanticsNode().boundsInRoot
        val panel = compose.onNodeWithTag(SHARE_PANEL_TAG).fetchSemanticsNode().boundsInRoot
        val pill = compose.onNodeWithTag(SHARE_PILL_TAG).fetchSemanticsNode().boundsInRoot
        File(dir, "layout.csv").appendText(
            "%s,%.0f,%.0f,%.0f,%.0f,%.0f\n".format(
                case.fileName,
                panel.top - card.top,
                panel.bottom - card.top,
                pill.left - card.left,
                pill.right - card.left,
                pill.bottom - card.top,
            ),
        )
    }

    companion object {
        private const val TAG = "share-card"

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun cases(): List<Array<Any>> {
            val sunset = PreviewSport.entries.flatMap { sport ->
                ShareFormat.entries.flatMap { format ->
                    listOf(ShareMapMode.Map, ShareMapMode.None).map { map ->
                        PreviewCase(sport, format, map, ShareStyle.Sunset)
                    }
                }
            }
            val night = PreviewSport.entries.map {
                PreviewCase(it, ShareFormat.Post, ShareMapMode.None, ShareStyle.Night)
            }
            // Surf mode only changes the scenes of the sports that are not tropical by default.
            val surfMode = PreviewSport.entries
                .filter { SportMotif.fromTypeKey(it.typeKey)?.isWinter == true }
                .map {
                    PreviewCase(
                        it,
                        ShareFormat.Post,
                        ShareMapMode.None,
                        ShareStyle.Sunset,
                        surfMode = true,
                    )
                }
            return (sunset + night + surfMode).map { arrayOf<Any>(it) }
        }
    }
}
