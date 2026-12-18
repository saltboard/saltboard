// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.map

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.ResolvedTextDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.theme.SaltboardTheme
import io.github.saltboard.core.ui.theme.typographyFor
import io.github.saltboard.data.model.GeoPoint
import java.util.Locale
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The map credit over the map's stand-in on a 360 dp window (#109), with native text layout, in
 * English and Arabic at 100 % and 200 % font: it sits [MapCreditDefaults.bottom] above the map's
 * bottom edge and [MapCreditDefaults.side] from its end edge (the right in English, the left in
 * Arabic), reads "© OpenFreeMap © OpenMapTiles © OpenStreetMap" left to right in both languages,
 * takes at most two lines and follows the font scale up to [MapCreditDefaults.MAX_FONT_SCALE].
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    application = android.app.Application::class,
    qualifiers = "w360dp-h2000dp-mdpi",
)
class MapCreditRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    /** One map: its [language] (Arabic is right to left) at [fontScale]. */
    private data class Case(val language: String, val fontScale: Float) {
        val rtl: Boolean get() = language == "ar"
    }

    private val cases = listOf("en", "ar").flatMap { language ->
        listOf(1f, 2f).map { Case(language, it) }
    }

    @Test
    fun theCreditSitsAtTheBottomEndReadsLeftToRightAndStaysLegible() {
        compose.setContent {
            SaltboardTheme(darkTheme = false, dynamicColor = false) {
                Column {
                    cases.forEachIndexed { index, case ->
                        val direction = if (case.rtl) LayoutDirection.Rtl else LayoutDirection.Ltr
                        CompositionLocalProvider(
                            LocalLayoutDirection provides direction,
                            LocalDensity provides Density(1f, case.fontScale),
                        ) {
                            MaterialTheme(
                                colorScheme = MaterialTheme.colorScheme,
                                shapes = MaterialTheme.shapes,
                                typography = typographyFor(Locale.forLanguageTag(case.language)),
                            ) {
                                TrackMap(
                                    track = TRACK,
                                    lineColor = Color(0xFF00897B),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(MAP_HEIGHT.dp)
                                        .testTag("map$index"),
                                )
                            }
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        val heights = cases.mapIndexed { index, case -> case to check(index, case) }.toMap()
        // Larger text makes a larger credit, up to the cap.
        for (language in listOf("en", "ar")) {
            val small = heights.getValue(Case(language, 1f))
            val large = heights.getValue(Case(language, 2f))
            assertTrue("$language: the credit grows ($small → $large)", large > small)
        }
    }

    /** Checks the credit of map [index]; returns the height of one of its lines (px). */
    private fun check(index: Int, case: Case): Float {
        val map = compose.onNodeWithTag("map$index").fetchSemanticsNode().boundsInRoot
        val node = compose.onNode(
            hasTestTag(MAP_CREDIT_TAG) and hasAnyAncestor(hasTestTag("map$index")),
        ).fetchSemanticsNode()
        val credit = node.boundsInRoot
        val bottom = map.bottom - credit.bottom
        assertNear("$case: bottom margin", MapCreditDefaults.bottom.value, bottom)
        assertEndMargin(case, map, credit)

        val results = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results)
        val layout = results.single()
        val text = layout.layoutInput.text.text
        assertEquals("©\u00A0OpenFreeMap ©\u00A0OpenMapTiles ©\u00A0OpenStreetMap", text)
        val direction = layout.getParagraphDirection(0)
        assertEquals("$case: left to right", ResolvedTextDirection.Ltr, direction)
        // Every "©" stands just before its name, on the left: the bidi algorithm moved none, and
        // the no-break space keeps them on one line.
        var at = text.indexOf('©')
        while (at >= 0) {
            val sign = layout.getBoundingBox(at)
            val name = layout.getBoundingBox(at + 2)
            assertEquals("$case: \"©\" at $at on its name's line", name.top, sign.top)
            assertTrue("$case: \"©\" at $at before its name", sign.right <= name.left)
            at = text.indexOf('©', at + 1)
        }
        assertTrue("$case: ${layout.lineCount} lines", layout.lineCount <= 2)
        val scale = minOf(case.fontScale, MapCreditDefaults.MAX_FONT_SCALE)
        assertEquals("$case: font scale", scale, layout.layoutInput.density.fontScale)
        return layout.getLineBottom(0) - layout.getLineTop(0)
    }

    private fun assertEndMargin(case: Case, map: Rect, credit: Rect) {
        val margin = if (case.rtl) credit.left - map.left else map.right - credit.right
        assertNear("$case: end margin", MapCreditDefaults.side.value, margin)
    }

    private fun assertNear(message: String, expected: Float, actual: Float) =
        assertTrue("$message: $actual, expected $expected", abs(expected - actual) < 0.5f)

    private companion object {
        /** Height of each map (dp): about the activity detail's header on a small phone. */
        const val MAP_HEIGHT = 240

        val TRACK = listOf(
            GeoPoint(lat = -33.060, lon = 68.250),
            GeoPoint(lat = -33.050, lon = 68.260),
        )
    }
}
