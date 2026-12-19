// SPDX-FileCopyrightText: 2026 Bartłomiej Krukowski and the Saltboard contributors
// SPDX-License-Identifier: Apache-2.0

package io.github.saltboard.core.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.saltboard.core.ui.theme.SaltboardTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * [AutoSizeNumber] with native text layout at 100 % and 200 % font (design.md 8: a hero number
 * never truncates): a number that fits keeps its style's size; one too wide for its tile shrinks
 * on one line until it fits, never below the 14 sp minimum. Widths are compared with the same
 * text laid out at the style's size on one unbounded line. mdpi, so 1 px = 1 dp.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(
    sdk = [35],
    qualifiers = "en-w400dp-h2000dp-mdpi",
    application = android.app.Application::class,
)
class AutoSizeNumberRenderTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    /** [text] in a tile [widthDp] wide at [fontScale]. */
    private data class Case(val text: String, val widthDp: Int, val fontScale: Float) {
        val tag: String get() = "$text@$widthDp@$fontScale"
    }

    /** The style's font size (sp). */
    private var styleSize = 0f

    private val cases = listOf(1f, 2f).flatMap { scale ->
        listOf(Case(SHORT, WIDE, scale), Case(LONG, narrow(scale), scale))
    }

    @Test
    fun aNumberThatFitsKeepsItsSizeAndAWideOneShrinksOnOneLine() {
        compose.setContent {
            val density = LocalDensity.current.density
            SaltboardTheme(darkTheme = false, dynamicColor = false) {
                val style = MaterialTheme.typography.displaySmall
                styleSize = style.fontSize.value
                Column {
                    cases.forEach { case ->
                        CompositionLocalProvider(
                            LocalDensity provides Density(density, case.fontScale),
                        ) {
                            Box(Modifier.width(case.widthDp.dp).testTag(case.tag)) {
                                AutoSizeNumber(case.text, style)
                            }
                            // The same text at the style's size on one unbounded line.
                            Box(
                                Modifier
                                    .wrapContentWidth(unbounded = true)
                                    .testTag(REF + case.tag),
                            ) { BasicText(case.text, style = style, softWrap = false) }
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        for (case in cases) {
            val auto = layout(case.tag)
            val natural = width(layout(REF + case.tag))
            val shown = width(auto)
            assertEquals("$case: one line", 1, auto.lineCount)
            assertTrue("$case: fits its tile ($shown px)", shown <= case.widthDp + 0.5f)
            if (natural <= case.widthDp) {
                assertEquals("$case: keeps its size", natural, shown, 0.5f)
            } else {
                assertTrue("$case: shrinks ($shown < $natural px)", shown < natural)
                // Never below the minimum: at 14 sp it is at least this wide.
                val atMinimum = natural * MIN_SP / styleSize
                assertTrue("$case: not below 14 sp ($shown px)", shown >= atMinimum - 1f)
            }
        }
        // The long number really needs shrinking, at both font scales.
        for (scale in listOf(1f, 2f)) {
            val case = Case(LONG, narrow(scale), scale)
            val natural = width(layout(REF + case.tag))
            assertTrue("$case: too wide at full size ($natural px)", natural > case.widthDp)
        }
    }

    /**
     * The narrow tile at [scale]: wider at 200 %, so the long number needs shrinking at both
     * scales and still fits at the 14 sp minimum. Android's non-linear font scaling grows a 36 sp
     * number less than twice at 200 %, so the tile grows less than twice too.
     */
    private fun narrow(scale: Float): Int = if (scale > 1f) NARROW_LARGE_FONT else NARROW

    private fun layout(tag: String): TextLayoutResult {
        val node = compose.onNode(
            hasAnyAncestor(hasTestTag(tag)) and
                SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult),
        ).fetchSemanticsNode()
        val results = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results)
        return results.single()
    }

    /** Width (px) of the text on one line at the size it was laid out at. */
    private fun width(layout: TextLayoutResult): Float =
        layout.multiParagraph.intrinsics.maxIntrinsicWidth

    private companion object {
        const val SHORT = "7h 16m"
        const val LONG = "1,234,567,890"
        const val WIDE = 360
        const val NARROW = 150
        const val NARROW_LARGE_FONT = 220
        const val MIN_SP = 14f
        const val REF = "natural:"
    }
}
