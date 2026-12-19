// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.theme.SaltboardSpacing
import io.github.saltboard.core.ui.theme.SaltboardTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The attribution line with native text layout at the QA renders' density (xxhdpi), so text
 * wraps as on a phone (#191). On a 360 dp window's line (328 dp between the gutters) at 200 %
 * font a long device model would need a second line: the line keeps the height of "Data from
 * Garmin", shows it whole instead of a cut model, and TalkBack still gets the model. Narrower,
 * the generic line itself wraps and the line keeps all its lines.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    application = android.app.Application::class,
    qualifiers = "en-rUS-w360dp-h800dp-xxhdpi",
)
class GarminSourceLabelTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var model by mutableStateOf<String?>(null)

    @Test
    fun aLongModelAt200PercentKeepsTheWholeGenericLine() {
        show(widthDp = LINE_WIDTH_DP, probe = "$GENERIC $LONG_MODEL")
        // The full text really needs two lines here: without the reserved lines the line grows.
        assertTrue("the probe wraps", layout(PROBE).lineCount >= 2)
        val before = bounds()
        assertEquals(GENERIC, shownText())
        assertEquals(1, layout(TAG).lineCount)

        model = LONG_MODEL
        compose.waitForIdle()

        assertEquals(before.height, bounds().height, 0.5f)
        // The generic line whole, never a model cut with "…".
        assertEquals(GENERIC, shownText())
        assertWhole(layout(TAG))
        assertEquals(listOf("$GENERIC $LONG_MODEL"), mergedDescription())
    }

    @Test
    fun aShortModelShowsInFullAtTheSameHeight() {
        show(widthDp = LINE_WIDTH_DP)
        val before = bounds()

        model = SHORT_MODEL
        compose.waitForIdle()

        assertEquals("$GENERIC $SHORT_MODEL", shownText())
        assertEquals(before.height, bounds().height, 0.5f)
        assertNull(mergedDescription())
    }

    @Test
    fun aNarrowLineKeepsTheLinesOfTheWrappedGenericText() {
        show(widthDp = NARROW_DP)
        val generic = layout(TAG)
        assertTrue("the generic line wraps: ${generic.lineCount}", generic.lineCount >= 2)
        val before = bounds()

        model = SHORT_MODEL
        compose.waitForIdle()

        assertEquals(before.height, bounds().height, 0.5f)
        assertWhole(layout(TAG))
    }

    @Test
    fun aGarminConnectLineKeepsAllItsLines() {
        show(widthDp = NARROW_DP, viaConnectOnly = true, probe = CONNECT)
        assertEquals(CONNECT, shownText())
        assertEquals(layout(PROBE).lineCount, layout(TAG).lineCount)
        assertWhole(layout(TAG))
    }

    @Test
    fun probeWidthsTemporary() {
        compose.setContent {
            SaltboardTheme(darkTheme = false, dynamicColor = false) {
                val density = LocalDensity.current.density
                CompositionLocalProvider(LocalDensity provides Density(density, FONT_SCALE)) {
                    Column {
                        GarminSourceLabel(
                            Modifier.width(LINE_WIDTH_DP.dp).testTag(TAG),
                            deviceModel = model,
                        )
                        val textWidth = LINE_WIDTH_DP.dp - ICON_DP.dp - SaltboardSpacing.xxs
                        Column(Modifier.width(textWidth)) {
                            Text(
                                GENERIC,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.testTag(PROBE),
                            )
                            Text(
                                GENERIC,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                minLines = 1,
                                modifier = Modifier.testTag("probe2"),
                            )
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        val out = StringBuilder()
        fun facts(tag: String, phase: String) {
            val l = layout(tag)
            val node = textNode(tag)
            out.appendLine(
                "PROBE $phase $tag '${l.layoutInput.text.text}' size=${l.size} " +
                    "mpWidth=${l.multiParagraph.width} " +
                    "maxIntr=${l.multiParagraph.intrinsics.maxIntrinsicWidth} " +
                    "constraints=${l.layoutInput.constraints} node=${node.size} " +
                    "overflowW=${l.didOverflowWidth} right0=${l.getLineRight(0)}",
            )
        }
        for (t in listOf(TAG, PROBE, "probe2")) facts(t, "before")
        model = LONG_MODEL
        compose.waitForIdle()
        for (t in listOf(TAG, PROBE, "probe2")) facts(t, "after")
        org.junit.Assert.fail(out.toString())
    }

    /**
     * The label [widthDp] wide at 200 % font, and under it [probe] as plain text in the label's
     * style and text width, to show how many lines that text takes unconstrained.
     */
    private fun show(widthDp: Int, viaConnectOnly: Boolean = false, probe: String? = null) {
        compose.setContent {
            SaltboardTheme(darkTheme = false, dynamicColor = false) {
                val density = LocalDensity.current.density
                CompositionLocalProvider(LocalDensity provides Density(density, FONT_SCALE)) {
                    Column {
                        GarminSourceLabel(
                            Modifier.width(widthDp.dp).testTag(TAG),
                            deviceModel = model,
                            viaConnectOnly = viaConnectOnly,
                        )
                        if (probe != null) {
                            Text(
                                probe,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier
                                    .width(widthDp.dp - ICON_DP.dp - SaltboardSpacing.xxs)
                                    .testTag(PROBE),
                            )
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    /** Every character of the text is laid out and drawn within the text's box: nothing is cut. */
    private fun assertWhole(layout: TextLayoutResult) {
        val text = layout.layoutInput.text.text
        val facts = "\"$text\": ${layout.lineCount} lines, width overflow " +
            "${layout.didOverflowWidth}, height ${layout.size.height} of " +
            "${layout.multiParagraph.height}"
        assertEquals(facts, text.length, layout.getLineEnd(layout.lineCount - 1))
        // Drawn inside the text's box: every line ends before its right edge (English, left to
        // right).
        for (line in 0 until layout.lineCount) {
            assertTrue(facts, layout.getLineRight(line) <= layout.size.width + 0.5f)
        }
    }

    private fun bounds(): Rect = compose.onNodeWithTag(TAG).fetchSemanticsNode().boundsInRoot

    /** The text node of [tag]: the label's own text, or the probe. */
    private fun textNode(tag: String): SemanticsNode {
        val hasLayout = SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult)
        return compose.onNode(
            hasLayout and (hasTestTag(tag) or hasAnyAncestor(hasTestTag(tag))),
            useUnmergedTree = true,
        ).fetchSemanticsNode()
    }

    private fun layout(tag: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        textNode(tag).config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results)
        return results.single()
    }

    /** What the screen shows. */
    private fun shownText(): String = layout(TAG).layoutInput.text.text

    /** What TalkBack reads instead of the shown text, if anything: on the line's one node. */
    private fun mergedDescription(): List<String>? = compose.onNode(
        hasAnyAncestor(hasTestTag(TAG)) and hasText(GENERIC, substring = true),
    ).fetchSemanticsNode().config.getOrNull(SemanticsProperties.ContentDescription)

    private companion object {
        const val TAG = "source"
        const val PROBE = "probe"
        const val FONT_SCALE = 2f
        const val ICON_DP = 16

        /** A 360 dp window less the two 16 dp gutters. */
        const val LINE_WIDTH_DP = 328

        /** Narrow enough that "Data from Garmin" wraps at 200 %. */
        const val NARROW_DP = 120

        const val GENERIC = "Data from Garmin"
        const val CONNECT = "Data via Garmin Connect"
        const val LONG_MODEL = "Forerunner 965 Solar Titanium Edition"
        const val SHORT_MODEL = "Venu"
    }
}
