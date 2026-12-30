// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import io.github.saltboard.core.ui.art.SceneBox
import io.github.saltboard.core.ui.art.ScenePartKind
import io.github.saltboard.core.ui.art.sportCore
import io.github.saltboard.core.ui.art.sportSceneParts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders the real [ShareCard] for every sport scene × Story / Post × with / without a map and checks,
 * with the panel and the pill it really measures, the layout of the image and that the core of the
 * scene and the parts around it are whole and clear of the panel and the pill
 * ([ShareScenePlacementTest] checks every rule for every scene setting).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    qualifiers = "w1080dp-h1920dp-mdpi",
    application = android.app.Application::class,
)
class ShareSceneRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun everySceneIsWholeOnTheRenderedCard() {
        val cases = PreviewSport.entries.flatMap { sport ->
            ShareFormat.entries.flatMap { format ->
                listOf(ShareMapMode.Map, ShareMapMode.None).map { map ->
                    PreviewCase(sport, format, map, ShareStyle.Sunset)
                }
            }
        }
        var model by mutableStateOf(previewModel(cases.first()))
        compose.setContent { ShareCard(model, Modifier.testTag(TAG)) }
        cases.forEach { case ->
            compose.runOnIdle { model = previewModel(case) }
            compose.waitForIdle()
            val covers = compose.measuredCovers(TAG)
            val f = case.format
            val mapShown = case.mapMode != ShareMapMode.None
            val scene = checkNotNull(model.scene) { case.label }
            val core = sportCore(scene, model.sceneSetting)
            val parts = sportSceneParts(scene, model.sceneSetting, model.palette.light)
            val place = shareScenePlacement(f, mapShown, core, parts, covers)
            val rect = place.toImage(core.reach, f.widthPx.toFloat())
            val spaces = shareCoreSpaces(f, mapShown, covers)
            assertTrue(
                "${case.label}: core $rect, spaces $spaces",
                spaces.any { it.grown(0.5f).holds(rect) },
            )
            val image = SceneBox(0f, 0f, f.widthPx.toFloat(), f.heightPx.toFloat())
            shownParts(parts, place, f.widthPx.toFloat()).forEach { (part, box) ->
                val what = "${case.label}: ${part.kind} $box, $covers"
                val window = part.kind == ScenePartKind.Window
                assertTrue(what, window || image.holds(box))
                assertTrue(what, !box.overlaps(covers.panel))
                assertTrue(what, window || !box.overlaps(covers.pill))
            }
        }
    }

    @Test
    fun aPostWithoutAMapIsMoreThanHalfScene() {
        val case = PreviewCase(
            PreviewSport.Run,
            ShareFormat.Post,
            ShareMapMode.None,
            ShareStyle.Sunset,
        )
        compose.setContent { ShareCard(previewModel(case), Modifier.testTag(TAG)) }
        val (panel, pill) = compose.measuredCovers(TAG)
        val height = ShareFormat.Post.heightPx
        assertTrue("panel $panel", panel.top >= 0.52f * height)
        // The attribution stands at the bottom with the margin of the sides around it.
        assertEquals("pill $pill", height - 48f, pill.bottom, 1f)
    }

    private companion object {
        const val TAG = "share-card"
    }
}

/** The panel and the pill of the [ShareCard] tagged [cardTag], in pixels of the image. */
internal fun ComposeTestRule.measuredCovers(cardTag: String): ShareCovers {
    val card = onNodeWithTag(cardTag).fetchSemanticsNode().boundsInRoot
    fun box(tag: String) = onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
        .translate(-card.left, -card.top)
        .run { SceneBox(left, top, right, bottom) }
    return ShareCovers(box(SHARE_PANEL_TAG), box(SHARE_PILL_TAG))
}
