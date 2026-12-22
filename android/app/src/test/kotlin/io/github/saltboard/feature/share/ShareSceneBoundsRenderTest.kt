// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.feature.share

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import io.github.saltboard.core.ui.art.sportSubject
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders the real [ShareCard] for every sport scene × Story / Post × with / without a map and
 * checks, with the panel and pill rows it really measures, that the scene's subject group (figure,
 * gear, palms or side props, and the walk scene's sun) lies inside the exported image and clear of
 * the panel and pill (e.g. the walk scene's palm stays inside the story image).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    qualifiers = "w1080dp-h1920dp-mdpi",
    application = android.app.Application::class,
)
class ShareSceneBoundsRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun everySubjectGroupIsInsideTheImage() {
        val cases = PreviewSport.entries.flatMap { sport ->
            ShareFormat.entries.flatMap { format ->
                listOf(ShareMapMode.Map, ShareMapMode.None).map { map ->
                    SharePreviewRenderTest.PreviewCase(sport, format, map, ShareStyle.Sunset)
                }
            }
        }
        var model by mutableStateOf(previewModel(cases.first()))
        compose.setContent { ShareCard(model, Modifier.testTag(TAG)) }
        cases.forEach { case ->
            compose.runOnIdle { model = previewModel(case) }
            compose.waitForIdle()
            val card = compose.onNodeWithTag(TAG).fetchSemanticsNode().boundsInRoot
            val panel = compose.onNodeWithTag(SHARE_PANEL_TAG).fetchSemanticsNode().boundsInRoot
            val pill = compose.onNodeWithTag(SHARE_PILL_TAG).fetchSemanticsNode().boundsInRoot
            val f = case.format
            val mapShown = case.mapMode != ShareMapMode.None
            val scene = model.scene
            assertNotNull(case.fileName, scene)
            val band = shareFreeBand(f, mapShown, panel.top - card.top, pill.bottom - card.top)
            val subject = sportSubject(scene!!)
            val place = shareScenePlacement(f, mapShown, subject, band)
            val (l, t, r, b) = place.subjectRect(subject, f.widthPx)
            val what = "${case.fileName}: subject $l,$t..$r,$b, band ${band.top}..${band.bottom}"
            assertTrue(what, l >= 0f && r <= f.widthPx && t >= 0f && b <= f.heightPx)
            assertTrue(what, t >= band.top - 0.5f && b <= band.bottom + 0.5f)
        }
    }

    private companion object {
        const val TAG = "share-card"
    }
}
